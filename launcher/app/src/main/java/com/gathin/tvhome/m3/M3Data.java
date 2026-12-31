package com.gathin.tvhome.m3;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Where every row comes from:
 *  - Xperience (the add-on Nuvio is set up with): For you, Movies, Shows and genre catalogs, cached on disk
 *    and refreshed once they are an hour old. Play opens Nuvio's stream picker (movies), Details opens the title's page in Nuvio, Trailer
 *    opens the trailer in YouTube.
 *  - Nuvio's own Continue watching entries in the TV provider (Play resumes where you left off).
 *  - YouTube's preview channels in the TV provider (Subscriptions, Recommended, ...).
 *  - TiviMate, launched for Live TV (it publishes nothing to the TV provider).
 * Sample mode (--ez m3_demo true) fills the Nuvio and YouTube rows from Xperience, for an emulator.
 */
public final class M3Data {
    private M3Data() {}

    static final String TAG = "M3Home";
    /** Nuvio's own two builds: Google Play's and GitHub's. Forks may have any name: see nuvios(). */
    static final String NUVIO_PLAY = "com.nuvio.app", NUVIO_GITHUB = "com.nuvio.tv";
    /** The screen that takes a title to open. Builds and forks keep its class name when they change their package. */
    private static final String NUVIO_MAIN = "com.nuvio.tv.MainActivity";
    static final String KEY_NUVIO = "nuvio_pkg";
    /** The Nuvio in use, for the titles' intents. Kept by nuvio(). */
    private static volatile List<ComponentName> nuviosKnown;
    private static volatile long nuviosAt;
    private static volatile ComponentName nuvioMain = new ComponentName(NUVIO_PLAY, NUVIO_MAIN);
    public static final String YOUTUBE = "com.google.android.youtube.tv";
    public static final String TIVIMATE = "ar.tvplayer.tv";
    public static final String SPARKLE = "se.hedekonsult.sparkle";
    static final String PREFS = "m3";
    /** The first add-on in use. Older versions knew only this one. */
    static final String KEY_XP = "xperience_manifest";
    private static final String KEY_ADDONS = "addons";
    static final String KEY_DEMO = "demo";
    private static final long TTL = 60 * 60 * 1000L;

    /** Your sources first in the apps row, then the rest alphabetically. */
    private static final List<String> APP_ORDER = Arrays.asList(TIVIMATE, YOUTUBE, "com.netflix.ninja",
            "com.amazon.amazonvideo.livingroom", "in.startv.hotstar", "com.spotify.tv.android", "com.android.vending");

    /** Genre tiles: key in the Xperience catalog ids, label, and the expressive shape (lobes, depth). */
    public static final String[][] GENRES = {
            {"action", "Action"}, {"comedy", "Comedy"}, {"drama", "Drama"}, {"thriller", "Thriller"},
            {"scifi", "Sci-Fi"}, {"horror", "Horror"}, {"romance", "Romance"}, {"crime", "Crime"},
            {"bollywood", "Bollywood"}, {"animation", "Animated"}, {"documentary", "Documentary"},
            {"fantasy", "Fantasy"}, {"mystery", "Mystery"}, {"family", "Family"}, {"anime", "Anime"}};

    public static final class Item {
        public String title, subtitle, meta, description, genre;
        public String poster, backdrop, wide;   // wide = landscape still
        public String backdropAlt;              // the picture to use when backdrop can't be had
        public String logo;                     // the title's logo (transparent PNG), when the catalog has one
        public float progress = -1;
        public Intent intent;                   // what OK on the card does
        public Intent play, details, trailer;   // the hero's button group
        public Drawable icon;
        public boolean banner;
        /** An app: the colour its focus glows in, worked out from its icon the first time it shows (0: not yet). */
        public int glow;
        public String action;                   // in-launcher actions: "apps" (open the Apps tab), "genre"
        public boolean channelLogo;             // wide is a channel logo: fit on a tile, never cropped
        public String cardTitle, cardText;      // what the card says under its picture, when not title and meta
        public String chip, playLabel;          // the hero's chip and Play button, when not the defaults
    }

    public static final class Row {
        public final String title;
        public final int kind;
        public List<Item> items;       // null while loading
        public String note;            // small text after the row title
        String pkg;                    // the Live tab: the app it came from
        public Row(String title, int kind) { this.title = title; this.kind = kind; }
    }

    /** LAND: 16:9 title card. CONTINUE: still + info below. APP: landscape banner. GENRE: expressive tile. */
    public static final int LAND = 0, CONTINUE = 1, APP = 2, FEATURE = 3, GENRE = 4;
    /** A movie or show: only its landscape artwork, with the title's logo drawn into it. */
    public static final int TITLE = 5;
    /** An app as a round icon with its name under it (Launcher settings > App icons). */
    public static final int CIRCLE = 6;

    /** An app's banner on the Apps tab: a little larger, so that six fill the page's width. */
    public static final int GRID = 7;
    static boolean isApp(int kind) { return kind == APP || kind == CIRCLE || kind == GRID; }

    /** How For you's row draws its apps: wide banners, or round icons. The Apps tab and search keep banners. */
    static int homeAppKind(Context c) { return opt(c, "circle_apps", false) ? CIRCLE : APP; }

    static boolean demo(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DEMO, false);
    }

    static void setDemo(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DEMO, on).apply();
    }

    // ---------------- Xperience ----------------

    static List<Addons.Addon> addons(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return Addons.parse(p.getString(KEY_ADDONS, null), p.getString(KEY_XP, null));
    }

    /** Saved on this TV only. */
    static void setAddons(Context c, List<Addons.Addon> all) {
        List<String> on = Addons.links(all);
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ADDONS, Addons.json(all))
                .putString(KEY_XP, on.isEmpty() ? null : on.get(0)).apply();
        clearXpCache(c);                              // saved by place in the list; and the same link again fetches changed rows
        bumpSettings(c);
    }

    /** Only its name on screen changes, so what is cached stays. */
    static void nameAddon(Context c, String link, String name) {
        List<Addons.Addon> all = addons(c);
        for (int i = 0; i < all.size(); i++)
            if (all.get(i).link.equals(link))
                c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                        .putString(KEY_ADDONS, Addons.json(Addons.named(all, i, name))).apply();
    }

    /** The one link the first-run setup asks for. Accepts https links ending in /manifest.json. */
    public static boolean setXperience(Context c, String url, String name) {
        if (!Addons.valid(url)) return false;
        setAddons(c, Addons.withFirst(addons(c), url, name));
        return true;
    }

    /** The links of the add-ons in use, first to last. */
    private static List<String> links(Context c) { return Addons.links(addons(c)); }

    public static boolean hasXperience(Context c) {
        return demo(c) || c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_XP, null) != null;
    }

    /**
     * One catalog, at most 30 titles, from the first add-on that has it. Disk-cached for an hour; a stale copy is used
     * when the network fails. cached: whatever is on disk, however old, without asking the network.
     */
    static List<Item> xperience(Context c, String type, String catalog, boolean cached) {
        nuvio(c);                                     // titles open in the Nuvio that is here now
        if (demo(c)) return parse(sample(c, type, catalog), type, catalog, true);
        List<String> links = links(c);
        for (int i = 0; i < links.size(); i++) {
            List<Item> l = from(c, links.get(i), i, type, catalog, cached);
            if (!l.isEmpty()) return l;
        }
        return new ArrayList<>();
    }

    /** A catalog from the add-on that offers it, or from the first that has it when it doesn't say. */
    static List<Item> xperience(Context c, Catalog cat, boolean cached) {
        if (cat.link == null) return xperience(c, cat.type, cat.id, cached);
        nuvio(c);
        int at = links(c).indexOf(cat.link);
        return at < 0 ? new ArrayList<>() : from(c, cat.link, at, cat.type, cat.id, cached);
    }

    private static List<Item> from(Context c, String link, int at, String type, String catalog, boolean cached) {
        File f = catalogFile(c, at, type, catalog);
        String json = null;
        if (!cached && !fresh(f)) {
            json = fetch(base(link) + "catalog/" + segment(type) + "/" + segment(catalog) + ".json");
            if (hasList(json, "metas")) { if (current(c, link, at)) write(f, json); } else json = null;   // an error page never replaces a good list
        }
        if (json == null && f.exists()) json = read(f);
        return parse(json, type, catalog, false);
    }

    private static String base(String link) { return link.substring(0, link.length() - "manifest.json".length()); }

    /** Still the add-on in that place: an answer from the one before it isn't saved. */
    private static boolean current(Context c, String link, int at) { return links(c).indexOf(link) == at; }

    /** What the add-on in this place answered. The first one's files have the plain names. */
    private static File xpFile(Context c, int at, String name) {
        return new File(new File(c.getCacheDir(), "xp"), at == 0 ? name : (at + 1) + "_" + name);
    }

    private static File catalogFile(Context c, int at, String type, String catalog) {
        return xpFile(c, at, cacheName(type, catalog));
    }

    private static boolean fresh(File f) {
        return f.exists() && Math.abs(System.currentTimeMillis() - f.lastModified()) < TTL;
    }

    /** Whether a catalog's saved copy is young enough to need no look at the network. */
    static boolean fresh(Context c, Catalog cat) {
        if (demo(c)) return true;
        List<String> links = links(c);
        if (cat.link != null) {
            int at = links.indexOf(cat.link);
            return at < 0 || fresh(catalogFile(c, at, cat.type, cat.id));
        }
        boolean all = !links.isEmpty();
        for (int i = 0; i < links.size(); i++) {
            File f = catalogFile(c, i, cat.type, cat.id);
            boolean young = fresh(f);
            // The copy that is shown is the first with titles in it.
            if (links.size() == 1 || f.exists() && !parse(read(f), cat.type, cat.id, false).isEmpty()) return young;
            all &= young;
        }
        return all;
    }

    /** The same titles in the same order: nothing on screen would change. */
    static boolean sameTitles(List<Item> a, List<Item> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++)
            if (!Objects.equals(a.get(i).title, b.get(i).title) || !Objects.equals(a.get(i).wide, b.get(i).wide)) return false;
        return true;
    }

    /** Whether two readings of a row would look and act the same, so the row on screen can stay as it is. */
    static boolean sameItems(List<Item> a, List<Item> b) {
        if (a == null || b == null || a.size() != b.size()) return a == b;
        for (int i = 0; i < a.size(); i++) {
            Item x = a.get(i), y = b.get(i);
            if (x == y) continue;
            if (!Arrays.equals(shown(x), shown(y)) || x.progress != y.progress || x.banner != y.banner
                    || (x.icon == null) != (y.icon == null) || !sameIntent(x.intent, y.intent) || !sameIntent(x.play, y.play)) return false;
        }
        return true;
    }

    private static String[] shown(Item i) {
        return new String[]{i.title, i.subtitle, i.meta, i.description, i.genre, i.wide, i.backdrop, i.logo, i.action,
                i.cardTitle, i.cardText, i.chip, i.playLabel};
    }

    private static boolean sameIntent(Intent a, Intent b) { return a == b || a != null && b != null && a.filterEquals(b); }

    static boolean sameRows(List<Row> a, List<Row> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            Row x = a.get(i), y = b.get(i);
            if (x.kind != y.kind || !x.title.equals(y.title) || x.items == null || !sameItems(x.items, y.items)) return false;
        }
        return true;
    }

    /** Whether an answer is JSON with that list in it. */
    static boolean hasList(String json, String list) {
        if (json == null) return false;
        try {
            return new JSONObject(json).optJSONArray(list) != null;
        } catch (JSONException e) {
            return false;
        }
    }

    /**
     * Typed search, by Stremio's add-on standard: the catalogs whose manifest entry takes a "search" extra are
     * asked for catalog/{type}/{id}/search={query}.json. The first such catalog of the type answers (movie or
     * series), in every add-on. Empty when none has a searchable catalog.
     */
    public static List<Item> search(Context c, String type, String query) {
        List<Item> out = new ArrayList<>();
        if (query == null || query.trim().length() < 2) return out;
        nuvio(c);
        if (demo(c)) {                                  // sample mode: filter the sample catalogs by name
            String q = query.trim().toLowerCase(Locale.ROOT);
            for (Item it : parse(sample(c, type, "search"), type, "search", false))
                if (it.title != null && it.title.toLowerCase(Locale.ROOT).contains(q)) out.add(it);
            return out;
        }
        List<String> links = links(c);
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < links.size(); i++) {
            String catalog = searchCatalog(manifestJson(c, links.get(i), i), type);
            if (catalog == null) continue;
            String json = fetch(base(links.get(i)) + "catalog/" + type + "/" + segment(catalog) + "/search=" + segment(query.trim()) + ".json");
            for (Item it : parse(json, type, catalog, false))
                if (seen.add(it.details.getStringExtra("contentId"))) out.add(it);
        }
        return out;
    }

    /**
     * The add-on's manifest. Its lists rarely change, so a saved copy is used at once; past an hour it is fetched
     * again behind it, for the next look. Null without a copy or a network.
     */
    private static String manifestJson(Context c, String link, int at) {
        File f = xpFile(c, at, "manifest.json");
        String m = f.exists() ? read(f) : null;
        if (m == null) return fetchManifest(c, link, at, f);
        if (!fresh(f) && refreshing.add(link)) M3Work.run(M3Work.DATA, () -> {
            try {
                fetchManifest(c, link, at, f);
            } finally {
                refreshing.remove(link);
            }
        });
        return m;
    }

    private static final Set<String> refreshing = ConcurrentHashMap.newKeySet();

    private static String fetchManifest(Context c, String link, int at, File f) {
        String m = fetch(link);
        if (!hasList(m, "catalogs")) return null;
        if (current(c, link, at)) write(f, m);
        return m;
    }

    /** One list the add-on offers for a home screen. */
    static final class Catalog {
        final String type, id, name;
        /** The add-on it is from; null: whichever has it. */
        String link;
        /** That add-on's place in the list, and its name when there are several. */
        int at;
        String source;
        Catalog(String type, String id, String name) { this.type = type; this.id = id; this.name = name; }
    }

    /** The add-ons' own home rows, in their order. Null when no manifest can be read (or in sample mode). */
    static List<Catalog> catalogs(Context c) {
        if (demo(c)) return null;
        List<Addons.Addon> all = addons(c);
        List<String> links = Addons.links(all), names = Addons.names(all);
        List<List<Catalog>> each = new ArrayList<>();
        for (int i = 0, n = 0; n < all.size(); n++) {
            if (!all.get(n).on) continue;
            String manifest = manifestJson(c, links.get(i), i);
            if (all.get(n).name.isEmpty()) {          // saved before names were, or its own name is wanted again
                String name = Addons.nameIn(manifest);
                if (name != null && !name.isEmpty()) {
                    nameAddon(c, links.get(i), name);
                    all = addons(c);
                    if (!Addons.links(all).equals(links)) return null;   // changed meanwhile: Home starts afresh
                    names = Addons.names(all);
                }
            }
            List<Catalog> own = homeCatalogs(manifest);
            if (own != null) for (Catalog cat : own) {
                cat.link = links.get(i);
                cat.at = i;
                if (links.size() > 1) cat.source = names.get(n);
            }
            each.add(own);
            i++;
        }
        return together(each);
    }

    /** One add-on's lists after the other's. The same list from a second add-on is left out; null: none could be read. */
    static List<Catalog> together(List<List<Catalog>> each) {
        List<Catalog> out = null;
        Set<List<String>> seen = new HashSet<>();
        for (List<Catalog> own : each) {
            if (own == null) continue;
            if (out == null) out = new ArrayList<>();
            for (Catalog cat : own)
                if (seen.add(Arrays.asList(cat.type, cat.id, cat.name)) || personal(cat)) out.add(cat);
        }
        return out;
    }

    /** Suggestions from a second add-on are made for someone else: never the same list as the first one's. */
    private static boolean personal(Catalog cat) { return cat.at > 0 && cat.id.startsWith("recs_"); }

    /** An add-on in use whose manifest hasn't been read yet: its rows are missing. */
    static boolean unread(Context c) {
        if (demo(c)) return false;
        for (int i = links(c).size() - 1; i >= 0; i--) if (!xpFile(c, i, "manifest.json").exists()) return true;
        return false;
    }

    /**
     * The manifest's catalogs meant for a home screen. By Stremio's standard one with a required extra (a search
     * term, a genre) isn't: it answers only when asked for that. Null when this isn't a manifest with catalogs.
     */
    static List<Catalog> homeCatalogs(String manifestJson) {
        if (manifestJson == null) return null;
        try {
            JSONArray cats = new JSONObject(manifestJson).optJSONArray("catalogs");
            if (cats == null) return null;
            List<Catalog> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < cats.length(); i++) {
                JSONObject cat = cats.optJSONObject(i);
                if (cat == null) continue;
                String type = cat.optString("type"), id = cat.optString("id"), name = cat.optString("name").trim();
                if (type.isEmpty() || id.isEmpty()) continue;
                JSONArray required = cat.optJSONArray("extraRequired");   // the older form
                boolean asks = required != null && required.length() > 0;
                JSONArray extra = cat.optJSONArray("extra");
                if (extra != null) for (int j = 0; j < extra.length(); j++) {
                    JSONObject e = extra.optJSONObject(j);
                    if (e != null && e.optBoolean("isRequired")) asks = true;
                }
                if (asks || !seen.add(type + "/" + id)) continue;
                out.add(new Catalog(type, id, name.isEmpty() ? id : name));
            }
            return out;
        } catch (JSONException e) {
            return null;                              // a web page, an error message: not a manifest
        }
    }

    /**
     * Which tab a catalog's type belongs on: 1 Movies, 2 Shows, 0 For you (mixed lists and add-ons' own types),
     * -1 none (live channels and events, which Nuvio's title pages can't open).
     */
    static int tabFor(String type) {
        switch (type.toLowerCase(Locale.ROOT)) {
            case "movie": return 1;
            case "series": case "anime": return 2;
            case "tv": case "channel": case "events": return -1;
            default: return 0;
        }
    }

    /**
     * The catalogs for one tab, without the ids in skip, at most max of them. Several add-ons share twice as many, so
     * that a long one doesn't leave the next without any.
     */
    static List<Catalog> forTab(List<Catalog> all, int tab, Set<String> skip, int max) {
        Map<Integer, Integer> taken = new HashMap<>();
        for (Catalog cat : all) taken.put(cat.at, 0);
        int each = taken.size() < 2 ? max : max * 2 / taken.size();
        List<Catalog> out = new ArrayList<>();
        for (Catalog cat : all) {
            int n = taken.get(cat.at);
            if (n >= each || tabFor(cat.type) != tab || skip.contains(cat.id) && !personal(cat)) continue;
            out.add(cat);
            taken.put(cat.at, n + 1);
        }
        return out;
    }

    /**
     * For you: the add-ons' mixed lists. An add-on with none of the lists For you asks for by id gives its first few
     * movie and show lists too, so that it has something here.
     */
    static List<Catalog> forYou(List<Catalog> all, Set<String> asked, int max) {
        List<Catalog> out = new ArrayList<>(), mixed = forTab(all, 0, asked, max);
        Map<Integer, List<Catalog>> each = new LinkedHashMap<>();
        for (Catalog cat : all) each.computeIfAbsent(cat.at, k -> new ArrayList<>()).add(cat);
        for (List<Catalog> own : each.values()) {
            boolean has = false;
            for (Catalog cat : own) has |= asked.contains(cat.id);
            if (!has) {
                out.addAll(forTab(own, 1, asked, 3));
                out.addAll(forTab(own, 2, asked, 3));
            }
            for (Catalog cat : mixed) if (cat.at == own.get(0).at) out.add(cat);
        }
        return out;
    }

    /** One URL path segment. Add-ons' ids may hold slashes, spaces or anything else. */
    static String segment(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    /** A catalog's file in the cache. Ids that a plain name can't hold get a hash, so no two share a file. */
    static String cacheName(String type, String catalog) {
        String key = type + "_" + catalog, plain = key.replaceAll("[^a-z0-9_]", "");
        return (plain.equals(key) ? key : plain + "-" + Integer.toHexString(key.hashCode())) + ".json";
    }

    /** The id of the manifest's first catalog of this type that can search, or null. */
    static String searchCatalog(String manifestJson, String type) {
        if (manifestJson == null) return null;
        try {
            JSONArray cats = new JSONObject(manifestJson).optJSONArray("catalogs");
            if (cats == null) return null;
            for (int i = 0; i < cats.length(); i++) {
                JSONObject cat = cats.getJSONObject(i);
                if (!type.equals(cat.optString("type"))) continue;
                boolean can = false;
                JSONArray extra = cat.optJSONArray("extra");
                if (extra != null) for (int j = 0; j < extra.length(); j++)
                    if ("search".equals(extra.getJSONObject(j).optString("name"))) can = true;
                JSONArray supported = cat.optJSONArray("extraSupported");   // the older form
                if (supported != null) for (int j = 0; j < supported.length(); j++)
                    if ("search".equals(supported.optString(j))) can = true;
                if (can) return cat.optString("id", null);
            }
        } catch (JSONException | RuntimeException e) {
            Log.w(TAG, "manifest: " + e.getClass().getSimpleName());
        }
        return null;
    }

    /** Installed apps whose name contains the query, for the search page. */
    public static List<Item> searchApps(Context c, String query) {
        List<Item> out = new ArrayList<>();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return out;
        PackageManager pm = c.getPackageManager();
        Set<String> hits = new HashSet<>();            // by name first: only their pictures are loaded
        for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0))
            if (String.valueOf(ri.loadLabel(pm)).toLowerCase(Locale.ROOT).contains(q)) hits.add(ri.activityInfo.packageName);
        if (!hits.isEmpty())
            for (Item it : apps(c, false, hits)) if (it.title.toLowerCase(Locale.ROOT).contains(q)) out.add(it);
        return out;
    }

    /**
     * Sample mode: catalogs copied to the app's external files folder (adb push ... /sdcard/Android/data/
     * com.gathin.tvhome/files/sample/movie_trending_movies.json). A catalog without its own file borrows
     * another of the same type, rotated so rows differ.
     */
    private static String sample(Context c, String type, String catalog) {
        File d = c.getExternalFilesDir("sample");
        if (d == null) return null;
        File f = new File(d, type + "_" + catalog + ".json");
        if (f.exists()) return read(f);
        File[] all = d.listFiles((dir, n) -> n.startsWith(type + "_") && n.endsWith(".json"));
        if (all == null || all.length == 0) return null;
        Arrays.sort(all);
        return read(all[Math.abs(catalog.hashCode()) % all.length]);
    }

    private static List<Item> parse(String json, String type, String catalog, boolean rotate) {
        List<Item> out = new ArrayList<>();
        if (json == null) return out;
        try {
            JSONArray metas = new JSONObject(json).optJSONArray("metas");
            if (metas == null) return out;
            for (int i = 0; i < metas.length() && out.size() < 30; i++) {
                JSONObject m = metas.getJSONObject(i);
                String id = m.optString("id"), t = m.optString("type", type);
                if (id.isEmpty()) continue;
                Item it = new Item();
                it.title = m.optString("name");
                it.poster = opt(m, "poster");
                it.backdrop = opt(m, "background");
                it.wide = it.backdrop != null ? it.backdrop : it.poster;
                it.logo = titleLogo(opt(m, "logo"), id);
                it.description = opt(m, "description");
                it.genre = genres(m.opt("genres"));
                String year = opt(m, "releaseInfo");
                if (year != null && year.endsWith("-")) year = year.substring(0, year.length() - 1) + "–now";
                it.meta = join(" • ", year, it.genre,
                        m.optString("imdbRating", "").isEmpty() ? null : "★ " + m.optString("imdbRating"));
                it.details = nuvioDetail(id, t, it.title, it.poster, it.backdrop);
                it.play = "movie".equals(t) ? nuvioStream(id, t, it.title, it.poster, it.backdrop) : it.details;
                it.trailer = trailer(m.optJSONArray("trailers"));
                it.intent = it.details;
                out.add(it);
            }
        } catch (JSONException | RuntimeException e) {
            Log.w(TAG, "catalog " + catalog + ": " + e);
        }
        if (rotate && out.size() > 1) Collections.rotate(out, catalog.hashCode() % out.size());
        return out;
    }

    /** The logo the source gave, else metahub's (the public logo host Stremio add-ons use) for an IMDb id. */
    private static String titleLogo(String given, String id) {
        if (given != null && given.startsWith("http")) return given;
        String imdb = imdbId(id);
        return imdb == null ? null : "https://images.metahub.space/logo/medium/" + imdb + "/img";
    }

    /** The IMDb id a content id is or starts with (tt0460649, tt0460649:5:12), or null. */
    private static String imdbId(String id) {
        Matcher m = Pattern.compile("^(tt\\d{5,10})\\b").matcher(id == null ? "" : id);
        return m.find() ? m.group(1) : null;
    }

    private static String opt(JSONObject m, String k) {
        String v = m.optString(k, "");
        return v.isEmpty() || "null".equals(v) ? null : v;
    }

    /**
     * Every Nuvio on this TV: the Play and GitHub builds first, then others by package name. An app counts when it
     * opens nuvio:// links or has Nuvio's main screen, whatever its package, so forks and debug builds do too.
     */
    static List<ComponentName> nuvios(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, ComponentName> found = new HashMap<>();
        Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("nuvio://open")).addCategory(Intent.CATEGORY_BROWSABLE);
        for (ResolveInfo ri : pm.queryIntentActivities(link, 0))
            if (ri.activityInfo.exported) found.putIfAbsent(ri.activityInfo.packageName,
                    new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
        Set<String> apps = new HashSet<>(found.keySet());
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0))
                apps.add(ri.activityInfo.packageName);
        for (String p : apps) {
            ComponentName cn = new ComponentName(p, NUVIO_MAIN);
            try {
                if (pm.getActivityInfo(cn, 0).exported) found.put(p, cn);
            } catch (PackageManager.NameNotFoundException notNuvio) { /* or a fork with its own class: the link's */ }
        }
        List<ComponentName> out = new ArrayList<>();
        for (String p : nuvioOrder(found.keySet()))
            if (!p.equals(c.getPackageName()) && launchIntent(c, p) != null) out.add(found.get(p));
        nuviosAt = SystemClock.elapsedRealtime();
        nuviosKnown = out;
        return out;
    }

    static List<String> nuvioOrder(Collection<String> pkgs) {
        List<String> l = new ArrayList<>(pkgs);
        l.sort(Comparator.comparingInt((String p) -> NUVIO_PLAY.equals(p) ? 0 : NUVIO_GITHUB.equals(p) ? 1 : 2)
                .thenComparing(p -> p));
        return l;
    }

    /** The package of the Nuvio in use: the one chosen, else the first there is. Null when none is installed. */
    static String nuvio(Context c) {
        List<ComponentName> all = nuviosKnown;        // a tab asks once per row: look again after a few seconds only
        if (all == null || SystemClock.elapsedRealtime() - nuviosAt > 5000) all = nuvios(c);
        if (all.isEmpty()) return null;
        String chosen = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_NUVIO, null);
        ComponentName use = all.get(0);
        for (ComponentName cn : all) if (cn.getPackageName().equals(chosen)) use = cn;
        nuvioMain = use;
        return use.getPackageName();
    }

    static void setNuvio(Context c, String pkg) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_NUVIO, pkg).apply();
        bumpSettings(c);
    }

    /** "Nuvio (GitHub)": the builds share one name on the TV, so this says which it is. */
    static String nuvioName(Context c, String pkg) {
        return appLabel(c, pkg) + " (" + (NUVIO_PLAY.equals(pkg) ? "Google Play" : NUVIO_GITHUB.equals(pkg) ? "GitHub" : pkg) + ")";
    }

    /** Opens the title's page in Nuvio, even when Nuvio is already running (clear-task makes it a fresh launch). */
    static Intent nuvioDetail(String id, String type, String name, String poster, String backdrop) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .setComponent(nuvioMain)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra("contentId", id)
                .putExtra("contentType", type);
        if (name != null) i.putExtra("name", name);
        if (poster != null) i.putExtra("poster", poster);
        if (backdrop != null) i.putExtra("backdrop", backdrop);
        return i;
    }

    /** Nuvio's stream picker for a movie, the route its own Continue watching rows use. */
    static Intent nuvioStream(String id, String type, String name, String poster, String backdrop) {
        return nuvioDetail(id, type, name, poster, backdrop).putExtra("videoId", id).putExtra("launchMode", "stream");
    }

    private static Intent trailer(JSONArray trailers) {
        if (trailers == null) return null;
        for (int i = 0; i < trailers.length(); i++) {
            JSONObject t = trailers.optJSONObject(i);
            String src = t == null ? null : t.optString("source", null);
            if (src != null && src.matches("[A-Za-z0-9_-]{6,20}"))
                return new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + src))
                        .setPackage(YOUTUBE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return null;
    }

    private static final Pattern VIDEO = Pattern.compile("[?&]v=([A-Za-z0-9_-]{6,20})$");
    private static final Map<String, String> trailers = new ConcurrentHashMap<>();

    /**
     * The YouTube id of a title's trailer, or null. Continue watching comes without trailers: those are looked up by
     * IMDb id at Cinemeta, Stremio's public list of titles (the logos come from the same people). May wait for the network.
     */
    static String trailerId(Item it) {
        if (it.trailer != null) return videoId(it.trailer.getDataString());
        String id = it.details == null ? null : imdbId(it.details.getStringExtra("contentId"));
        if (id == null) return null;
        String known = trailers.get(id);
        if (known == null) {
            String type = "movie".equals(it.details.getStringExtra("contentType")) ? "movie" : "series";
            String json = fetch("https://v3-cinemeta.strem.io/meta/" + type + "/" + id + ".json");
            if (json == null) return null;            // no network: asked again next time
            known = "";
            try {
                JSONObject meta = new JSONObject(json).optJSONObject("meta");
                Intent t = meta == null ? null : trailer(meta.optJSONArray("trailers"));
                if (t != null) known = String.valueOf(videoId(t.getDataString()));
            } catch (JSONException e) { /* none */ }
            trailers.put(id, known);
        }
        return known.isEmpty() ? null : known;
    }

    static String videoId(String link) {
        Matcher m = VIDEO.matcher(link == null ? "" : link);
        return m.find() ? m.group(1) : null;
    }

    // ---------------- the top of For you ----------------

    /** Launcher settings: what the top of For you shows. */
    static final String HERO_SOURCE = "hero_source";
    static final int HERO_CONTINUE = 0, HERO_TRENDING = 1, HERO_TOP = 2;
    private static final int HERO_TITLES = 10;

    /** Continue watching without an add-on to ask. */
    static int heroSource(Context c) { return hasXperience(c) ? optInt(c, HERO_SOURCE, HERO_CONTINUE) : HERO_CONTINUE; }

    /** The catalogs behind it, movies then shows. */
    static List<Catalog> heroCatalogs(int source) {
        String id = source == HERO_TOP ? "snoak_top100" : "trending", name = source == HERO_TOP ? "Top 100" : "Trending";
        return Arrays.asList(new Catalog("movie", id + "_movies", name), new Catalog("series", id + "_series", name));
    }

    /** Their titles in turn. An add-on that has nothing under one of them (its manifest needn't say) gives the first list
     *  of that type it does have. */
    static List<Item> heroTitles(Context c, List<Catalog> from, boolean cached) {
        List<List<Item>> lists = new ArrayList<>();
        for (Catalog want : from) {
            Catalog cat = want;
            List<Item> l = xperience(c, cat, cached);
            Catalog other = l.isEmpty() ? firstOf(catalogs(c), cat.type) : null;
            if (other != null) l = xperience(c, cat = other, cached);
            for (Item it : l) it.chip = (cat.name + " · " + (tabFor(cat.type) == 1 ? "movie" : "show")).toUpperCase(Locale.ROOT);
            lists.add(l);
        }
        return inTurn(lists, HERO_TITLES);
    }

    static Catalog firstOf(List<Catalog> own, String type) {
        List<Catalog> l = own == null ? Collections.emptyList() : forTab(own, tabFor(type), Collections.emptySet(), 1);
        return l.isEmpty() ? null : l.get(0);
    }

    /** One from each list in turn, best first, at most max. */
    static <T> List<T> inTurn(List<List<T>> lists, int max) {
        List<T> out = new ArrayList<>();
        boolean more = true;
        for (int i = 0; more; i++) {
            more = false;
            for (List<T> l : lists) {
                if (i >= l.size()) continue;
                if (out.size() == max) return out;
                out.add(l.get(i));
                more = true;
            }
        }
        return out;
    }

    private static String genres(Object g) {
        if (g == null) return null;
        List<String> l = new ArrayList<>();
        if (g instanceof JSONArray) {
            JSONArray a = (JSONArray) g;
            for (int i = 0; i < a.length(); i++) l.add(a.optString(i));
        } else {
            for (String s : String.valueOf(g).replaceAll("[\\[\\]'\"]", "").split(",")) if (!s.trim().isEmpty()) l.add(s.trim());
        }
        return l.isEmpty() ? null : String.join(" · ", l.subList(0, Math.min(2, l.size())));
    }

    /** The genre tiles, each with the backdrop of its top title as artwork. */
    static List<Item> genres(Context c, boolean cached) {
        List<Item> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        List<Catalog> own = catalogs(c);
        if (own != null) for (Catalog cat : own) ids.add(cat.id);
        for (String[] g : GENRES) {
            Item it = new Item();
            it.title = g[1];
            it.genre = g[0];
            it.action = "genre";
            it.meta = "Movies & shows";
            it.description = "Browse " + g[1].toLowerCase(Locale.ROOT) + " movies and shows.";
            List<Item> top = xperience(c, "movie", "genre_" + g[0] + "_movies", cached);
            if (!top.isEmpty()) { it.backdrop = top.get(0).backdrop; it.wide = top.get(0).wide; }
            else if (!ids.contains("genre_" + g[0] + "_series")) continue;   // nothing behind this tile
            out.add(it);
        }
        return out;
    }

    static boolean genresFresh(Context c) {
        for (String[] g : GENRES) if (!fresh(c, new Catalog("movie", "genre_" + g[0] + "_movies", g[1]))) return false;
        return true;
    }

    // ---------------- TV provider: Nuvio Continue watching ----------------

    public static List<Item> nuvioContinue(Context c) {
        if (demo(c)) return sampleContinue(c);
        String nuvio = nuvio(c);
        if (nuvio == null) return new ArrayList<>();
        String[] proj = {"package_name", "title", "episode_title", "season_display_number", "episode_display_number",
                "poster_art_uri", "intent_uri", "last_engagement_time_utc_millis", "last_playback_position_millis",
                "duration_millis"};
        List<Object[]> rows = new ArrayList<>();
        try (Cursor cur = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI, proj, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                if (!nuvio.equals(cur.getString(0))) continue;
                rows.add(new Object[]{cur.getString(1), cur.getString(2), cur.getString(3), cur.getString(4),
                        cur.getString(5), cur.getString(6), cur.getLong(7), cur.getLong(8), cur.getLong(9)});
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "watch next: " + e);
        }
        rows.sort((a, b) -> Long.compare((Long) b[6], (Long) a[6]));
        List<Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Object[] r : rows) {
            String title = (String) r[0];
            long pos = (Long) r[7], dur = (Long) r[8];
            if (title == null || !seen.add(title)) continue;
            if (dur > 0 && pos > dur * 0.97) continue;                  // finished
            Intent i = safeIntent((String) r[5], nuvio);
            if (i == null) continue;
            Item it = new Item();
            it.title = title;
            String ep = r[2] != null ? "S" + r[2] + " E" + r[3] : null;
            it.subtitle = join(" · ", ep, (String) r[1]);
            it.poster = (String) r[4];
            it.backdrop = i.getStringExtra("backdrop");
            it.wide = it.backdrop != null ? it.backdrop : it.poster;
            it.progress = dur > 0 ? Math.max(0.02f, pos / (float) dur) : -1;
            it.meta = dur > 0 && pos > 0 ? left(dur - pos) : "Next up";
            it.description = it.subtitle;
            it.intent = i;
            it.play = i;
            String id = i.getStringExtra("contentId"), type = i.getStringExtra("contentType");
            if (id != null && type != null) it.details = nuvioDetail(id, type, title, it.poster, it.backdrop);
            it.logo = titleLogo(i.getStringExtra("logo"), id);
            // A show: its own artwork, not a still from the episode (which stays as the fallback, and on cards).
            String imdb = "movie".equals(type) || !opt(c, "show_art", true) ? null : imdbId(id);
            if (imdb != null) {
                it.backdropAlt = it.wide;
                it.backdrop = "https://images.metahub.space/background/medium/" + imdb + "/img";
            }
            out.add(it);
        }
        return out;
    }

    private static List<Item> sampleContinue(Context c) {
        List<Item> src = xperience(c, "series", "recs_series_for_you", false);
        List<Item> out = new ArrayList<>();
        float[] p = {.72f, .38f, .15f, .88f, .55f, .3f};
        for (int i = 0; i < Math.min(6, src.size()); i++) {
            Item it = src.get(i);
            it.progress = p[i];
            it.subtitle = "S1 E" + (i + 2) + " · Sample episode";
            it.meta = (int) ((1 - p[i]) * 45) + "m left";
            out.add(it);
        }
        return out;
    }

    static String left(long ms) {
        long m = Math.max(1, ms / 60000);
        return (m >= 60 ? (m / 60) + "h " + (m % 60) + "m" : m + "m") + " left";
    }

    // ---------------- TV provider: YouTube preview channels ----------------

    /** For you's last row: only YouTube's Subscriptions channel (no Recommended), as title cards. */
    public static List<Item> youtubeSubscriptions(Context c) {
        for (Row r : youtube(c, 99))
            if (r.title.toLowerCase(Locale.ROOT).contains("subscription")) return r.items;
        return new ArrayList<>();
    }

    /** YouTube's channels as rows, Subscriptions first. */
    public static List<Row> youtube(Context c, int maxRows) {
        if (demo(c)) {
            Row r = new Row("YouTube · Subscriptions (sample)", LAND);
            r.items = xperience(c, "movie", "trending_movies", false);
            List<Row> l = new ArrayList<>();
            if (!r.items.isEmpty()) l.add(r);
            return l;
        }
        Map<Long, String> names = new LinkedHashMap<>();
        try (Cursor cur = c.getContentResolver().query(TvContract.Channels.CONTENT_URI,
                new String[]{"_id", "package_name", "display_name"}, null, null, null)) {
            while (cur != null && cur.moveToNext())
                if (YOUTUBE.equals(cur.getString(1))) names.put(cur.getLong(0), cur.getString(2));
        } catch (RuntimeException e) {
            Log.w(TAG, "channels: " + e);
        }
        Map<Long, List<Item>> byChannel = new LinkedHashMap<>();
        try (Cursor cur = c.getContentResolver().query(TvContract.PreviewPrograms.CONTENT_URI,
                new String[]{"package_name", "channel_id", "title", "poster_art_uri", "intent_uri", "duration_millis",
                        "short_description", "thumbnail_uri"}, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                if (!YOUTUBE.equals(cur.getString(0))) continue;
                Intent i = safeIntent(cur.getString(4), YOUTUBE);
                if (i == null) continue;
                Item it = new Item();
                it.title = cur.getString(2);
                it.poster = cur.getString(3) != null ? cur.getString(3) : cur.getString(7);   // some videos only set a thumbnail
                it.wide = it.poster;
                it.backdrop = it.poster;
                long d = cur.getLong(5);
                it.meta = d >= 60000 ? join(" • ", "YouTube", d >= 3600000 ? (d / 3600000) + "h " + (d / 60000 % 60) + "m" : (d / 60000) + " min") : "YouTube";
                it.description = cur.getString(6);
                it.intent = i;
                it.play = i;
                List<Item> l = byChannel.get(cur.getLong(1));
                if (l == null) byChannel.put(cur.getLong(1), l = new ArrayList<>());
                if (l.size() < 25) l.add(it);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "preview programs: " + e);
        }
        List<Row> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Item>> e : byChannel.entrySet()) {
            String n = names.get(e.getKey());
            Row r = new Row(n == null ? "YouTube" : "YouTube · " + n, LAND);
            r.items = e.getValue();
            if (n != null && n.toLowerCase(Locale.ROOT).contains("subscription")) rows.add(0, r); else rows.add(r);
        }
        return rows.size() > maxRows ? rows.subList(0, maxRows) : rows;
    }

    /**
     * Parses another app's deep link and keeps it pointed at that app: no selector, no URI grants, and an
     * explicit component may only name the publishing package.
     */
    static Intent safeIntent(String uri, String pkg) {
        if (uri == null) return null;
        try {
            Intent i = uri.startsWith("intent:") ? Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
            i.setSelector(null);
            i.setFlags(i.getFlags() & ~(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION));
            ComponentName cn = i.getComponent();
            if (cn != null && !pkg.equals(cn.getPackageName())) return null;
            if (cn == null) i.setPackage(pkg);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        } catch (URISyntaxException | RuntimeException e) {
            return null;
        }
    }

    // ---------------- apps ----------------

    /** Installed TV apps as landscape banners, your sources first. */
    public static List<Item> apps(Context c) { return apps(c, false, null); }

    /** circles: with round icons for For you's row, instead of banners. only: just these packages, null for all. */
    static List<Item> apps(Context c, boolean circles, Collection<String> only) {
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<Item> out = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
            ActivityInfo a = ri.activityInfo;
            if (c.getPackageName().equals(a.packageName) || only != null && !only.contains(a.packageName)) continue;
            Item it = new Item();
            it.title = String.valueOf(ri.loadLabel(pm));
            it.subtitle = a.packageName;
            Drawable banner = a.loadBanner(pm);
            if (banner == null) banner = a.applicationInfo.loadBanner(pm);
            it.banner = banner != null;
            it.icon = banner != null ? banner : ri.loadIcon(pm);
            if (circles) {
                boolean own = a.icon != 0 || a.applicationInfo.icon != 0;   // else Android's stand-in icon
                it.icon = new BitmapDrawable(c.getResources(),
                        M3Style.circleIcon(own || banner == null ? ri.loadIcon(pm) : banner, M3Style.u(72)));
                it.banner = false;
            }
            it.glow = M3Motion.glowColor(it.icon, 0xFFE6E6E6);     // here, not when the card first shows
            it.meta = "App";
            it.intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                    .setComponent(new ComponentName(a.packageName, a.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            it.play = it.intent;
            out.add(it);
        }
        List<String> mine = appOrder(c);              // the order you set with Move, then the default
        String nuvio = nuvio(c);
        out.sort((x, y) -> {
            int a = rank(mine, nuvio, x.subtitle), b = rank(mine, nuvio, y.subtitle);
            return a != b ? Integer.compare(a, b) : x.title.compareToIgnoreCase(y.title);
        });
        return out;
    }

    /** The TV apps' package names in the order the rows show them (no icons loaded): what Move reorders. */
    public static List<String> appPackages(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<String[]> l = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(q, 0)) {
            if (c.getPackageName().equals(ri.activityInfo.packageName)) continue;
            l.add(new String[]{ri.activityInfo.packageName, String.valueOf(ri.loadLabel(pm))});
        }
        List<String> mine = appOrder(c);
        String nuvio = nuvio(c);
        l.sort((x, y) -> {
            int a = rank(mine, nuvio, x[0]), b = rank(mine, nuvio, y[0]);
            return a != b ? Integer.compare(a, b) : x[1].compareToIgnoreCase(y[1]);
        });
        List<String> out = new ArrayList<>();
        for (String[] x : l) out.add(x[0]);
        return out;
    }

    private static int rank(List<String> mine, String nuvio, String pkg) {
        int m = mine.indexOf(pkg);
        if (m >= 0) return m;
        if (pkg.equals(nuvio)) return 999;
        int d = APP_ORDER.indexOf(pkg);
        return d >= 0 ? 1000 + d : 2000;
    }

    /** Package names in the order set with Move in the app menu; empty until then. */
    public static List<String> appOrder(Context c) {
        String s = c.getSharedPreferences("m3", Context.MODE_PRIVATE).getString("app_order", "");
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split(",")));
    }

    public static void setAppOrder(Context c, List<String> pkgs) {
        c.getSharedPreferences("m3", Context.MODE_PRIVATE).edit().putString("app_order", String.join(",", pkgs)).apply();
    }

    static final int HOME_APPS = 9;

    /** The apps in For you's row, in order: the ones you chose, or the first few until you choose. */
    static List<String> homeApps(Context c) {
        return homeAppsOf(c, appPackages(c));
    }

    static List<String> homeAppsOf(Context c, List<String> installed) {
        return homeApps(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("home_apps", null), installed);
    }

    /** saved: null until something was chosen; "" when every app was taken off. Uninstalled apps drop out. */
    static List<String> homeApps(String saved, List<String> installed) {
        Set<String> all = new LinkedHashSet<>(installed), out = new LinkedHashSet<>();
        if (saved == null) {
            for (String p : all) if (out.size() < HOME_APPS) out.add(p);
        } else {
            for (String p : saved.split(",")) if (all.contains(p)) out.add(p);
        }
        return new ArrayList<>(out);
    }

    /** Doesn't mark Home for a rebuild: Home saves its own changes with this. */
    static void setHomeApps(Context c, List<String> pkgs) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("home_apps", String.join(",", pkgs)).apply();
    }

    /** Live TV apps the setup wizard suggests first, when installed. */
    public static final List<String> KNOWN_LIVE = Arrays.asList(TIVIMATE, "studio.scillarium.ottnavigator",
            "se.hedekonsult.sparkle", "com.nst.iptvsmarterstvbox", "com.google.android.tv", "com.android.tv",
            "com.mediatek.wwtv.tvcenter");

    /** The Live TV apps chosen in setup, installed ones only. Before setup, Sparkle TV and TiviMate (this fork's TV). */
    public static List<String> liveApps(Context c) {
        String s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("live_apps", null);
        List<String> l = s == null ? new ArrayList<>(Arrays.asList(SPARKLE, TIVIMATE))
                : s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split(",")));
        List<String> out = new ArrayList<>();
        for (String p : l) if (launchIntent(c, p) != null) out.add(p);
        return out;
    }

    public static void setLiveApps(Context c, List<String> pkgs) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("live_apps", String.join(",", pkgs)).apply();
    }

    static Intent launchIntent(Context c, String pkg) {
        Intent i = c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : c.getPackageManager().getLaunchIntentForPackage(pkg);
    }

    /** The Live tab's card for one Live TV app. */
    public static Item liveApp(Context c, String pkg) {
        Intent i = launchIntent(c, pkg);
        if (i == null) return null;
        PackageManager pm = c.getPackageManager();
        String name = appLabel(c, pkg);
        Item it = new Item();
        it.title = name;
        it.subtitle = "Opens " + name;
        it.meta = "Live TV • " + name;
        it.description = "Your channels and guide in " + name + ".";
        try {
            it.icon = pm.getApplicationBanner(pkg);
            it.banner = it.icon != null;
            if (it.icon == null) it.icon = pm.getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException ignored) {   // just uninstalled: the card goes at the next reading
        }
        it.intent = i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        it.play = it.intent;
        return it;
    }

    /** A Live TV app is playing this channel now (from Now Playing): it moves to the front of Recent channels. */
    public static void seen(Context c, String channel) {
        if (channel == null || channel.isEmpty()) return;
        long now = System.currentTimeMillis() / 1000;
        if (channel.equals(seenLast) && Math.abs(now - seenAt) < 60) return;     // players report every few seconds
        seenLast = channel;
        seenAt = now;
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        for (String old : seenToDrop(p.getAll())) e.remove(old);
        e.putLong("seen_" + channel.toLowerCase(Locale.ROOT), now).apply();
    }

    private static String seenLast;
    private static long seenAt;
    private static final int SEEN_KEPT = 30;

    /** The channels watched longest ago, past the SEEN_KEPT newest: they would pile up for ever. */
    static List<String> seenToDrop(Map<String, ?> prefs) {
        List<Map.Entry<String, ?>> l = new ArrayList<>();
        for (Map.Entry<String, ?> e : prefs.entrySet())
            if (e.getKey().startsWith("seen_") && e.getValue() instanceof Long) l.add(e);
        l.sort((a, b) -> Long.compare((Long) b.getValue(), (Long) a.getValue()));
        List<String> out = new ArrayList<>();
        for (int i = SEEN_KEPT; i < l.size(); i++) out.add(l.get(i).getKey());
        return out;
    }

    static String appLabel(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /** An app's icon with the launcher's rounded corners: many TV apps ship a plain square. */
    static Drawable appIcon(Context c, String pkg) {
        return appIcon(c, pkg, .26f);
    }

    /** The same, with corners of round times its size: .5 is a circle. */
    static Drawable appIcon(Context c, String pkg, float round) {
        try {
            Drawable d = c.getPackageManager().getApplicationIcon(pkg);
            int size = M3Style.u(40);
            Bitmap flat = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, size, size);
            d.draw(new Canvas(flat));
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new BitmapShader(flat, Shader.TileMode.CLAMP,
                    Shader.TileMode.CLAMP));
            new Canvas(out).drawRoundRect(0, 0, size, size, size * round, size * round, p);
            return new BitmapDrawable(c.getResources(), out);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // ---------------- launcher settings (M3Settings) ----------------

    /** For you rows that can be hidden in Launcher settings: key, title. */
    public static final String[][] FOR_YOU_ROWS = {
            {"row_movies", "For you · Movies"}, {"row_shows", "For you · Shows"}, {"row_genres", "Browse by genre"},
            {"row_top_movies", "Top 10 movies today"}, {"row_more_movies", "More like what you watched"},
            {"row_top_shows", "Top 10 shows today"}, {"row_more_shows", "More shows like what you watched"},
            {"row_youtube", "YouTube · Subscriptions"}};

    /** Accent choices: name, hue (-1: from the artwork, as before). */
    public static final String[][] ACCENTS = {{"From artwork", "-1"}, {"Lavender", "252"}, {"Blue", "215"},
            {"Teal", "175"}, {"Green", "130"}, {"Amber", "40"}, {"Rose", "340"}};

    public static boolean opt(Context c, String key, boolean def) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(key, def);
    }

    public static int optInt(Context c, String key, int def) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(key, def);
    }

    static String optString(Context c, String key) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, "");
    }

    /** Saves a setting and marks Home for a rebuild when it next comes to the front. */
    public static void setOpt(Context c, String key, Object v) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor e = p.edit();
        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
        else if (v instanceof String) e.putString(key, (String) v);
        else e.putInt(key, (Integer) v);
        e.putInt("settings_rev", p.getInt("settings_rev", 0) + 1).apply();
    }

    public static int settingsRev(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("settings_rev", 0);
    }

    public static void bumpSettings(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putInt("settings_rev", p.getInt("settings_rev", 0) + 1).apply();
    }

    /** What the button at the top left does: one of these, or TL_APP and a package name. */
    static final String TL_INPUTS = "inputs", TL_QUICK = "quick", TL_NONE = "none", TL_APP = "app:";
    /** The install script's TOP_LEFT_BUTTON, written with `settings put global`: used until one is picked here. */
    static final String TL_INSTALLED = "m3_home_top_left";

    static String topLeft(Context c) {
        String installed = null;
        try {
            installed = Settings.Global.getString(c.getContentResolver(), TL_INSTALLED);
        } catch (RuntimeException ignored) { /* not readable here: as if the script never wrote one */ }
        return topLeft(topLeftPick(c), installed, hasInputs(c), p -> launchIntent(c, p) != null);
    }

    /** The choice made in Launcher settings, "" for automatic. */
    static String topLeftPick(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("top_left", "");
    }

    /** The first choice that works here, else Inputs where there are any and quick actions where there are none. */
    static String topLeft(String picked, String installed, boolean inputs, Predicate<String> hasApp) {
        for (String s : new String[]{picked, installed}) {
            if (s == null) continue;
            if (s.equals(TL_QUICK) || s.equals(TL_NONE) || s.equals(TL_INPUTS) && inputs) return s;
            if (s.startsWith(TL_APP) && hasApp.test(s.substring(TL_APP.length()))) return s;
        }
        return inputs ? TL_INPUTS : TL_QUICK;
    }

    /** Whether this device has inputs to switch to (HDMI ports and the like): a TV does, a stick or a box doesn't. */
    static boolean hasInputs(Context c) {
        TvInputManager tim =
                (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return false;
        try {
            for (TvInputInfo i : tim.getTvInputList())
                if (i.isPassthroughInput() && i.getParentId() == null) return true;
        } catch (RuntimeException ignored) { /* the TV can't list them: none */ }
        return false;
    }

    static String topLeftName(Context c, String what) {
        return what.equals(TL_INPUTS) ? "Inputs" : what.equals(TL_QUICK) ? "Quick actions" : what.equals(TL_NONE) ? "Hidden"
                : appLabel(c, what.substring(TL_APP.length()));
    }

    /** Catalogs cached from the old links would show for up to an hour: drop them when the links change. */
    private static void clearXpCache(Context c) {
        File[] old = new File(c.getCacheDir(), "xp").listFiles();
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    public static void resetAppOrder(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("app_order").remove("home_apps").apply();
        bumpSettings(c);
    }

    /** First-run setup (the general edition's wizard) has been finished or skipped. */
    public static boolean setupDone(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("setup_done", false);
    }

    public static void setSetupDone(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("setup_done", true).apply();
    }

    // ---------------- io ----------------

    static String join(String sep, String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty() || "null".equals(p)) continue;
            if (b.length() > 0) b.append(sep);
            b.append(p);
        }
        return b.length() == 0 ? null : b.toString();
    }

    static String fetch(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(15000);
            c.setRequestProperty("Accept", "application/json");
            try {
                if (c.getResponseCode() != 200) return null;
                byte[] b = M3Images.readAll(c.getInputStream());
                return b == null ? null : new String(b, StandardCharsets.UTF_8);
            } finally {
                c.disconnect();
            }
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "fetch failed: " + e.getClass().getSimpleName());   // never log the link: it carries a token
            return null;
        }
    }

    private static String read(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = M3Images.readAll(in);
            return b == null ? null : new String(b, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /** Written beside the old copy, then swapped in: another thread, or a power cut, never finds half a file. */
    private static void write(File f, String s) {
        File dir = f.getParentFile();
        if (dir == null || !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return;
        File part = null;
        try {
            part = File.createTempFile("part", null, dir);
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(s.getBytes(StandardCharsets.UTF_8));
            }
            if (part.renameTo(f)) part = null;
        } catch (IOException ignored) {        // no room: it is fetched again next time
        } finally {
            if (part != null) //noinspection ResultOfMethodCallIgnored
                part.delete();
        }
    }
}
