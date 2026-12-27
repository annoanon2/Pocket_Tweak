package dev.nova.deck;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** A small sun or moon, for a theme's light and dark side. */
final class DayNightIcon extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean day;
    private final float size;

    /** @param size width in pixels, drawn in the middle of whatever it is put on */
    DayNightIcon(boolean day, int colour, float size) {
        this.day = day;
        this.size = size;
        paint.setColor(colour);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(size * .11f);
    }

    @Override public void draw(Canvas canvas) {
        float x = getBounds().exactCenterX(), y = getBounds().exactCenterY(), half = size / 2;
        if (day) {
            canvas.drawCircle(x, y, half * .46f, paint);
            for (int i = 0; i < 8; i++) {
                double turn = i * Math.PI / 4;
                float across = (float) Math.cos(turn), down = (float) Math.sin(turn);
                canvas.drawLine(x + across * half * .74f, y + down * half * .74f, x + across * half * .92f, y + down * half * .92f, paint);
            }
            return;
        }
        Path moon = new Path(), bite = new Path();
        moon.addCircle(x, y, half * .8f, Path.Direction.CW);
        bite.addCircle(x + half * .42f, y - half * .28f, half * .7f, Path.Direction.CW);
        moon.op(bite, Path.Op.DIFFERENCE);
        canvas.drawPath(moon, paint);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
