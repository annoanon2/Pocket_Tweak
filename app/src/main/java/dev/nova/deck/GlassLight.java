package dev.nova.deck;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import java.util.HashMap;
import java.util.Map;

/**
 * The indicator light: a strip of deep coloured glass with a soft glow inside and two small sparks
 * that drift, glow up and fade like fireflies. Everything soft is a mask made once per size, so a
 * frame is only a handful of tinted pictures and no blurring.
 */
final class GlassLight {
    private static final Map<Long, GlassLight> MADE = new HashMap<>();

    private final int width, height, reach, dot;
    private final Bitmap edges, sheen, core, spark, halo;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float[] place = new float[3];
    private final Rect window = new Rect(), target = new Rect();

    private interface Shade {
        /** Strength 0-1 at a point measured in pixels from the middle. */
        double at(double x, double y);
    }

    private GlassLight(int width, int height, int reach) {
        this.width = width;
        this.height = height;
        this.reach = reach;
        double half = width / 2.0, tall = height / 2.0, soft = .046 * height;
        dot = Math.max(3, (int) Math.ceil(soft * 5) | 1);
        edges = mask(width, height, (x, y) -> inside(x, y) * (.34 * x * x / (half * half) + .22 * Math.pow(Math.abs(y / tall), 6)));
        sheen = mask(width, height, (x, y) -> inside(x, y) * .15 * Math.exp(-Math.pow((x / half + .55) / .22, 2)));
        // Twice as tall as the strip: the strip shows a part of it, so the glow can move without peeking out.
        core = mask(width, height * 2, (x, y) -> Math.exp(-Math.pow(x / half / .95, 2)) * Math.exp(-Math.pow(y / height / .36, 2)));
        spark = mask(dot, dot, (x, y) -> Math.exp(-(x * x + y * y) / (soft * soft)));
        halo = mask(width + 2 * reach, height + 2 * reach, (x, y) -> {
            double far = Math.hypot(Math.max(0, Math.abs(x) - half), Math.max(0, Math.abs(y) - tall * .7)) / reach;
            return far >= 1 ? 0 : Math.pow(1 - far, 2.2);
        });
    }

    /** 1 inside the strip's rounded outline, soft on the edge. */
    private double inside(double x, double y) {
        double radius = width / 2.0;
        return Math.max(0, Math.min(1, radius + .5 - Math.hypot(x, Math.max(0, Math.abs(y) - (height / 2.0 - radius)))));
    }

    private static Bitmap mask(int width, int height, Shade shade) {
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                pixels[y * width + x] = (int) Math.round(255 * Math.max(0, Math.min(1, shade.at(x + .5 - width / 2.0, y + .5 - height / 2.0)))) << 24;
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).extractAlpha();
    }

    /**
     * Draws a strip. {@code up} is how far it is lit (0-1), {@code reach} how far its light falls on
     * the tile around it.
     */
    static void draw(Canvas canvas, float left, float top, float width, float height, float reach, int dark, int light, float up, long now, int seed) {
        int w = Math.max(2, Math.round(width)), h = Math.max(4, Math.round(height)), r = Math.max(1, Math.round(reach));
        long key = (long) w << 40 | (long) h << 20 | r;
        GlassLight made = MADE.get(key);
        if (made == null) {
            if (MADE.size() > 12) MADE.clear();
            MADE.put(key, made = new GlassLight(w, h, r));
        }
        made.paint(canvas, Math.round(left), Math.round(top), dark, light, Math.max(0, Math.min(1, up)), now, seed);
    }

    private void paint(Canvas canvas, int left, int top, int dark, int light, float up, long now, int seed) {
        light |= 0xff000000;
        float flame = LampGlow.flame(now, seed), middle = .47f + .24f * (LampGlow.flame(now / 2, seed + 77) - .5f);
        // Light falling on a bright tile would only look like a smudge.
        put(canvas, halo, left - reach, top - reach, light, (ControlStyle.light() ? .14f : .29f) * up * LampGlow.halo(flame));
        // The unlit colour is see-through in the glass themes, so the lit glass goes on top of it.
        if (up < 1) {
            paint.setColor(dark);
            canvas.drawRoundRect(left, top, left + width, top + height, width / 2f, width / 2f, paint);
        }
        if (up < .01f) return;
        // On a bright tile dark glass would look switched off, so it stays closer to its colour.
        paint.setColor(ThemePalette.blend(0xff000000, light, ControlStyle.light() ? .86f : .66f));
        paint.setAlpha(Math.round(255 * up));
        canvas.drawRoundRect(left, top, left + width, top + height, width / 2f, width / 2f, paint);
        int inset = Math.round(width * .3f), from = Math.round(middle * height);
        window.set(0, from + inset, width, from + height - inset);
        place(left, top + inset, width, height - 2 * inset);
        paint.setColor(light);
        paint.setAlpha(Math.round(255 * up * LampGlow.brightness(flame)));
        canvas.drawBitmap(core, window, target, paint);
        put(canvas, edges, left, top, 0xff000000, ControlStyle.light() ? .5f * up : up);
        put(canvas, sheen, left, top, 0xffffffff, up);
        int bright = ThemePalette.blend(light, 0xffffffff, .36f);
        for (int i = 0; i < LampGlow.SPARKS; i++) {
            LampGlow.spark(i, now, seed, place);
            put(canvas, spark, left + width / 2f + place[0] * width - dot / 2f, top + (1 - place[1]) * height - dot / 2f, bright, up * up * place[2]);
        }
    }

    private void place(int left, int top, int width, int height) {
        target.set(left, top, left + width, top + height);
    }

    private void put(Canvas canvas, Bitmap mask, float x, float y, int colour, float strength) {
        if (strength < .004f) return;
        paint.setColor(colour);
        paint.setAlpha(Math.round(255 * Math.min(1, strength)));
        canvas.drawBitmap(mask, x, y, paint);
    }
}
