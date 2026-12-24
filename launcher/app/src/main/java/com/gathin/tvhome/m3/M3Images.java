package com.gathin.tvhome.m3;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.net.http.HttpResponseCache;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * A small poster loader with no library: three low-priority threads, a 16 MB memory cache that is emptied
 * whenever Home leaves the screen, and the platform HTTP cache on disk so posters come back without
 * re-downloading. Pictures are decoded at the size they are shown, in RGB_565.
 */
public final class M3Images {
    private M3Images() {}

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static Context app;

    public static void init(Context c) {
        app = c.getApplicationContext();
        if (HttpResponseCache.getInstalled() == null) {
            try {
                HttpResponseCache.install(new File(app.getCacheDir(), "http"), 40L * 1024 * 1024);
            } catch (Exception ignored) {
            }
        }
    }

    /** Frees every decoded picture; called when Home leaves the screen so apps get the memory. */
    public static void trim() {
        MEM.evictAll();
        lastFull = null;
        lastFullKey = null;
    }

    /** Writes the HTTP cache's index to disk, off the main thread. */
    public static void flush() {
        M3Work.run(M3Work.IMAGES, () -> {
            HttpResponseCache c = HttpResponseCache.getInstalled();
            if (c != null) c.flush();
        });
    }

    /** TMDB serves several widths; ask for the one that matches what we draw. */
    public static String sized(String url, int px) {
        if (url == null || !url.contains("image.tmdb.org/t/p/")) return url;
        String w = px <= 200 ? "w185" : px <= 360 ? "w342" : px <= 800 ? "w780" : px <= 1280 ? "w1280" : "original";
        return url.replaceFirst("/t/p/[a-z0-9]+/", "/t/p/" + w + "/");
    }

    /** wanted is asked again when a thread gets to it: a card that has scrolled away needs no picture. */
    public static void load(String url, int w, int h, BooleanSupplier wanted, Consumer<Bitmap> done) {
        String key = url + "@" + w + "x" + h;
        Bitmap hit = MEM.get(key);
        if (hit != null) { done.accept(hit); return; }
        M3Work.run(M3Work.IMAGES, () -> {
            if (!wanted.getAsBoolean()) return;
            Bitmap b = decode(url, w, h, Bitmap.Config.RGB_565);
            if (b == null) return;
            MEM.put(key, b);
            MAIN.post(() -> done.accept(b));
        });
    }

    /** Fetches url into the HTTP cache in the background, without decoding it. */
    public static void prefetch(String url) {
        M3Work.run(M3Work.IMAGES, () -> {
            try {
                bytes(url);
            } catch (Throwable ignored) {
            }
        });
    }

    /**
     * A big picture in full colour (ARGB_8888, no 16-bit banding), for the hero backdrop. Too big for the memory
     * cache: the HTTP cache keeps the download, and only the last one is held.
     * alt: another picture to show when url has none, or null.
     */
    public static void loadFull(String url, String alt, int w, int h, Consumer<Bitmap> done) {
        String key = url + "@" + w + "x" + h;
        if (key.equals(lastFullKey) && lastFull != null) { done.accept(lastFull); return; }
        M3Work.run(M3Work.IMAGES, () -> {
            Bitmap b = decode(url, w, h, Bitmap.Config.ARGB_8888);
            if (b == null && url.contains("/t/p/original/"))      // an original too big to fetch: the 1280 one
                b = decode(url.replace("/t/p/original/", "/t/p/w1280/"), w, h, Bitmap.Config.ARGB_8888);
            if (b == null && alt != null) b = decode(alt, w, h, Bitmap.Config.ARGB_8888);
            if (b == null) return;
            Bitmap got = b;
            MAIN.post(() -> {
                lastFullKey = key;
                lastFull = got;
                done.accept(got);
            });
        });
    }

    private static String lastFullKey;
    private static Bitmap lastFull;

    /** Like load(), but answers with null when there is no picture or it fails. */
    public static void loadOrNull(String url, int w, int h, BooleanSupplier wanted, Consumer<Bitmap> done) {
        if (url == null || url.isEmpty()) { done.accept(null); return; }
        String key = url + "@" + w + "x" + h;
        Bitmap hit = MEM.get(key);
        if (hit != null) { done.accept(hit); return; }
        M3Work.run(M3Work.IMAGES, () -> {
            if (!wanted.getAsBoolean()) return;
            Bitmap b = decode(url, w, h, Bitmap.Config.RGB_565);
            if (b != null) MEM.put(key, b);
            MAIN.post(() -> done.accept(b));
        });
    }

    /**
     * A channel logo on a w x h tile, fitted, never cropped, with its transparency kept. The tile is light for a dark
     * logo and dark for a light one, so white logos and black ones both read.
     */
    public static void logo(String url, int w, int h, Consumer<Bitmap> done) {
        if (url == null || url.isEmpty()) { done.accept(null); return; }
        String key = "logo|" + url + "@" + w + "x" + h;
        Bitmap hit = MEM.get(key);
        if (hit != null) { done.accept(hit); return; }
        M3Work.run(M3Work.IMAGES, () -> {
            Bitmap raw = decode(url, w, h, Bitmap.Config.ARGB_8888);
            Bitmap b = raw == null ? null : logoTile(raw, w, h, .72f, .6f);
            if (b != null) MEM.put(key, b);
            MAIN.post(() -> done.accept(b));
        });
    }

    /** The logo itself, transparency kept, for the hero to lay out. */
    public static void logoRaw(String url, int w, int h, Consumer<Bitmap> done) {
        if (url == null || url.isEmpty()) { done.accept(null); return; }
        M3Work.run(M3Work.IMAGES, () -> {
            Bitmap b = decode(url, w, h, Bitmap.Config.ARGB_8888);
            MAIN.post(() -> done.accept(b));
        });
    }

    /** Fills w x h with the colour that suits the logo and draws it fitted into fw x fh of the space, centred. */
    static Bitmap logoTile(Bitmap logo, int w, int h, float fw, float fh) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        c.drawColor(logoLight(logo) ? 0xFF24262B : 0xFFEDEEF2);
        drawFitted(c, logo, w / 2f, h / 2f, w * fw, h * fh);
        return out;
    }

    static void drawFitted(android.graphics.Canvas c, Bitmap logo, float cx, float cy, float bw, float bh) {
        float s = Math.min(bw / logo.getWidth(), bh / logo.getHeight());
        float lw = logo.getWidth() * s, lh = logo.getHeight() * s;
        c.drawBitmap(logo, null, new android.graphics.RectF(cx - lw / 2, cy - lh / 2, cx + lw / 2, cy + lh / 2),
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG));
    }

    static boolean logoLight(Bitmap b) { return luminance(b) > 150; }

    /** Logos that turned out missing or unreadable on a dark card: not asked for again until the launcher restarts. */
    private static final java.util.Set<String> NO_LOGO = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * A title's logo for the hero, its empty margins trimmed so it lines up with the text. Null when there is
     * none, or when it is too dark to read on the card: the hero then writes the title.
     */
    static void heroLogo(String url, int w, int h, Consumer<Bitmap> done) {
        if (url == null || NO_LOGO.contains(url)) { done.accept(null); return; }
        String key = "herologo|" + url;
        Bitmap hit = MEM.get(key);
        if (hit != null) { done.accept(hit); return; }
        M3Work.run(M3Work.IMAGES, () -> {
            Bitmap b = null;
            try {
                byte[] data = bytes(url);
                if (data == null) NO_LOGO.add(url);
                else {
                    b = trimmed(decode(url, w, h, Bitmap.Config.ARGB_8888));
                    if (b == null || logoDark(b)) { NO_LOGO.add(url); b = null; }
                }
            } catch (Throwable t) {
                b = null;                             // no network just now: worth another try later
            }
            if (b != null) MEM.put(key, b);
            Bitmap got = b;
            MAIN.post(() -> done.accept(got));
        });
    }

    /** b without its fully transparent margins; null when nothing is drawn in it. */
    private static Bitmap trimmed(Bitmap b) {
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight(), l = w, t = h, r = -1, bt = -1;
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            b.getPixels(row, 0, w, 0, y, w, 1);
            for (int x = 0; x < w; x++) {
                if ((row[x] >>> 24) < 24) continue;
                if (x < l) l = x;
                if (x > r) r = x;
                if (y < t) t = y;
                bt = y;
            }
        }
        return r < l ? null : Bitmap.createBitmap(b, l, t, r - l + 1, bt - t + 1);
    }

    /** Black or near-black: would vanish on a dark background. */
    static boolean logoDark(Bitmap b) { return luminance(b) < 60; }

    /** Average luminance of the logo's visible pixels, 0-255; 128 when it has none. */
    static double luminance(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 24, Math.max(1, 24 * b.getHeight() / Math.max(1, b.getWidth())), true);
        double lum = 0, weight = 0;
        for (int y = 0; y < s.getHeight(); y++) for (int x = 0; x < s.getWidth(); x++) {
            int p = s.getPixel(x, y), a = p >>> 24;
            if (a < 40) continue;
            lum += a * (.299 * ((p >> 16) & 255) + .587 * ((p >> 8) & 255) + .114 * (p & 255));
            weight += a;
        }
        if (s != b) s.recycle();
        return weight > 0 ? lum / weight : 128;
    }

    private static Bitmap decode(String url, int w, int h, Bitmap.Config colours) {
        try {
            byte[] data = bytes(url);
            if (data == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = colours;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] bytes(String url) throws Exception {
        if (url.startsWith("http")) {
            int[] status = new int[1];
            byte[] data = http(url, status);
            return status[0] == 404 && url.startsWith("https://i.ytimg.com/vi") ? youtubeFallback(url) : data;
        }
        // Another app chose this address: only what an app may share, never a path to a file of our own.
        Uri u = Uri.parse(url);
        if (!"content".equals(u.getScheme()) && !"android.resource".equals(u.getScheme())) return null;
        try (InputStream in = app.getContentResolver().openInputStream(u)) {
            return in == null ? null : readAll(in);
        }
    }

    private static byte[] http(String url, int[] status) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        try {
            status[0] = c.getResponseCode();
            return status[0] == 200 ? readAll(c.getInputStream()) : null;
        } finally {
            c.disconnect();
        }
    }

    /**
     * YouTube sometimes publishes a thumbnail size the video doesn't have (404). Every video has the standard
     * 16:9 ones: try 720p, then 320x180, then the 4:3 one every video has.
     */
    private static byte[] youtubeFallback(String url) throws Exception {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^https://i\\.ytimg\\.com/vi(?:_webp)?/([A-Za-z0-9_-]{6,20})/").matcher(url);
        if (!m.find()) return null;
        for (String name : new String[]{"hq720.jpg", "mqdefault.jpg", "hqdefault.jpg"}) {
            String alt = "https://i.ytimg.com/vi/" + m.group(1) + "/" + name;
            if (alt.equals(url)) continue;
            byte[] data = http(alt, new int[1]);
            if (data != null) return data;
        }
        return null;
    }

    static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > 6 * 1024 * 1024) return null;   // refuse anything absurd
        }
        in.close();
        return out.toByteArray();
    }
}
