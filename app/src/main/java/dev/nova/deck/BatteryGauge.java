package dev.nova.deck;

import static dev.nova.deck.ControlStyle.*;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class BatteryGauge extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int level = -1;
    private boolean charging, green;
    BatteryGauge(Context context) {
        super(context);
        paint.setTextAlign(Paint.Align.CENTER);
    }
    void update(int level, boolean charging) {
        update(level, charging, false);
    }
    /** green: tint the icon (bolt and fill) green while charging, if the user chose that. */
    void update(int level, boolean charging, boolean green) {
        this.level = Math.max(-1, Math.min(100, level));
        this.charging = charging;
        this.green = green && charging;
        invalidate();
    }
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // The charging bolt sits beside the battery on the left, so the body starts after it.
        float left = dp(12.5f), top = (getHeight() - dp(17)) / 2f, right = getWidth() - dp(8.5f),
              bottom = top + dp(17), cap = dp(3.5f);
        RectF body = new RectF(left, top, right, bottom);
        float radius = dp(3);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(RAISED);
        canvas.drawRoundRect(body, radius, radius, paint);
        float inner = dp(1.5f);
        RectF fill = new RectF(body.left + inner, body.top + inner,
                body.left + inner
                        + Math.max(0, body.width() - 2 * inner) * Math.max(0, level) / 100f,
                body.bottom - inner);
        boolean low = level >= 0 && level < 20;
        int fillColor = green ? ControlStyle.chargingGreen() : low ? RED : INVERSE;
        if (fill.width() > 0) {
            canvas.save();
            Path clip = new Path();
            clip.addRoundRect(new RectF(body.left + inner, body.top + inner, body.right - inner,
                                      body.bottom - inner),
                    dp(1.5f), dp(1.5f), Path.Direction.CW);
            canvas.clipPath(clip);
            paint.setColor(fillColor);
            canvas.drawRect(fill, paint);
            canvas.restore();
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(MUTED);
        canvas.drawRoundRect(body, radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        RectF nub = new RectF(right, top + dp(5), right + cap, bottom - dp(5));
        canvas.drawRoundRect(nub, dp(1), dp(1), paint);
        String digits = level >= 0 ? Integer.toString(level) : "";
        paint.setTypeface(MEDIUM);
        paint.setTextSize(dp(digits.length() >= 3 ? 7.2f : 8f));
        float numberWidth = paint.measureText(digits), start = body.centerX() - numberWidth / 2f;
        float baseline = body.centerY() - (paint.ascent() + paint.descent()) / 2f;
        if (charging) {
            // Bolt next to the battery, not squeezed in with the digits.
            float x = left - dp(10.5f), y = body.centerY(), u = dp(1.15f);
            Path bolt = new Path();
            bolt.moveTo(x + 5 * u, y - 7 * u);
            bolt.lineTo(x + 1.5f * u, y + 0.8f * u);
            bolt.lineTo(x + 4.4f * u, y + 0.8f * u);
            bolt.lineTo(x + 3.4f * u, y + 7 * u);
            bolt.lineTo(x + 7.4f * u, y - 1.2f * u);
            bolt.lineTo(x + 4.6f * u, y - 1.2f * u);
            bolt.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(green ? ControlStyle.chargingGreen() : TEXT);
            canvas.drawPath(bolt, paint);
        }
        // Text colour over the empty part of the cell, the on-fill colour where it overlaps the fill.
        drawLabel(canvas, digits, start + numberWidth / 2f, baseline, null, TEXT);
        if (fill.width() > 0 && !low) {
            canvas.save();
            canvas.clipRect(fill);
            drawLabel(canvas, digits, start + numberWidth / 2f, baseline, null,
                    green ? 0xff000000 : ON_INVERSE);
            canvas.restore();
        }
    }
    private void drawLabel(Canvas canvas, String digits, float x, float baseline, Path bolt,
            int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        if (!digits.isEmpty())
            canvas.drawText(digits, x, baseline, paint);
        if (bolt != null)
            canvas.drawPath(bolt, paint);
    }
    private int dp(float value) {
        return ControlStyle.dp(getContext(), value);
    }
}
