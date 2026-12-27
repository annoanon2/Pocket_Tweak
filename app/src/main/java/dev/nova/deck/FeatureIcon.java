package dev.nova.deck;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/**
 * The icon of a feature or a settings page, drawn from its pixels in the current theme's colours: the plain part takes the
 * text colour and the lamp takes the indicator colour (red, or the theme's own, including what
 * Adaptive picks from the album cover). The lamp glows softly, each icon in its own time.
 */
final class FeatureIcon extends Drawable {
    /** Room around the 56 pixels for the glow. */
    private static final float MARGIN = 6f, SPAN = FeaturePixels.SIZE + 2 * MARGIN;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int[] offset = new int[2];
    private final Runnable next = this::invalidateSelf;
    private final String[] rows;
    private final int seed;
    private int alpha = 255, builtFor;
    private Bitmap plain, lamp, unlit, plainGlow, lampGlow;
    private int plainX, plainY, lampX, lampY;

    FeatureIcon(String feature) {
        rows = FeaturePixels.of(feature);
        seed = feature.hashCode();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect box = getBounds();
        int size = Math.min(box.width(), box.height());
        if (size <= 0) return;
        if (builtFor != size) build(size);
        int x = box.left + (box.width() - size) / 2, y = box.top + (box.height() - size) / 2;
        long now = SystemClock.uptimeMillis();
        float flame = LampGlow.flame(now, seed);
        int text = ControlStyle.TEXT, light = ControlStyle.LIGHT;
        put(canvas, unlit, x, y, text, .10f);
        // Dark ink on a light theme gets no halo: it would only look smudged.
        if (!ControlStyle.light()) put(canvas, plainGlow, x + plainX, y + plainY, text, .34f);
        put(canvas, lampGlow, x + lampX, y + lampY, light, .85f * LampGlow.halo(flame));
        put(canvas, plain, x, y, text, 1f);
        put(canvas, lamp, x, y, light, LampGlow.brightness(flame));
        if (ValueAnimator.areAnimatorsEnabled()) {
            unscheduleSelf(next);
            scheduleSelf(next, now + LampGlow.FRAME_MS);
        }
    }

    /** Draws a mask in a colour. */
    private void put(Canvas canvas, Bitmap mask, float x, float y, int colour, float strength) {
        if (mask == null) return;
        paint.setColor(colour | 0xff000000);
        paint.setAlpha(Math.round(alpha * Math.max(0, Math.min(1, strength))));
        canvas.drawBitmap(mask, x, y, paint);
    }

    /** The masks for this size, made once; after that a frame is only a few tinted pictures. */
    private void build(int size) {
        builtFor = size;
        plain = mask(rows[FeaturePixels.PLAIN], size);
        lamp = mask(rows[FeaturePixels.LAMP], size);
        unlit = mask(rows[FeaturePixels.UNLIT], size);
        float cell = size / SPAN;
        plainGlow = glow(plain, 2.4f * cell);
        plainX = offset[0]; plainY = offset[1];
        lampGlow = glow(lamp, 3f * cell);
        lampX = offset[0]; lampY = offset[1];
    }

    private Bitmap glow(Bitmap mask, float radius) {
        if (mask == null) return null;
        Paint blur = new Paint();
        blur.setMaskFilter(new BlurMaskFilter(Math.max(1, radius * 1.7f), BlurMaskFilter.Blur.NORMAL));
        return mask.extractAlpha(blur, offset);
    }

    /**
     * Pixels with fine gaps between them. Drawn four times larger and halved twice, so the gaps
     * soften evenly at small sizes instead of turning into stripes.
     */
    private static Bitmap mask(String rows, int size) {
        int big = size * 4;
        float cell = big / SPAN, gap = cell * .11f;
        Bitmap picture = Bitmap.createBitmap(big, big, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(picture);
        Paint full = new Paint(), pixel = new Paint(Paint.ANTI_ALIAS_FLAG);
        full.setColor(0x73ffffff);
        pixel.setColor(0xffffffff);
        boolean any = false;
        for (int y = 0; y < FeaturePixels.SIZE; y++)
            for (int x = 0; x < FeaturePixels.SIZE; x++) {
                if (!FeaturePixels.on(rows, x, y)) continue;
                any = true;
                float left = (x + MARGIN) * cell, top = (y + MARGIN) * cell;
                canvas.drawRect(Math.round(left), Math.round(top), Math.round(left + cell), Math.round(top + cell), full);
                canvas.drawRect(left + gap, top + gap, left + cell - gap, top + cell - gap, pixel);
            }
        if (!any) return null;
        Bitmap half = Bitmap.createScaledBitmap(picture, size * 2, size * 2, true);
        return Bitmap.createScaledBitmap(half, size, size, true).extractAlpha();
    }

    @Override public void setAlpha(int value) { alpha = value; invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
