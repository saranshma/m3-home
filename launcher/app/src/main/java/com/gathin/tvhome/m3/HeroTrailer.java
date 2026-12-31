package com.gathin.tvhome.m3;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebViewRenderProcess;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plays a title's trailer in the hero, over its artwork and under its text, in YouTube's own embedded player. The web
 * view behind it is made for the first trailer and let go whenever Home leaves the screen; with the setting off (as it
 * is at first) there never is one. The page tells how it is getting on through its title, which only it can set: the
 * player inside it has no way into the launcher. Main thread only.
 */
@SuppressLint("ViewConstructor")
final class HeroTrailer extends FrameLayout {
    /** Launcher settings: OFF, MUTED or SOUND. */
    static final String KEY = "hero_trailer";
    static final int OFF = 0, MUTED = 1, SOUND = 2;
    /** Slow to start: the artwork stays, and that trailer isn't tried again until Home is made anew. */
    private static final int GIVE_UP_MS = 15_000;
    /** The player's own symbols show as it starts: until they are gone it plays unseen and unheard. */
    private static final int SETTLE_MS = 3000;
    /** YouTube's player wants to know which site it is on. */
    private static final String SITE = "https://saranshma.github.io/m3-home/";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> failed = new HashSet<>();
    private final boolean full;
    private final int videoHeight;
    private final Runnable onEnd;
    private final Runnable giveUp = this::fail;
    private final Runnable blank = this::blank;
    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Rect place = new Rect();
    private final View under;
    private Bitmap shade;
    private WebView web;
    private String id;                                // what plays or is about to, null for nothing
    private boolean shown;

    /** full: behind the whole top of the screen; else in the card, at its right. under: the artwork, not
     *  drawn while the video covers it. onEnd: it finished, or couldn't play. */
    HeroTrailer(Context c, View under, boolean full, int width, float radius, Runnable onEnd) {
        super(c);
        this.full = full;
        this.under = under;
        this.onEnd = onEnd;
        videoHeight = width * 9 / 16;
        setAlpha(0f);
        setVisibility(INVISIBLE);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (!full) {                                  // the card's own round corners, on its right
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(-Math.round(radius), 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            setClipToOutline(true);
        }
    }

    static boolean possible(Context c) {
        return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WEBVIEW) && WebView.getCurrentWebViewPackage() != null;
    }

    /** On screen or loading: the page shouldn't turn. */
    boolean busy() { return id != null; }

    void play(String video, boolean sound) {
        stop();
        if (failed.contains(video)) { onEnd.run(); return; }
        main.removeCallbacks(blank);
        if (web == null && !make()) { onEnd.run(); return; }
        id = video;
        setVisibility(VISIBLE);
        web.onResume();
        web.loadDataWithBaseURL(SITE, page(video, sound), "text/html", "utf-8", null);
        main.postDelayed(giveUp, GIVE_UP_MS);
    }

    private void blank() { if (web != null) web.loadUrl("about:blank"); }

    /** Back to the artwork. */
    void stop() {
        if (id == null) return;
        id = null;
        shown = false;
        main.removeCallbacks(giveUp);
        under.setVisibility(VISIBLE);
        animate().cancel();
        animate().alpha(0f).setDuration(200).withEndAction(() -> setVisibility(INVISIBLE)).start();
        main.postDelayed(blank, 220);
    }

    /** Lets the web view and its memory go. Android would keep its helper process, the larger part, for as long as the
     *  launcher runs: it is ended here, and onRenderProcessGone() then does the rest. */
    void release() {
        WebView w = forget();
        if (w == null) return;
        if (Build.VERSION.SDK_INT >= 29) {
            WebViewRenderProcess helper = w.getWebViewRenderProcess();
            if (helper != null && helper.terminate()) return;
        }
        w.destroy();
    }

    private WebView forget() {
        id = null;
        shown = false;
        main.removeCallbacks(giveUp);
        main.removeCallbacks(blank);
        under.setVisibility(VISIBLE);
        animate().cancel();
        setAlpha(0f);
        setVisibility(INVISIBLE);
        WebView w = web;
        web = null;
        if (w != null) removeView(w);
        return w;
    }

    private void fail() {
        if (id != null) failed.add(id);
        end();
    }

    private void end() {
        if (id == null) return;
        stop();
        onEnd.run();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private boolean make() {
        WebView w;
        try {
            w = new WebView(getContext());
        } catch (RuntimeException | UnsatisfiedLinkError none) {      // being updated, or not there at all
            return false;
        }
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        w.setBackgroundColor(Color.BLACK);
        w.setFocusable(false);
        w.setFocusableInTouchMode(false);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setWebViewClient(new WebViewClient() {
            /** Stays on its page, whatever the player offers. */
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }

            /** Ended by release(), or out of memory: without this, Android would end the launcher too. */
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                boolean was = v == web && id != null;
                if (v == web) forget();
                v.destroy();
                if (was) onEnd.run();
                return true;
            }
        });
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView v, String title) {
                if (id == null || title == null || !title.endsWith(":" + id)) return;   // an earlier trailer's
                if (title.startsWith("playing")) show();
                else if (title.startsWith("ended")) end();
                else if (title.startsWith("error")) fail();
            }
        });
        web = w;
        addView(w, 0, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, videoHeight));
        return true;
    }

    private void show() {
        main.removeCallbacks(giveUp);
        if (shown) return;
        shown = true;
        shades();
        animate().cancel();
        animate().alpha(1f).setDuration(700).withEndAction(() -> under.setVisibility(INVISIBLE)).start();
    }

    /**
     * video has been checked to be a plain YouTube id (M3Data.trailerId). Most film trailers carry black bars above and
     * below a 2.39:1 picture: 1.34 times as large, the bars are outside.
     */
    static String page(String video, boolean sound) {
        return "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<meta name=referrer content=strict-origin-when-cross-origin>"
                + "<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}#p{transform:scale(1.34)}</style><div id=p></div>"
                + "<script>var on=0;function say(s){document.title=s+':" + video + "'}"
                + "function onYouTubeIframeAPIReady(){new YT.Player('p',{width:'100%',height:'100%',videoId:'" + video + "',"
                + "host:'https://www.youtube-nocookie.com',playerVars:{autoplay:1,mute:1,controls:0,"
                + "disablekb:1,fs:0,rel:0,iv_load_policy:3,playsinline:1,origin:location.origin},events:{"
                + "onReady:function(e){e.target.playVideo()},"
                + "onStateChange:function(e){if(e.data==1&&!on){on=1;setTimeout(function(){"
                + (sound ? "e.target.unMute();" : "") + "say('playing')}," + SETTLE_MS + ")}if(e.data==0)say('ended')},"
                + "onError:function(){say('error')}}})}</script>"
                + "<script src='https://www.youtube.com/iframe_api' onerror=\"say('error')\"></script>";
    }

    // ------------------------------------------------------------------ the shade over it, as on the artwork

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); shades(); }

    /** In the colours of the moment: M3Home.bakeFull() and bake() draw the same into the artwork. */
    private void shades() {
        int w = getWidth(), h = getHeight(), n = 16, c = full ? M3Style.surface : M3Style.surfaceContainer;
        if (w == 0 || h == 0) return;
        int[] cols = new int[n + 1];
        float[] pos = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            cols[i] = M3Style.withAlpha(c, (full ? .95f : 1f) * (1 - t * t * t * (t * (t * 6 - 15) + 10)));
            pos[i] = full ? .18f + t * .56f : t * .68f;
        }
        Shader.TileMode clamp = Shader.TileMode.CLAMP;
        List<Shader> all = new ArrayList<>();
        // The card's strip goes under the fade, which has to end in the card's plain colour.
        if (!full) all.add(new LinearGradient(0, h * .7f, 0, h, Color.TRANSPARENT, Color.argb(110, 0, 0, 0), clamp));
        all.add(new LinearGradient(0, 0, w, 0, cols, pos, clamp));
        if (full) {
            all.add(new LinearGradient(0, videoHeight * .4f, 0, h, M3Style.withAlpha(c, 0), c, clamp));
            all.add(new LinearGradient(0, 0, 0, videoHeight * .2f, M3Style.withAlpha(c, .6f), M3Style.withAlpha(c, 0), clamp));
        }
        // One small picture stretched over the video, not three full-size blends a frame. It is all soft gradients.
        float k = 1 / 4f;
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), Bitmap.Config.ARGB_8888);
        Canvas on = new Canvas(b);
        on.scale(b.getWidth() / (float) w, b.getHeight() / (float) h);
        Paint p = new Paint(Paint.DITHER_FLAG);
        for (Shader x : all) {
            p.setShader(x);
            on.drawRect(0, 0, w, h, p);
        }
        shade = b;
        invalidate();
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int saved = canvas.save();
        canvas.clipRect(0, 0, getWidth(), getHeight());   // the video is taller than its place
        super.dispatchDraw(canvas);
        if (shade != null) {
            place.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(shade, null, place, smooth);
        }
        canvas.restoreToCount(saved);
    }
}
