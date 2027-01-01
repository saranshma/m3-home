package com.gathin.tvhome.m3;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.bluetooth.BluetoothDevice;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.CaptioningManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import com.gathin.tvhome.InputNamesBridge;
import com.gathin.tvhome.R;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Quick settings: what the gear on Home and the remote's Settings button open, on the right over whatever is on
 * screen. Volume, what's playing, headphones, captions and the sleep timer change right here; picture, sound, network and
 * Bluetooth open the TV's own pages, which an app can't change. Translucent and in a task of its own, so Back returns
 * to the app behind it. Pressing Settings again closes it.
 */
public final class M3Panel extends Activity {
    private static final String CAPTIONS = "accessibility_captioning_enabled";
    private static final int ASK_BLUETOOTH = 41, ASK_HEADPHONES = 42;
    /** As many rows as fit with the one for the TV's page. */
    private static final int MOST_PHONES = 4;
    /** Launcher setting: the Dim screen slider. */
    static final String DIM = "panel_dim";

    private final Handler main = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    /** Volume steps, off the main thread and in order: Android can take a while over each with a soundbar. */
    private final ExecutorService steps = Executors.newSingleThreadExecutor();
    private NowPlaying now;
    private View scrim;
    private LinearLayout panel, media, grid;
    private Headphones phones;
    private Tile phonesTile;
    /** The buttons are replaced by the paired headphones, to pick one. */
    private boolean choosing;
    private FrameLayout art;
    private LinearLayout weather;
    private ImageView weatherIcon;
    private TextView weatherText;
    private TextView clock, date, mediaTitle, mediaBy;
    private M3Style.RoundImage mediaArt;
    private M3Home.WaveProgress mediaBar;
    private RoundButton playPause, skip;
    private Volume volume;
    /** null when switched off, or without the helper it works through. */
    private Dim dim;
    private final List<Tile> tiles = new ArrayList<>();
    private boolean asking, closing;
    private long dated;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        M3Style.init(this);
        audio = getSystemService(AudioManager.class);

        FrameLayout root = new FrameLayout(this);
        root.setClipChildren(false);
        scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x33000000, 0xB3000000}));
        scrim.setOnClickListener(v -> close());
        scrim.setFocusable(false);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(u(18), u(16), u(18), u(18));
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setBackground(M3Style.round(M3Style.surfaceContainer, 36));
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(u(352), -2, Gravity.TOP | Gravity.RIGHT);
        pp.setMargins(0, u(16), u(16), u(16));
        root.addView(panel, pp);

        if (M3Data.opt(this, DIM, true) && ScreenDim.possible()) dim = new Dim(this);
        header();
        mediaCard();
        volume = new Volume(this);
        add(volume, dim == null ? 48 : 42, 12);
        if (dim != null) add(dim, 42, 6);             // the rest is a little lower then, so it all still fits
        phones = new Headphones(this);
        phones.start(() -> { for (Tile t : tiles) t.refresh(false); });
        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false);
        panel.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        tileGrid();
        footer();
        setContentView(root);

        now = new NowPlaying(this, main, np -> paintMedia());
        refresh();
        firstStop().requestFocus();

        scrim.setAlpha(0);
        scrim.animate().alpha(1).setDuration(220);
        panel.setTranslationX(u(380));
        panel.animate().translationX(0).setDuration(380).setInterpolator(new OvershootInterpolator(.6f));
    }

    @Override
    protected void onResume() {
        super.onResume();
        asking = false;
        now.start();
        paintMedia();
        Context app = getApplicationContext();
        if (M3Weather.due(app)) M3Work.run(M3Work.DATA, () -> {     // over an app, Home hasn't asked for a while
            M3Weather.refresh(app);
            main.post(this::paintWeather);
        });
        main.removeCallbacks(tick);
        main.post(tick);
    }

    /** Settings pressed again while the panel is up. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        close();
    }

    /** The same press when no helper took it first. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (!InputNamesBridge.isSettingsKey(this, e.getKeyCode())) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) close();
        return true;
    }

    /** Anything else taking the screen (Home, an app, a screensaver) closes the panel; Android's question doesn't. */
    @Override
    @SuppressWarnings("deprecation")
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(tick);
        now.stop();
        if (asking) return;
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    @SuppressLint("GestureBackNavigation")
    public void onBackPressed() {
        if (choosing) showButtons(); else close();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacks(volume.settle);          // only that: Turn off and Screensaver run just after closing
        phones.close();
        steps.shutdown();                             // the presses already made still count
    }

    private void close() {
        if (closing) return;
        closing = true;
        scrim.animate().alpha(0).setDuration(160);
        panel.animate().translationX(u(380)).setDuration(180).setInterpolator(new DecelerateInterpolator())
                .withEndAction(this::finish);
    }

    // ------------------------------------------------------------------ the parts

    private void paintWeather() {
        String now = M3Weather.label(this);
        weather.setVisibility(now == null ? View.GONE : View.VISIBLE);
        if (now == null) return;
        weatherText.setText(M3Data.join(" · ", now, M3Weather.place(this)));
        weatherIcon.setImageResource(M3Weather.icon(this));
    }

    /** The clock, and on the right the date with the weather and its town over it, when Launcher settings has a town. */
    private void header() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        clock = text(30, M3Style.flex(900, 125));
        clock.setLetterSpacing(-.02f);
        row.addView(clock, new LinearLayout.LayoutParams(0, -2, 1));
        date = text(11, M3Style.flex(600, 100));
        date.setTextColor(M3Style.onSurfaceVar);
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setGravity(Gravity.RIGHT);
        side.setPadding(0, 0, 0, u(4));
        weather = new LinearLayout(this);
        weather.setGravity(Gravity.CENTER_VERTICAL);
        weatherIcon = new ImageView(this);
        weatherIcon.setImageTintList(ColorStateList.valueOf(M3Style.primary));
        weather.addView(weatherIcon, new LinearLayout.LayoutParams(u(14), u(14)));
        weatherText = line(11, M3Style.flex(600, 100));
        weatherText.setTextColor(M3Style.onSurfaceVar);
        weatherText.setMaxWidth(u(130));              // a long town's name is cut, not the clock
        weatherText.setPadding(u(5), 0, 0, 0);
        weather.addView(weatherText);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.bottomMargin = u(2);
        side.addView(weather, wp);
        side.addView(date, new LinearLayout.LayoutParams(-2, -2));
        row.addView(side);
        paintWeather();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(u(6), 0, u(6), 0);
        panel.addView(row, lp);
    }

    private void mediaCard() {
        media = new LinearLayout(this);
        media.setGravity(Gravity.CENTER_VERTICAL);
        media.setClipChildren(false);
        media.setClipToPadding(false);
        media.setPadding(u(8), 0, u(10), 0);
        media.setBackground(M3Style.round(M3Style.tertiaryContainer, 24));
        art = new FrameLayout(this);                  // the cover, with a button in its corner: opens the app
        art.setClipChildren(false);
        mediaArt = new M3Style.RoundImage(u(16));
        mediaArt.setFill(M3Style.surfaceHighest);
        art.setBackground(mediaArt);
        ImageView go = new ImageView(this);
        go.setImageResource(R.drawable.m3_ic_open);
        go.setPadding(u(4), u(4), u(4), u(4));
        go.setBackground(M3Style.round(M3Style.tertiary, 99));
        go.setImageTintList(ColorStateList.valueOf(M3Style.tertiaryContainer));
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(u(18), u(18), Gravity.BOTTOM | Gravity.RIGHT);
        gp.setMargins(0, 0, u(3), u(3));
        art.addView(go, gp);
        ring(art, 16, 1.06f);
        art.setOnClickListener(v -> {
            if (!now.open(this)) Toast.makeText(this, "Couldn't open " + now.appLabel, Toast.LENGTH_SHORT).show();
        });
        media.addView(art, new LinearLayout.LayoutParams(u(48), u(48)));
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        mediaTitle = line(12.5f, M3Style.flex(740, 104));
        words.addView(mediaTitle);
        mediaBy = line(9.5f, M3Style.flex(520, 100));
        mediaBy.setTextColor(M3Style.onSurfaceVar);
        mediaBy.setPadding(0, u(3), 0, u(5));
        words.addView(mediaBy);
        mediaBar = new M3Home.WaveProgress(this);
        words.addView(mediaBar, new LinearLayout.LayoutParams(-1, u(7)));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(0, -2, 1);
        wp.setMargins(u(11), 0, u(12), 0);
        media.addView(words, wp);
        playPause = new RoundButton(this, R.drawable.m3_ic_pause, true);
        playPause.setOnClickListener(v -> {
            if (now.controller == null) return;
            if (now.playing) now.controller.getTransportControls().pause();
            else now.controller.getTransportControls().play();
        });
        media.addView(playPause, new LinearLayout.LayoutParams(u(38), u(38)));
        skip = new RoundButton(this, R.drawable.m3_ic_next, false);
        skip.setContentDescription("Next");
        skip.setOnClickListener(v -> { if (now.controller != null) now.controller.getTransportControls().skipToNext(); });
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(u(32), u(38));
        sp.leftMargin = u(8);
        media.addView(skip, sp);
        media.setVisibility(View.GONE);
        add(media, dim == null ? 64 : 58, 12);
    }

    private void tileGrid() {
        Set<String> hidden = PanelButtons.hidden(this);
        for (String id : PanelButtons.here(this)) if (!hidden.contains(id) && !PanelButtons.needsHelper(id)) button(id);
        layTiles(2);
    }

    /** Past four rows they get slimmer, so that the panel still fits the screen. */
    private void layTiles(int across) {
        int rows = (tiles.size() + across - 1) / across, high = dim == null ? 50 : 44, gap = 8;
        if (rows > 4) {
            int room = 4 * high + 3 * gap;
            gap = 6;
            high = (room - (rows - 1) * gap) / rows;
        }
        for (int i = 0; i < tiles.size(); i += across) {
            LinearLayout row = new LinearLayout(this);
            row.setClipChildren(false);
            for (int j = i; j < Math.min(i + across, tiles.size()); j++) {   // a last one on its own fills the row
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                if (j > i) lp.leftMargin = u(8);
                row.addView(tiles.get(j), lp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, u(high));
            rp.topMargin = u(i == 0 ? 12 : gap);
            grid.addView(row, rp);
        }
    }

    private void button(String id) {
        int icon = PanelButtons.icon(id);
        String name = PanelButtons.name(id);
        Intent page = PanelButtons.page(this, id);
        CaptioningManager cc = getSystemService(CaptioningManager.class);
        switch (id) {
            case PanelButtons.NETWORK: tile(icon, name, this::network, () -> false, () -> open(page)); break;
            case PanelButtons.BLUETOOTH: tile(icon, name, () -> "Remotes and more", () -> false, () -> openBluetooth(page)); break;
            case PanelButtons.HEADPHONES: phonesTile = tile(icon, name, phones::status, () -> phones.connected() != null, this::headphones); break;
            case PanelButtons.PICTURE: tile(icon, name, () -> "Modes and brightness", () -> false, () -> open(page)); break;
            case PanelButtons.SOUND: tile(icon, name, () -> "Modes and speakers", () -> false, () -> open(page)); break;
            case PanelButtons.CAPTIONS: tile(icon, name, () -> cc.isEnabled() ? "On" : "Off", cc::isEnabled, this::captions); break;
            case PanelButtons.TIMER: tile(icon, name, SleepTimer::status, SleepTimer::on, () -> SleepTimer.step(this)); break;
            case PanelButtons.SCREENSAVER: tile(icon, name, () -> "Start now", () -> false, () -> leaveThen("screensaver")); break;
            default: tile(icon, name, () -> "Standby", () -> false, () -> leaveThen("sleep"));
        }
    }

    /** Where the panel's focus starts: its first button, or the volume when every button is switched off. */
    private View firstStop() { return tiles.isEmpty() ? volume : tiles.get(0); }

    private Tile tile(int icon, String name, Supplier<String> status,
                      BooleanSupplier on, Runnable action) {
        Tile t = new Tile(this, icon, name, status, on);
        t.setOnClickListener(v -> { action.run(); t.refresh(true); });
        tiles.add(t);
        return t;
    }

    private void footer() {
        LinearLayout row = new LinearLayout(this);
        row.setClipChildren(false);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -1, 1), b = new LinearLayout.LayoutParams(0, -1, 1);
        b.leftMargin = u(8);
        row.addView(new Pill(this, R.drawable.m3_ic_settings, "TV settings", false,
                () -> open(InputNamesBridge.systemSettings(this))), a);
        boolean update = M3Update.available(this) != null;
        row.addView(new Pill(this, R.drawable.m3_ic_tune, update ? "Update available" : "Launcher", update,
                () -> open(new Intent(this, M3Settings.class))), b);
        add(row, dim == null ? 40 : 36, dim == null ? 14 : 12);
    }

    private void add(View v, int height, int above) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, u(height));
        lp.topMargin = u(above);
        panel.addView(v, lp);
    }

    // ------------------------------------------------------------------ what they show and do

    private void refresh() {
        Date d = new Date();
        clock.setText(DateFormat.getTimeFormat(this).format(d));
        long minute = d.getTime() / 60_000;
        if (minute != dated) {                        // working out the date's pattern is slow, and this runs every second
            dated = minute;
            date.setText(DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMM"), d));
        }
        for (Tile t : tiles) t.refresh(false);
        volume.refresh();
        if (dim != null) dim.invalidate();
        paintProgress();
    }

    private void paintMedia() {
        boolean there = now.active();
        if (!there && media.hasFocus()) firstStop().requestFocus();
        media.setVisibility(there ? View.VISIBLE : View.GONE);
        if (!there) return;
        mediaTitle.setText(now.title);
        mediaBy.setText(now.artist == null ? now.appLabel : now.artist + " · " + now.appLabel);
        mediaArt.setBitmap(now.art);
        art.setContentDescription("Open " + now.appLabel);
        playPause.icon(now.playing ? R.drawable.m3_ic_pause : R.drawable.m3_ic_play);
        playPause.setContentDescription(now.playing ? "Pause" : "Play");
        PlaybackState s = now.controller == null ? null : now.controller.getPlaybackState();
        boolean next = s != null && (s.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
        if (!next && skip.isFocused()) playPause.requestFocus();
        skip.setVisibility(next ? View.VISIBLE : View.GONE);
        paintProgress();
    }

    private void paintProgress() {
        float at = now.active() ? now.progress() : -1;
        mediaBar.setVisibility(at < 0 ? View.GONE : View.VISIBLE);
        mediaBar.progress = Math.max(0, at);
        mediaBar.invalidate();
    }

    private String network() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        NetworkCapabilities c = cm.getNetworkCapabilities(cm.getActiveNetwork());
        if (c == null) return "Not connected";
        String how = c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Ethernet"
                : c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : "Connected";
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? how : how + ", no internet";
    }

    /** Android's own captions switch, which apps read. Changing it needs a permission the installer grants over adb. */
    private void captions() {
        boolean on = getSystemService(CaptioningManager.class).isEnabled();
        try {
            Settings.Secure.putInt(getContentResolver(), CAPTIONS, on ? 0 : 1);
        } catch (SecurityException e) {
            open(new Intent(Settings.ACTION_CAPTIONING_SETTINGS));
        }
    }

    /** Closes first, so the screensaver or standby doesn't start over the panel. */
    private void leaveThen(String word) {
        Context app = getApplicationContext();
        finish();
        main.postDelayed(() -> InputNamesBridge.action(app, word), 250);
    }

    private void open(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            try {                                     // a page this TV names but won't open: its Settings instead
                startActivity(InputNamesBridge.systemSettings(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException | SecurityException none) {
                Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openBluetooth(Intent page) {
        String need = page.getStringExtra(M3Home.NEEDS);
        if (need == null || checkSelfPermission(need) == PackageManager.PERMISSION_GRANTED) {
            open(new Intent(page).replaceExtras((Bundle) null));
        } else {
            asking = true;
            requestPermissions(new String[]{need}, ASK_BLUETOOTH);
        }
    }

    /** One pair: connects or disconnects it. Several: shows them to pick from. None: the TV's page, to pair some. */
    private void headphones() {
        if (!phones.allowed()) {
            asking = true;
            requestPermissions(new String[]{M3Home.BLUETOOTH_CONNECT}, ASK_HEADPHONES);
            return;
        }
        List<BluetoothDevice> all = phones.paired();
        if (all.isEmpty()) bluetoothPage();
        else if (all.size() == 1) toggle(all.get(0));
        else choose(all);
    }

    private void bluetoothPage() {
        Intent page = M3Home.bluetoothPage(this);
        if (page == null) open(InputNamesBridge.systemSettings(this)); else openBluetooth(page);
    }

    private void toggle(BluetoothDevice d) {
        if (phones.busy()) return;
        phones.toggle(d, steps, () -> main.post(() -> {
            phones.forget();
            if (isFinishing()) return;
            Toast.makeText(this, "The TV said no. Connect them on its Bluetooth page once, then this button works.", Toast.LENGTH_LONG).show();
            bluetoothPage();
        }));
    }

    /** The paired headphones in place of the buttons, one to a row, and the TV's page last. Back brings the buttons back. */
    private void choose(List<BluetoothDevice> all) {
        choosing = true;
        volume.requestFocus();                        // the focused button is about to go
        tiles.clear();
        grid.removeAllViews();
        int icon = PanelButtons.icon(PanelButtons.HEADPHONES);
        for (BluetoothDevice d : all.subList(0, Math.min(all.size(), MOST_PHONES)))
            tile(icon, phones.name(d), () -> phones.status(d), () -> phones.connected(d), () -> toggle(d));
        tile(PanelButtons.icon(PanelButtons.BLUETOOTH), "Bluetooth", () -> "Pair another, or see every device", () -> false, this::bluetoothPage);
        layTiles(1);
        firstStop().requestFocus();
    }

    private void showButtons() {
        choosing = false;
        volume.requestFocus();
        tiles.clear();
        grid.removeAllViews();
        tileGrid();
        phonesTile.requestFocus();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] asked, int[] results) {
        super.onRequestPermissionsResult(code, asked, results);
        if (code == ASK_HEADPHONES && results.length > 0) {
            if (results[0] == PackageManager.PERMISSION_GRANTED) phones.start(this::headphones); else bluetoothPage();
        }
        if (code != ASK_BLUETOOTH || results.length == 0) return;
        Intent page = M3Home.bluetoothPage(this);
        open(results[0] == PackageManager.PERMISSION_GRANTED && page != null ? page.replaceExtras((Bundle) null)
                : InputNamesBridge.systemSettings(this));
    }

    // ------------------------------------------------------------------ pieces

    private static int u(float v) { return M3Style.u(v); }

    private TextView text(float size, Typeface tf) { return M3Rows.text(this, size, tf, M3Style.onSurface); }

    private TextView line(float size, Typeface tf) {
        TextView t = text(size, tf);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** Focus as on Home: a ring a little outside the view, and a small spring. */
    private static M3Style.Ring ring(View v, float radius, float grow) {
        M3Style.Ring ring = new M3Style.Ring();
        ring.radius = u(radius);
        v.setForeground(ring);
        v.setFocusable(true);
        v.setOnFocusChangeListener((x, has) -> {
            ring.set(has, M3Style.onSurface, u(2));
            M3Style.springScale(v, has ? grow : 1f);
        });
        return ring;
    }

    /** A setting: a pill while off; when on it fills with the page's colour, squares up, and its icon sits on a cookie. */
    private final class Tile extends LinearLayout {
        private final Supplier<String> status;
        private final BooleanSupplier state;
        private final GradientDrawable back = M3Style.round(M3Style.surfaceHighest, 25);
        private final Blob blob = new Blob();
        private final M3Style.Ring ring;
        private final ImageView icon;
        private final TextView name, note;
        private boolean on;
        private float at;
        private ValueAnimator anim;

        Tile(Context c, int res, String label, Supplier<String> status,
             BooleanSupplier state) {
            super(c);
            this.status = status;
            this.state = state;
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(u(8), 0, u(10), 0);
            setBackground(back);
            icon = new ImageView(c);
            icon.setImageResource(res);
            icon.setPadding(u(9), u(9), u(9), u(9));
            icon.setBackground(blob);
            addView(icon, new LayoutParams(u(34), u(34)));
            LinearLayout words = new LinearLayout(c);
            words.setOrientation(VERTICAL);
            name = line(12, M3Style.flex(700, 102));
            name.setText(label);
            words.addView(name);
            note = line(9.5f, M3Style.flex(520, 100));
            note.setPadding(0, u(2.5f), 0, 0);
            words.addView(note);
            LayoutParams wp = new LayoutParams(0, -2, 1);
            wp.leftMargin = u(9);
            addView(words, wp);
            ring = ring(this, 25, 1.02f);
            on = state.getAsBoolean();
            at = on ? 1 : 0;
            paint();
        }

        void refresh(boolean animate) {
            String s = status.get();
            if (!TextUtils.equals(note.getText(), s)) note.setText(s);
            boolean v = state.getAsBoolean();
            if (v == on) return;
            on = v;
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(at, on ? 1 : 0);
            anim.setDuration(animate ? 420 : 0);
            anim.setInterpolator(new OvershootInterpolator(1.6f));
            anim.addUpdateListener(a -> { at = (float) a.getAnimatedValue(); paint(); });
            anim.start();
        }

        private void paint() {
            float t = Math.max(0, Math.min(1, at)), radius = u(25 - 10 * at);
            back.setCornerRadius(radius);
            back.setColor(mix(M3Style.surfaceHighest, M3Style.primary, t));
            ring.radius = radius;
            ring.invalidateSelf();
            blob.set(mix(M3Style.secondaryContainer, M3Style.onPrimary, t), .08f * at, 90 * at);
            icon.setImageTintList(ColorStateList.valueOf(mix(M3Style.onSecondaryContainer, M3Style.primary, t)));
            name.setTextColor(mix(M3Style.onSurface, M3Style.onPrimary, t));
            note.setTextColor(mix(M3Style.onSurfaceVar, M3Style.onPrimary, t));
        }
    }

    private static int mix(int a, int b, float t) { return ColorUtils.blendARGB(a, b, t); }

    /** A circle that grows the cookie's nine bumps. */
    private static final class Blob extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float bumps, turn;

        void set(int color, float bumps, float turn) {
            p.setColor(color);
            this.bumps = bumps;
            this.turn = turn;
            invalidateSelf();
        }

        @Override public void draw(Canvas c) {
            float x = getBounds().exactCenterX(), y = getBounds().exactCenterY(), r = getBounds().width() / 2f;
            path.rewind();
            for (int i = 0; i < 180; i++) {
                double a = i / 180.0 * Math.PI * 2;
                double d = r * (1 - Math.abs(bumps) + bumps * Math.cos(9 * (a + Math.toRadians(turn))));
                if (i == 0) path.moveTo((float) (x + d), y); else path.lineTo((float) (x + d * Math.cos(a)), (float) (y + d * Math.sin(a)));
            }
            path.close();
            c.drawPath(path, p);
        }

        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class RoundButton extends ImageView {
        RoundButton(Context c, int res, boolean filled) {
            super(c);
            setImageResource(res);
            setScaleType(ScaleType.CENTER_INSIDE);
            setPadding(u(filled ? 10 : 8), u(8), u(filled ? 10 : 8), u(8));
            setBackground(M3Style.round(filled ? M3Style.tertiary : M3Style.withAlpha(M3Style.tertiary, .18f), filled ? 13 : 16));
            setImageTintList(ColorStateList.valueOf(filled ? M3Style.tertiaryContainer : M3Style.tertiary));
            ring(this, filled ? 13 : 16, 1.08f);
        }

        void icon(int res) { setImageResource(res); }
    }

    private final class Pill extends LinearLayout {
        Pill(Context c, int res, String label, boolean strong, Runnable action) {
            super(c);
            setGravity(Gravity.CENTER);
            setBackground(M3Style.round(strong ? M3Style.tertiary : M3Style.secondaryContainer, 20));
            int fg = strong ? M3Style.tertiaryContainer : M3Style.onSecondaryContainer;
            ImageView icon = new ImageView(c);
            icon.setImageResource(res);
            icon.setImageTintList(ColorStateList.valueOf(fg));
            addView(icon, new LayoutParams(u(15), u(15)));
            TextView t = line(11.5f, M3Style.flex(700, 102));
            t.setText(label);
            t.setTextColor(fg);
            t.setPadding(u(8), 0, 0, 0);
            addView(t);
            ring(this, 20, 1.02f);
            setOnClickListener(v -> action.run());
        }
    }

    /** Material 3 Expressive's thick slider: a filled track, a gap, a tall handle and the rest. It lights up in focus. */
    private abstract class Slider extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Path path = new Path();
        float shown = -1;
        private float focus;                         // 0: dimmed, 1: focused and bright
        private ValueAnimator glow;

        Slider(Context c, String name) {
            super(c);
            setContentDescription(name);
            setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_NONE);
            setFocusable(true);
            setDefaultFocusHighlightEnabled(false);
            setOnFocusChangeListener((v, has) -> {    // no ring: the slider itself lights up
                if (glow != null) glow.cancel();
                glow = ValueAnimator.ofFloat(focus, has ? 1 : 0);
                glow.setDuration(180);
                glow.addUpdateListener(a -> { focus = (float) a.getAnimatedValue(); invalidate(); });
                glow.start();
            });
            p.setTypeface(M3Style.flex(720, 105));
        }

        /** level: 0 to 100. s: what it says, at the end with room. */
        void slider(Canvas c, float level, String s, Drawable icon, int color, int on) {
            if (Math.abs(level - shown) > .1f) {      // glides after the level, however quickly that moves
                shown += (level - shown) * .35f;
                postInvalidateOnAnimation();
            } else shown = level;
            float w = getWidth(), h = getHeight(), top = u(8) - u(4) * focus, bottom = h - top, gap = u(5), handle = u(4) + u(2) * focus;
            float x = u(44) + (w - u(44) - u(12)) * Math.max(0, shown) / 100f;
            int fill = mix(M3Style.surfaceContainer, color, .55f + .45f * focus);
            track(c, 0, x - gap, top, bottom, u(16), u(4), fill);
            track(c, x + handle + gap, w, top, bottom, u(4), u(16), M3Style.secondaryContainer);
            p.setColor(mix(fill, M3Style.onSurface, focus));
            r.set(x, u(5) * (1 - focus), x + handle, h - u(5) * (1 - focus));
            c.drawRoundRect(r, handle / 2, handle / 2, p);
            sign(c, icon, u(20), h / 2, u(18), on);
            p.setTextSize(u(12));
            float tw = p.measureText(s);
            boolean right = w - x > tw + u(34);
            p.setColor(right ? M3Style.onSecondaryContainer : on);
            c.drawText(s, right ? w - tw - u(14) : x - gap - tw - u(10), h / 2 + u(4.3f), p);
        }

        void sign(Canvas c, Drawable d, float x, float y, int size, int color) {
            d.setTint(color);
            d.setBounds(Math.round(x - size / 2f), Math.round(y - size / 2f), Math.round(x + size / 2f), Math.round(y + size / 2f));
            d.draw(c);
        }

        void track(Canvas c, float l, float right, float t, float b, float a, float z, int color) {
            if (right <= l) return;
            r.set(l, t, right, b);
            path.rewind();
            path.addRoundRect(r, new float[]{a, a, z, z, z, z, a, a}, Path.Direction.CW);
            p.setColor(color);
            c.drawPath(path, p);
        }
    }

    /** How dark the layer over the screen is. Right is darker, OK turns it off. */
    private final class Dim extends Slider {
        private final Drawable moon = getDrawable(R.drawable.m3_ic_sleep).mutate();

        Dim(Context c) {
            super(c, "Dim screen");
            setOnClickListener(v -> to(0));
        }

        private void to(int level) {
            ScreenDim.set(level);
            invalidate();
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return super.onKeyDown(code, e);
            to(ScreenDim.step(ScreenDim.level(), code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1));
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            int at = ScreenDim.level();
            slider(c, 100f * at / ScreenDim.MOST, at == 0 ? "Dim screen: off" : at + "%", moon, M3Style.tertiary, M3Style.tertiaryContainer);
        }
    }

    /**
     * Left and Right change the volume, OK mutes. Some soundbars and receivers don't tell the TV their level, so a press changes nothing Android can
     * see: then it's a minus and a plus that light up as you press.
     */
    private final class Volume extends Slider {
        private final Drawable loud = getDrawable(R.drawable.m3_ic_volume).mutate(), mute = getDrawable(R.drawable.m3_ic_volume_off).mutate();
        private float lit;               // lit: -1 quieter, 1 louder, fading to 0
        private int level;
        private boolean muted, outside, external, follows;       // follows: its level has moved, so it is reported
        /** In the TV's own steps: the level asked for (-1: none pending), where that began, and the last one reported. */
        private int want = -1, from, reported = -1;
        private long pressedAt, changedAt;
        private ValueAnimator fade;

        Volume(Context c) {
            super(c, "Volume");
            setOnClickListener(v -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0);
                refresh();
            });
        }

        /** Shows the level: the one being asked for while the button is held and just after, else the TV's own. */
        void refresh() {
            int max = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            int now = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            boolean m = audio.isStreamMute(AudioManager.STREAM_MUSIC);
            if (now != reported) {
                if (reported >= 0) { follows = true; outside = false; }
                reported = now;
                changedAt = SystemClock.uptimeMillis();
            }
            int v = Math.round(100f * (want >= 0 ? want : now) / max);
            if (shown < 0) shown = v;
            if (v != level || m != muted) invalidate();
            level = v;
            muted = m;
        }

        /**
         * After the last press: a soundbar follows a few steps a second, and until it has caught up Android's level
         * jumps ahead and back. So the slider keeps the level asked for until the reported one has been still a while.
         */
        private final Runnable settle = new Runnable() {
            @Override public void run() {
                refresh();
                if (want < 0) return;
                if (SystemClock.uptimeMillis() - Math.max(changedAt, pressedAt) < (!external ? 200 : follows ? 900 : 1500)) {
                    main.postDelayed(this, 100);
                    return;
                }
                // Asked to move and never did: its level isn't known here, so buttons rather than a slider.
                outside = external && !follows && !muted && want != from && reported == from;
                want = -1;
                refresh();
                invalidate();
            }
        };

        private boolean external() {
            for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_HDMI_ARC || t == 29 /* TYPE_HDMI_EARC, from Android 12 */) return true;
            }
            return false;
        }

        @Override public boolean onKeyDown(int code, KeyEvent e) {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return super.onKeyDown(code, e);
            int d = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1;
            long at = SystemClock.uptimeMillis();
            if (e.getRepeatCount() == 0) external = external();
            else if (external && at - pressedAt < 100) return true;   // held: no further ahead of a soundbar than need be
            pressedAt = at;
            if (want < 0) want = from = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            want = Math.max(0, Math.min(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), want + d));
            steps.execute(() -> audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, d, 0));
            main.removeCallbacks(settle);
            main.postDelayed(settle, 100);
            if (fade != null) fade.cancel();
            fade = ValueAnimator.ofFloat(d, 0);
            fade.setDuration(420);
            fade.addUpdateListener(a -> { lit = (float) a.getAnimatedValue(); invalidate(); });
            fade.start();
            refresh();
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            if (outside) halves(c);
            else slider(c, level, muted ? "Muted" : String.valueOf(level), muted ? mute : loud,
                    muted ? M3Style.outline : M3Style.primary, muted ? M3Style.surface : M3Style.onPrimary);
        }

        private void halves(Canvas c) {
            float w = getWidth(), h = getHeight(), mid = w / 2, gap = u(1.5f), big = u(20), small = u(6);
            int base = isFocused() ? M3Style.primary : M3Style.secondaryContainer;
            int fg = isFocused() ? M3Style.onPrimary : M3Style.onSecondaryContainer;
            float third = w * .24f;
            track(c, 0, third - gap, 0, h, big, small, mix(base, M3Style.onSurface, Math.max(0, -lit) * .7f));
            track(c, third + gap, w - third - gap, 0, h, small, small, base);
            track(c, w - third + gap, w, 0, h, small, big, mix(base, M3Style.onSurface, Math.max(0, lit) * .7f));
            p.setColor(fg);
            float bar = u(1.3f), arm = u(6.5f);
            c.drawRoundRect(third / 2 - arm, h / 2 - bar, third / 2 + arm, h / 2 + bar, bar, bar, p);
            float px = w - third / 2;
            c.drawRoundRect(px - arm, h / 2 - bar, px + arm, h / 2 + bar, bar, bar, p);
            c.drawRoundRect(px - bar, h / 2 - arm, px + bar, h / 2 + arm, bar, bar, p);
            String s = muted ? "Muted" : "Volume";
            p.setTextSize(u(12));
            float tw = p.measureText(s), start = mid - (u(17) + u(7) + tw) / 2;
            sign(c, muted ? mute : loud, start + u(8.5f), h / 2, u(17), fg);
            p.setColor(fg);
            c.drawText(s, start + u(24), h / 2 + u(4.3f), p);
        }
    }

}
