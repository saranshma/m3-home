package com.gathin.tvhome.m3;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * Material 3 Expressive tokens for the TV home: a tonal palette seeded from one hue (re-seeded from the
 * hero artwork), the expressive shape library (cookie, clover, burst, pill), heavy display type and
 * spring motion. Everything is sized in "units" of a 960-wide canvas so it scales to any TV.
 */
public final class M3Style {
    private M3Style() {}

    public static float unit = 2f;              // px per canvas unit, set from the screen width
    public static int u(float v) { return Math.round(v * unit); }

    // Tonal palette (dark scheme). Replaced by seed(hue).
    public static int surface, surfaceContainer, surfaceHigh, surfaceHighest, onSurface, onSurfaceVar, outline;
    public static int primary, onPrimary, primaryContainer, onPrimaryContainer;
    public static int secondaryContainer, onSecondaryContainer, tertiary, tertiaryContainer;
    public static float seedHue = 252f;
    /** Launcher setting: the page behind everything is pure black instead of a dark tint of the artwork's hue. */
    public static boolean pureBlack;

    static { seed(252f); }

    public static void init(Context c) {
        unit = c.getResources().getDisplayMetrics().widthPixels / 960f;
        assets = c.getApplicationContext().getAssets();
    }

    private static int hsl(float h, float s, float l) {
        float a = s * Math.min(l, 1 - l);
        return Color.rgb(Math.round(255 * f(0, h, a, l)), Math.round(255 * f(8, h, a, l)), Math.round(255 * f(4, h, a, l)));
    }

    private static float f(int n, float h, float a, float l) {
        float k = (n + h / 30f) % 12;
        return l - a * Math.max(-1, Math.min(Math.min(k - 3, 9 - k), 1));
    }

    /** Builds the whole dark tonal scheme from one hue, like M3 dynamic colour. */
    public static void seed(float h) {
        seedHue = h;
        float t = (h + 60) % 360;
        primary = hsl(h, .90f, .82f);
        onPrimary = hsl(h, .60f, .20f);
        primaryContainer = hsl(h, .42f, .32f);
        onPrimaryContainer = hsl(h, .90f, .92f);
        secondaryContainer = hsl(h, .18f, .28f);
        onSecondaryContainer = hsl(h, .55f, .92f);
        tertiary = hsl(t, .90f, .80f);
        tertiaryContainer = hsl(t, .50f, .30f);
        surface = pureBlack ? Color.BLACK : hsl(h, .14f, .06f);
        surfaceContainer = hsl(h, .12f, .105f);
        surfaceHigh = hsl(h, .10f, .15f);
        surfaceHighest = hsl(h, .09f, .20f);
        onSurface = hsl(h, .20f, .92f);
        onSurfaceVar = hsl(h, .10f, .78f);
        outline = hsl(h, .06f, .58f);
    }

    /** Average hue of a picture, skipping near-grey pixels; -1 when the picture is too grey to seed from. */
    public static float hueOf(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 12, 7, true);
        double x = 0, y = 0, w = 0;
        float[] hsv = new float[3];
        for (int i = 0; i < 12; i++)
            for (int j = 0; j < 7; j++) {
                Color.colorToHSV(s.getPixel(i, j), hsv);
                double weight = hsv[1] * hsv[2];
                if (weight < .08) continue;
                x += Math.cos(Math.toRadians(hsv[0])) * weight;
                y += Math.sin(Math.toRadians(hsv[0])) * weight;
                w += weight;
            }
        if (s != b) s.recycle();
        if (w < .4) return -1;
        return (float) ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360);
    }

    // ---------- type ----------
    private static android.content.res.AssetManager assets;
    private static final java.util.HashMap<Integer, Typeface> flexCache = new java.util.HashMap<>();

    /**
     * Roboto Flex at a weight (400-1000) and width (75-151), the M3 Expressive type. The font in assets is
     * trimmed to Latin with only those two axes. Falls back to the system sans if it can't be read.
     */
    public static Typeface flex(int weight, int width) {
        int key = weight * 1000 + width;
        Typeface t = flexCache.get(key);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(assets, "fonts/RobotoFlex-m3.ttf")
                    .setFontVariationSettings("'wght' " + weight + ", 'wdth' " + width).build();
        } catch (RuntimeException e) {
            t = null;
        }
        if (t == null) t = Build.VERSION.SDK_INT >= 28 ? Typeface.create(Typeface.SANS_SERIF, Math.min(weight, 1000), false)
                : Typeface.DEFAULT_BOLD;
        flexCache.put(key, t);
        return t;
    }

    public static Typeface display() {
        return Build.VERSION.SDK_INT >= 28 ? Typeface.create(Typeface.SANS_SERIF, 900, false)
                : Typeface.create("sans-serif-black", Typeface.NORMAL);
    }

    public static Typeface title() {
        return Build.VERSION.SDK_INT >= 28 ? Typeface.create(Typeface.SANS_SERIF, 700, false)
                : Typeface.create("sans-serif-medium", Typeface.BOLD);
    }

    public static Typeface body() {
        return Build.VERSION.SDK_INT >= 28 ? Typeface.create(Typeface.SANS_SERIF, 500, false)
                : Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    // ---------- shapes ----------
    public static GradientDrawable round(int color, float radiusUnits) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(u(radiusUnits));
        return g;
    }

    /** A view clipped to a rounded rectangle whose radius can be animated (the focus shape morph). */
    public static final class RoundOutline extends ViewOutlineProvider {
        public float radius;
        public RoundOutline(float radiusPx) { radius = radiusPx; }
        @Override public void getOutline(View v, Outline o) {
            o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
        }
    }

    /**
     * An app's icon as a circle. Adaptive icons fill it, as Android's own launchers mask them; so do plain pictures
     * that reach the circle's edge. Others (a logo with empty space round it, a wide banner) sit inside it whole.
     */
    static Bitmap circleIcon(Drawable icon, int size) {
        Bitmap flat = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(flat);
        if (icon instanceof android.graphics.drawable.AdaptiveIconDrawable) {
            android.graphics.drawable.AdaptiveIconDrawable a = (android.graphics.drawable.AdaptiveIconDrawable) icon;
            int over = size / 4;                      // layers are 108 wide, of which the middle 72 show
            for (Drawable layer : new Drawable[]{a.getBackground(), a.getForeground()}) {
                if (layer == null) continue;
                layer.setBounds(-over, -over, size + over, size + over);
                layer.draw(c);
            }
        } else if (icon != null) {
            int iw = Math.max(1, icon.getIntrinsicWidth()), ih = Math.max(1, icon.getIntrinsicHeight());
            boolean wide = iw > ih * 1.2f || ih > iw * 1.2f;
            if (!wide) {
                icon.setBounds(0, 0, size, size);
                icon.draw(c);
            }
            if (wide || !reachesEdge(flat)) {
                flat.eraseColor(Color.TRANSPARENT);
                float s = size * (wide ? .84f : .66f) / Math.max(iw, ih);
                int w = Math.round(iw * s), h = Math.round(ih * s);
                icon.setBounds((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2);
                icon.draw(c);
                int corner = flat.getPixel((size - w) / 2 + 1, (size - h) / 2 + 1);
                if (Color.alpha(corner) == 255) {     // a banner on its own colour: carry the colour on
                    c.drawColor(corner);
                    icon.draw(c);
                }
            }
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new android.graphics.BitmapShader(flat, android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP));
        new Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f, p);
        flat.recycle();
        return out;
    }

    /** Whether the picture is solid all round, just inside the circle's edge. */
    private static boolean reachesEdge(Bitmap b) {
        float mid = b.getWidth() / 2f, r = mid * .94f;
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            if (Color.alpha(b.getPixel((int) (mid + Math.cos(a) * r), (int) (mid + Math.sin(a) * r))) < 200) return false;
        }
        return true;
    }

    /** M3 Expressive polar shapes: lobes=9 amp=.06 cookie, lobes=4 amp=.16 clover, lobes=12 amp=.05 burst. */
    public static final class PolarShape extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int lobes;
        private final float amp;
        public float rotation;

        public PolarShape(int color, int lobes, float amp) {
            paint.setColor(color);
            this.lobes = lobes;
            this.amp = amp;
        }

        public void setColor(int c) { paint.setColor(c); invalidateSelf(); }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), r = Math.min(b.width(), b.height()) / 2f;
            path.reset();
            for (int i = 0; i <= 180; i++) {
                double t = i / 180.0 * Math.PI * 2;
                double rr = r * (1 - amp + amp * Math.cos(lobes * (t + Math.toRadians(rotation))));
                float x = (float) (cx + rr * Math.cos(t)), y = (float) (cy + rr * Math.sin(t));
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, paint);
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * A picture painted straight into a rounded rectangle with a BitmapShader (centre-cropped), plus an optional
     * bottom shade. Replaces clipToOutline on cards: one draw call, no clip, and the radius can still morph.
     */
    public static final class RoundImage extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();
        private final boolean shade;
        /** Square bottom corners: the picture sits flush on top of a card's info area. */
        public boolean squareBottom;
        /** Square top corners: an info strip sitting flush under a picture. */
        public boolean squareTop;
        private Bitmap bitmap;
        private android.graphics.BitmapShader shader;
        public float radius;

        public RoundImage(float radius, boolean shade) {
            this.radius = radius;
            this.shade = shade;
        }

        public void setFill(int color) { fill.setColor(color); invalidateSelf(); }
        public void setRadius(float r) { radius = r; invalidateSelf(); }

        public void setBitmap(Bitmap b) {
            bitmap = b;
            shader = b == null ? null : new android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(shader);
            fit();
            invalidateSelf();
        }

        @Override protected void onBoundsChange(Rect b) {
            rect.set(b);
            fit();
            if (shade) shadePaint.setShader(new android.graphics.LinearGradient(0, b.top + b.height() * .45f, 0, b.bottom,
                    0x00000000, 0xCC000000, android.graphics.Shader.TileMode.CLAMP));
        }

        private void fit() {
            if (shader == null || rect.isEmpty()) return;
            float s = Math.max(rect.width() / bitmap.getWidth(), rect.height() / bitmap.getHeight());
            matrix.setScale(s, s);
            matrix.postTranslate(rect.left + (rect.width() - bitmap.getWidth() * s) / 2, rect.top + (rect.height() - bitmap.getHeight() * s) / 2);
            shader.setLocalMatrix(matrix);
        }

        @Override public void draw(Canvas c) {
            Paint p = shader != null ? paint : fill;
            c.drawRoundRect(rect, radius, radius, p);
            if (squareBottom) c.drawRect(rect.left, rect.centerY(), rect.right, rect.bottom, p);
            if (squareTop) c.drawRect(rect.left, rect.top, rect.right, rect.centerY(), p);
            if (shade && shader != null) c.drawRoundRect(rect, radius, radius, shadePaint);
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); fill.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * An expressive polar shape (cookie, clover, burst...) filled with a picture, or a tonal colour until the
     * picture arrives. Rotation and lobe depth animate on focus: the shape-morph of the mockup's tiles.
     */
    public static final class ShapeImage extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final android.graphics.Matrix matrix = new android.graphics.Matrix();
        private final int lobes;
        private android.graphics.BitmapShader shader;
        private Bitmap bitmap;
        public float amp, rotation;

        /** Draws the cached shape; carries the colour, so a palette change needs no new cache. */
        private final Paint out = new Paint(Paint.FILTER_BITMAP_FLAG);
        private int color;

        public ShapeImage(int lobes, float amp, int color) {
            this.lobes = lobes;
            this.amp = amp;
            fill.setColor(Color.WHITE);
            this.color = color;
            tone();
        }

        /*
         * The colour is applied when the cached shape is drawn, as a colour filter the GPU applies for free: the
         * tonal wash over a picture (SRC_ATOP, the same as painting the wash over it), or the plain fill (SRC_IN on a
         * white shape). Baked into the cache, a new palette redrew every tile's outline in software, ~4 ms each.
         */
        private void tone() {
            out.setColorFilter(new android.graphics.PorterDuffColorFilter(shader != null ? withAlpha(color, .15f) : color,
                    shader != null ? android.graphics.PorterDuff.Mode.SRC_ATOP : android.graphics.PorterDuff.Mode.SRC_IN));
        }

        public void setColor(int c) {
            if (c == color) return;
            color = c;
            tone();
            super.invalidateSelf();
        }

        public void setBitmap(Bitmap b) {
            bitmap = b;
            shader = b == null ? null : new android.graphics.BitmapShader(b, android.graphics.Shader.TileMode.CLAMP,
                    android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(shader);
            fit();
            tone();
            invalidateSelf();
        }

        public void set(float amp, float rotation) { this.amp = amp; this.rotation = rotation; invalidateSelf(); }

        @Override protected void onBoundsChange(Rect b) { fit(); dirty = true; }

        private void fit() {
            Rect b = getBounds();
            if (shader == null || b.isEmpty()) return;
            float s = Math.max(b.width() / (float) bitmap.getWidth(), b.height() / (float) bitmap.getHeight());
            matrix.setScale(s, s);
            matrix.postTranslate(b.left + (b.width() - bitmap.getWidth() * s) / 2, b.top + (b.height() - bitmap.getHeight() * s) / 2);
            shader.setLocalMatrix(matrix);
        }

        /*
         * Drawn through a cached picture: an antialiased curved outline is re-rasterised by the TV's GPU every
         * frame, which with a row of tiles cost several ms. The cache is redrawn only when something changes.
         */
        private Bitmap cache;
        private boolean dirty = true;

        @Override public void invalidateSelf() { dirty = true; super.invalidateSelf(); }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            if (cache == null || cache.getWidth() != b.width() || cache.getHeight() != b.height()) {
                cache = Bitmap.createBitmap(b.width(), b.height(), Bitmap.Config.ARGB_8888);
                dirty = true;
            }
            if (dirty) {
                cache.eraseColor(0);
                Canvas cc = new Canvas(cache);
                cc.translate(-b.left, -b.top);
                drawShape(cc);
                dirty = false;
            }
            c.drawBitmap(cache, b.left, b.top, out);
        }

        private void drawShape(Canvas c) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), r = Math.min(b.width(), b.height()) / 2f;
            path.reset();
            for (int i = 0; i <= 120; i++) {
                double t = i / 120.0 * Math.PI * 2;
                double rr = r * (1 - amp + amp * Math.cos(lobes * (t + Math.toRadians(rotation))));
                float x = (float) (cx + rr * Math.cos(t)), y = (float) (cy + rr * Math.sin(t));
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, shader != null ? paint : fill);   // the colour is added in draw(), see tone()
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); fill.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ---------- motion ----------
    /** Expressive spatial spring: a little overshoot, settles fast. */
    public static void springScale(View v, float to) {
        spring(v, DynamicAnimation.SCALE_X, to);
        spring(v, DynamicAnimation.SCALE_Y, to);
    }

    /** One spring per view and property, retargeted: two springs started back to back would fight. */
    private static void spring(View v, DynamicAnimation.ViewProperty p, float to) {
        int key = p == DynamicAnimation.SCALE_X ? 0x7f0d3e01 : 0x7f0d3e02;
        springTo(v, p, to, key, SpringForce.STIFFNESS_MEDIUM * 0.8f, 0.55f);
    }

    /** Expressive spatial spring for moving whole regions: a slight overshoot (damping 0.8), quick. */
    public static void slide(View v, float toY) {
        springTo(v, DynamicAnimation.TRANSLATION_Y, toY, 0x7f0d3e03, 420f, 0.8f);
    }

    private static void springTo(View v, DynamicAnimation.ViewProperty p, float to, int key, float stiffness, float damping) {
        SpringAnimation a = (SpringAnimation) v.getTag(key);
        if (a == null) {
            a = new SpringAnimation(v, p);
            a.setSpring(new SpringForce().setStiffness(stiffness).setDampingRatio(damping));
            v.setTag(key, a);
        }
        a.animateToFinalPosition(to);
    }

    /**
     * A focus ring drawn outside its view, like the mockup's outline with an offset: a stroked rounded rect
     * (cheap on the TV's GPU, unlike a path). The parent must not clip children.
     */
    public static final class Ring extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF r = new android.graphics.RectF();
        public float radius, offset;
        public boolean on;

        public Ring(float offset) {
            this.offset = offset;
            paint.setStyle(Paint.Style.STROKE);
        }

        public void set(boolean on, int color, float width) {
            this.on = on;
            paint.setColor(color);
            paint.setStrokeWidth(width);
            invalidateSelf();
        }

        @Override public void draw(Canvas c) {
            if (!on) return;
            float o = offset + paint.getStrokeWidth() / 2f;
            r.set(getBounds());
            r.inset(-o, -o);
            c.drawRoundRect(r, radius + o, radius + o, paint);
        }

        @Override public void setAlpha(int a) { paint.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    public static int withAlpha(int color, float a) {
        return Color.argb(Math.round(a * 255), Color.red(color), Color.green(color), Color.blue(color));
    }
}
