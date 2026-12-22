package com.gathin.tvhome.m3;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * The Material 3 switch: an outlined track with a small thumb when off; when on, a filled track and a larger thumb
 * with a check. It only draws: the settings row it sits in takes the focus and the OK press.
 */
final class M3Switch extends View {
    /** The spec's 52 x 32 dp, a little smaller to suit the rows. */
    static final float W = 42, H = 26;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path check = new Path();
    private boolean on, onAccent;
    private float at;                                 // 0 off, 1 on; overshoots a little on the way
    private ValueAnimator anim;

    M3Switch(Context c, boolean on) {
        super(c);
        this.on = on;
        at = on ? 1 : 0;
        describe();
    }

    void set(boolean v) {
        if (v == on) return;
        on = v;
        describe();
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(at, on ? 1 : 0);
        anim.setDuration(280);
        anim.setInterpolator(new OvershootInterpolator(1.4f));
        anim.addUpdateListener(a -> { at = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    /** True while its row is focused, so filled with the primary colour: the switch then swaps its colours. */
    void setOnAccent(boolean v) {
        onAccent = v;
        invalidate();
    }

    private void describe() { setContentDescription(on ? "On" : "Off"); }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (anim != null) anim.end();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), t = Math.max(0, Math.min(1, at)), line = h / 16f;
        int fill = onAccent ? M3Style.onPrimary : M3Style.primary;
        int fillThumb = onAccent ? M3Style.primary : M3Style.onPrimary;
        int edge = onAccent ? M3Style.onPrimary : M3Style.outline;

        p.setStyle(Paint.Style.FILL);
        if (!onAccent) {
            p.setColor(M3Style.surfaceHighest);
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(line);
        p.setColor(M3Style.withAlpha(edge, 1 - t));
        c.drawRoundRect(line / 2, line / 2, w - line / 2, h - line / 2, (h - line) / 2, (h - line) / 2, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(M3Style.withAlpha(fill, t));
        c.drawRoundRect(0, 0, w, h, h / 2, h / 2, p);

        // Thumb: 16 dp off, 24 dp on, in a 32 dp high track.
        float r = h * (.25f + .125f * t), x = h / 2 + (w - h) * Math.max(-.04f, Math.min(1.04f, at)), y = h / 2;
        p.setColor((int) new android.animation.ArgbEvaluator().evaluate(t, edge, fillThumb));
        c.drawCircle(x, y, r, p);
        if (t > .4f) {
            float k = h * .11f;
            check.rewind();
            check.moveTo(x - k * 1.25f, y + k * .05f);
            check.lineTo(x - k * .35f, y + k * .95f);
            check.lineTo(x + k * 1.35f, y - k * .85f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(h * .065f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(M3Style.withAlpha(fill, (t - .4f) / .6f));
            c.drawPath(check, p);
        }
    }
}
