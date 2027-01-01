package com.gathin.tvhome.m3;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.gathin.tvhome.HomeKeyService;
import com.gathin.tvhome.InputNamesBridge;
import com.gathin.tvhome.R;

import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

/**
 * Launcher settings, from the gear's menu on Home: how Home looks, which For you rows show, Live TV, the sources and
 * setup. Every change is saved at once; Home rebuilds itself when it comes back to the front (M3Data.settingsRev).
 * Choices change with OK or Left/Right; Back leaves a sub-page, then the settings.
 */
public class M3Settings extends Activity {

    private static final int MAIN = 0, LIVE_APPS = 1, XPERIENCE = 2, TOP_LEFT = 3, ASSISTANT = 4, UPDATE = 5, HOME_APPS = 6, WEATHER = 7, PANEL = 8,
            BUTTONS = 9, LEARN = 10, BUTTON = 11, TARGET = 12, ADDON = 13, ADDON_NAME = 14;
    /** Opens at the top left button's choices (holding OK on it). */
    static final String EXTRA_TOP_LEFT = "top_left";
    /** Opens at the apps in For you's row; Back then returns to Home. */
    static final String EXTRA_HOME_APPS = "home_apps";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView title, help, status;
    private LinearLayout list;
    private ScrollView scroll;
    private int page = MAIN;
    /** The main page's focused row, to return to from a sub-page. */
    private int mainFocus;
    private boolean busy;
    /** Remote buttons: the button being set up, and whether its hold is what is being picked. */
    private RemoteButtons.Button button;
    private boolean pickingHold;
    private M3Remote remote;
    /** Add-ons: the one being set up, by its place in the list. */
    private int addonAt;
    /** Hears from Android's installer about an update. */
    private BroadcastReceiver installing;
    private M3Update.Release offered;
    private M3Rows rows;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        M3Style.init(this);
        build();
        if (b == null && getIntent().getBooleanExtra(EXTRA_TOP_LEFT, false)) showTopLeft();
        else if (getIntent().getBooleanExtra(EXTRA_HOME_APPS, false)) showHomeApps();
        else showMain(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (page == MAIN && list != null) showMain(focusedIndex());   // back from setup: values may have changed
        if (page == BUTTONS) {                        // back from Accessibility: the helper takes a moment to start
            showButtons(null, null);
            main.postDelayed(() -> {
                if (page == BUTTONS && !isDestroyed() && focusedIndex() <= 1) showButtons(null, null);
            }, 1200);
        }
        if (page == UPDATE && installing != null) checkInstall(offered);
        if (page == LEARN) showButtons("If that button opened something, the TV answers it before any app can see it, so "
                + "it can't be changed here.", null);
    }

    /**
     * Back from Android's installer. Without the permission to install, it can close without a word to us, or ask for ever
     * on a TV that saved the permission for its second user (#2 on GitHub).
     */
    private void checkInstall(M3Update.Release release) {
        main.postDelayed(() -> {
            if (page == UPDATE && installing != null && !busy && hasWindowFocus() && !M3Update.allowed(this))
                updateSaid(M3Update.BLOCKED, release);
        }, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopLearning();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
        stopListening();
    }

    @Override
    public void onBackPressed() {
        if (busy) return;
        if (page == HOME_APPS && getIntent().getBooleanExtra(EXTRA_HOME_APPS, false)) { finish(); return; }
        if (page == LEARN || page == BUTTON) showButtons(null, button);
        else if (page == TARGET && RemoteButtons.find(RemoteButtons.all(this), button.key, button.scan) != null) showButton();
        else if (page == TARGET) showButtons(null, null);         // a new button nothing was picked for
        else if (page == ADDON) showXperience(addonAt);
        else if (page == ADDON_NAME) showAddon(addonAt, 2);
        else if (page != MAIN) showMain(mainFocus);
        else super.onBackPressed();
    }

    // ------------------------------------------------------------------ layout

    private int u(float v) { return M3Style.u(v); }

    private TextView text(float size, Typeface tf, int color) { return M3Rows.text(this, size, tf, color); }

    private void build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(M3Style.surface);
        root.setClipChildren(false);
        setContentView(root);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(u(290), -2, Gravity.TOP | Gravity.START);
        lp.leftMargin = u(64);
        lp.topMargin = u(64);
        root.addView(left, lp);
        TextView chip = text(9, M3Style.flex(650, 100), M3Style.onSurface);
        chip.setText("M3 HOME");
        chip.setLetterSpacing(.03f);
        chip.setPadding(u(9), u(4), u(9), u(4));
        chip.setBackground(M3Style.round(M3Style.tertiaryContainer, 6));
        left.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        title = text(30, M3Style.flex(900, 130), M3Style.onSurface);
        title.setLetterSpacing(-.02f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = u(12);
        left.addView(title, tp);
        help = text(12, M3Style.flex(420, 100), M3Style.onSurfaceVar);
        help.setLineSpacing(u(3), 1);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = u(16);
        left.addView(help, hp);
        status = text(11, M3Style.flex(560, 100), M3Style.primary);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = u(12);
        left.addView(status, sp);

        TextView version = text(9, M3Style.flex(450, 100), M3Style.outline);
        try {
            version.setText("Version " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
        } catch (PackageManager.NameNotFoundException ignored) { /* our own package: always there */ }
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        vp.leftMargin = u(64);
        vp.bottomMargin = u(40);
        root.addView(version, vp);

        remote = new M3Remote(this);
        remote.setVisibility(View.GONE);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(u(M3Remote.W), u(M3Remote.H), Gravity.BOTTOM | Gravity.START);
        mp.leftMargin = u(58);
        mp.bottomMargin = u(60);
        root.addView(remote, mp);

        rows = new M3Rows(this);
        scroll = rows.scroll;
        list = rows.list;
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(u(M3Rows.WIDTH), -1, Gravity.END);
        rp.rightMargin = u(M3Rows.MARGIN_END);
        root.addView(scroll, rp);
    }

    private void clear(int p, String t, String h) {
        page = p;
        title.setText(t);
        help.setText(h);
        help.setTag(h);
        status.setText(null);
        boolean buttons = p == BUTTONS || p == LEARN || p == BUTTON || p == TARGET;
        remote.setVisibility(buttons ? View.VISIBLE : View.GONE);
        remote.setWaiting(p == LEARN);
        if (buttons) {
            List<RemoteButtons.Button> all = RemoteButtons.all(this);
            remote.setCount(all.size());
            remote.light(button == null || p == BUTTONS ? -1 : placeOf(all, button));
        }
        rows.clear();
    }

    private void section(String name) { rows.section(name); }

    /**
     * One settings row: icon, name, the current value on the right. OK runs onOk; Left/Right run onSide (for choices).
     * The page's help text shows the row's own help while it has focus. Rows under one heading form a Material 3
     * Expressive group: one card cut into segments, where the focused segment becomes a pill.
     */
    private LinearLayout row(int icon, String name, String value, String rowHelp, Runnable onOk, IntConsumer onSide) {
        return row(icon, name, value, null, rowHelp, onOk, onSide);
    }

    private LinearLayout row(int icon, String name, String value, M3Switch sw, String rowHelp, Runnable onOk, IntConsumer onSide) {
        return rows.row(icon, null, name, value, sw, () -> {
                    help.setText(rowHelp != null ? rowHelp : (String) help.getTag());
                    if (page == BUTTONS) remote.light(-1);
                },
                () -> { if (!busy && onOk != null) onOk.run(); }, onSide);
    }

    /** A row that cycles through choices with OK, Left and Right. */
    private void choice(int icon, String name, String rowHelp, String[] labels, int current, IntConsumer save) {
        int[] at = {Math.max(0, current)};
        View[] r = new View[1];
        IntConsumer step = d -> {
            at[0] = (at[0] + d + labels.length) % labels.length;
            M3Rows.setValue(r[0], "‹  " + labels[at[0]] + "  ›");
            save.accept(at[0]);
        };
        r[0] = row(icon, name, "‹  " + labels[at[0]] + "  ›", rowHelp, () -> step.accept(1), step);
    }

    private void toggle(int icon, String name, String rowHelp, String key, boolean def) {
        boolean[] on = {M3Data.opt(this, key, def)};
        M3Switch sw = new M3Switch(this, on[0]);
        row(icon, name, null, sw, rowHelp, () -> {
            on[0] = !on[0];
            M3Data.setOpt(this, key, on[0]);
            sw.set(on[0]);
        }, null);
    }

    private int focusedIndex() {
        View f = getCurrentFocus();
        return f == null ? 0 : Math.max(0, list.indexOfChild(f));
    }

    private void focusRow(int index) { rows.done(index); }

    // ------------------------------------------------------------------ main page

    private void showMain(int focus) {
        clear(MAIN, "Launcher\nsettings", "How Home looks and what it shows. Changes are saved straight away and "
                + "Home updates when you go back to it.");

        String update = M3Update.available(this);
        if (update != null) {                         // what the dot on the gear is about, so it comes first
            section("Update");
            updateRow("Version " + update + " is out", "OK to see it");
        }
        lookSection();
        settingsButtonSection();
        topSection();
        forYouRowsSection();
        moviesAndShowsSection();
        liveTvSection();
        sourcesSection();
        voiceSection();
        appsSection();
        setupSection();
        aboutSection();
        focusRow(focus);
    }

    private void lookSection() {
        section("Look");
        boolean fullDef = getResources().getBoolean(R.bool.m3_hero_full_bleed);
        choice(R.drawable.m3_ic_movie, "Top of Home", "Full-screen backdrop: the artwork fills the screen and fades "
                        + "as you scroll down. Card: the artwork sits in a rounded card.",
                new String[]{"Full-screen backdrop", "Card"}, M3Data.opt(this, "hero_full", fullDef) ? 0 : 1,
                i -> M3Data.setOpt(this, "hero_full", i == 0));
        choice(R.drawable.m3_ic_play, "Backdrop quality", "Sharp draws the artwork at the screen's full resolution. "
                        + "Balanced is a little softer and turns pages more smoothly on slower TVs.",
                new String[]{"Sharp", "Balanced"}, M3Data.opt(this, "hero_sharp", true) ? 0 : 1,
                i -> M3Data.setOpt(this, "hero_sharp", i == 0));
        String[] accentNames = new String[M3Data.ACCENTS.length];
        int accentAt = 0, accent = M3Data.optInt(this, "accent", -1);
        for (int i = 0; i < accentNames.length; i++) {
            accentNames[i] = M3Data.ACCENTS[i][0];
            if (Integer.parseInt(M3Data.ACCENTS[i][1]) == accent) accentAt = i;
        }
        choice(R.drawable.m3_ic_tune, "Colours", "From artwork: Home takes its colours from the picture on screen, "
                        + "as it does now. Or pick one colour to keep.", accentNames, accentAt,
                i -> M3Data.setOpt(this, "accent", Integer.parseInt(M3Data.ACCENTS[i][1])));
        String[] fonts = new String[M3Font.ALL.length];
        for (int i = 0; i < fonts.length; i++) fonts[i] = M3Font.ALL[i][0];
        choice(R.drawable.m3_ic_font, "Font", M3Font.ALL[M3Style.font()][2] + " This page shows it as you change it.",
                fonts, M3Style.font(), i -> {
                    M3Data.setOpt(this, M3Font.KEY, i);
                    M3Style.setFont(i);
                    int at = focusedIndex(), y = scroll.getScrollY();
                    list.post(() -> {                 // this page again, in the new font, at the same row
                        if (isDestroyed() || page != MAIN) return;
                        build();
                        showMain(at);
                        scroll.post(() -> scroll.scrollTo(0, y));
                    });
                });
        toggle(R.drawable.m3_ic_tune, "Pure black background", "The page behind the rows is true black instead of "
                + "a dark shade of the artwork's colour. Cards and artwork stand out more.", "pure_black", false);
        toggle(R.drawable.m3_ic_movie, "Title logos", "Movies and shows at the top of For you show their own logo. "
                + "Off, or when a title has none: its name in the launcher's font.", "hero_logos", true);
        toggle(R.drawable.m3_ic_movie, "Show artwork", "Shows you're watching appear with the show's own artwork. "
                + "Off, or when a show has none: a picture from the episode.", "show_art", true);

        choice(R.drawable.m3_ic_apps, "App icons on For you", "Banners: each app's wide picture. Circles: round icons "
                        + "with the name under them, as on Google TV's own home. The Apps tab keeps banners.", new String[]{"Banners", "Circles"},
                M3Data.opt(this, "circle_apps", false) ? 1 : 0, i -> M3Data.setOpt(this, "circle_apps", i == 1));
        row(R.drawable.m3_wx_partly, "Weather", M3Weather.on(this) ? M3Weather.place(this) : "Off", "The weather next to "
                + "the clock, for a town you pick.", () -> { mainFocus = focusedIndex(); showWeather(null); }, null);

        String tl = M3Data.topLeft(this);
        row(topLeftIcon(tl), "Top left button", M3Data.topLeftName(this, tl), "What the button at the top left of "
                + "Home does: the TV's inputs, quick actions, or an app you pick. It can be hidden too. Hold OK on the "
                + "button to get here.", () -> { mainFocus = focusedIndex(); showTopLeft(); }, null);
    }

    private void settingsButtonSection() {
        section("Settings button");
        toggle(R.drawable.m3_ic_settings, "Quick settings", "The gear on Home and the Settings button on the remote open a "
                + "panel with volume, what's playing and the buttons you pick. Off: a small menu with System settings and "
                + "Launcher settings.", PanelButtons.ON, true);
        List<String> panel = PanelButtons.here(this);
        int shown = panel.size();
        for (String id : PanelButtons.hidden(this)) if (panel.contains(id)) shown--;
        row(R.drawable.m3_ic_quick, "Quick settings buttons", shown + " of " + panel.size(), "Pick the buttons in quick settings and "
                + "put them in order.", () -> { mainFocus = focusedIndex(); showPanel(null); }, null);
        int mine = RemoteButtons.all(this).size();
        row(R.drawable.m3_ic_tune, "Remote buttons", mine == 0 ? null : mine == 1 ? "1 button" : mine + " buttons", "Make a "
                + "button on the remote open an app, or do something else. For buttons that stopped working with M3 Home, "
                + "or that open an app you don't use.", () -> { mainFocus = focusedIndex(); showButtons(null, null); }, null);

        toggle(R.drawable.m3_ic_sleep, "Dim screen slider", "A slider in quick settings that darkens the whole screen, for "
                + "watching at night. It can't go brighter than the TV's own setting. Home, or turning the TV off, brings the "
                + "full picture back." + (ScreenDim.possible() ? "" : "\n\nShows when M3 Home's button helper is on in "
                + "Accessibility."), M3Panel.DIM, true);
    }

    private void topSection() {
        section("Top of For you");
        if (M3Data.hasXperience(this))
            choice(R.drawable.m3_ic_movie, "Show", "Trending or Top 100: ten movies and shows from your add-on, and Continue "
                            + "watching moves to a row under your apps. An add-on without those lists shows the first movies "
                            + "and shows it has.", new String[]{"Continue watching", "Trending", "Top 100"},
                    M3Data.heroSource(this), i -> M3Data.setOpt(this, M3Data.HERO_SOURCE, i));
        if (HeroTrailer.possible(this))
            choice(R.drawable.m3_ic_play, "Play trailers", "A title's trailer plays behind its name after a few seconds, from "
                            + "YouTube, and the page turns when it ends. Not while something else is playing. After three "
                            + "without a button press it stops. Uses more memory and data; leave it off on a slow TV.",
                    new String[]{"Off", "Muted", "With sound"}, M3Data.optInt(this, HeroTrailer.KEY, HeroTrailer.OFF),
                    i -> M3Data.setOpt(this, HeroTrailer.KEY, i));
        int adv = M3Data.optInt(this, "hero_advance", 10);
        choice(R.drawable.m3_ic_next, "Turn pages automatically", "How often the top of For you moves to the next "
                        + "title while nobody is using it.", new String[]{"Off", "Every 5 s", "Every 10 s", "Every 15 s",
                        "Every 20 s", "Every 25 s", "Every 30 s"}, adv / 5, i -> M3Data.setOpt(this, "hero_advance", i * 5));
        toggle(R.drawable.m3_ic_play, "Now Playing", "Music, podcasts and live channels playing on the TV show at the "
                + "top of For you, with play, pause and next.", "now_playing", true);
    }

    private void forYouRowsSection() {
        section("For you rows");
        int home = M3Data.homeApps(this).size();
        row(R.drawable.m3_ic_apps, "Your apps", home == 1 ? "1 app" : home + " apps", "Pick the apps in the first row of "
                + "For you.", () -> { mainFocus = focusedIndex(); showHomeApps(); }, null);
        for (String[] r : M3Data.FOR_YOU_ROWS)
            toggle(0, r[1], r[0].equals("row_youtube") ? "Videos from your YouTube subscriptions."
                    : "Movies and shows from your Xperience add-on.", r[0], true);
    }

    private void moviesAndShowsSection() {
        section("Movies and Shows");
        choice(R.drawable.m3_ic_movie, "Rows", "M3 Home's picks first: Trending, Top 100, streaming services and "
                        + "genres, then the other rows in your add-on. Add-on's order: only your add-on's rows, as you "
                        + "arranged them there.", new String[]{"M3 Home's picks first", "Add-on's order"},
                M3Data.opt(this, "addon_order", false) ? 1 : 0, i -> M3Data.setOpt(this, "addon_order", i == 1));
    }

    private void liveTvSection() {
        section("Live TV");
        List<String> live = M3Data.liveApps(this);
        row(R.drawable.m3_ic_live, "Live TV apps", live.isEmpty() ? "None" : live.size() == 1
                        ? M3Data.appLabel(this, live.get(0)) : live.size() + " apps",
                "The apps on the Live tab. Sparkle TV shares the channels you watched; Nuvio + IPTV and "
                        + "Nuvio One also share favourites and live sports.",
                () -> { mainFocus = focusedIndex(); showLiveApps(); }, null);
        toggle(R.drawable.m3_ic_live, "Recent channels", "The channels you watched last, on the Live tab. Selecting one "
                + "tunes it. From Sparkle TV, Nuvio + IPTV and Nuvio One.", M3Live.KEYS[M3Live.RECENT], true);
        toggle(R.drawable.m3_ic_live, "Favourite channels", "Your favourites and what's on them now, on the Live tab. From "
                + "Nuvio + IPTV and Nuvio One.", M3Live.KEYS[M3Live.FAVOURITES], true);
        toggle(R.drawable.m3_ic_live, "Live sports", "Games on now that your channels are showing, on the Live tab. From "
                + "Nuvio + IPTV and Nuvio One.", M3Live.KEYS[M3Live.SPORTS], true);
    }

    private void sourcesSection() {
        section("Sources");
        int addons = M3Data.addons(this).size();
        row(R.drawable.m3_ic_search, "Xperience", addons > 1 ? addons + " add-ons" : M3Data.hasXperience(this) ? "Connected"
                        : addons == 1 ? "Off" : "Not connected",
                "Your Xperience add-on picks the For you rows, the Movies and Shows tabs, and powers search. You can add "
                + "more than one, and other Stremio add-ons with lists.",
                () -> { mainFocus = focusedIndex(); showXperience(0); }, null);
        String nuvio = M3Data.nuvio(this);
        List<ComponentName> nuvios = M3Data.nuvios(this);
        if (nuvios.size() > 1) {
            String[] names = new String[nuvios.size()];
            int at = 0;
            for (int i = 0; i < names.length; i++) {
                names[i] = M3Data.nuvioName(this, nuvios.get(i).getPackageName());
                if (nuvios.get(i).getPackageName().equals(nuvio)) at = i;
            }
            choice(R.drawable.m3_ic_movie, "Nuvio to use", "This TV has more than one Nuvio. Continue watching, title "
                    + "pages and playback come from the one you pick.", names, at,
                    i -> M3Data.setNuvio(this, nuvios.get(i).getPackageName()));
        }
        row(R.drawable.m3_ic_movie, nuvios.size() > 1 ? "Open Nuvio" : "Nuvio", nuvios.size() > 1 ? null
                        : nuvio != null ? "Installed" : "Not installed",
                "Continue watching, title pages and playback come from Nuvio. The Google Play version, the GitHub "
                        + "version and forks all work." + (nuvio != null ? " OK opens it." : ""),
                () -> {
                    String p = M3Data.nuvio(this);
                    Intent i = p == null ? null : M3Data.launchIntent(this, p);
                    if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }, null);
    }

    private void voiceSection() {
        if (!M3Assistant.available(this)) return;
        section("Voice");
        row(R.drawable.m3_ic_mic, "Google Assistant", M3Assistant.on(this) ? "On" : "Off", "Shows the Assistant's "
                + "answers on screen, such as weather and time. It needs Google's own launcher in the background.",
                () -> { mainFocus = focusedIndex(); showAssistant(null, false); }, null);
    }

    private void appsSection() {
        section("Apps");
        row(R.drawable.m3_ic_move, "Reset app order", null, "Puts the Apps tab and Your apps on For you back as they "
                + "were at first. To move one app, hold OK on it and choose Move.", () -> {
            M3Data.resetAppOrder(this);
            showMain(focusedIndex());
            status.setText("App order reset.");
        }, null);
    }

    private void setupSection() {
        section("Setup");
        row(R.drawable.m3_ic_settings, "Home button", null, "How the remote's Home button reaches M3 Home: the Home "
                + "button helper, or making M3 Home the TV's real Home.", () -> startActivity(new Intent(this, M3Setup.class)
                .putExtra(M3Setup.EXTRA_STEP, M3Setup.STEP_HOME)), null);
        row(R.drawable.m3_ic_play, "Run setup again", null, "The first-run setup: Nuvio, Live TV apps, Xperience and "
                + "the Home button.", () -> startActivity(new Intent(this, M3Setup.class)), null);
    }

    private void aboutSection() {
        section("About");
        updateRow("Check for updates", "Version " + M3Update.installed(this));
        toggle(R.drawable.m3_ic_info, "Check automatically", "Looks on GitHub once a day while Home is on screen. When "
                + "there is a newer version, the gear on Home gets a dot. Nothing is downloaded until you ask.",
                "update_auto", true);
    }

    private void updateRow(String name, String value) {
        row(R.drawable.m3_ic_info, name, value, "Looks on GitHub for a newer M3 Home, and offers to install it.",
                () -> { mainFocus = focusedIndex(); showUpdate("Checking…", null); checkUpdate(); }, null);
    }

    // ------------------------------------------------------------------ Top left button

    private static int topLeftIcon(String what) {
        return what.equals(M3Data.TL_INPUTS) ? R.drawable.m3_ic_input : what.equals(M3Data.TL_QUICK) ? R.drawable.m3_ic_quick
                : what.equals(M3Data.TL_NONE) ? R.drawable.m3_ic_stop : R.drawable.m3_ic_apps;
    }

    private void showTopLeft() {
        clear(TOP_LEFT, "Top left\nbutton", "Pick what the button at the top left of Home does. Back returns without "
                + "changing it.");
        boolean inputs = M3Data.hasInputs(this);
        String pick = M3Data.topLeftPick(this);
        section("Button");
        topLeftRow("", R.drawable.m3_ic_tune, "Automatic", "Inputs on a TV. Quick actions on a stick or box, which has "
                + "no inputs.", pick);
        if (inputs) topLeftRow(M3Data.TL_INPUTS, R.drawable.m3_ic_input, "Inputs", "The TV's HDMI inputs, with the names "
                + "of what is plugged in.", pick);
        topLeftRow(M3Data.TL_QUICK, R.drawable.m3_ic_quick, "Quick actions", "Sleep, Screensaver, Bluetooth and Wi-Fi. "
                + "Sleep shows when M3 Home's button helper is on in Accessibility.", pick);
        topLeftRow(M3Data.TL_NONE, R.drawable.m3_ic_stop, "Hidden", "No button: the tabs move to the left.", pick);
        section("Open an app");
        for (String p : tvApps()) topLeftRow(M3Data.TL_APP + p, 0, M3Data.appLabel(this, p), null, pick);
        focusRow(0);
    }

    /** The TV's apps by name, without this one. */
    private List<String> tvApps() {
        Set<String> apps = new LinkedHashSet<>();
        for (ResolveInfo ri : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0))
            if (!ri.activityInfo.packageName.equals(getPackageName())) apps.add(ri.activityInfo.packageName);
        List<String> sorted = new ArrayList<>(apps);
        sorted.sort((a, b) -> M3Data.appLabel(this, a).compareToIgnoreCase(M3Data.appLabel(this, b)));
        return sorted;
    }

    private void topLeftRow(String what, int icon, String name, String rowHelp, String pick) {
        Drawable app = what.startsWith(M3Data.TL_APP)
                ? M3Data.appIcon(this, what.substring(M3Data.TL_APP.length())) : null;
        rows.row(icon, app, name, what.equals(pick) ? "✓" : null, null,
                () -> help.setText(rowHelp != null ? rowHelp : (String) help.getTag()), () -> {
            M3Data.setOpt(this, "top_left", what);
            showMain(mainFocus);
        }, null);
    }

    // ------------------------------------------------------------------ Quick settings buttons

    /** focus: the button to focus, or null for the first. */
    private void showPanel(String focus) {
        clear(PANEL, "Quick settings\nbuttons", "OK shows or hides a button. Left and Right move it earlier or later.\n\nVolume, "
                + "TV settings and Launcher settings always show, and so does what's playing.");
        section("Buttons, in order");
        List<String> here = PanelButtons.here(this);
        Set<String> hidden = PanelButtons.hidden(this);
        int at = 1;                                   // after the heading
        for (String id : here) {
            if (id.equals(focus)) at = list.getChildCount();
            M3Switch sw = new M3Switch(this, !hidden.contains(id));
            row(PanelButtons.icon(id), PanelButtons.name(id), null, sw, PanelButtons.needsHelper(id)
                    ? "Shows when M3 Home's button helper is on in Accessibility.\n\nOK shows or hides it. Left and Right move it."
                    : null, () -> {
                if (!hidden.remove(id)) hidden.add(id);
                sw.set(!hidden.contains(id));
                M3Data.setOpt(this, PanelButtons.HIDDEN, String.join(",", hidden));
            }, by -> {
                List<String> before = PanelButtons.order(this), after = PanelButtons.move(before, here, id, by);
                if (after.equals(before)) return;     // already first or last
                M3Data.setOpt(this, PanelButtons.ORDER, String.join(",", after));
                showPanel(id);
            });
        }
        section("Reset");
        row(R.drawable.m3_ic_move, "Reset buttons", null, "Shows every button again, in the usual order.", () -> {
            M3Data.setOpt(this, PanelButtons.HIDDEN, "");
            M3Data.setOpt(this, PanelButtons.ORDER, "");
            showPanel(null);
            status.setText("Buttons reset.");
        }, null);
        focusRow(at);
    }

    // ------------------------------------------------------------------ Remote buttons

    /** What a button can do besides opening an app: target, name, help. */
    private static final String[][] ACTIONS = {
            {"settings", "Quick settings", "Volume, what's playing and the buttons you picked, over any app."},
            {RemoteButtons.APPS, "App switcher", "The apps you used last, over any app. OK goes back to the one before. "
                    + "The list starts when you pick this, and again when the TV restarts."},
            {"inputs", "Inputs", "The TV's HDMI inputs."},
            {"home", "Home", null},
            {"mute", "Mute", null},
            {RemoteButtons.TIMER, "Sleep timer", "Each press picks the next time: 15, 30, 60, 90 or 120 minutes, then off."},
            {"screensaver", "Screensaver", null},
            {"sleep", "Turn off", "Puts the TV in standby."},
            {"ignore", "Nothing", "For a button that gets pressed by accident."}};

    private static int actionIcon(String target) {
        switch (target) {
            case "settings": return R.drawable.m3_ic_settings;
            case RemoteButtons.APPS: return R.drawable.m3_ic_switch;
            case "inputs": return R.drawable.m3_ic_input;
            case "home": return R.drawable.m3_ic_tv;
            case "mute": return R.drawable.m3_ic_volume_off;
            case RemoteButtons.TIMER: return R.drawable.m3_ic_timer;
            case "screensaver": return R.drawable.m3_ic_picture;
            case "sleep": return R.drawable.m3_ic_power;
            default: return R.drawable.m3_ic_stop;
        }
    }

    private static boolean isAction(String target) { return !target.contains("."); }   // a package always has a dot

    private String targetName(String target) {
        for (String[] a : ACTIONS) if (a[0].equals(target)) return a[1];
        return M3Data.launchIntent(this, target) == null ? "App not installed" : M3Data.appLabel(this, target);
    }

    /** focus: the button to focus, or null for the first row. */
    private void showButtons(String message, RemoteButtons.Button focus) {
        stopLearning();
        button = null;
        clear(BUTTONS, "Remote\nbuttons", "Choose what the buttons on your remote do, in Home and in every app.\n\nThe arrows, OK, "
                + "Back, Home, volume, power and numbers always keep their own work.");
        status.setText(message);
        boolean on = InputNamesBridge.helper() != null;
        int at = 1;                                   // after the heading
        section(on ? "Buttons" : "First");
        if (!on) row(R.drawable.m3_ic_open, "Turn on the button helper", "Off", "Opens Accessibility. Turn on “M3 Home "
                + "button” there, then press Back until you are here again.\n\nIf the switch is greyed out: Settings › Apps › "
                + "M3 Home › Allow restricted settings, on TVs that have it.", this::openAccessibility, null);
        else row(R.drawable.m3_ic_add, "Add a button", null, null, this::showLearn, null);
        List<RemoteButtons.Button> all = RemoteButtons.all(this);
        for (RemoteButtons.Button b : all) {
            if (focus != null && focus.is(b.key, b.scan)) at = list.getChildCount();
            boolean action = isAction(b.tap);
            rows.row(action ? actionIcon(b.tap) : 0, action ? null : M3Data.appIcon(this, b.tap), RemoteButtons.name(b.key, b.scan),
                    targetName(b.tap), null, () -> {
                        help.setText((String) help.getTag());
                        remote.light(placeOf(all, b));
                    },
                    () -> { button = b; showButton(); }, null);
        }
        if (HomeKeyService.isRunning()) {
            section("App switcher");
            choice(R.drawable.m3_ic_switch, "Press twice to open", "Two quick presses show the apps you used last. One press "
                    + "works as before.\n\nHome: the same button on every TV. It goes Home first. Settings button: opens over "
                    + "what you're watching, but some TVs only pass that button on at Home.",
                    new String[]{"Home button", "Settings button", "Off"}, RemoteButtons.twice(this),
                    i -> RemoteButtons.setTwice(this, i));
        }
        if (on) {
            section("Volume");
            boolean[] pauses = {InputNamesBridge.volumePauses(this)};
            M3Switch sw = new M3Switch(this, pauses[0]);
            row(R.drawable.m3_ic_volume, "Fix holding volume", null, sw, "Turn this on if holding a volume button only moves it "
                    + "one step. After a volume press, the buttons you set up here then wait 4 seconds before they work again.",
                    () -> {
                pauses[0] = !pauses[0];
                M3Data.setOpt(this, RemoteButtons.VOLUME, pauses[0]);
                sw.set(pauses[0]);
                HomeKeyService.reloadFilter();
            }, null);
        }
        if (!all.isEmpty()) {
            section("Reset");
            row(R.drawable.m3_ic_delete, "Reset all buttons", null, "Every button goes back to what it did before you set it up "
                    + "here.", () -> {
                RemoteButtons.reset(this);
                HomeKeyService.reloadFilter();
                showButtons("Buttons reset.", null);
            }, null);
        }
        focusRow(at);
    }

    /** The button's place in the list; a new one comes after the rest. */
    private static int placeOf(List<RemoteButtons.Button> all, RemoteButtons.Button b) {
        for (int i = 0; i < all.size(); i++) if (all.get(i).is(b.key, b.scan)) return i;
        return all.size();
    }

    private void openAccessibility() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (RuntimeException e) {
            status.setText("This TV has no Accessibility page to open. Look in Settings › Device Preferences.");
        }
    }

    private final Runnable nothingHeard = () -> status.setText("Nothing arrived. Some buttons go straight to the TV, and no app can "
            + "see them." + (InputNamesBridge.bothHelpers() ? "" : " On some TVs it helps to turn on “Home” in Accessibility too, "
            + "next to “M3 Home button”."));

    private void stopLearning() {
        RemoteButtons.learn(null);
        main.removeCallbacks(nothingHeard);
    }

    private void showLearn() {
        clear(LEARN, "Press the\nbutton", "Press the button on your remote that you want to set up. It won't open anything "
                + "this time.");
        status.setText("Waiting for a button…");
        section("Remote");
        row(R.drawable.m3_ic_stop, "Cancel", null, null, () -> showButtons(null, null), null);
        focusRow(0);
        main.postDelayed(nothingHeard, 8000);
        RemoteButtons.learn((key, scan) -> {
            stopLearning();
            RemoteButtons.Button had = RemoteButtons.find(RemoteButtons.all(this), key, scan);
            button = had != null ? had : new RemoteButtons.Button(key, scan, "", null);
            if (had != null) showButton(); else showTargets(false);
        });
    }

    /** Keys that get here while waiting are ones the helper left alone, or didn't get. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (page != LEARN || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER)
            return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            main.removeCallbacks(nothingHeard);
            status.setText(RemoteButtons.fixed(k) ? "That button always keeps its own work. Try another one."
                    : "M3 Home's button helper missed that press. Wait a few seconds, then press it again.");
        }
        // Volume still works; anything else would only move around here.
        return !(k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN || k == KeyEvent.KEYCODE_VOLUME_MUTE)
                || super.dispatchKeyEvent(e);
    }

    /** The one button in this.button: what pressing and holding do. */
    private void showButton() {
        RemoteButtons.Button b = button;
        clear(BUTTON, RemoteButtons.name(b.key, b.scan), "Holding means keeping the button down for half a second.");
        section("What it does");
        targetRow("Press", b.tap, false);
        targetRow("Hold", b.hold, true);
        section("Remove");
        row(R.drawable.m3_ic_delete, "Remove", null, "The button goes back to what it did before.", () -> {
            RemoteButtons.remove(this, b.key, b.scan);
            showButtons(null, null);
        }, null);
        focusRow(0);
    }

    private void targetRow(String name, String target, boolean hold) {
        row(target == null ? R.drawable.m3_ic_play : isAction(target) ? actionIcon(target) : R.drawable.m3_ic_apps, name,
                target == null ? "Same as press" : targetName(target), null, () -> showTargets(hold), null);
    }

    /** Picks what pressing, or holding, this.button does. */
    private void showTargets(boolean hold) {
        pickingHold = hold;
        clear(TARGET, hold ? "Hold" : "Press", "Pick what " + (hold ? "holding " : "pressing ")
                + RemoteButtons.name(button.key, button.scan) + " does.");
        String now = hold ? button.hold : button.tap;
        section("Actions");
        if (hold) pickRow(null, R.drawable.m3_ic_play, "Same as press", null, now);
        for (String[] a : ACTIONS) {
            if (a[0].equals("inputs") && !M3Data.hasInputs(this)) continue;
            if (a[0].equals(RemoteButtons.APPS) && !HomeKeyService.isRunning()) continue;   // that helper keeps the list
            if (a[0].equals("sleep") && !InputNamesBridge.canSleep()) continue;
            if (a[0].equals(RemoteButtons.TIMER) && !InputNamesBridge.canSleep()) continue;
            pickRow(a[0], actionIcon(a[0]), a[1], a[2], now);
        }
        section("Open an app");
        for (String p : tvApps()) pickRow(p, 0, M3Data.appLabel(this, p), null, now);
        focusRow(0);
    }

    private void pickRow(String target, int icon, String name, String rowHelp, String now) {
        rows.row(icon, icon == 0 ? M3Data.appIcon(this, target) : null, name, Objects.equals(target, now) ? "✓" : null, null,
                () -> help.setText(rowHelp != null ? rowHelp : (String) help.getTag()), () -> {
            button = new RemoteButtons.Button(button.key, button.scan, pickingHold ? button.tap : target,
                    pickingHold ? target : button.hold);
            RemoteButtons.put(this, button);
            showButton();
            status.setText("Saved. Try it on the remote.");
        }, null);
    }

    // ------------------------------------------------------------------ Google Assistant

    /** debugging: offer to turn USB debugging off, once a switch here has used it. */
    private void showAssistant(String message, boolean debugging) {
        boolean on = M3Assistant.on(this);
        clear(ASSISTANT, "Google\nAssistant", "On: answers such as weather and time show on screen. This keeps Google's own "
                + "launcher running, and its home may flash when you press Home.\n\n" + M3Assistant.memoryNote(this)
                + "\n\nOff: Google's launcher is turned off. The microphone button leaves Home, as answers wouldn't show.");
        status.setText(message);
        section("Answers");
        M3Switch sw = new M3Switch(this, on);
        row(R.drawable.m3_ic_mic, "Show answers on screen", null, sw, null, () -> switchAssistant(!on), null);
        if (debugging && Settings.Global.getInt(getContentResolver(),
                Settings.Global.ADB_ENABLED, 0) == 1)
            row(R.drawable.m3_ic_settings, "Turn USB debugging off", null, "The switch is done with it. Leaving debugging "
                    + "on lets anything on your network ask to control the TV.", this::debuggingOff, null);
        focusRow(0);
    }

    private void switchAssistant(boolean on) {
        overAdb(adb -> {
            if (on) M3Assistant.turnOn(this, adb); else M3Assistant.turnOff(this, adb);
            return on ? "On. Press the microphone and ask for the weather." : "Off. Google's launcher is turned off.";
        }, true);
    }

    private void debuggingOff() {
        overAdb(adb -> {
            adb.shell("settings put global adb_wifi_enabled 0");
            try { adb.shell("settings put global adb_enabled 0"); } catch (IOException closes) { /* expected */ }
            return "USB debugging is off.";
        }, false);
    }

    private interface AdbWork { String run(LocalAdb adb) throws Exception; }

    /** Runs work over the TV's own debugging, off the main thread, then shows the page again with what came of it. */
    private void overAdb(AdbWork work, boolean offerDebuggingOff) {
        busy = true;
        status.setText("Connecting to this TV…");
        io.execute(() -> {
            String said;
            boolean connected = false;
            try (LocalAdb adb = new LocalAdb()) {
                adb.connect(this, 5555, () -> main.post(() -> status.setText(
                        "On the TV: choose Allow (tick “Always allow from this computer”).")));
                connected = true;
                main.post(() -> status.setText("Working…"));
                said = work.run(adb);
            } catch (M3Assistant.Refused e) {
                said = e.getMessage();
            } catch (LocalAdb.TlsOnly e) {
                said = "This TV only offers Wireless debugging with a pairing code, which M3 Home can't use.";
            } catch (ConnectException e) {
                said = "This needs USB debugging. Turn on Developer options (Settings › System › About › press Build "
                        + "seven times), then USB debugging, and try again.";
            } catch (Exception e) {
                said = "That didn't work: debugging wasn't allowed, or the TV stopped answering. Try again.";
            }
            String message = said;
            boolean offer = connected && offerDebuggingOff;
            main.post(() -> {
                busy = false;
                if (!isFinishing() && !isDestroyed()) showAssistant(message, offer);
            });
        });
    }

    // ------------------------------------------------------------------ updates

    /** release: a newer one that can be installed from here, or null. */
    private void showUpdate(String message, M3Update.Release release) {
        clear(UPDATE, "Updates", "You have M3 Home " + M3Update.installed(this) + ". Updates come from its releases on "
                + "GitHub. Your settings stay.");
        status.setText(message);
        section("M3 Home");
        if (release != null) row(R.drawable.m3_ic_open, "Install version " + release.version, null, "Downloads it, then "
                + "Android asks you to confirm. The first time, it may ask you to allow M3 Home to install apps. If the "
                + "Home button stops working afterwards, turn on “M3 Home button” in Accessibility.",
                () -> installUpdate(release), null);
        row(R.drawable.m3_ic_search, "Check again", null, null, () -> { status.setText("Checking…"); checkUpdate(); }, null);
        focusRow(0);
    }

    private void checkUpdate() {
        busy = true;
        io.execute(() -> {
            String said;
            M3Update.Release found = null;
            try {
                M3Update.Release r = M3Update.latest();
                M3Update.remember(this, r);
                if (!M3Update.newer(r.version, M3Update.installed(this))) {
                    said = "You have the latest version.";
                } else if (!getResources().getBoolean(R.bool.m3_setup_wizard)) {
                    // A build made for one TV holds its remote's buttons; the public APK would replace them.
                    said = "Version " + r.version + " is out. This copy was built for this TV's remote, so update it "
                            + "from the computer you installed it with.";
                } else if (r.url.isEmpty()) {
                    said = "Version " + r.version + " is out, but it can't be downloaded from here.";
                } else {
                    said = "Version " + r.version + " is out.";
                    found = r;
                }
            } catch (Exception e) {
                said = "Couldn't reach GitHub. Check the TV's internet and try again.";
            }
            String message = said;
            M3Update.Release release = found;
            main.post(() -> updateSaid(message, release));
        });
    }

    private void installUpdate(M3Update.Release release) {
        busy = true;
        status.setText("Downloading…");
        io.execute(() -> {
            try {
                File apk = M3Update.download(this, release,
                        p -> main.post(() -> status.setText("Downloading… " + p + "%")));
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) { apk.delete(); return; }
                    status.setText("Opening Android's installer…");
                    busy = false;
                    stopListening();
                    offered = release;
                    try {
                        installing = M3Update.install(this, apk, m -> updateSaid(m, release));
                    } catch (IOException | RuntimeException e) {
                        updateSaid("Android couldn't install the update.", release);
                    }
                });
            } catch (M3Update.Failed e) {
                main.post(() -> updateSaid(e.getMessage(), release));
            } catch (Exception e) {
                main.post(() -> updateSaid("The download stopped. Try again.", release));
            }
        });
    }

    private void updateSaid(String message, M3Update.Release release) {
        busy = false;
        stopListening();                              // heard: coming back later has nothing more to say
        if (!isFinishing() && !isDestroyed()) showUpdate(message, release);
    }

    private void stopListening() {
        if (installing != null) getApplicationContext().unregisterReceiver(installing);
        installing = null;
    }

    // ------------------------------------------------------------------ Live TV apps

    private void showLiveApps() {
        clear(LIVE_APPS, "Live TV\napps", "Each app you pick gets a card on the Live tab. Back saves and returns.");
        Set<String> chosen = new LinkedHashSet<>(M3Data.liveApps(this));
        LiveApps apps = new LiveApps(this, chosen);
        Runnable save = () -> {
            M3Data.setLiveApps(this, apps.kept(chosen));
            M3Data.bumpSettings(this);
        };
        if (!apps.suggested.isEmpty()) section("Suggested");
        for (String p : apps.suggested) appRow(p, chosen, save);
        if (!apps.others.isEmpty()) section("Other apps");
        for (String p : apps.others) appRow(p, chosen, save);
        focusRow(0);
    }

    private void appRow(String pkg, Set<String> chosen, Runnable save) {
        M3Switch sw = new M3Switch(this, chosen.contains(pkg));
        rows.row(0, M3Data.appIcon(this, pkg), M3Data.appLabel(this, pkg), null, sw, null, () -> {
            if (!chosen.remove(pkg)) chosen.add(pkg);
            sw.set(chosen.contains(pkg));
            save.run();
        }, null);
    }

    // ------------------------------------------------------------------ Your apps

    private void showHomeApps() {
        clear(HOME_APPS, "Your apps", "Switch on the apps you want in the first row of For you. New ones go to the end of "
                + "the row.\n\nTo change their order, hold OK on an app on For you and choose Move. Every app stays on the "
                + "Apps tab.");
        List<String> chosen = M3Data.homeApps(this);
        List<String> others = new ArrayList<>(new LinkedHashSet<>(M3Data.appPackages(this)));
        others.removeAll(chosen);
        others.sort((a, b) -> M3Data.appLabel(this, a).compareToIgnoreCase(M3Data.appLabel(this, b)));
        Set<String> on = new LinkedHashSet<>(chosen);
        Runnable save = () -> {
            M3Data.setHomeApps(this, new ArrayList<>(on));
            M3Data.bumpSettings(this);
        };
        if (!chosen.isEmpty()) section("On For you, in order");
        for (String p : chosen) appRow(p, on, save);
        if (!others.isEmpty()) section("Other apps");
        for (String p : others) appRow(p, on, save);
        focusRow(0);
    }

    // ------------------------------------------------------------------ Weather

    /** found: towns to pick from after a search, or null. */
    private void showWeather(List<M3Weather.Place> found) {
        boolean on = M3Weather.on(this);
        clear(WEATHER, "Weather", (on ? "Showing the weather for " + M3Weather.place(this) + ".\n\n" : "")
                + "Type your town, then pick it from the list. Your town goes to Open-Meteo.com, a free weather service, "
                + "which M3 Home asks about once an hour while Home is on screen. Nothing else is sent.");
        EditText field = field(on ? "Another town" : "Your town", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        Runnable search = () -> {
            String q = field.getText().toString().trim();
            if (q.length() < 2) { status.setText("Type your town first."); return; }
            busy = true;
            status.setText("Looking for " + q + "…");
            io.execute(() -> {
                List<M3Weather.Place> got = M3Weather.search(q);
                main.post(() -> {
                    busy = false;
                    if (isFinishing() || isDestroyed()) return;
                    if (got == null) { status.setText("Couldn't reach Open-Meteo. Check the TV's internet and try again."); return; }
                    if (got.isEmpty()) { status.setText("No town called " + q + ". Check the spelling, or try a bigger one nearby."); return; }
                    showWeather(got);
                });
            });
        };
        M3Rows.onDone(field, search);
        row(R.drawable.m3_ic_search, "Search", null, null, search, null);
        int first = -1;
        if (found != null) {
            section("Pick your town");
            first = list.getChildCount();
            for (M3Weather.Place p : found) row(0, p.name, p.where, null, () -> {
                M3Weather.set(this, p);
                showMain(mainFocus);
            }, null);
        }
        section("Display");
        choice(R.drawable.m3_ic_tune, "Units", null, new String[]{"Celsius", "Fahrenheit"}, M3Weather.fahrenheit(this) ? 1 : 0,
                i -> M3Data.setOpt(this, "weather_f", i == 1));
        if (on) row(R.drawable.m3_ic_delete, "Turn off", null, "Takes the weather off Home and forgets your town.", () -> {
            M3Weather.clear(this);
            showMain(mainFocus);
        }, null);
        if (first >= 0) focusRow(first);
        else { rows.round(); field.requestFocus(); }
    }

    // ------------------------------------------------------------------ text fields

    /** A pill-shaped text field at the end of the page. */
    private EditText field(String hint, int type) {
        EditText field = M3Rows.field(this, hint, type);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, u(38));
        fp.topMargin = u(4);
        list.addView(field, fp);
        return field;
    }

    // ------------------------------------------------------------------ Xperience

    /** focus: the add-on to focus, by its place in the list. */
    private void showXperience(int focus) {
        List<Addons.Addon> all = M3Data.addons(this);
        List<String> names = Addons.names(all);
        clear(XPERIENCE, "Xperience", (all.isEmpty() ? "" : "Pick an add-on to move it, turn it off or remove it.\n\n")
                + (all.size() < Addons.MAX ? "To " + (all.isEmpty() ? "connect one" : "add another") + ", paste its link: it "
                + "ends in /manifest.json. The Google TV app on your phone has a keyboard, so you can paste it from there."
                : "M3 Home can use " + Addons.MAX + " add-ons. Remove one to add another."));
        if (!all.isEmpty()) section("Your add-ons");
        for (int i = 0; i < all.size(); i++) {
            int at = i;
            row(R.drawable.m3_ic_search, names.get(i), all.get(i).on ? "On" : "Off", null, () -> showAddon(at, 0), null);
        }
        if (all.size() < Addons.MAX) {
            if (!all.isEmpty()) section("Add another");
            EditText field = field("https://…/manifest.json", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            Runnable connect = () -> connect(field.getText().toString().trim());
            M3Rows.onDone(field, connect);
            row(R.drawable.m3_ic_next, "Connect", null, null, connect, null);
            if (all.isEmpty()) { rows.round(); field.requestFocus(); return; }
        }
        focusRow(1 + Math.max(0, Math.min(focus, all.size() - 1)));      // after the heading
    }

    private void connect(String url) {
        if (!Addons.valid(url)) {
            status.setText("That doesn't look like an add-on link: it starts with https:// and ends in /manifest.json.");
            return;
        }
        busy = true;
        status.setText("Checking the link…");
        io.execute(() -> {
            String name = M3Setup.addonName(url);            // never logs the link: it's the person's own
            main.post(() -> {
                busy = false;
                if (isFinishing()) return;
                if (name == null) { status.setText("That link didn't answer as an add-on. Check it and try again."); return; }
                List<Addons.Addon> all = Addons.with(M3Data.addons(this), url, name);
                M3Data.setAddons(this, all);
                if (all.size() == 1) {
                    Toast.makeText(this, "Xperience connected", Toast.LENGTH_SHORT).show();
                    showMain(mainFocus);
                    return;
                }
                int at = 0;
                while (!all.get(at).link.equals(url)) at++;
                showXperience(at);
                status.setText(Addons.names(all).get(at) + " connected.");
            });
        });
    }

    private void showAddon(int at, int focus) {
        List<Addons.Addon> all = M3Data.addons(this);
        Addons.Addon a = all.get(at);
        addonAt = at;
        clear(ADDON, Addons.names(all).get(at), "Its rows show on For you, Movies and Shows, and search asks it too.\n\nThe first "
                + "add-on that has a list, such as Trending, fills M3 Home's own row for it.");
        section("Add-on");
        M3Switch sw = new M3Switch(this, a.on);
        row(R.drawable.m3_ic_movie, "Use this add-on", null, sw, "Off keeps the link on this TV without asking the add-on for "
                + "anything.", () -> {
            List<Addons.Addon> now = M3Data.addons(this);
            Addons.Addon was = now.get(at);
            now.set(at, new Addons.Addon(was.link, was.name, !was.on));
            M3Data.setAddons(this, now);
            sw.set(!was.on);
        }, null);
        row(R.drawable.m3_ic_font, "Name", null, "What it's called here and next to its rows.", () -> showAddonName(at), null);
        if (all.size() > 1) row(R.drawable.m3_ic_move, "Order", at + 1 + " of " + all.size(), "Left and Right move it earlier or "
                + "later.", () -> { }, by -> {
            int to = at + by;
            if (to < 0 || to >= all.size()) return;
            List<Addons.Addon> now = M3Data.addons(this);
            Collections.swap(now, at, to);
            M3Data.setAddons(this, now);
            showAddon(to, 3);
        });
        row(R.drawable.m3_ic_delete, "Remove", null, "Takes the add-on and its link off this TV." + (all.size() == 1
                ? " For you then shows Continue watching, your apps and YouTube only." : ""), () -> {
            List<Addons.Addon> now = M3Data.addons(this);
            now.remove(at);
            M3Data.setAddons(this, now);
            Toast.makeText(this, "Add-on removed", Toast.LENGTH_SHORT).show();
            if (now.isEmpty()) showMain(mainFocus); else showXperience(at);
        }, null);
        focusRow(Math.max(1, focus));
    }

    private void showAddonName(int at) {
        List<Addons.Addon> all = M3Data.addons(this);
        String link = all.get(at).link, name = Addons.names(all).get(at);
        clear(ADDON_NAME, "Name", "What " + name + " is called on this TV. Leave it empty to use the add-on's own name.");
        EditText field = field("The add-on's own name", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Addons.MAX_NAME)});
        field.setText(name);
        field.setSelection(field.length());
        Runnable save = () -> {
            busy = true;                                      // its own name may have to be asked for
            String typed = field.getText().toString().trim();
            io.execute(() -> {
                String own = typed.isEmpty() ? M3Setup.addonName(link) : null;
                main.post(() -> {
                    busy = false;
                    if (isFinishing()) return;
                    M3Data.nameAddon(this, link, own == null ? typed : own);
                    M3Data.bumpSettings(this);                // Home shows it next to the rows
                    showAddon(at, 2);
                });
            });
        };
        M3Rows.onDone(field, save);
        row(R.drawable.m3_ic_next, "Save", null, null, save, null);
        rows.round();
        field.requestFocus();
    }
}
