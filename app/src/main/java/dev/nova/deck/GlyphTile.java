package dev.nova.deck;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * The Glyph look's control tile: a quiet dark tile with a thin outline, and a short light strip
 * on its left edge, like the light strips on the back of a Nothing phone. The strip glows when
 * the control is on and sits dark when it is off. Every theme is a colourway of this: the strip
 * is red in black-and-white themes and takes the active colour in coloured ones; the tile takes
 * the surface colour.
 */
final class GlyphTile extends Drawable {
    static final float STRIP_INSET_DP = 12f, STRIP_WIDTH_DP = 4f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF(), strip = new RectF();
    private final float density, radius;
    private final boolean on, usable;
    private final int fill, line, light, dark;
    /** When it was last switched (uptime), or 0 when it simply shows its state. */
    private final long changed;
    private final int seed;
    private final Runnable next = this::invalidateSelf;

    GlyphTile(float density, boolean on, boolean usable, int light, long changed, int seed) {
        this.changed = changed;
        this.seed = seed;
        this.density = density;
        this.on = on;
        this.usable = usable;
        this.light = light;
        this.radius = 18 * density;
        // See-through cards (the glass themes) stay see-through; mixing them would turn them pale.
        this.fill = android.graphics.Color.alpha(ControlStyle.SURFACE) < 0xf0
                ? ControlStyle.withAlpha(ControlStyle.SURFACE, Math.round(android.graphics.Color.alpha(ControlStyle.SURFACE) * .75f))
                : ThemePalette.blend(ControlStyle.BACKGROUND, ControlStyle.SURFACE, .6f);
        this.line = ThemePalette.blend(ControlStyle.BACKGROUND, ControlStyle.TEXT, .12f);
        this.dark = ControlStyle.dotOff();
    }

    /** Whether a control should be drawn this way (everything but the text-mode ASCII theme). */
    static boolean active() {
        return !ControlStyle.ascii();
    }

    /** Room the label needs on the left so it clears the strip. */
    static int contentInset(float density) {
        return Math.round((STRIP_INSET_DP + STRIP_WIDTH_DP + 10) * density);
    }

    @Override
    public void draw(Canvas canvas) {
        box.set(getBounds());
        box.inset(.5f * density, .5f * density);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawRoundRect(box, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        // The outline stays neutral; only the strip is a coloured light.
        paint.setColor(on ? ThemePalette.blend(line, light == ControlStyle.LIGHT ? ControlStyle.INVERSE : light, .35f) : line);
        canvas.drawRoundRect(box, radius, radius, paint);
        float height = Math.max(16 * density, Math.min(box.height() * .42f, 30 * density));
        float left = box.left + STRIP_INSET_DP * density;
        strip.set(left, box.centerY() - height / 2, left + STRIP_WIDTH_DP * density,
                box.centerY() + height / 2);
        long now = android.os.SystemClock.uptimeMillis();
        boolean animated = android.animation.ValueAnimator.areAnimatorsEnabled();
        float up = !usable ? 0 : on ? changed == 0 || !animated ? 1 : LampGlow.fade(now - changed)
                : changed == 0 || !animated ? 0 : LampGlow.cool(now - changed);
        int layer = canvas.save();
        canvas.clipRect(box);
        GlassLight.draw(canvas, strip.left, strip.top, strip.width(), strip.height(), 26 * density, dark, light, up, now, seed);
        canvas.restoreToCount(layer);
        // Nothing is drawn, and so nothing is scheduled, once the dashboard is closed.
        if (animated && usable && (on || up > 0)) {
            unscheduleSelf(next);
            scheduleSelf(next, now + LampGlow.FRAME_MS);
        }
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
