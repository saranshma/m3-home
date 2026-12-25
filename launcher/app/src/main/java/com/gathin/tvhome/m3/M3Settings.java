package com.gathin.tvhome.m3;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.gathin.tvhome.R;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Launcher settings, from the gear's menu on Home: how Home looks, which For you rows show, Live TV, the sources and
 * setup. Every change is saved at once; Home rebuilds itself when it comes back to the front (M3Data.settingsRev).
 * Choices change with OK or Left/Right; Back leaves a sub-page, then the settings.
 */
public class M3Settings extends Activity {

    private static final int MAIN = 0, LIVE_APPS = 1, XPERIENCE = 2, TOP_LEFT = 3, ASSISTANT = 4, UPDATE = 5, HOME_APPS = 6, WEATHER = 7, PANEL = 8;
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
    /** Hears from Android's installer about an update. */
    private android.content.BroadcastReceiver installing;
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
        if (page != MAIN) showMain(mainFocus); else super.onBackPressed();
    }

    // ------------------------------------------------------------------ layout

    private int u(float v) { return M3Style.u(v); }

    private TextView text(float size, android.graphics.Typeface tf, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size));
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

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
        } catch (PackageManager.NameNotFoundException ignored) { }
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        vp.leftMargin = u(64);
        vp.bottomMargin = u(40);
        root.addView(version, vp);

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
        rows.clear();
    }

    private void section(String name) { rows.section(name); }

    /**
     * One settings row: icon, name, the current value on the right. OK runs onOk; Left/Right run onSide (for choices).
     * The page's help text shows the row's own help while it has focus. Rows under one heading form a Material 3
     * Expressive group: one card cut into segments, where the focused segment becomes a pill.
     */
    private LinearLayout row(int icon, String name, String value, String rowHelp, Runnable onOk, java.util.function.IntConsumer onSide) {
        return row(icon, name, value, null, rowHelp, onOk, onSide);
    }

    private LinearLayout row(int icon, String name, String value, M3Switch sw, String rowHelp, Runnable onOk, java.util.function.IntConsumer onSide) {
        return rows.row(icon, null, name, value, sw, () -> help.setText(rowHelp != null ? rowHelp : (String) help.getTag()),
                () -> { if (!busy && onOk != null) onOk.run(); }, onSide);
    }

    /** A row that cycles through choices with OK, Left and Right. */
    private void choice(int icon, String name, String rowHelp, String[] labels, int current, java.util.function.IntConsumer save) {
        int[] at = {Math.max(0, current)};
        View[] r = new View[1];
        java.util.function.IntConsumer step = d -> {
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

        section("Settings button");
        toggle(R.drawable.m3_ic_settings, "Quick settings", "The gear on Home and the Settings button on the remote open a "
                + "panel with volume, what's playing and the buttons you pick. Off: a small menu with System settings and "
                + "Launcher settings.", PanelButtons.ON, true);
        List<String> panel = PanelButtons.here(this);
        int shown = panel.size();
        for (String id : PanelButtons.hidden(this)) if (panel.contains(id)) shown--;
        row(R.drawable.m3_ic_quick, "Quick settings buttons", shown + " of " + panel.size(), "Pick the buttons in quick settings and "
                + "put them in order.", () -> { mainFocus = focusedIndex(); showPanel(null); }, null);

        section("Top of For you");
        int adv = M3Data.optInt(this, "hero_advance", 10);
        choice(R.drawable.m3_ic_next, "Turn pages automatically", "How often the top of For you moves to the next "
                        + "title while nobody is using it.", new String[]{"Every 10 s", "Every 20 s", "Off"},
                adv == 10 ? 0 : adv == 20 ? 1 : 2, i -> M3Data.setOpt(this, "hero_advance", i == 0 ? 10 : i == 1 ? 20 : 0));
        toggle(R.drawable.m3_ic_play, "Now Playing", "Music, podcasts and live channels playing on the TV show at the "
                + "top of For you, with play, pause and next.", "now_playing", true);

        section("For you rows");
        int home = M3Data.homeApps(this).size();
        row(R.drawable.m3_ic_apps, "Your apps", home == 1 ? "1 app" : home + " apps", "Pick the apps in the first row of "
                + "For you.", () -> { mainFocus = focusedIndex(); showHomeApps(); }, null);
        for (String[] r : M3Data.FOR_YOU_ROWS)
            toggle(0, r[1], r[0].equals("row_youtube") ? "Videos from your YouTube subscriptions."
                    : "Movies and shows from your Xperience add-on.", r[0], true);

        section("Movies and Shows");
        choice(R.drawable.m3_ic_movie, "Rows", "M3 Home's picks first: Trending, Top 100, streaming services and "
                        + "genres, then the other rows in your add-on. Add-on's order: only your add-on's rows, as you "
                        + "arranged them there.", new String[]{"M3 Home's picks first", "Add-on's order"},
                M3Data.opt(this, "addon_order", false) ? 1 : 0, i -> M3Data.setOpt(this, "addon_order", i == 1));

        section("Live TV");
        List<String> live = M3Data.liveApps(this);
        row(R.drawable.m3_ic_live, "Live TV apps", live.isEmpty() ? "None" : live.size() == 1
                        ? M3Data.appLabel(this, live.get(0)) : live.size() + " apps",
                "The apps on the Live tab. Sparkle TV shares the channels you watched; Nuvio + IPTV also "
                        + "shares favourites and live sports.",
                () -> { mainFocus = focusedIndex(); showLiveApps(); }, null);
        toggle(R.drawable.m3_ic_live, "Recent channels", "The channels you watched last, on the Live tab. Selecting one "
                + "tunes it. From Sparkle TV and Nuvio + IPTV.", M3Live.KEYS[M3Live.RECENT], true);
        toggle(R.drawable.m3_ic_live, "Favourite channels", "Your favourites and what's on them now, on the Live tab. From "
                + "Nuvio + IPTV.", M3Live.KEYS[M3Live.FAVOURITES], true);
        toggle(R.drawable.m3_ic_live, "Live sports", "Games on now that your channels are showing, on the Live tab. From "
                + "Nuvio + IPTV.", M3Live.KEYS[M3Live.SPORTS], true);

        section("Sources");
        row(R.drawable.m3_ic_search, "Xperience", M3Data.hasXperience(this) ? "Connected" : "Not connected",
                "Your Xperience add-on picks the For you rows, the Movies and Shows tabs, and powers search.",
                () -> { mainFocus = focusedIndex(); showXperience(); }, null);
        String nuvio = M3Data.nuvio(this);
        List<android.content.ComponentName> nuvios = M3Data.nuvios(this);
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

        if (M3Assistant.available(this)) {
            section("Voice");
            row(R.drawable.m3_ic_mic, "Google Assistant", M3Assistant.on(this) ? "On" : "Off", "Shows the Assistant's "
                    + "answers on screen, such as weather and time. It needs Google's own launcher in the background.",
                    () -> { mainFocus = focusedIndex(); showAssistant(null, false); }, null);
        }

        section("Apps");
        row(R.drawable.m3_ic_move, "Reset app order", null, "Puts the Apps tab and Your apps on For you back as they "
                + "were at first. To move one app, hold OK on it and choose Move.", () -> {
            M3Data.resetAppOrder(this);
            showMain(focusedIndex());
            status.setText("App order reset.");
        }, null);

        section("Setup");
        row(R.drawable.m3_ic_settings, "Home button", null, "How the remote's Home button reaches M3 Home: the Home "
                + "button helper, or making M3 Home the TV's real Home.", () -> startActivity(new Intent(this, M3Setup.class)
                .putExtra(M3Setup.EXTRA_STEP, M3Setup.STEP_HOME)), null);
        row(R.drawable.m3_ic_play, "Run setup again", null, "The first-run setup: Nuvio, Live TV apps, Xperience and "
                + "the Home button.", () -> startActivity(new Intent(this, M3Setup.class)), null);

        section("About");
        updateRow("Check for updates", "Version " + M3Update.installed(this));
        toggle(R.drawable.m3_ic_info, "Check automatically", "Looks on GitHub once a day while Home is on screen. When "
                + "there is a newer version, the gear on Home gets a dot. Nothing is downloaded until you ask.",
                "update_auto", true);
        focusRow(focus);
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
        Set<String> apps = new LinkedHashSet<>();
        for (ResolveInfo ri : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0))
            if (!ri.activityInfo.packageName.equals(getPackageName())) apps.add(ri.activityInfo.packageName);
        List<String> sorted = new ArrayList<>(apps);
        sorted.sort((a, b) -> M3Data.appLabel(this, a).compareToIgnoreCase(M3Data.appLabel(this, b)));
        for (String p : sorted) topLeftRow(M3Data.TL_APP + p, 0, M3Data.appLabel(this, p), null, pick);
        focusRow(0);
    }

    private void topLeftRow(String what, int icon, String name, String rowHelp, String pick) {
        android.graphics.drawable.Drawable app = what.startsWith(M3Data.TL_APP)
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
        if (debugging && android.provider.Settings.Global.getInt(getContentResolver(),
                android.provider.Settings.Global.ADB_ENABLED, 0) == 1)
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
            try { adb.shell("settings put global adb_enabled 0"); } catch (java.io.IOException closes) { /* expected */ }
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
            } catch (java.net.ConnectException e) {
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
                java.io.File apk = M3Update.download(this, release,
                        p -> main.post(() -> status.setText("Downloading… " + p + "%")));
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) { apk.delete(); return; }
                    status.setText("Opening Android's installer…");
                    busy = false;
                    stopListening();
                    try {
                        installing = M3Update.install(this, apk, m -> updateSaid(m, release));
                    } catch (java.io.IOException | RuntimeException e) {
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
        PackageManager pm = getPackageManager();
        List<String> suggested = new ArrayList<>(), others = new ArrayList<>();
        Set<String> tvInputApps = new LinkedHashSet<>();
        for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.media.tv.TvInputService"), 0))
            tvInputApps.add(ri.serviceInfo.packageName);
        for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            String p = ri.activityInfo.packageName;
            if (p.equals(getPackageName()) || suggested.contains(p) || others.contains(p)) continue;
            if (M3Data.KNOWN_LIVE.contains(p) || tvInputApps.contains(p) || chosen.contains(p)) suggested.add(p);
            else others.add(p);
        }
        others.sort((a, b) -> M3Data.appLabel(this, a).compareToIgnoreCase(M3Data.appLabel(this, b)));
        Runnable save = () -> {
            List<String> keep = new ArrayList<>();
            for (String p : suggested) if (chosen.contains(p)) keep.add(p);
            for (String p : others) if (chosen.contains(p)) keep.add(p);
            M3Data.setLiveApps(this, keep);
            M3Data.bumpSettings(this);
        };
        if (!suggested.isEmpty()) section("Suggested");
        for (String p : suggested) appRow(p, chosen, save);
        if (!others.isEmpty()) section("Other apps");
        for (String p : others) appRow(p, chosen, save);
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
        onDone(field, search);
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
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setHintTextColor(M3Style.onSurfaceVar);
        field.setTextColor(M3Style.onSurface);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(11));
        field.setTypeface(M3Style.flex(500, 100));
        field.setInputType(type);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setPadding(u(16), 0, u(16), 0);
        Runnable paint = () -> {
            android.graphics.drawable.GradientDrawable g = M3Style.round(M3Style.surfaceHighest, 99);
            if (field.isFocused()) g.setStroke(u(2), M3Style.primary);
            field.setBackground(g);
        };
        field.setOnFocusChangeListener((v, f) -> paint.run());
        paint.run();
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, u(38));
        fp.topMargin = u(4);
        list.addView(field, fp);
        return field;
    }

    /** The keyboard's Done key: puts the keyboard away and runs the page's action. */
    private void onDone(EditText field, Runnable action) {
        field.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(), 0);
                action.run();
                return true;
            }
            return false;
        });
    }

    // ------------------------------------------------------------------ Xperience

    private void showXperience() {
        boolean has = M3Data.hasXperience(this);
        clear(XPERIENCE, "Xperience", "Paste your add-on's link: it ends in /manifest.json. The Google TV app on your "
                + "phone has a keyboard, so you can paste it from there." + (has ? " Your current link stays until a "
                + "new one is checked." : ""));
        EditText field = field(has ? "A new link, https://…/manifest.json" : "https://…/manifest.json",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        Runnable connect = () -> {
            String url = field.getText().toString().trim();
            if (!url.startsWith("https://") || !url.endsWith("/manifest.json")) {
                status.setText("That doesn't look like an add-on link: it starts with https:// and ends in /manifest.json.");
                return;
            }
            busy = true;
            status.setText("Checking the link…");
            io.execute(() -> {
                boolean ok = M3Setup.looksLikeAddon(url);        // never logs the link: it's the person's own
                main.post(() -> {
                    busy = false;
                    if (isFinishing()) return;
                    if (!ok) { status.setText("That link didn't answer as an add-on. Check it and try again."); return; }
                    M3Data.setXperience(this, url);
                    Toast.makeText(this, "Xperience connected", Toast.LENGTH_SHORT).show();
                    showMain(mainFocus);
                });
            });
        };
        onDone(field, connect);
        row(R.drawable.m3_ic_next, "Connect", null, null, connect, null);
        if (has) row(R.drawable.m3_ic_delete, "Remove link", null, "Takes Xperience off this TV. For you then "
                + "shows Continue watching, your apps and YouTube only.", () -> {
            M3Data.clearXperience(this);
            Toast.makeText(this, "Xperience removed", Toast.LENGTH_SHORT).show();
            showMain(mainFocus);
        }, null);
        rows.round();
        field.requestFocus();
    }
}
