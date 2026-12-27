package dev.nova.deck;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.util.StateSet;
import android.widget.Switch;

/**
 * The switches of setup and Settings: off is an empty outline with a grey dot, on is a filled pill
 * that shines a little, with a dark dot. The text-mode theme keeps Android's own plain switch.
 */
final class GlowSwitch extends Drawable {
    private static final float WIDTH = 46, HEIGHT = 26;
    private static final int[] CHECKED = {android.R.attr.state_checked}, ENABLED = {android.R.attr.state_enabled};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean dot;
    private final float density;
    private final int light;
    private boolean on, enabled = true;

    private GlowSwitch(boolean dot, float density, int light) {
        this.dot = dot;
        this.density = density;
        this.light = light;
    }

    static void on(Switch toggle, int light) {
        if (toggle.getThumbDrawable() instanceof GlowSwitch || !GlyphTile.active())
            return;
        float density = toggle.getResources().getDisplayMetrics().density;
        toggle.setThumbTintList((ColorStateList) null);
        toggle.setTrackTintList((ColorStateList) null);
        toggle.setShowText(false);
        toggle.setSwitchMinWidth(Math.round(WIDTH * density));
        toggle.setThumbDrawable(new GlowSwitch(true, density, light));
        toggle.setTrackDrawable(new GlowSwitch(false, density, light));
        // Room for the glow, which would otherwise be cut off at the edge.
        toggle.setPaddingRelative(toggle.getPaddingStart(), toggle.getPaddingTop(),
                toggle.getPaddingEnd() + Math.round(8 * density), toggle.getPaddingBottom());
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float cy = b.exactCenterY();
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.FILL);
        if (dot) {
            // The dot sits a little closer to the middle than Android's own thumb would.
            paint.setColor(on ? ThemePalette.luminance(light) > .45 ? 0xff000000 : 0xffffffff : ControlStyle.MUTED);
            paint.setAlpha(enabled ? 255 : 110);
            canvas.drawCircle(b.exactCenterX() + (on ? -1 : 1) * density, cy, 8 * density, paint);
            return;
        }
        float half = HEIGHT / 2 * density, edge = on ? 0 : density;
        if (on) {
            paint.setColor(enabled ? light : ControlStyle.withAlpha(light, 110));
            if (enabled) paint.setShadowLayer(7 * density, 0, 0, ControlStyle.withAlpha(light, 130));
        } else {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * density);
            paint.setColor(ThemePalette.blend(ControlStyle.OUTLINE, ControlStyle.MUTED, .5f));
            paint.setAlpha(enabled ? 255 : 110);
        }
        canvas.drawRoundRect(b.left + edge, cy - half + edge, b.right - edge, cy + half - edge, half, half, paint);
    }

    @Override public boolean isStateful() { return true; }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean nextOn = StateSet.stateSetMatches(CHECKED, state), nextEnabled = StateSet.stateSetMatches(ENABLED, state);
        if (on == nextOn && enabled == nextEnabled) return false;
        on = nextOn;
        enabled = nextEnabled;
        invalidateSelf();
        return true;
    }

    @Override public int getIntrinsicWidth() { return Math.round((dot ? WIDTH / 2 : WIDTH) * density); }
    @Override public int getIntrinsicHeight() { return Math.round(HEIGHT * density); }
    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
