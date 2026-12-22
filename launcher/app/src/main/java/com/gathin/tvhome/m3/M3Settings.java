package com.gathin.tvhome.m3;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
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
import android.widget.ImageView;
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

    private static final int MAIN = 0, LIVE_APPS = 1, XPERIENCE = 2;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView title, help, status;
    private LinearLayout list;
    private ScrollView scroll;
    private int page = MAIN;
    /** The main page's focused row, to return to from a sub-page. */
    private int mainFocus;
    private boolean busy;
    /** Rounds each row for its place in its group, once the page is complete. */
    private final List<Runnable> shapes = new ArrayList<>();
    /** Corner sizes of a group of rows: its outer corners, and those between its rows. */
    private static final int OUTER = 20, INNER = 4, ROW_H = 46;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        M3Style.init(this);
        build();
        showMain(0);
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
    }

    @Override
    public void onBackPressed() {
        if (busy) return;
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

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);  // rows fade out at the edges, and focus scrolls clear of them
        scroll.setFadingEdgeLength(u(56));
        scroll.setClipToPadding(false);
        scroll.setClipChildren(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);               // a focused row grows into the padding: keep its round ends
        list.setPadding(u(10), u(48), u(10), u(72));
        scroll.addView(list);
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(u(470), -1, Gravity.END);
        rp.rightMargin = u(56);
        root.addView(scroll, rp);
    }

    private void clear(int p, String t, String h) {
        page = p;
        title.setText(t);
        help.setText(h);
        help.setTag(h);
        status.setText(null);
        list.removeAllViews();
        shapes.clear();
        scroll.scrollTo(0, 0);
    }

    private void section(String name) {
        TextView h = text(10, M3Style.flex(650, 100), M3Style.primary);
        h.setText(name);
        h.setPadding(u(16), list.getChildCount() == 0 ? 0 : u(22), 0, u(8));
        list.addView(h);
    }

    /**
     * One settings row: icon, name, the current value on the right. OK runs onOk; Left/Right run onSide (for choices).
     * The page's help text shows the row's own help while it has focus. Rows under one heading form a Material 3
     * Expressive group: one card cut into segments, where the focused segment becomes a pill.
     */
    private LinearLayout row(int icon, String name, String value, String rowHelp, Runnable onOk, java.util.function.IntConsumer onSide) {
        return row(icon, name, value, null, rowHelp, onOk, onSide);
    }

    private LinearLayout row(int icon, String name, String value, M3Switch sw, String rowHelp, Runnable onOk, java.util.function.IntConsumer onSide) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(icon != 0 ? u(10) : u(18), 0, u(16), 0);
        r.setFocusable(true);
        ImageView ic = new ImageView(this);
        if (icon != 0) ic.setImageResource(icon);
        ic.setPadding(u(7), u(7), u(7), u(7));
        android.graphics.drawable.GradientDrawable icBg = M3Style.round(M3Style.secondaryContainer, 99);
        ic.setBackground(icBg);
        r.addView(ic, new LinearLayout.LayoutParams(icon != 0 ? u(29) : 0, u(29)));
        TextView n = text(12, M3Style.flex(680, 100), M3Style.onSurface);
        n.setText(name);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = icon != 0 ? u(11) : 0;
        r.addView(n, np);
        TextView v = text(11, M3Style.flex(600, 100), M3Style.onSurfaceVar);
        v.setText(value);
        if (sw == null) r.addView(v);
        else r.addView(sw, new LinearLayout.LayoutParams(u(M3Switch.W), u(M3Switch.H)));
        android.graphics.drawable.GradientDrawable bg = M3Style.round(M3Style.surfaceContainer, INNER);
        r.setBackground(bg);
        float[] pill = {0};                           // 0: its segment's corners, 1: a pill
        android.animation.ValueAnimator[] morph = new android.animation.ValueAnimator[1];
        Runnable shape = () -> {
            int i = list.indexOfChild(r);
            boolean first = i <= 0 || !(list.getChildAt(i - 1) instanceof LinearLayout);
            boolean last = i == list.getChildCount() - 1 || !(list.getChildAt(i + 1) instanceof LinearLayout);
            float full = u(ROW_H) / 2f;
            float top = u(first ? OUTER : INNER), bottom = u(last ? OUTER : INNER);
            top += (full - top) * pill[0];
            bottom += (full - bottom) * pill[0];
            bg.setCornerRadii(new float[]{top, top, top, top, bottom, bottom, bottom, bottom});
        };
        shapes.add(shape);
        Runnable paint = () -> {
            boolean f = r.isFocused();
            bg.setColor(f ? M3Style.primary : M3Style.surfaceContainer);
            icBg.setColor(f ? M3Style.withAlpha(M3Style.onPrimary, .14f) : M3Style.secondaryContainer);
            if (sw != null) sw.setOnAccent(f);
            int fg = f ? M3Style.onPrimary : M3Style.onSurface;
            n.setTextColor(fg);
            v.setTextColor(f ? M3Style.onPrimary : M3Style.onSurfaceVar);
            ic.setImageTintList(ColorStateList.valueOf(f ? M3Style.onPrimary : M3Style.onSecondaryContainer));
        };
        r.setOnFocusChangeListener((x, has) -> {
            paint.run();
            M3Style.springScale(x, has ? 1.02f : 1f);
            if (morph[0] != null) morph[0].cancel();
            morph[0] = android.animation.ValueAnimator.ofFloat(pill[0], has ? 1 : 0);
            morph[0].setDuration(200);
            morph[0].addUpdateListener(a -> { pill[0] = (float) a.getAnimatedValue(); shape.run(); });
            morph[0].start();
            if (has) help.setText(rowHelp != null ? rowHelp : (String) help.getTag());
        });
        r.setOnClickListener(x -> { if (!busy && onOk != null) onOk.run(); });
        if (onSide != null) r.setOnKeyListener((x, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) { onSide.accept(-1); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { onSide.accept(1); return true; }
            return false;
        });
        paint.run();
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, u(ROW_H));
        View above = list.getChildAt(list.getChildCount() - 1);
        lp.topMargin = above instanceof LinearLayout ? u(2) : above instanceof EditText ? u(12) : 0;
        list.addView(r, lp);
        r.setTag(v);
        return r;
    }

    private static void setValue(View row, String value) { ((TextView) row.getTag()).setText(value); }

    /** A row that cycles through choices with OK, Left and Right. */
    private void choice(int icon, String name, String rowHelp, String[] labels, int current, java.util.function.IntConsumer save) {
        int[] at = {Math.max(0, current)};
        View[] r = new View[1];
        java.util.function.IntConsumer step = d -> {
            at[0] = (at[0] + d + labels.length) % labels.length;
            setValue(r[0], "‹  " + labels[at[0]] + "  ›");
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

    private void focusRow(int index) {
        for (Runnable s : shapes) s.run();
        View target = null;
        if (index >= 0 && index < list.getChildCount() && list.getChildAt(index).isFocusable()) target = list.getChildAt(index);
        for (int i = 0; target == null && i < list.getChildCount(); i++)
            if (list.getChildAt(i).isFocusable()) target = list.getChildAt(i);
        if (target != null) { View t = target; t.requestFocus(); main.post(() -> t.requestFocus()); }
    }

    // ------------------------------------------------------------------ main page

    private void showMain(int focus) {
        clear(MAIN, "Launcher\nsettings", "How Home looks and what it shows. Changes are saved straight away and "
                + "Home updates when you go back to it.");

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
        toggle(R.drawable.m3_ic_tune, "Pure black background", "The page behind the rows is true black instead of "
                + "a dark shade of the artwork's colour. Cards and artwork stand out more.", "pure_black", false);
        toggle(R.drawable.m3_ic_movie, "Title logos", "Movies and shows at the top of For you show their own logo. "
                + "Off, or when a title has none: its name in the launcher's font.", "hero_logos", true);
        toggle(R.drawable.m3_ic_movie, "Show artwork", "Shows you're watching appear with the show's own artwork. "
                + "Off, or when a show has none: a picture from the episode.", "show_art", true);

        section("Top of For you");
        int adv = M3Data.optInt(this, "hero_advance", 10);
        choice(R.drawable.m3_ic_next, "Turn pages automatically", "How often the top of For you moves to the next "
                        + "title while nobody is using it.", new String[]{"Every 10 s", "Every 20 s", "Off"},
                adv == 10 ? 0 : adv == 20 ? 1 : 2, i -> M3Data.setOpt(this, "hero_advance", i == 0 ? 10 : i == 1 ? 20 : 0));
        toggle(R.drawable.m3_ic_play, "Now Playing", "Music, podcasts and live channels playing on the TV show at the "
                + "top of For you, with play, pause and next.", "now_playing", true);

        section("For you rows");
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
                "The apps on the Live tab. Sparkle TV also gives the Recent channels row.",
                () -> { mainFocus = focusedIndex(); showLiveApps(); }, null);
        toggle(R.drawable.m3_ic_live, "Recent channels", "Channels you watched in Sparkle TV, newest first, on the "
                + "Live tab. Selecting one tunes it.", "live_recent", true);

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

        section("Apps");
        row(R.drawable.m3_ic_move, "Reset app order", null, "Puts Your apps back in the default order. To move one "
                + "app, long-press it on Home and choose Move.", () -> {
            M3Data.resetAppOrder(this);
            status.setText("App order reset.");
        }, null);

        section("Setup");
        row(R.drawable.m3_ic_settings, "Home button", null, "How the remote's Home button reaches M3 Home: the Home "
                + "button helper, or making M3 Home the TV's real Home.", () -> startActivity(new Intent(this, M3Setup.class)
                .putExtra(M3Setup.EXTRA_STEP, M3Setup.STEP_HOME)), null);
        row(R.drawable.m3_ic_play, "Run setup again", null, "The first-run setup: Nuvio, Live TV apps, Xperience and "
                + "the Home button.", () -> startActivity(new Intent(this, M3Setup.class)), null);
        focusRow(focus);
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
        row(0, M3Data.appLabel(this, pkg), null, sw, null, () -> {
            if (!chosen.remove(pkg)) chosen.add(pkg);
            sw.set(chosen.contains(pkg));
            save.run();
        }, null);
    }

    // ------------------------------------------------------------------ Xperience

    private void showXperience() {
        boolean has = M3Data.hasXperience(this);
        clear(XPERIENCE, "Xperience", "Paste your add-on's link: it ends in /manifest.json. The Google TV app on your "
                + "phone has a keyboard, so you can paste it from there." + (has ? " Your current link stays until a "
                + "new one is checked." : ""));
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(has ? "A new link, https://…/manifest.json" : "https://…/manifest.json");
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
        field.setOnFocusChangeListener((v, f) -> paint.run());
        paint.run();
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(-1, u(38));
        fp.topMargin = u(4);
        list.addView(field, fp);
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
        field.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(), 0);
                connect.run();
                return true;
            }
            return false;
        });
        row(R.drawable.m3_ic_next, "Connect", null, null, connect, null);
        if (has) row(R.drawable.m3_ic_delete, "Remove link", null, "Takes Xperience off this TV. For you then "
                + "shows Continue watching, your apps and YouTube only.", () -> {
            M3Data.clearXperience(this);
            Toast.makeText(this, "Xperience removed", Toast.LENGTH_SHORT).show();
            showMain(mainFocus);
        }, null);
        for (Runnable s : shapes) s.run();
        field.requestFocus();
    }
}
