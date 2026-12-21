package dev.nova.deck;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Rounded outline drawn as evenly spaced round dots, in the dot-matrix style. */
final class DottedOutline extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float cornerRadius, dotSize, spacing;
    private final Path path = new Path();
    private final float[] position = new float[2];

    DottedOutline(float cornerRadius, float dotSize, float spacing, int color) {
        this.cornerRadius = cornerRadius;
        this.dotSize = dotSize;
        this.spacing = Math.max(1f, spacing);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    @Override
    public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty())
            return;
        float inset = dotSize / 2f + .5f;
        RectF rect = new RectF(bounds.left + inset, bounds.top + inset, bounds.right - inset,
                bounds.bottom - inset);
        float radius = Math.max(0, Math.min(cornerRadius, Math.min(rect.width(), rect.height()) / 2f));
        path.reset();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        PathMeasure measure = new PathMeasure(path, true);
        float length = measure.getLength();
        int count = Math.max(4, Math.round(length / spacing));
        float step = length / count;
        for (int i = 0; i < count; i++) {
            measure.getPosTan(i * step, position, null);
            canvas.drawCircle(position[0], position[1], dotSize / 2f, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
