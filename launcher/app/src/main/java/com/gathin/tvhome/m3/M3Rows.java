package com.gathin.tvhome.m3;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The list on the right of Launcher settings and of the setup wizard: rows under one heading form a Material 3
 * Expressive group, one card cut into segments, where the focused segment becomes a pill.
 */
final class M3Rows {

    /** Corner sizes of a group of rows: its outer corners, and those between its rows. */
    private static final int OUTER = 20, INNER = 4, ROW_H = 46;
    /** The list's place on the page, the same on every page that has one. */
    static final int WIDTH = 470, MARGIN_END = 56;

    final ScrollView scroll;
    final LinearLayout list;
    private final Activity a;
    /** Rounds each row for its place in its group, once the page is complete. */
    private final List<Runnable> shapes = new ArrayList<>();

    M3Rows(Activity a) {
        this.a = a;
        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);  // rows fade out at the edges, and focus scrolls clear of them
        scroll.setFadingEdgeLength(u(56));
        scroll.setClipToPadding(false);
        scroll.setClipChildren(false);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);               // a focused row grows into the padding: keep its round ends
        list.setPadding(u(10), u(48), u(10), u(72));
        scroll.addView(list);
    }

    private static int u(float v) { return M3Style.u(v); }

    static TextView text(Activity a, float size, Typeface tf, int color) {
        TextView t = new TextView(a);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, u(size));
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    void clear() {
        list.removeAllViews();
        shapes.clear();
        scroll.scrollTo(0, 0);
    }

    void section(String name) {
        TextView h = M3Rows.text(a, 10, M3Style.flex(650, 100), M3Style.primary);
        h.setText(name);
        h.setPadding(u(16), list.getChildCount() == 0 ? 0 : u(22), 0, u(8));
        list.addView(h);
    }

    /**
     * One row: a tinted icon or an app's own (either may be left out), a name, and a value or a switch on the right.
     * OK runs onOk; Left and Right run onSide, for choices.
     */
    LinearLayout row(int icon, Drawable app, String name, String value, M3Switch sw, Runnable onFocus, Runnable onOk,
            java.util.function.IntConsumer onSide) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        boolean pic = icon != 0 || app != null;
        r.setPadding(pic ? u(10) : u(18), 0, u(16), 0);
        r.setFocusable(true);
        ImageView ic = new ImageView(a);
        if (icon != 0) ic.setImageResource(icon);
        if (app != null) ic.setImageDrawable(app);
        int inset = app != null ? u(1) : u(7);
        ic.setPadding(inset, inset, inset, inset);
        android.graphics.drawable.GradientDrawable icBg = M3Style.round(M3Style.secondaryContainer, 99);
        if (app == null) ic.setBackground(icBg);
        r.addView(ic, new LinearLayout.LayoutParams(pic ? u(29) : 0, u(29)));
        TextView n = M3Rows.text(a, 12, M3Style.flex(680, 100), M3Style.onSurface);
        n.setText(name);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, -2, 1);
        np.leftMargin = pic ? u(11) : 0;
        r.addView(n, np);
        TextView v = M3Rows.text(a, 11, M3Style.flex(600, 100), M3Style.onSurfaceVar);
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
            if (app == null) ic.setImageTintList(ColorStateList.valueOf(f ? M3Style.onPrimary : M3Style.onSecondaryContainer));
        };
        r.setOnFocusChangeListener((x, has) -> {
            paint.run();
            M3Style.springScale(x, has ? 1.02f : 1f);
            if (morph[0] != null) morph[0].cancel();
            morph[0] = android.animation.ValueAnimator.ofFloat(pill[0], has ? 1 : 0);
            morph[0].setDuration(200);
            morph[0].addUpdateListener(a -> { pill[0] = (float) a.getAnimatedValue(); shape.run(); });
            morph[0].start();
            if (has && onFocus != null) onFocus.run();
        });
        r.setOnClickListener(x -> { if (onOk != null) onOk.run(); });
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

    static void setValue(View row, String value) { ((TextView) row.getTag()).setText(value); }

    /** Rounds the rows for their places; done() does it too. */
    void round() {
        for (Runnable s : shapes) s.run();
    }

    /** Call once the page's rows are all there: rounds them and focuses the one at index, else the first. */
    void done(int index) {
        round();
        View target = null;
        if (index >= 0 && index < list.getChildCount() && list.getChildAt(index).isFocusable()) target = list.getChildAt(index);
        for (int i = 0; target == null && i < list.getChildCount(); i++)
            if (list.getChildAt(i).isFocusable()) target = list.getChildAt(i);
        if (target != null) { View t = target; t.requestFocus(); scroll.post(() -> t.requestFocus()); }
    }
}
