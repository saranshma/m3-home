package com.gathin.tvhome.m3;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.gathin.tvhome.m3.M3Data.Item;
import com.gathin.tvhome.m3.M3Data.Row;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The Live tab's rows of channels and games: what the chosen Live TV apps publish to the home screen. Sparkle TV gives
 * the channels last watched, each with its logo. Nuvio + IPTV and Nuvio One give those, favourites and the games on now, each with
 * the programme and a card it has drawn. TiviMate publishes nothing. Read once when the tab is built, off the main
 * thread, a few cards from each. Between times it only notes when a game was first listed (watch()).
 */
final class M3Live {
    private M3Live() { }

    static final int NONE = -1, RECENT = 0, FAVOURITES = 1, SPORTS = 2;
    static final String[] KEYS = {"live_recent", "live_favourites", "live_sports"};
    static final String[] TITLES = {"Recent channels", "Favourite channels", "Live sports"};
    private static final String[] CHIPS = {"RECENT CHANNEL", "FAVOURITE CHANNEL", "LIVE SPORTS"};
    private static final int MOST = 10;

    /** Which row an app's home-screen channel is, by its name. */
    static int kind(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return n.contains("recent") ? RECENT : n.contains("favorite") || n.contains("favourite") ? FAVOURITES
                : n.contains("sport") ? SPORTS : NONE;
    }

    /** Not something to watch now: Sparkle's advert for its guide, and an event Nuvio + IPTV lists before its day. */
    static boolean skip(String title) {
        return title == null || title.startsWith("Play this to learn") || title.startsWith("Next Event:");
    }

    /** A card the app drew itself, as Nuvio + IPTV, Nuvio One and their forks do even for a channel alone: not a logo. */
    static boolean drawn(String picture, String pkg) {
        return "com.nuvio.livetv".equals(pkg)
                || picture != null && !M3Data.SPARKLE.equals(pkg) && picture.startsWith("content://" + pkg + ".");
    }

    /** How far into a programme now is, or -1 when it has no times, hasn't begun or is over. */
    static float progress(long start, long end, long now) {
        return start <= 0 || end <= start || now < start || now >= end ? -1 : Math.max(.02f, (now - start) / (float) (end - start));
    }

    /** "TLC  ·  Until 11:00 pm" as the card's two lines; the second is null when there is only one. */
    static String[] lines(String description) {
        if (description == null || description.trim().isEmpty()) return new String[]{null, null};
        String[] p = description.split("\\s*·\\s*", 2);
        return new String[]{p[0].trim(), p.length > 1 && !p[1].trim().isEmpty() ? p[1].trim() : null};
    }

    /** How long a game without an end time counts as on: Nuvio + IPTV can go on listing it after a night in standby. */
    private static final long GAME = 5 * 3600_000L, LONG_GAME = 9 * 3600_000L;
    private static final Pattern LONG_SPORT = Pattern.compile(
            "cricket|indian premier league|\\bipl\\b|big bash|sa20|golf|\\bpga|\\blpga|dp world tour|korn ferry|tennis|\\batp\\b|\\bwta\\b", Pattern.CASE_INSENSITIVE);

    /** Whether it has finished: past its end time or, without one, listed for longer than a game lasts. */
    static boolean over(long end, long since, String text, long now) {
        if (end > 0) return now >= end;
        return now - since > (text != null && LONG_SPORT.matcher(text).find() ? LONG_GAME : GAME);
    }

    /**
     * The end time to go by. A channel's card that turns into a game keeps the times of the programme before it; only a
     * programme says "Until" after the channel's name.
     */
    static long end(String text, long end) { return lines(text)[1] == null ? 0 : end; }

    /** When each card listed now was first listed. One that has gone is forgotten, so it starts afresh if it returns. */
    static Map<String, Long> since(Map<String, ?> before, Set<String> listed, long now) {
        Map<String, Long> out = new HashMap<>();
        for (String k : listed) {
            Object t = before.get(k);
            out.put(k, t instanceof Long && (Long) t <= now ? (Long) t : now);
        }
        return out;
    }

    /** A card with this title on it, without keeping the app's own id, which can hold a playlist's address. */
    private static String key(String id, String title) {
        UUID u = UUID.nameUUIDFromBytes((id + "|" + title).getBytes(StandardCharsets.UTF_8));
        return u.toString();
    }

    private static final String SINCE = "m3_live_since";

    /** Notes the cards listed now, and answers since when each has been. */
    private static synchronized Map<String, Long> note(Context c) {
        SharedPreferences p = c.getSharedPreferences(SINCE, Context.MODE_PRIVATE);
        Map<String, ?> before = p.getAll();
        List<String> apps = M3Data.liveApps(c);
        Set<String> listed = new HashSet<>();
        try (Cursor cur = c.getContentResolver().query(TvContract.PreviewPrograms.CONTENT_URI,
                new String[]{"package_name", "internal_provider_id", "title"}, null, null, null)) {
            if (cur == null) return since(before, before.keySet(), System.currentTimeMillis());
            while (cur.moveToNext())
                if (apps.contains(cur.getString(0))) listed.add(key(cur.getString(1), cur.getString(2)));
        } catch (RuntimeException e) {
            Log.w("M3Live", "since: " + e);
            return since(before, before.keySet(), System.currentTimeMillis());
        }
        Map<String, Long> now = since(before, listed, System.currentTimeMillis());
        if (!now.equals(before)) {
            SharedPreferences.Editor e = p.edit().clear();
            for (Map.Entry<String, Long> x : now.entrySet()) e.putLong(x.getKey(), x.getValue());
            e.apply();
        }
        return now;
    }

    private static boolean watching;

    /** From now on, notes games as the apps list them, so one that is still there in the morning is known to be over. */
    static void watch(Context context) {
        if (watching) return;
        watching = true;
        Context c = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        Runnable note = () -> M3Work.run(M3Work.DATA, () -> note(c));
        try {
            c.getContentResolver().registerContentObserver(TvContract.PreviewPrograms.CONTENT_URI, true,
                    new ContentObserver(main) {
                        @Override public void onChange(boolean self) {      // many cards change at once: note them together
                            main.removeCallbacks(note);
                            main.postDelayed(note, 15_000);
                        }
                    });
        } catch (RuntimeException e) {
            Log.w("M3Live", "watch: " + e);
        }
        main.postDelayed(note, 15_000);
    }

    private static final class Found {
        Item item;
        long weight, id;
        boolean times;
    }

    /** One row for each app and kind that has something, recent channels first. */
    static List<Row> rows(Context c) {
        List<String> apps = M3Data.liveApps(c);
        Map<Long, String> pkgs = new LinkedHashMap<>();
        Map<Long, Integer> kinds = new LinkedHashMap<>();
        try (Cursor cur = c.getContentResolver().query(TvContract.Channels.CONTENT_URI,
                new String[]{"_id", "package_name", "display_name", "type"}, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                int k = kind(cur.getString(2));
                if (k == NONE || !apps.contains(cur.getString(1)) || !TvContract.Channels.TYPE_PREVIEW.equals(cur.getString(3))
                        || !M3Data.opt(c, KEYS[k], true)) continue;
                pkgs.put(cur.getLong(0), cur.getString(1));
                kinds.put(cur.getLong(0), k);
            }
        } catch (RuntimeException e) {
            Log.w("M3Live", "channels: " + e);
        }
        List<Row> out = new ArrayList<>();
        if (pkgs.isEmpty()) return out;
        Map<Long, List<Found>> found = new LinkedHashMap<>();
        for (Long ch : pkgs.keySet()) found.put(ch, new ArrayList<>());
        Map<String, Long> since = note(c);
        long now = System.currentTimeMillis();
        try (Cursor cur = c.getContentResolver().query(TvContract.PreviewPrograms.CONTENT_URI,
                new String[]{"channel_id", "title", "poster_art_uri", "logo_uri", "intent_uri", "short_description",
                        "weight", "_id", "start_time_utc_millis", "end_time_utc_millis", "internal_provider_id"}, null, null, null)) {
            while (cur != null && cur.moveToNext()) {
                String pkg = pkgs.get(cur.getLong(0)), title = cur.getString(1);
                if (pkg == null || skip(title)) continue;
                Intent i = M3Data.safeIntent(cur.getString(4), pkg);
                if (i == null) continue;
                int k = kinds.get(cur.getLong(0));
                String app = M3Data.appLabel(c, pkg), text = cur.getString(5);
                Long first = since.get(key(cur.getString(10), title));
                boolean over = text != null && !M3Data.SPARKLE.equals(pkg) && over(end(text, cur.getLong(9)), first == null ? now : first, text, now);
                if (over && k == SPORTS) continue;
                Found f = new Found();
                f.weight = cur.getLong(6);
                f.id = cur.getLong(7);
                Item it = f.item = new Item();
                it.title = title;
                it.chip = CHIPS[k] + " · " + app.toUpperCase(Locale.ROOT);
                it.playLabel = "Watch";
                it.intent = it.play = i;
                if (M3Data.SPARKLE.equals(pkg) || text == null) {      // a channel and its logo
                    it.wide = cur.getString(3) != null ? cur.getString(3) : cur.getString(2);
                    it.channelLogo = !drawn(it.wide, pkg);
                    it.meta = app;
                    it.description = text;
                } else if (over) {                                     // the channel is still there; what it showed is not
                    it.title = lines(text)[0] == null ? app : lines(text)[0];
                    it.wide = M3Images.NAME + it.title;
                    it.meta = app;
                } else {                                               // a programme or a game, on a card of its own
                    String[] l = lines(text);
                    it.wide = cur.getString(2);
                    it.cardTitle = l[0];
                    it.cardText = l[1];
                    it.meta = text.replaceAll("\\s*·\\s*", " · ");
                    long start = cur.getLong(8), end = end(text, cur.getLong(9));
                    it.progress = progress(start, end, now);
                    f.times = it.progress > 0;
                    if (f.times) it.cardText = M3Data.left(end - now);   // the picture says until when
                }
                if (it.wide != null) it.backdrop = (it.channelLogo ? "logo:" : "card:") + it.wide;
                found.get(cur.getLong(0)).add(f);
            }
        } catch (RuntimeException e) {
            Log.w("M3Live", "programmes: " + e);
        }
        // Sparkle refreshes its row some time after a channel change; Now Playing tells us at once (M3Data.seen()).
        Map<String, ?> seen = c.getSharedPreferences(M3Data.PREFS, Context.MODE_PRIVATE).getAll();
        for (int k = 0; k < KEYS.length; k++) {
            for (String pkg : apps) {                 // in the order the apps were chosen
                for (Map.Entry<Long, List<Found>> e : found.entrySet()) {
                    if (kinds.get(e.getKey()) != k || !pkg.equals(pkgs.get(e.getKey())) || e.getValue().isEmpty()) continue;
                    List<Found> l = e.getValue();
                    boolean times = false;
                    for (Found f : l) {
                        Object t = k == RECENT ? seen.get("seen_" + f.item.title.toLowerCase(Locale.ROOT)) : null;
                        if (t instanceof Long && (Long) t > f.weight) f.weight = (Long) t;
                        times |= f.times;
                    }
                    l.sort((a, b) -> a.weight != b.weight ? Long.compare(b.weight, a.weight) : Long.compare(b.id, a.id));
                    Row r = new Row(TITLES[k], times ? M3Data.CONTINUE : M3Data.LAND);   // CONTINUE has the progress wave
                    r.note = M3Data.appLabel(c, pkg);
                    r.pkg = pkg;
                    r.items = new ArrayList<>();
                    for (Found f : l.subList(0, Math.min(MOST, l.size()))) r.items.add(f.item);
                    out.add(r);
                }
            }
        }
        return out;
    }

    /** Puts what's playing now at the front of its app's Recent channels, tuned by that channel's own link. */
    static void addOnNow(List<Row> rows, Item now, String pkg) {
        Row to = null;
        for (Row r : rows) if (TITLES[RECENT].equals(r.title) && pkg.equals(r.pkg)) to = r;
        if (to == null) {
            to = new Row(TITLES[RECENT], M3Data.LAND);
            to.pkg = pkg;
            to.items = new ArrayList<>();
            rows.add(0, to);
        }
        for (Item c : to.items)                       // Watch returns to that channel, with its logo
            if (now.meta != null && (now.meta.equalsIgnoreCase(c.title) || now.meta.equalsIgnoreCase(c.cardTitle))) {
                now.play = now.intent = c.intent;
                now.wide = c.wide;
                now.backdrop = c.backdrop;
                now.channelLogo = c.channelLogo;
            }
        to.items.add(0, now);
    }
}
