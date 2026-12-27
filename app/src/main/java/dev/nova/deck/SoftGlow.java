package dev.nova.deck;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** A round, soft patch of light. The picture is made once and then only stretched and tinted. */
final class SoftGlow {
    private static final int SIZE = 96;
    private static Bitmap mask;
    private static final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final RectF place = new RectF();

    private SoftGlow() {}

    static void draw(Canvas canvas, float x, float y, float halfWidth, float halfHeight, int colour, float strength) {
        if (strength < .01f) return;
        if (mask == null) {
            int[] pixels = new int[SIZE * SIZE];
            for (int row = 0; row < SIZE; row++)
                for (int column = 0; column < SIZE; column++) {
                    double away = Math.hypot(column + .5 - SIZE / 2.0, row + .5 - SIZE / 2.0) / (SIZE / 2.0);
                    pixels[row * SIZE + column] = away >= 1 ? 0 : (int) Math.round(255 * Math.pow(1 - away, 2.2)) << 24;
                }
            mask = Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888).extractAlpha();
        }
        paint.setColor(colour);
        paint.setAlpha(Math.round(255 * Math.min(1, strength)));
        place.set(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight);
        canvas.drawBitmap(mask, null, place, paint);
    }
}
