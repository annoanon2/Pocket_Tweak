package dev.nova.deck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;

/**
 * The small indicator light in front of a switch, the same as on a dashboard tile: dark while off,
 * and glowing glass while on. Switching on, it follows a moment after the switch's own white.
 */
final class LampStrip extends View {
    /** Width of the column the strip stands in; rows without a switch keep it free. */
    static final int COLUMN_DP = 26;
    private final int seed;
    private boolean on;
    /** When it was last switched, or 0 when it simply shows its state. */
    private long changed;

    LampStrip(Context context, String name, boolean on) {
        super(context);
        this.on = on;
        seed = name.hashCode();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void set(boolean next) {
        if (on == next) return;
        on = next;
        changed = ValueAnimator.areAnimatorsEnabled() ? SystemClock.uptimeMillis() : 0;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density;
        float left = 8 * d, width = 4 * d, height = Math.min(26 * d, getHeight() - 16 * d), top = (getHeight() - height) / 2;
        long now = SystemClock.uptimeMillis();
        float up = on ? changed == 0 ? 1 : LampGlow.fade(now - changed) : changed == 0 ? 0 : LampGlow.cool(now - changed);
        GlassLight.draw(canvas, left, top, width, height, 12 * d, ControlStyle.dotOff(), ControlStyle.LIGHT, up, now, seed);
        if ((on || up > 0) && ValueAnimator.areAnimatorsEnabled()) postInvalidateDelayed(LampGlow.FRAME_MS);
    }
}
