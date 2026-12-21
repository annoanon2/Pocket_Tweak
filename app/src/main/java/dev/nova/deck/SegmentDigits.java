package dev.nova.deck;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Calculator-style digits built from rounded capsules that glow softly, like the light strips on
 * the back of a Nothing phone (the Glyph look's clock and weather). Unlit segments stay faintly
 * visible. Digits, ':', '.', '-', '°' and spaces are drawn as segments; anything else (AM/PM, a
 * unit) is written small in the value face beside them.
 */
final class SegmentDigits {
    private SegmentDigits() {}

    //                                 a      b      c      d      e      f      g
    private static final boolean[][] DIGITS = {
        {true, true, true, true, true, true, false},     // 0
        {false, true, true, false, false, false, false}, // 1
        {true, true, false, true, true, false, true},    // 2
        {true, true, true, true, false, false, true},    // 3
        {false, true, true, false, false, true, true},   // 4
        {true, false, true, true, false, true, true},    // 5
        {true, false, true, true, true, true, true},     // 6
        {true, true, true, false, false, false, false},  // 7
        {true, true, true, true, true, true, true},      // 8
        {true, true, true, true, false, true, true},     // 9
    };

    /** Width of one digit for a given height. */
    static float digitWidth(float height) {
        return height * .52f;
    }

    /** Width the text takes when drawn at this height. */
    static float measure(String text, float height, Paint paint, Typeface small) {
        float width = 0, gap = height * .14f;
        text = text.replace('\u2212', '-').replace('\u2013', '-');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (i > 0) width += gap;
            width += advance(c, height, paint, small);
        }
        return width;
    }

    private static float advance(char c, float height, Paint paint, Typeface small) {
        if (Character.isDigit(c) || c == '-') return digitWidth(height);
        if (c == ':' || c == '.') return height * .12f;
        if (c == '°') return height * .26f;
        if (c == ' ') return height * .2f;
        paint.setTypeface(small);
        paint.setTextSize(height * .38f);
        return paint.measureText(String.valueOf(c));
    }

    /** Draws text with its bottom-left corner at (left, bottom). Returns the width used. */
    static float draw(Canvas canvas, String text, float left, float bottom, float height, int lit, int unlit,
            Paint paint, Typeface small) {
        float x = left, gap = height * .14f, thick = Math.max(2f, height * .11f);
        float top = bottom - height;
        RectF r = new RectF();
        text = text.replace('\u2212', '-').replace('\u2013', '-');
        unlit = ControlStyle.withAlpha(unlit, Math.round(android.graphics.Color.alpha(unlit) * .55f));
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (i > 0) x += gap;
            if (Character.isDigit(c) || c == '-') {
                boolean[] on = c == '-' ? new boolean[] {false, false, false, false, false, false, true}
                        : DIGITS[c - '0'];
                float w = digitWidth(height), half = height / 2f, pad = thick * .35f;
                float[][] seg = {
                    {x + pad, top, x + w - pad, top + thick},                                 // a
                    {x + w - thick, top + pad, x + w, top + half - pad},                     // b
                    {x + w - thick, top + half + pad, x + w, bottom - pad},                  // c
                    {x + pad, bottom - thick, x + w - pad, bottom},                          // d
                    {x, top + half + pad, x + thick, bottom - pad},                          // e
                    {x, top + pad, x + thick, top + half - pad},                             // f
                    {x + pad, top + half - thick / 2, x + w - pad, top + half + thick / 2},  // g
                };
                for (int s = 0; s < 7; s++) {
                    r.set(seg[s][0], seg[s][1], seg[s][2], seg[s][3]);
                    capsule(canvas, r, on[s] ? lit : unlit, on[s], thick, paint);
                }
                x += w;
            } else if (c == ':' || c == '.') {
                float d = thick * 1.05f;
                if (c == ':') {
                    r.set(x, top + height * .28f - d / 2, x + d, top + height * .28f + d / 2);
                    capsule(canvas, r, lit, true, thick, paint);
                    r.set(x, top + height * .72f - d / 2, x + d, top + height * .72f + d / 2);
                } else
                    r.set(x, bottom - d, x + d, bottom);
                capsule(canvas, r, lit, true, thick, paint);
                x += height * .12f;
            } else if (c == '°') {
                float d = height * .26f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(thick * .8f);
                paint.setColor(lit);
                paint.setShadowLayer(thick * 1.4f, 0, 0, ControlStyle.withAlpha(lit, 140));
                canvas.drawCircle(x + d / 2, top + d / 2, d / 2 - thick * .4f, paint);
                paint.clearShadowLayer();
                paint.setStyle(Paint.Style.FILL);
                x += d;
            } else if (c == ' ') {
                x += height * .2f;
            } else {
                paint.setTypeface(small);
                paint.setTextSize(height * .38f);
                paint.setColor(lit);
                paint.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(String.valueOf(c), x, bottom, paint);
                x += paint.measureText(String.valueOf(c));
            }
        }
        paint.clearShadowLayer();
        return x - left;
    }

    private static void capsule(Canvas canvas, RectF r, int color, boolean glowing, float thick, Paint paint) {
        paint.setColor(color);
        if (glowing)
            paint.setShadowLayer(thick * 1.4f, 0, 0, ControlStyle.withAlpha(color, 140));
        float radius = Math.min(r.width(), r.height()) / 2f;
        canvas.drawRoundRect(r, radius, radius, paint);
        paint.clearShadowLayer();
    }
}
