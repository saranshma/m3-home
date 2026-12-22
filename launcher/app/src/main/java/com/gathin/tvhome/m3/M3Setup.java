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
import android.widget.ScrollView;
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
import java.util.Locale;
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
    private LinearLayout column, content, buttons;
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
        FrameLayout decoBox = new FrameLayout(this);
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
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(u(540), -2, Gravity.START | Gravity.CENTER_VERTICAL);
        cp.leftMargin = u(64);
        root.addView(column, cp);

        chip = text(9, M3Style.flex(650, 100), M3Style.onSurface);
        chip.setPadding(u(9), u(4), u(9), u(4));
        chip.setLetterSpacing(.03f);
        chip.setBackground(M3Style.round(M3Style.tertiaryContainer, 6));
        column.addView(chip, new LinearLayout.LayoutParams(-2, -2));
        title = text(34, M3Style.flex(900, 130), M3Style.onSurface);
        title.setLetterSpacing(-.02f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = u(12);
        column.addView(title, tp);
        body = text(12, M3Style.flex(420, 100), M3Style.onSurfaceVar);
        body.setLineSpacing(u(3), 1);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = u(10);
        column.addView(body, bp);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        LinearLayout.LayoutParams ctp = new LinearLayout.LayoutParams(-1, -2);
        ctp.topMargin = u(14);
        column.addView(content, ctp);
        status = text(11, M3Style.flex(560, 100), M3Style.primary);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.topMargin = u(10);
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

    private void page(String chipText, String titleText, String bodyText, int icon) {
        chip.setText(chipText);
        chip.setVisibility(chipText == null ? View.GONE : View.VISIBLE);
        title.setText(titleText);
        body.setText(bodyText);
        content.removeAllViews();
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
            page(stepChip(1), "Which Nuvio?", "This TV has more than one. Continue watching, title pages and playback "
                    + "come from the one you pick.", R.drawable.m3_ic_movie);
            LinearLayout list = new LinearLayout(this);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setClipChildren(false);
            ScrollView sv = new ScrollView(this);
            sv.setClipChildren(false);
            sv.setVerticalScrollBarEnabled(false);
            list.setPadding(u(10), u(4), u(10), u(4));
            sv.addView(list);
            content.addView(sv, new LinearLayout.LayoutParams(-1, u(Math.min(200, 34 * all.size() + 8))));
            List<Runnable> paints = new ArrayList<>();
            View use = null;
            for (ComponentName cn : all) {
                String p = cn.getPackageName();
                View r = checkRow(list, p, M3Data.nuvioName(this, p), () -> p.equals(M3Data.nuvio(this)), () -> {
                    M3Data.setNuvio(this, p);
                    for (Runnable paint : paints) paint.run();
                }, paints);
                if (p.equals(M3Data.nuvio(this))) use = r;
            }
            pill("Next", R.drawable.m3_ic_next, () -> show(LIVE));
            if (use != null) use.requestFocus();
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
        page(stepChip(2), "Live TV apps", "Which apps do you watch Live TV in? Each gets a card on the Live tab. "
                + "Pick any number, or none.", R.drawable.m3_ic_live);
        ScrollView sv = new ScrollView(this);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setPadding(u(10), u(4), u(10), u(4));    // room for a focused row to grow inside the scroll area
        sv.addView(list);
        content.addView(sv, new LinearLayout.LayoutParams(-1, u(200)));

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
        View first = null;
        if (!suggested.isEmpty()) list.addView(header("Suggested"));
        for (String p : suggested) { View r = checkRow(list, p); if (first == null) first = r; }
        if (!others.isEmpty()) list.addView(header("Other apps"));
        others.sort((a, b) -> label(a).compareToIgnoreCase(label(b)));
        for (String p : others) { View r = checkRow(list, p); if (first == null) first = r; }
        pill("Next", R.drawable.m3_ic_next, () -> {
            List<String> keep = new ArrayList<>();
            for (String p : suggested) if (liveChosen.contains(p)) keep.add(p);
            for (String p : others) if (liveChosen.contains(p)) keep.add(p);
            M3Data.setLiveApps(this, keep);
            show(XPERIENCE);
        });
        if (first != null) first.requestFocus(); else buttons.getChildAt(0).requestFocus();
    }

    private TextView header(String s) {
        TextView h = text(10, M3Style.flex(650, 100), M3Style.onSurfaceVar);
        h.setText(s);
        h.setPadding(u(12), u(8), 0, u(6));
        return h;
    }

    private String label(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private View checkRow(LinearLayout list, String pkg) {
        return checkRow(list, pkg, label(pkg), () -> liveChosen.contains(pkg), () -> {
            if (!liveChosen.remove(pkg)) liveChosen.add(pkg);
        }, new ArrayList<>());
    }

    /** An app with a tick. Its repainting goes into paints, for lists where picking one changes another. */
    private View checkRow(LinearLayout list, String pkg, String label, java.util.function.BooleanSupplier isOn,
            Runnable pick, List<Runnable> paints) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(u(12), 0, u(14), 0);
        row.setFocusable(true);
        ImageView ic = new ImageView(this);
        try { ic.setImageDrawable(getPackageManager().getApplicationIcon(pkg)); } catch (PackageManager.NameNotFoundException ignored) { }
        row.addView(ic, new LinearLayout.LayoutParams(u(18), u(18)));
        TextView name = text(12, M3Style.flex(680, 100), M3Style.onSurface);
        name.setText(label);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = u(10);
        row.addView(name, np);
        TextView mark = text(12, M3Style.flex(800, 100), M3Style.onSurface);
        row.addView(mark);
        Runnable paint = () -> {
            boolean f = row.isFocused(), on = isOn.getAsBoolean();
            row.setBackground(f ? M3Style.round(M3Style.primary, 99) : on ? M3Style.round(M3Style.secondaryContainer, 99) : null);
            int fg = f ? M3Style.onPrimary : on ? M3Style.onSecondaryContainer : M3Style.onSurface;
            name.setTextColor(fg);
            mark.setTextColor(fg);
            mark.setText(on ? "✓" : "");
        };
        row.setOnFocusChangeListener((v, has) -> { paint.run(); M3Style.springScale(v, has ? 1.03f : 1f); });
        row.setOnClickListener(v -> {
            pick.run();
            paint.run();
        });
        paints.add(paint);
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, u(32));
        lp.topMargin = u(2);
        list.addView(row, lp);
        return row;
    }

    private void xperience() {
        page(stepChip(3), "Connect Xperience", "Your Xperience add-on picks the movies and shows on For you, and "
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
        content.addView(field, new LinearLayout.LayoutParams(-1, u(38)));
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
        field.requestFocus();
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
        page(stepChip(4), "The Home button", "Choose how the remote's Home button reaches M3 Home.",
                R.drawable.m3_ic_settings);
        LinearLayout cards = new LinearLayout(this);
        cards.setClipChildren(false);
        content.addView(cards, new LinearLayout.LayoutParams(-1, -2));
        View a = optionCard(cards, "A  ·  Home button helper", helper ? "On" : "Easiest",
                "Turn on “M3 Home button” in Accessibility. No developer mode. The TV's own home may flash for a "
                        + "moment at start-up, and some updates switch the helper off.", this::useHelper);
        optionCard(cards, "B  ·  The real Home", real ? "Set" : "Most reliable",
                "Needs Developer options once, then USB debugging on. M3 Home asks the TV itself to make it Home "
                        + "(you press Allow) and switches debugging off again.", this::useAdb);
        if (real) status("M3 Home is this TV's Home.", false);
        else if (helper) status("The Home button helper is on.", false);
        pill(real || helper ? "Next" : "Skip for now", real || helper ? R.drawable.m3_ic_next : 0, () -> {
            if (homeResult == null) homeResult = real ? "M3 Home is the TV's Home." : helper
                    ? "The Home button helper sends Home here." : "Home isn't set up yet: run setup again any time.";
            show(DONE);
        });
        a.requestFocus();
    }

    private View optionCard(LinearLayout parent, String name, String tag, String text, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(u(14), u(12), u(14), u(12));
        card.setFocusable(true);
        TextView t = text(9, M3Style.flex(650, 100), M3Style.onSurface);
        t.setText(tag.toUpperCase(Locale.ROOT));
        t.setLetterSpacing(.03f);
        card.addView(t);
        TextView n = text(14, M3Style.flex(800, 110), M3Style.onSurface);
        n.setText(name);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = u(6);
        card.addView(n, np);
        TextView d = text(10, M3Style.flex(450, 100), M3Style.onSurfaceVar);
        d.setText(text);
        d.setLineSpacing(u(2), 1);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, -2);
        dp.topMargin = u(6);
        card.addView(d, dp);
        Runnable paint = () -> {
            boolean f = card.isFocused();
            card.setBackground(M3Style.round(f ? M3Style.primaryContainer : M3Style.surfaceHigh, f ? 16 : 22));
            n.setTextColor(f ? M3Style.onPrimaryContainer : M3Style.onSurface);
            t.setTextColor(f ? M3Style.onPrimaryContainer : M3Style.primary);
            d.setTextColor(f ? M3Style.onPrimaryContainer : M3Style.onSurfaceVar);
        };
        card.setOnFocusChangeListener((v, has) -> { paint.run(); M3Style.springScale(v, has ? 1.04f : 1f); });
        card.setOnClickListener(v -> { if (!busy) action.run(); });
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        if (parent.getChildCount() > 0) lp.leftMargin = u(12);
        parent.addView(card, lp);
        return card;
    }

    /** Option A: note the TV's launcher for stock_home_redirect, then open Accessibility to switch the helper on. */
    private void useHelper() {
        String stock = stockHome();
        getSharedPreferences("m3", MODE_PRIVATE).edit().putString("stock_home_redirect", stock).apply();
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

    private static String lastLine(String s) {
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
        page(null, "You're all set", s + "\n\nTo run setup again, long-press the settings button on Home.",
                R.drawable.m3_ic_play);
        pill("Go to Home", R.drawable.m3_ic_play, this::finishSetup).requestFocus();
    }

    private void finishSetup() {
        M3Data.setSetupDone(this);
        startActivity(new Intent(this, M3Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }
}
