package dev.nova.deck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Controller focus ring. It is drawn in two tones, an outer ring in the text colour and an inner
 * ring in the background colour, so it stands out on white (active) tiles and dark tiles alike.
 * Styles: Full outline, Corner brackets or a Dot ring (Settings → Appearance).
 */
final class FocusHighlight extends Drawable {
    static final String PREFS = "ui", KEY = "focusStyle";
    static final String FULL = "full", CORNER = "corner", DOT = "dot";
    static final String[] STYLES = {CORNER, FULL, DOT};
    static final String[] LABELS = {"Corner", "Full", "Dot"};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String style;
    private final float radius, stroke;
    private final int outer, inner;

    FocusHighlight(String style, float radius, float stroke, int outer, int inner) {
        this.style = normalize(style);
        this.radius = radius;
        this.stroke = stroke;
        this.outer = outer;
        this.inner = inner;
    }

    static String normalize(String value) {
        return CORNER.equals(value) || DOT.equals(value) ? value : FULL;
    }

    static String style(Context context) {
        return normalize(context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, FULL));
    }

    static void setStyle(Context context, String value) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, normalize(value)).apply();
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        if (b.isEmpty())
            return;
        // Outer tone first, then the inner tone one stroke further in.
        drawRing(canvas, b, stroke / 2f, outer, radius);
        drawRing(canvas, b, stroke * 1.5f, inner, Math.max(0, radius - stroke));
    }

    private void drawRing(Canvas canvas, Rect b, float inset, int color, float r) {
        RectF rect = new RectF(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
        paint.setColor(color);
        switch (style) {
            case CORNER: {
                // Four L-shaped brackets, one per corner, each following the tile's rounding.
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setStrokeCap(Paint.Cap.ROUND);
                float arm = Math.min(rect.width(), rect.height()) * .24f;
                float armX = Math.max(0, Math.min(arm, rect.width() / 2f - r - stroke));
                float armY = Math.max(0, Math.min(arm, rect.height() / 2f - r - stroke));
                float l = rect.left, t = rect.top, rr = rect.right, bb = rect.bottom, d = 2 * r;
                Path p = new Path();
                p.moveTo(l, t + r + armY);
                p.lineTo(l, t + r);
                p.arcTo(new RectF(l, t, l + d, t + d), 180, 90, false);
                p.lineTo(l + r + armX, t);
                p.moveTo(rr - r - armX, t);
                p.lineTo(rr - r, t);
                p.arcTo(new RectF(rr - d, t, rr, t + d), 270, 90, false);
                p.lineTo(rr, t + r + armY);
                p.moveTo(rr, bb - r - armY);
                p.lineTo(rr, bb - r);
                p.arcTo(new RectF(rr - d, bb - d, rr, bb), 0, 90, false);
                p.lineTo(rr - r - armX, bb);
                p.moveTo(l + r + armX, bb);
                p.lineTo(l + r, bb);
                p.arcTo(new RectF(l, bb - d, l + d, bb), 90, 90, false);
                p.lineTo(l, bb - r - armY);
                canvas.drawPath(p, paint);
                break;
            }
            case DOT: {
                paint.setStyle(Paint.Style.FILL);
                Path path = new Path();
                path.addRoundRect(rect, r, r, Path.Direction.CW);
                PathMeasure measure = new PathMeasure(path, true);
                float length = measure.getLength(), spacing = stroke * 2.6f;
                int count = Math.max(8, Math.round(length / spacing));
                float[] pos = new float[2];
                for (int i = 0; i < count; i++) {
                    measure.getPosTan(i * length / count, pos, null);
                    canvas.drawCircle(pos[0], pos[1], stroke * .62f, paint);
                }
                break;
            }
            default:
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                canvas.drawRoundRect(rect, r, r, paint);
        }
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        paint.setColorFilter(filter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
