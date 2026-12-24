package com.gathin.tvhome.m3;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.gathin.tvhome.HomeKeyService;
import com.gathin.tvhome.R;

import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * First-run setup for the general edition (m3_setup_wizard): Nuvio, Live TV apps, the Xperience link, then how the
 * remote's Home button reaches this launcher. Two ways, as the person chooses:
 *  A. the Home button helper (HomeKeyService, an accessibility service with stock_home_redirect): no developer mode;
 *  B. the TV's own ADB (LocalAdb): developer mode once, then this launcher is Android's real Home, and debugging is
 *     switched off again.
 * Re-run any time: long-press the settings button on Home.
 */
public class M3Setup extends Activity {

    private static final int WELCOME = 0, NUVIO = 1, LIVE = 2, XPERIENCE = 3, HOME = 4, DONE = 5;
    static final String EXTRA_STEP = "step";
    static final int STEP_HOME = HOME;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private int step = WELCOME;
    private FrameLayout root;
    private LinearLayout column, buttons;
    /** The rows on the right, as in Launcher settings; a page without any shows the cookie there instead. */
    private M3Rows rows;
    private FrameLayout decoBox;
    private TextView chip, title, body, status;
    private ImageView decoIcon;
    private M3Style.PolarShape deco;
    private final Set<String> liveChosen = new LinkedHashSet<>();
    private boolean busy;
    /** How Home was set up, for the last page. */
    private String homeResult;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        M3Style.init(this);
        liveChosen.addAll(M3Data.liveApps(this));
        build();
        show(getIntent().getIntExtra(EXTRA_STEP, WELCOME));   // Launcher settings opens the Home button step
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (step == HOME && !busy) show(HOME);        // back from Accessibility settings: show whether it's on
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (busy) return;
        if (step > WELCOME && step < DONE) show(step - 1);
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
        root = new FrameLayout(this);
        root.setBackgroundColor(M3Style.surface);
        root.setClipChildren(false);                  // buttons and cards grow on focus past the column's edge
        setContentView(root);

        // The step's cookie on the right: the expressive shape of the Inputs button, large.
        decoBox = new FrameLayout(this);
        deco = new M3Style.PolarShape(M3Style.primaryContainer, 9, .07f);
        decoBox.setBackground(deco);
        decoIcon = new ImageView(this);
        decoIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        decoBox.addView(decoIcon, new FrameLayout.LayoutParams(u(90), u(90), Gravity.CENTER));
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(u(230), u(230), Gravity.END | Gravity.CENTER_VERTICAL);
        dp.rightMargin = u(90);
        root.addView(decoBox, dp);

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setClipChildren(false);
        column.setClipToPadding(false);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(0, -2);
        cp.leftMargin = u(64);
        root.addView(column, cp);

        rows = new M3Rows(this);
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(u(M3Rows.WIDTH), -1, Gravity.END);
        rp.rightMargin = u(M3Rows.MARGIN_END);
        root.addView(rows.scroll, rp);

        chip = text(9, M3Style.flex(650, 100), M3Style.onSurface);
        chip.setPadding(u(9), u(4), u(9), u(4));
        chip.setLetterSpacing(.03f);
        chip.setBackground(M3Style.round(M3Style.tertiaryContainer, 6));
        column.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        title = text(30, M3Style.flex(900, 130), M3Style.onSurface);
        title.setLetterSpacing(-.02f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = u(12);
        column.addView(title, tp);
        body = text(12, M3Style.flex(420, 100), M3Style.onSurfaceVar);
        body.setLineSpacing(u(3), 1);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = u(16);
        column.addView(body, bp);
        status = text(11, M3Style.flex(560, 100), M3Style.primary);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = u(12);
        column.addView(status, sp);
        buttons = new LinearLayout(this);
        buttons.setClipChildren(false);
        buttons.setClipToPadding(false);
        LinearLayout.LayoutParams btp = new LinearLayout.LayoutParams(-1, u(40));
        btp.topMargin = u(16);
        column.addView(buttons, btp);
    }

    /** A pill button: tonal, primary while focused. */
    private TextView pill(String label, int icon, Runnable action) {
        TextView t = text(12, M3Style.flex(720, 100), M3Style.onSurface);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        t.setPadding(u(18), 0, u(18), 0);
        t.setFocusable(true);
        Drawable ic = icon == 0 ? null : getDrawable(icon).mutate();
        if (ic != null) {
            ic.setBounds(0, 0, u(14), u(14));
            t.setCompoundDrawablesRelative(ic, null, null, null);
            t.setCompoundDrawablePadding(u(7));
        }
        Runnable paint = () -> {
            boolean f = t.isFocused();
            t.setBackground(M3Style.round(f ? M3Style.primary : M3Style.surfaceHighest, 99));
            int fg = f ? M3Style.onPrimary : M3Style.onSurface;
            t.setTextColor(fg);
            if (ic != null) ic.setTint(fg);
        };
        t.setOnFocusChangeListener((v, has) -> { paint.run(); M3Style.springScale(v, has ? 1.06f : 1f); });
        t.setOnClickListener(v -> { if (!busy) action.run(); });
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -1);
        if (buttons.getChildCount() > 0) lp.leftMargin = u(10);
        buttons.addView(t, lp);
        return t;
    }

    /** A page with rows on the right, laid out like Launcher settings. Finish it with rowsDone(). */
    private void rowsPage(String chipText, String titleText, String bodyText, int icon) {
        page(chipText, titleText, bodyText, icon);
        decoBox.setVisibility(View.GONE);
        rows.scroll.setVisibility(View.VISIBLE);
        rows.scroll.setAlpha(0f);
        rows.scroll.animate().alpha(1f).setDuration(260).start();
        place(true);
    }

    /** The text column: narrow at the top beside rows, wide and centred without them. */
    private void place(boolean beside) {
        FrameLayout.LayoutParams cp = (FrameLayout.LayoutParams) column.getLayoutParams();
        cp.width = u(beside ? 320 : 540);
        cp.gravity = Gravity.START | (beside ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        cp.topMargin = beside ? u(64) : 0;
        column.setLayoutParams(cp);
    }

    /** Left from any row, and Down from the last, reach the page's buttons. Focuses the row at index. */
    private void rowsDone(int index) {
        View go = buttons.getChildAt(0);
        go.setId(View.generateViewId());
        View last = null;
        for (int i = 0; i < rows.list.getChildCount(); i++) {
            View r = rows.list.getChildAt(i);
            if (!r.isFocusable()) continue;
            if (!(r instanceof EditText)) r.setNextFocusLeftId(go.getId());
            last = r;
        }
        if (last != null) last.setNextFocusDownId(go.getId());
        rows.done(index);
    }

    private void page(String chipText, String titleText, String bodyText, int icon) {
        chip.setText(chipText);
        chip.setVisibility(chipText == null ? View.GONE : View.VISIBLE);
        title.setText(titleText);
        body.setMinLines(0);
        body.setText(bodyText);
        rows.clear();
        rows.scroll.setVisibility(View.GONE);
        decoBox.setVisibility(View.VISIBLE);
        place(false);
        buttons.removeAllViews();
        status.setText(null);
        status.setTextColor(M3Style.primary);
        decoIcon.setImageResource(icon);
        decoIcon.setImageTintList(ColorStateList.valueOf(M3Style.onPrimaryContainer));
        deco.setColor(M3Style.primaryContainer);
        root.animate().cancel();
        column.setAlpha(0f);
        column.setTranslationX(u(16));
        column.animate().alpha(1f).translationX(0).setDuration(260).start();
    }

    /** The Home button step is for an install from the APK alone: when M3 Home already is Home (an assistant or the
     *  install script did it), there is nothing to choose. Launcher settings can still open the step directly. */
    private boolean homeDone;

    private void show(int s) {
        homeDone = getIntent().getIntExtra(EXTRA_STEP, WELCOME) != HOME && getPackageName().equals(homePackage());
        if (s == HOME && homeDone) {
            homeResult = "M3 Home is the TV's Home.";
            s = step == DONE ? XPERIENCE : DONE;
        }
        step = s;
        switch (s) {
            case WELCOME: welcome(); break;
            case NUVIO: nuvio(); break;
            case LIVE: live(); break;
            case XPERIENCE: xperience(); break;
            case HOME: home(); break;
            default: done();
        }
    }

    private String stepChip(int s) { return "STEP " + s + (homeDone ? " OF 3" : " OF 4"); }

    // ------------------------------------------------------------------ steps

    private void welcome() {
        page(null, "Welcome to\nM3 Home", homeDone
                ? "Three questions and your TV is ready: Nuvio, your Live TV apps and your Xperience link."
                : "A few questions and your TV is ready: where your shows come from, which apps have Live TV, and how "
                + "the remote's Home button finds this screen. About two minutes.",
                R.drawable.m3_ic_play);
        pill("Start", R.drawable.m3_ic_play, () -> show(NUVIO)).requestFocus();
        pill("Skip setup", 0, this::finishSetup);
    }

    private void nuvio() {
        List<ComponentName> all = M3Data.nuvios(this);
        if (all.size() > 1) {
            rowsPage(stepChip(1), "Which\nNuvio?", "This TV has more than one. Continue watching, title pages and "
                    + "playback come from the one you pick. Press Left for Next.", R.drawable.m3_ic_movie);
            rows.section("Installed");
            List<Runnable> marks = new ArrayList<>();
            int use = 0;
            for (ComponentName cn : all) {
                String p = cn.getPackageName();
                View[] r = new View[1];
                r[0] = rows.row(0, M3Data.appIcon(this, p), M3Data.nuvioName(this, p), null, null, null, () -> {
                    M3Data.setNuvio(this, p);
                    for (Runnable m : marks) m.run();
                }, null);
                marks.add(() -> M3Rows.setValue(r[0], p.equals(M3Data.nuvio(this)) ? "✓" : null));
                if (p.equals(M3Data.nuvio(this))) use = rows.list.indexOfChild(r[0]);
            }
            for (Runnable m : marks) m.run();
            pill("Next", R.drawable.m3_ic_next, () -> show(LIVE));
            rowsDone(use);
        } else if (all.size() == 1) {
            page(stepChip(1), "Nuvio is ready", "Continue watching, title pages and playback open in Nuvio. "
                    + "Nothing to do here.", R.drawable.m3_ic_movie);
            pill("Next", R.drawable.m3_ic_next, () -> show(LIVE)).requestFocus();
        } else {
            page(stepChip(1), "Get Nuvio first", "Continue watching, title pages and playback open in Nuvio, which "
                    + "isn't on this TV yet. Install the Google Play version, the one from Nuvio's GitHub, or a fork, "
                    + "then check again. Without it, the top of Home shows suggestions only.", R.drawable.m3_ic_movie);
            pill("Check again", R.drawable.m3_ic_search, () -> {
                if (!M3Data.nuvios(this).isEmpty()) show(NUVIO);
                else status("Still not installed.", true);
            }).requestFocus();
            pill("Continue without", 0, () -> show(LIVE));
        }
    }

    private void live() {
        rowsPage(stepChip(2), "Live TV\napps", "Which apps do you watch Live TV in? Each gets a card on the Live tab. "
                + "Pick any number, or none, then press Left for Next.", R.drawable.m3_ic_live);
        PackageManager pm = getPackageManager();
        List<String> suggested = new ArrayList<>(), others = new ArrayList<>();
        Set<String> tvInputApps = new LinkedHashSet<>();
        for (ResolveInfo ri : pm.queryIntentServices(new Intent("android.media.tv.TvInputService"), 0))
            tvInputApps.add(ri.serviceInfo.packageName);
        for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            String p = ri.activityInfo.packageName;
            if (p.equals(getPackageName()) || suggested.contains(p) || others.contains(p)) continue;
            if (M3Data.KNOWN_LIVE.contains(p) || tvInputApps.contains(p) || liveChosen.contains(p)) suggested.add(p);
            else others.add(p);
        }
        if (!suggested.isEmpty()) rows.section("Suggested");
        for (String p : suggested) liveRow(p);
        others.sort((a, b) -> label(a).compareToIgnoreCase(label(b)));
        if (!others.isEmpty()) rows.section("Other apps");
        for (String p : others) liveRow(p);
        pill("Next", R.drawable.m3_ic_next, () -> {
            List<String> keep = new ArrayList<>();
            for (String p : suggested) if (liveChosen.contains(p)) keep.add(p);
            for (String p : others) if (liveChosen.contains(p)) keep.add(p);
            M3Data.setLiveApps(this, keep);
            show(XPERIENCE);
        });
        rowsDone(0);
        if (suggested.isEmpty() && others.isEmpty()) buttons.getChildAt(0).requestFocus();
    }

    private void liveRow(String pkg) {
        M3Switch sw = new M3Switch(this, liveChosen.contains(pkg));
        rows.row(0, M3Data.appIcon(this, pkg), label(pkg), null, sw, null, () -> {
            if (!liveChosen.remove(pkg)) liveChosen.add(pkg);
            sw.set(liveChosen.contains(pkg));
        }, null);
    }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private void xperience() {
        rowsPage(stepChip(3), "Connect\nXperience", "Your Xperience add-on picks the movies and shows on For you, and "
                + "powers search. Paste your add-on's link: it ends in /manifest.json. Tip: the Google TV app on your "
                + "phone has a keyboard, so you can paste it from there.", R.drawable.m3_ic_search);
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint("https://…/manifest.json");
        field.setHintTextColor(M3Style.onSurfaceVar);
        field.setTextColor(M3Style.onSurface);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(11));
        field.setTypeface(M3Style.flex(500, 100));
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setPadding(u(16), 0, u(16), 0);
        Runnable paint = () -> {
            android.graphics.drawable.GradientDrawable g = M3Style.round(M3Style.surfaceHighest, 99);
            if (field.isFocused()) g.setStroke(u(2), M3Style.primary);
            field.setBackground(g);
        };
        field.setOnFocusChangeListener((v, has) -> paint.run());
        paint.run();
        rows.section("Your add-on's link");
        rows.list.addView(field, new LinearLayout.LayoutParams(-1, u(38)));
        Runnable connect = () -> {
            String url = field.getText().toString().trim();
            if (!url.startsWith("https://") || !url.endsWith("/manifest.json")) {
                status("That doesn't look like an add-on link: it starts with https:// and ends in /manifest.json.", true);
                return;
            }
            busy = true;
            status("Checking the link…", false);
            io.execute(() -> {
                boolean ok = looksLikeAddon(url);
                main.post(() -> {
                    busy = false;
                    if (isFinishing()) return;
                    if (!ok) { status("That link didn't answer as an add-on. Check it and try again.", true); return; }
                    M3Data.setXperience(this, url);
                    show(HOME);
                });
            });
        };
        field.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(), 0);
                connect.run();
                return true;
            }
            return false;
        });
        pill("Connect", R.drawable.m3_ic_next, connect);
        pill(M3Data.hasXperience(this) ? "Keep current" : "Skip", 0, () -> show(HOME));
        rowsDone(0);
    }

    /** Fetches the manifest once to check it's a Stremio add-on. The link is the person's own: never logged. */
    static boolean looksLikeAddon(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            if (c.getResponseCode() != 200) return false;
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[64 * 1024];
                int n = 0, r;
                while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
                String s = new String(buf, 0, n, StandardCharsets.UTF_8);
                return s.contains("\"catalogs\"") || s.contains("\"resources\"");
            }
        } catch (IOException | RuntimeException e) {
            return false;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ------------------------------------------------------------------ Home

    private boolean helperOn() {
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        String full = new ComponentName(this, HomeKeyService.class).flattenToString();
        String brief = new ComponentName(this, HomeKeyService.class).flattenToShortString();
        for (String s : on.split(":")) if (s.equalsIgnoreCase(full) || s.equalsIgnoreCase(brief)) return true;
        return false;
    }

    /** What answers the Home button now. */
    private String homePackage() {
        ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return r == null || r.activityInfo == null ? "" : r.activityInfo.packageName;
    }

    /** The TV's own launcher: a system app with a Home screen that isn't this one (or Settings' fallback). */
    private String stockHome() {
        for (ResolveInfo r : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME), 0)) {
            String p = r.activityInfo.packageName;
            if (p.equals(getPackageName()) || r.activityInfo.name.contains("FallbackHome")) continue;
            if ((r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0) return p;
        }
        return "";
    }

    private void home() {
        boolean real = getPackageName().equals(homePackage()), helper = helperOn();
        rowsPage(stepChip(4), "The Home\nbutton", "Choose how the remote's Home button reaches M3 Home.",
                R.drawable.m3_ic_settings);
        body.setMinLines(6);                          // each option's text is its own length: the button stays put
        rows.section("Choose one");
        homeRow(R.drawable.m3_ic_open, "A  ·  Home button helper", helper ? "On" : "Easiest",
                "Turn on “M3 Home button” in Accessibility. No developer mode. The TV's own home may flash for a "
                        + "moment at start-up, and some updates switch the helper off.", this::useHelper);
        homeRow(R.drawable.m3_ic_settings, "B  ·  The real Home", real ? "Set" : "Most reliable",
                "Needs Developer options once, then USB debugging on. M3 Home asks the TV itself to make it Home "
                        + "(you press Allow) and switches debugging off again.", this::useAdb);
        if (real) status("M3 Home is this TV's Home.", false);
        else if (helper) status("The Home button helper is on.", false);
        pill(real || helper ? "Next" : "Skip for now", real || helper ? R.drawable.m3_ic_next : 0, () -> {
            if (homeResult == null) homeResult = real ? "M3 Home is the TV's Home." : helper
                    ? "The Home button helper sends Home here." : "Home isn't set up yet: run setup again any time.";
            show(DONE);
        });
        rowsDone(0);
    }

    /** One way to set Home; what it means shows on the left while it has focus, as in Launcher settings. */
    private void homeRow(int icon, String name, String tag, String text, Runnable action) {
        rows.row(icon, null, name, tag, null, () -> body.setText(text), () -> { if (!busy) action.run(); }, null);
    }

    /** Option A: note the TV's launcher for stock_home_redirect, then open Accessibility to switch the helper on. */
    private void useHelper() {
        String stock = stockHome();
        getSharedPreferences("m3", MODE_PRIVATE).edit().putString("stock_home_redirect", stock).apply();
        com.gathin.tvhome.HomeKeyService.reload();    // already on: it takes the new launcher now
        homeResult = "The Home button helper sends Home here.";
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            status("Turn on “M3 Home button”, then come back with Back.", false);
        } catch (RuntimeException e) {
            status("This TV has no Accessibility page to open. Look in Settings › Device Preferences.", true);
        }
    }

    /** Option B: the TV's own ADB, as LocalAdb describes. Runs off the main thread; asks before anything big. */
    private void useAdb() {
        busy = true;
        status("Connecting to this TV…", false);
        io.execute(() -> {
            String pkg = getPackageName(), comp = pkg + "/" + M3Home.class.getName();
            try (LocalAdb adb = new LocalAdb()) {
                adb.connect(this, 5555, () -> ui(() -> status(
                        "On the TV: choose Allow (tick “Always allow from this computer”).", false)));
                ui(() -> status("Setting up…", false));
                adb.shell("pm grant " + pkg + " android.permission.WRITE_SECURE_SETTINGS");
                adb.shell("cmd notification allow_listener " + pkg + "/" + MediaListener.class.getName());
                // Smoother from the next start. Before it is Home: Android 14 compiles the Home app only as far as it has
                // been used, which on a new install is not at all.
                ui(() -> status("Getting M3 Home ready to run smoothly…", false));
                adb.shell("timeout 20 cmd package compile -m speed -f " + pkg);   // LocalAdb gives up after 30 s
                adb.shell("cmd package set-home-activity --user 0 " + comp);
                String home = lastLine(adb.shell(
                        "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"));
                if (!home.startsWith(pkg + "/")) {
                    // The TV's own launcher still wins (Google TV's does): turning it off is the person's call.
                    String stock = home.contains("/") ? home.substring(0, home.indexOf('/')) : stockHome();
                    boolean off = !stock.isEmpty() && ask("Turn off " + label(stock) + "?",
                            "The TV's own launcher still answers the Home button. Turn it off so M3 Home can? To bring "
                                    + "it back: Settings › Apps › See all apps › Show system apps › " + label(stock)
                                    + " › Enable. Do that before uninstalling M3 Home.", "Turn it off", "Keep it");
                    if (off) {
                        adb.shell("pm disable-user --user 0 " + stock);
                        home = lastLine(adb.shell(
                                "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"));
                        if (!home.startsWith(pkg + "/")) {     // Home would be left to nothing: put it back
                            adb.shell("pm enable " + stock);
                            throw new IOException("Home didn't move to M3 Home, so the TV's launcher is back on.");
                        }
                    }
                }
                boolean set = home.startsWith(pkg + "/");
                homeResult = set ? "M3 Home is the TV's Home." : "The TV's own launcher still answers Home; the "
                        + "Home button helper (option A) can take it from there.";
                if (ask("Turn debugging off?", "Setup is done with it. Leaving debugging on lets anything on your "
                        + "network ask to control the TV.", "Turn it off", "Leave it on")) {
                    adb.shell("settings put global adb_wifi_enabled 0");
                    try { adb.shell("settings put global adb_enabled 0"); } catch (IOException closes) { /* expected */ }
                }
                ui(() -> { busy = false; show(HOME); });
            } catch (LocalAdb.TlsOnly e) {
                fail("This TV only offers Wireless debugging with a pairing code, which M3 Home can't use. "
                        + "Use the Home button helper instead.");
            } catch (ConnectException e) {
                fail("Couldn't reach the TV's debugging. Turn on Developer options (Settings › System › About › "
                        + "press Build seven times), then USB debugging, and try again.");
            } catch (Exception e) {
                fail(e.getMessage() != null && e.getMessage().startsWith("Home didn't") ? e.getMessage()
                        : "That didn't work: debugging wasn't allowed, or the TV stopped answering. Try again.");
            }
        });
    }

    static String lastLine(String s) {
        String last = "";
        for (String l : s.split("\n")) if (!l.trim().isEmpty()) last = l.trim();
        return last;
    }

    private void fail(String message) {
        ui(() -> { busy = false; status(message, true); });
    }

    private void ui(Runnable r) { main.post(r); }

    /** Asks on screen from the ADB thread and waits for the answer. */
    private boolean ask(String q, String detail, String yes, String no) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        boolean[] answer = new boolean[1];
        ui(() -> {
            page(stepChip(4), q, detail, R.drawable.m3_ic_settings);
            busy = false;
            pill(yes, 0, () -> { answer[0] = true; busy = true; status("Working…", false); buttons.removeAllViews(); done.countDown(); }).requestFocus();
            pill(no, 0, () -> { busy = true; status("Working…", false); buttons.removeAllViews(); done.countDown(); });
        });
        done.await();
        return answer[0];
    }

    private void status(String s, boolean error) {
        status.setText(s);
        status.setTextColor(error ? 0xFFFFB4AB : M3Style.primary);   // M3 error tone on dark
    }

    // ------------------------------------------------------------------ done

    private void done() {
        StringBuilder s = new StringBuilder();
        s.append(M3Data.nuvio(this) != null ? "Nuvio: ready.\n" : "Nuvio: not installed.\n");
        int live = M3Data.liveApps(this).size();
        s.append("Live TV: ").append(live == 0 ? "no apps" : live == 1 ? "1 app" : live + " apps").append(".\n");
        s.append(M3Data.hasXperience(this) ? "Xperience: connected.\n" : "Xperience: not connected.\n");
        s.append(homeResult != null ? homeResult : "");
        page(null, "You're all set", s + "\n\nTo change the top left button, hold OK on it. To run setup again, hold OK "
                        + "on the settings button.",
                R.drawable.m3_ic_play);
        pill("Go to Home", R.drawable.m3_ic_play, this::finishSetup).requestFocus();
    }

    private void finishSetup() {
        M3Data.setSetupDone(this);
        startActivity(new Intent(this, M3Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
