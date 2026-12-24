package com.gathin.tvhome.m3;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;

/** Home's moving parts: the tabs' sliding highlight, the hero's dissolve, and the glow behind a focused app. */
final class M3Motion {
    private M3Motion() { }

    /** Material 3's emphasized easing, near enough: quick away, long settle. */
    static final Interpolator EASE = new PathInterpolator(.2f, 0f, 0f, 1f);

    /**
     * The tabs' bar, with one highlight that slides between them. Its front edge leaves first and its back edge
     * follows, so it stretches on the way. The tabs ask cover() how much of them it is behind, for their colours.
     */
    static class SlidingBar extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF at = new RectF(), from = new RectF();
        private View target;
        private float focus, focusFrom, focusTo;
        private ValueAnimator anim;

        SlidingBar(Context c) { super(c); }

        /** Slides to tab; focused: in the remote's focus colours and a little larger. */
        void moveTo(View tab, boolean focused) {
            float f = focused ? 1 : 0;
            if (tab == target && f == focusTo) return;
            boolean first = target == null || at.isEmpty();
            target = tab;
            focusTo = f;
            if (anim != null) anim.cancel();
            if (first) { focus = f; invalidate(); return; }
            from.set(at);
            focusFrom = focus;
            anim = ValueAnimator.ofFloat(0, 1);
            anim.setDuration(360);
            anim.addUpdateListener(a -> {
                step(a.getAnimatedFraction());
                invalidate();
                for (int i = 0; i < getChildCount(); i++) moved(getChildAt(i));
            });
            anim.start();
        }

        private void step(float t) {
            float lead = EASE.getInterpolation(Math.min(1, t * 1.35f)), trail = EASE.getInterpolation(Math.max(0, (t - .12f) / .88f));
            boolean right = target.getLeft() > from.left;
            focus = focusFrom + (focusTo - focusFrom) * lead;
            at.left = from.left + (target.getLeft() - from.left) * (right ? trail : lead);
            at.right = from.right + (target.getRight() - from.right) * (right ? lead : trail);
        }

        /** Called for each tab as the highlight moves. */
        void moved(View tab) { }

        /** 0 to 1: how much of a tab the highlight is behind. */
        float cover(View tab) {
            if (at.isEmpty()) return tab == target ? 1 : 0;
            float w = tab.getWidth();
            return w <= 0 ? 0 : Math.max(0, Math.min(1, (Math.min(at.right, tab.getRight()) - Math.max(at.left, tab.getLeft())) / w));
        }

        float focus() { return focus; }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (target != null && (anim == null || !anim.isRunning())) at.set(target.getLeft(), 0, target.getRight(), 1);
        }

        @Override protected void dispatchDraw(Canvas c) {
            if (target != null && !at.isEmpty()) {
                paint.setColor(androidx.core.graphics.ColorUtils.blendARGB(M3Style.secondaryContainer, M3Style.onSurface, focus));
                float grow = M3Style.u(1.5f) * focus, top = target.getTop() - grow, bottom = target.getBottom() + grow;
                float round = (bottom - top) / 2;
                c.drawRoundRect(at.left - grow, top, at.right + grow, bottom, round, round, paint);
            }
            super.dispatchDraw(c);
        }
    }

    /**
     * One hero picture dissolving into the next, which starts a little large and settles back to its size. The zoom
     * holds the picture's bottom edge still: that is where it fades into the page, or ends the card.
     */
    static final class Dissolve extends Drawable {
        private static final float ZOOM = .06f;
        private static final int FADE = 420, SETTLE = 900;
        private final Bitmap next;
        private final boolean card;
        private final float radius;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final Path corners = new Path();
        private Bitmap last;
        private float lastZoom;
        private float fade = 1, zoom;
        private ValueAnimator anim;

        /** card: see-through on the left and round on the right, so both pictures fade; else the new one covers the last. */
        Dissolve(Bitmap next, Drawable before, boolean card, float radius) {
            this.next = next;
            this.card = card;
            this.radius = radius;
            if (!(before instanceof Dissolve)) return;
            Dissolve d = (Dissolve) before;
            d.stop();
            last = d.next;
            lastZoom = d.zoom;
            fade = 0;
            zoom = ZOOM;
        }

        void start() {
            if (last == null) return;
            anim = ValueAnimator.ofFloat(0, SETTLE);
            anim.setDuration(SETTLE);
            anim.setInterpolator(null);
            anim.addUpdateListener(a -> {
                float ms = (float) a.getAnimatedValue();
                fade = Math.min(1, ms / FADE);
                zoom = ZOOM * (1 - EASE.getInterpolation(ms / SETTLE));
                if (fade == 1) last = null;           // free it as soon as it is covered
                invalidateSelf();
            });
            anim.start();
        }

        void stop() { if (anim != null) anim.cancel(); }

        @Override protected void onBoundsChange(Rect b) {
            corners.rewind();
            if (card) corners.addRoundRect(new RectF(b), new float[]{0, 0, radius, radius, radius, radius, 0, 0}, Path.Direction.CW);
        }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            int s = c.save();
            if (zoom > 0 || last != null) { if (card) c.clipPath(corners); else c.clipRect(b); }
            if (last != null) picture(c, b, last, lastZoom, card ? 1 - fade : 1);
            picture(c, b, next, zoom, fade);
            c.restoreToCount(s);
        }

        private void picture(Canvas c, Rect b, Bitmap bmp, float z, float alpha) {
            paint.setAlpha(Math.round(255 * alpha));
            int s = c.save();
            c.scale(1 + z, 1 + z, b.left + b.width() * .7f, b.bottom);
            c.drawBitmap(bmp, null, b, paint);
            c.restoreToCount(s);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * A soft glow behind a rounded shape, in one colour. The blur is drawn once, small, for each size of shape and
     * stretched when drawn, so focus costs the TV one little picture.
     */
    static final class Glow extends Drawable {
        /** Out of 255: a hint of colour, half of it already gone at the icon's edge. */
        private static final int SMALL = 4, STRENGTH = 130;
        private static final java.util.HashMap<Long, Bitmap> made = new java.util.HashMap<>();
        private final int width, height, radius, spread;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private float shown;
        private ValueAnimator anim;

        Glow(int width, int height, int radius, int spread) {
            this.width = width;
            this.height = height;
            this.radius = radius;
            this.spread = spread;
        }

        /** Its card redraws with it. */
        void on(View card) { setCallback(card); }

        void setColor(int color) {
            paint.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            invalidateSelf();
        }

        void show(boolean on) {
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(shown, on ? 1 : 0);
            anim.setDuration(on ? 260 : 160);
            anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidateSelf(); });
            anim.start();
        }

        private Bitmap blurred() {
            long key = ((long) width << 32) | ((long) height << 16) | radius;
            Bitmap b = made.get(key);
            if (b != null) return b;
            b = Bitmap.createBitmap((width + 2 * spread) / SMALL, (height + 2 * spread) / SMALL, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(1f / SMALL, 1f / SMALL);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            p.setMaskFilter(new BlurMaskFilter(spread * .62f, BlurMaskFilter.Blur.NORMAL));
            c.drawRoundRect(spread, spread, spread + width, spread + height, radius, radius, p);
            made.put(key, b);
            return b;
        }

        @Override public void draw(Canvas c) {
            if (shown <= 0) return;
            paint.setAlpha(Math.round(STRENGTH * shown));
            r.set(getBounds());
            r.inset(-spread, -spread);
            c.drawBitmap(blurred(), null, r, paint);
        }

        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * The colour an app's icon glows in: its most colourful hue, light enough to see on a dark page. An icon with no
     * colour of its own (black and white) glows in fallback.
     */
    static int glowColor(Drawable icon, int fallback) {
        if (icon == null) return fallback;
        Bitmap b = Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888);
        Rect was = icon.copyBounds();
        icon.setBounds(0, 0, 24, 14);
        icon.draw(new Canvas(b));
        icon.setBounds(was);
        int[] px = new int[24 * 14];
        b.getPixels(px, 0, 24, 0, 0, 24, 14);
        b.recycle();
        return glowColor(px, fallback);
    }

    static int glowColor(int[] px, int fallback) {
        double x = 0, y = 0, w = 0, sat = 0;
        for (int p : px) {
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255, max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
            double s = max == 0 ? 0 : (max - min) / (double) max, weight = s * s * max / 255 * (p >>> 24) / 255;
            if (weight < .06) continue;
            double h = Math.toRadians(hue(r, g, b, max, min));
            x += Math.cos(h) * weight;
            y += Math.sin(h) * weight;
            sat += s * weight;
            w += weight;
        }
        if (w < px.length * .008) return fallback;
        return hsv((float) ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360), (float) Math.min(.85, sat / w), 1f);
    }

    private static double hue(int r, int g, int b, int max, int min) {
        double d = max - min;
        double h = max == r ? (g - b) / d : max == g ? 2 + (b - r) / d : 4 + (r - g) / d;
        return (h * 60 + 360) % 360;
    }

    /** As Color.HSVToColor, which plain unit tests don't have. */
    private static int hsv(float h, float s, float v) {
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) {
            double k = ((i == 0 ? 5 : i == 1 ? 3 : 1) + h / 60) % 6;
            out[i] = (int) Math.round(255 * (v - v * s * Math.max(0, Math.min(1, Math.min(k, 4 - k)))));
        }
        return 0xFF000000 | out[0] << 16 | out[1] << 8 | out[2];
    }
}
