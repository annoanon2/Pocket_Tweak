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
 * takes the theme's active colour, the tile its surface colour.
 */
final class GlyphTile extends Drawable {
    static final float STRIP_INSET_DP = 12f, STRIP_WIDTH_DP = 4f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF(), strip = new RectF();
    private final float density, radius;
    private final boolean on, usable;
    private final int fill, line, light, dark;

    GlyphTile(float density, boolean on, boolean usable, int light) {
        this.density = density;
        this.on = on;
        this.usable = usable;
        this.light = light;
        this.radius = 18 * density;
        this.fill = ThemePalette.blend(ControlStyle.BACKGROUND, ControlStyle.SURFACE, .6f);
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
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fill);
        canvas.drawRoundRect(box, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        paint.setColor(on ? ThemePalette.blend(line, light, .35f) : line);
        canvas.drawRoundRect(box, radius, radius, paint);
        float height = Math.max(16 * density, Math.min(box.height() * .42f, 30 * density));
        float left = box.left + STRIP_INSET_DP * density;
        strip.set(left, box.centerY() - height / 2, left + STRIP_WIDTH_DP * density,
                box.centerY() + height / 2);
        paint.setStyle(Paint.Style.FILL);
        if (on && usable) {
            paint.setColor(light);
            paint.setShadowLayer(6 * density, 0, 0, ControlStyle.withAlpha(light, 150));
        } else
            paint.setColor(dark);
        canvas.drawRoundRect(strip, strip.width() / 2, strip.width() / 2, paint);
        paint.clearShadowLayer();
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
