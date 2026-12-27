package dev.nova.deck;

import static dev.nova.deck.ControlStyle.*;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.HashSet;
import java.util.Set;

@SuppressLint("ViewConstructor")
final class ControlSlider extends View {
    interface ValueChanged {
        void changed(int value);
    }
    interface Interaction {
        boolean isEditing();
        boolean isControllerNavigationEnabled();
        void startMove(ControlSlider slider);
        void remove(ControlSlider slider);
        void finishEditing();
        void unavailable(ControlSlider slider, String reason);
        void valueCommitted(ControlSlider slider);
    }
    void setSideButton(boolean present) {
        setSideRoom(present ? 40 : 0);
    }
    /** Room (dp) kept free on the right of a horizontal slider for the buttons that sit there. */
    void setSideRoom(int width) {
        hasSideButton = width > 0;
        sideRoom = width;
        invalidate();
    }
    private int dp(float value) {
        return ControlStyle.dp(getContext(), value);
    }

    private final String title;
    private final String subtitle;
    private final int fillColor;
    private final Interaction interaction;
    private final int minimum;
    private final ValueChanged listener;
    private final ValueChanged previewListener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF track = new RectF();
    private int value = 100;
    private boolean dragging;
    private boolean available = true;
    private boolean horizontal;
    private boolean mixed;
    private int mixedMain;
    private int mixedUpper;
    private String unavailableDescription = "";
    private String contextLabel = "";
    private boolean hasSideButton;
    private int sideRoom;
    private final Set<Integer> controllerAdjustmentKeys = new HashSet<>();
    private float touchStartX, touchStartY;
    private int touchStartValue;
    private boolean touchMoved, longPressTriggered, badgeCaptured, previewActive, trackGesture,
            parentScrollInterceptDisallowed;
    private Runnable longPressAction;

    ControlSlider(Context context, Interaction interaction, String title, String subtitle,
            int fillColor, int minimum, ValueChanged listener) {
        this(context, interaction, title, subtitle, fillColor, minimum, listener, null);
    }

    ControlSlider(Context context, Interaction interaction, String title, String subtitle,
            int fillColor, int minimum, ValueChanged listener, ValueChanged previewListener) {
        super(context);
        this.title = title;
        this.subtitle = subtitle;
        this.fillColor = fillColor;
        this.interaction = interaction;
        this.minimum = minimum;
        this.listener = listener;
        this.previewListener = previewListener;
        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(title + (subtitle.isEmpty() ? "" : " " + subtitle));
    }

    private long surge;
    private float energy;
    /** The sound comes back: the bar fills up from empty. */
    void surge() {
        if (!android.animation.ValueAnimator.areAnimatorsEnabled() || dragging) return;
        surge = android.os.SystemClock.uptimeMillis();
        invalidate();
    }
    /** How full the bar is drawn right now; also keeps a surge going. */
    private float shown() {
        energy = 0;
        if (surge == 0) return value / 100f;
        long elapsed = android.os.SystemClock.uptimeMillis() - surge;
        if (elapsed >= Surge.LENGTH_MS || dragging) {
            surge = 0;
            return value / 100f;
        }
        energy = Surge.strength(elapsed);
        postInvalidateOnAnimation();
        return Surge.front(elapsed, value / 100f);
    }
    interface FineChanged { void changed(float percent); }
    /** Brightness only: presses near the bottom move by fractions of a percent. */
    private FineChanged fine;
    private float exact = -1;

    void setFine(FineChanged next) { fine = next; }

    /** The exact brightness behind the whole number on the slider. */
    void setExact(float percent) {
        float next = percent > 0 && percent < BrightnessSteps.FINE_BELOW ? percent : -1;
        if (!dragging && next != exact) {
            exact = next;
            invalidate();
        }
    }

    private String percentText() { return exact > 0 ? BrightnessSteps.text(exact) : Integer.toString(value); }

    /** One press of the D-pad. */
    private void press(int direction) {
        if (fine == null) { changeValue(stepped(direction)); return; }
        float now = exact > 0 ? exact : value, next = BrightnessSteps.next(now, direction, step());
        if (next == now) return;
        Haptics.slide(this);
        value = Math.max(minimum, BrightnessSteps.whole(next));
        exact = next < BrightnessSteps.FINE_BELOW ? next : -1;
        mixed = false;
        fine.changed(next);
        invalidate();
    }

    void setValue(int next) {
        if (dragging)
            return;
        int bounded = Math.max(minimum, Math.min(100, next));
        if (value != bounded) {
            value = bounded;
            invalidate();
        }
    }

    void setHorizontal(boolean next) {
        if (horizontal != next) {
            horizontal = next;
            invalidate();
        }
    }
    void setContextLabel(String next) {
        String label = next == null ? "" : next;
        if (!label.equals(contextLabel)) {
            contextLabel = label;
            invalidate();
        }
    }
    void restoreDescription() {
        setContentDescription(title + (subtitle.isEmpty() ? "" : " " + subtitle));
    }

    void setMixedValues(int mainValue, int upperValue) {
        if (dragging)
            return;
        int boundedMain = Math.max(0, Math.min(100, mainValue));
        int boundedUpper = Math.max(0, Math.min(100, upperValue));
        boolean nextMixed = boundedMain != boundedUpper;
        if (mixed != nextMixed || mixedMain != boundedMain || mixedUpper != boundedUpper) {
            mixed = nextMixed;
            mixedMain = boundedMain;
            mixedUpper = boundedUpper;
            invalidate();
        }
    }

    void setAvailable(boolean next, String explanation) {
        available = next;
        unavailableDescription = ControlStyle.label(explanation, "Control unavailable");
        // Keep a tap target so an unavailable control explains what is missing.
        setEnabled(true);
        if (!next && (dragging || parentScrollInterceptDisallowed)) {
            dragging = false;
            releaseParentScrollInterception();
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float fontScale = Math.max(
                .85f, Math.min(1.15f, getResources().getDisplayMetrics().scaledDensity / density))
                * ControlStyle.FONT_SCALE;
        float width = getWidth() / density, height = getHeight() / density;
        canvas.save();
        canvas.scale(density, density);
        paint.setStyle(Paint.Style.FILL);
        if (horizontal)
            drawHorizontal(canvas, width, height, fontScale);
        else
            drawVertical(canvas, width, height, fontScale);
        canvas.restore();
    }

    /** Sets a colour scaled by an extra alpha, keeping any transparency the colour already has. */
    private void tint(int color, int alpha) {
        paint.setColor(color);
        paint.setAlpha(Color.alpha(color) * Math.max(0, Math.min(255, alpha)) / 255);
    }

    private int accent;

    /** Rainbow themes (Super EU): this slider's own button colour for its lit dots; 0 = theme colour. */
    void setAccent(int colour) {
        if (accent == colour)
            return;
        accent = colour;
        invalidate();
    }

    /** Lit dots follow the theme's active colour (or the slider's rainbow colour). */
    private int fillColor() {
        return accent != 0 ? accent : ControlStyle.INVERSE;
    }

    /*
     * Nothing-style dot-matrix track: the slider is a grid of round dots that light up as it
     * fills. The dot on the leading edge fades in by the remaining fraction, so dragging still
     * moves smoothly between whole dots.
     */
    private void drawDotGrid(Canvas canvas, RectF area, int columns, int rows, boolean vertical,
            float fraction, boolean lit, int alpha) {
        if (columns <= 0 || rows <= 0)
            return;
        float pitchX = area.width() / columns, pitchY = area.height() / rows;
        float radius = Math.max(.9f, Math.min(pitchX, pitchY) * .3f);
        int steps = vertical ? rows : columns;
        float filled = Math.max(0f, Math.min(1f, fraction)) * steps;
        int on = fillColor(), off = ControlStyle.dotOff();
        paint.setStyle(Paint.Style.FILL);
        for (int column = 0; column < columns; column++) {
            float cx = area.left + pitchX * (column + .5f);
            for (int row = 0; row < rows; row++) {
                float cy = area.top + pitchY * (row + .5f);
                int step = vertical ? rows - 1 - row : column;
                int color = off;
                if (lit) {
                    if (step + 1 <= filled)
                        color = on;
                    else if (step < filled)
                        color = ThemePalette.blend(off, on, filled - step);
                }
                tint(color, alpha);
                canvas.drawCircle(cx, cy, radius, paint);
            }
        }
        paint.setAlpha(255);
    }

    /** Glyph drawn inside pill sliders, the way the RG DDS panel marks brightness and sound. */
    static final int GLYPH_NONE = 0, GLYPH_SUN = 1, GLYPH_SPEAKER = 2;
    private int glyph = GLYPH_NONE;

    void setGlyph(int kind) {
        glyph = kind;
        invalidate();
    }

    private void drawVertical(Canvas canvas, float width, float height, float fontScale) {
        paint.setTypeface(MEDIUM);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(11 * fontScale);
        paint.setColor(TEXT);
        // Title and value sit on the column's centre line; the side button (mute / screen off)
        // lives in the bottom-right corner in this layout, clear of both.
        float labelCenter = width / 2;
        canvas.drawText(fit(title, width - 8), labelCenter, 19, paint);
        if (!subtitle.isEmpty()) {
            paint.setTypeface(REGULAR);
            paint.setTextSize(10 * fontScale);
            paint.setColor(MUTED);
            canvas.drawText(fit(subtitle, width - 8), labelCenter, 32, paint);
        }
        String style = ControlStyle.sliderStyle();
        // Pills stay capsule-shaped even in short cards: never wider than ~55% of their height.
        // Tracks fill most of the column so the slider reads as the widget, not a sliver in it.
        float trackWidth = ControlStyle.SLIDER_PILL.equals(style)
                ? Math.max(28, Math.min(Math.min(64, width * .58f), (height - 35 - 43) * .6f))
                : Math.max(30, Math.min(64, width * .58f));
        track.set((width - trackWidth) / 2, 43, (width + trackWidth) / 2,
                height - 35);
        float fraction = shown();
        int alpha = available ? 255 : 110;
        switch (style) {
            case ControlStyle.SLIDER_LINE:
                drawLine(canvas, track, true, fraction, available && value > 0, alpha);
                break;
            case ControlStyle.SLIDER_PILL:
                drawPill(canvas, track, true, fraction, available, alpha);
                break;
            case ControlStyle.SLIDER_GLYPH:
                drawGlyphBar(canvas, new RectF(track.centerX() - Math.min(12, track.width() / 2), track.top,
                        track.centerX() + Math.min(12, track.width() / 2), track.bottom), true, fraction,
                        available && value > 0, alpha);
                break;
            case ControlStyle.SLIDER_ASCII:
                drawAscii(canvas, track, true, fraction, available && value > 0, alpha, fontScale);
                break;
            default: {
                int columns = Math.max(4, Math.min(7, Math.round(trackWidth / 9f)));
                float pitch = track.width() / columns;
                int rows = Math.max(1, (int) Math.floor(track.height() / pitch));
                RectF grid = new RectF(track.left, track.bottom - rows * pitch, track.right,
                        track.bottom);
                drawDotGrid(canvas, grid, columns, rows, true, fraction, available && value > 0,
                        alpha);
            }
        }
        paint.setTextAlign(Paint.Align.CENTER);
        boolean glyphLook = ControlStyle.SLIDER_GLYPH.equals(style);
        paint.setTypeface(available ? (glyphLook ? ControlStyle.VALUE : ControlStyle.dot(getContext())) : MEDIUM);
        paint.setColor(available ? TEXT : MUTED);
        if (available) {
            paint.setTextSize((mixed ? 11.5f : glyphLook ? 13.5f : 15.5f) * fontScale);
            String shown = mixed ? mixedMain + "/" + mixedUpper + "%" : percentText() + "%";
            float half = paint.measureText(shown) / 2, centre = width / 2;
            if (hasSideButton)
                centre = Math.min(centre, width - 34 - half - 2);
            canvas.drawText(shown, Math.max(half + 2, centre), height - 11, paint);
        } else {
            paint.setTypeface(REGULAR);
            paint.setTextSize(9 * fontScale);
            float room = hasSideButton ? width - 44 : width - 8;
            canvas.drawText(fit(unavailableDescription, room), hasSideButton ? (width - 36) / 2 : width / 2, height - 11, paint);
        }
    }

    private void drawHorizontal(Canvas canvas, float width, float height, float fontScale) {
        float middle = height / 2;
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTypeface(MEDIUM);
        paint.setTextSize(10.5f * fontScale);
        paint.setColor(TEXT);
        canvas.drawText(title, 9, middle + (subtitle.isEmpty() ? 3 : -3), paint);
        if (!subtitle.isEmpty()) {
            paint.setTypeface(REGULAR);
            paint.setTextSize(9.5f * fontScale);
            paint.setColor(MUTED);
            canvas.drawText(subtitle, 9, middle + 9, paint);
        }
        track.set(62, middle - 12.5f, Math.max(63, width - 10 - sideRoom),
                middle + 12.5f);
        float pitch = 6.5f;
        String style = ControlStyle.sliderStyle();
        if (!available) {
            // A dim rule under the reason, so the row keeps its shape.
            int columns = Math.max(1, (int) Math.floor(track.width() / pitch));
            RectF rule = new RectF(track.left, middle + 5, track.left + columns * pitch,
                    middle + 5 + pitch);
            if (ControlStyle.SLIDER_DOTS.equals(style))
                drawDotGrid(canvas, rule, columns, 1, false, 0, false, 110);
            else
                drawLine(canvas, new RectF(track.left, middle + 6, track.right, middle + 9), false,
                        0, false, 110);
            paint.setTypeface(REGULAR);
            paint.setTextSize(9.5f * fontScale);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(MUTED);
            canvas.drawText(fit(ControlStyle.label(unavailableDescription, "No active audio"),
                                    track.width() - 4),
                    track.left + 2, middle + 1, paint);
            return;
        }
        String reading = mixed ? mixedMain + "/" + mixedUpper + "%" : percentText() + "%";
        boolean glyphLook = ControlStyle.SLIDER_GLYPH.equals(style);
        paint.setTypeface(glyphLook ? ControlStyle.VALUE : ControlStyle.dot(getContext()));
        paint.setTextSize((glyphLook ? 11.5f : 12.5f) * fontScale);
        float readingSlot = Math.max(paint.measureText("100%"), paint.measureText(reading));
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setColor(TEXT);
        canvas.drawText(reading, track.right, middle + 4.5f, paint);
        boolean labelled = !contextLabel.isEmpty();
        float gridRight = track.right - readingSlot - 8;
        float top = labelled ? middle - .5f : middle - 9.75f;
        float fraction = shown();
        boolean tall = height >= TALL;
        if (tall) {
            // A tall tile: the same slider, with every part of it stretched to the tile's height.
            RectF bars = new RectF(track.left, labelled ? 26 : 14, gridRight, height - 14);
            top = bars.top;
            drawTall(canvas, bars, style, fraction, fontScale);
        } else switch (style) {
            case ControlStyle.SLIDER_LINE:
                drawLine(canvas, new RectF(track.left, labelled ? middle + 4 : middle - 2,
                        gridRight, labelled ? middle + 8 : middle + 2), false, fraction, value > 0, 255);
                break;
            case ControlStyle.SLIDER_PILL:
                drawPill(canvas, new RectF(track.left, labelled ? middle - 1 : middle - 10,
                        gridRight, labelled ? middle + 13 : middle + 10), false, fraction, true, 255);
                break;
            case ControlStyle.SLIDER_ASCII:
                drawAscii(canvas, new RectF(track.left, labelled ? middle : middle - 7, gridRight,
                        labelled ? middle + 12 : middle + 7), false, fraction, value > 0, 255, fontScale);
                break;
            case ControlStyle.SLIDER_GLYPH:
                drawGlyphBar(canvas, new RectF(track.left, labelled ? middle + 2 : middle - 3, gridRight,
                        labelled ? middle + 8 : middle + 3), false, fraction, value > 0, 255);
                break;
            default: {
                // With an app name to show, the name sits above two rows of dots; otherwise three.
                int rows = labelled ? 2 : 3;
                float gridTop = labelled ? middle - .5f : middle - rows * pitch / 2f;
                int columns = Math.max(1, (int) Math.floor((gridRight - track.left) / pitch));
                RectF grid = new RectF(track.left, gridTop, track.left + columns * pitch,
                        gridTop + rows * pitch);
                drawDotGrid(canvas, grid, columns, rows, false, fraction, value > 0, 255);
                gridRight = grid.right;
                top = gridTop;
            }
        }
        if (labelled) {
            paint.setTypeface(REGULAR);
            paint.setTextSize(9 * fontScale);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(MUTED);
            canvas.drawText(fit(contextLabel, gridRight - track.left), track.left + 1,
                    top - 3.5f, paint);
        }
    }

    /** From this height (dp) on, a horizontal slider fills its tile instead of drawing one thin strip. */
    private static final float TALL = 74;

    private void drawTall(Canvas canvas, RectF bars, String style, float fraction, float fontScale) {
        switch (style) {
            case ControlStyle.SLIDER_LINE:
                drawLine(canvas, bars, false, fraction, value > 0, 255);
                break;
            case ControlStyle.SLIDER_PILL:
                drawPill(canvas, bars, false, fraction, true, 255);
                break;
            case ControlStyle.SLIDER_GLYPH:
                drawGlyphBar(canvas, bars, false, fraction, value > 0, 255);
                break;
            case ControlStyle.SLIDER_ASCII: {
                float line = 13 * fontScale;
                int rows = Math.max(1, (int) (bars.height() / line));
                float first = bars.centerY() - rows * line / 2;
                for (int row = 0; row < rows; row++)
                    drawAscii(canvas, new RectF(bars.left, first + row * line, bars.right, first + (row + 1) * line), false, fraction,
                            value > 0, 255, fontScale);
                break;
            }
            default: {
                float pitch = 6.5f;
                int columns = Math.max(1, (int) Math.floor(bars.width() / pitch)), rows = Math.max(1, (int) Math.floor(bars.height() / pitch));
                float first = bars.centerY() - rows * pitch / 2;
                drawDotGrid(canvas, new RectF(bars.left, first, bars.left + columns * pitch, first + rows * pitch), columns, rows, false, fraction,
                        value > 0, 255);
            }
        }
    }

    /*
     * The Glyph look: a row (or column) of small capsules, like the light strips on the back of
     * a Nothing phone. Lit capsules glow softly; the leading capsule fades in by the remaining
     * fraction so dragging stays smooth between whole capsules.
     */
    private void drawGlyphBar(Canvas canvas, RectF area, boolean vertical, float fraction, boolean lit,
            int alpha) {
        float length = vertical ? area.height() : area.width();
        float thickness = vertical ? area.width() : area.height();
        // Horizontal: short strips along the track. Vertical: a stack of short bars, like a level meter.
        // Tall tiles keep the strips' width and spacing and only make them longer.
        float strip = vertical ? thickness : Math.min(thickness, 6f);
        float gap = vertical ? 3f : Math.max(3f, strip * .55f);
        float pitch = vertical ? Math.max(9f, thickness * .42f) : Math.max(strip * 3.4f, 14f);
        int count = Math.max(4, (int) Math.floor((length + gap) / pitch));
        float segment = (length - gap * (count - 1)) / count;
        float filled = Math.max(0f, Math.min(1f, fraction)) * count;
        int on = fillColor(), off = ControlStyle.dotOff();
        float radius = Math.min(segment, thickness) / 2f;
        float glowSize = vertical ? Math.min(segment, thickness) : strip;
        RectF capsule = new RectF();
        for (int i = 0; i < count; i++) {
            float start = i * (segment + gap);
            if (vertical)
                capsule.set(area.left, area.bottom - start - segment, area.right, area.bottom - start);
            else
                capsule.set(area.left + start, area.top, area.left + start + segment, area.bottom);
            int color = off;
            float glow = 0f;
            if (lit) {
                if (i + 1 <= filled) {
                    color = on;
                    glow = 1f;
                } else if (i < filled) {
                    glow = filled - i;
                    color = ThemePalette.blend(off, on, glow);
                }
            }
            if (energy > 0 && glow > 0f) {
                // Thin strips swell to about twice their height, tall ones only a little.
                float swell = Surge.swell((i + .5f) / count, fraction, energy), more = swell * Math.min(3.5f, thickness * .5f);
                if (vertical) capsule.inset(-more * .6f, -gap * .3f * swell);
                else capsule.inset(-gap * .3f * swell, -more);
            }
            tint(color, alpha);
            if (glow > 0f)
                paint.setShadowLayer(glowSize * .9f, 0, 0,
                        ControlStyle.withAlpha(on, Math.round(150 * glow * alpha / 255f)));
            float round = energy > 0 ? Math.min(capsule.width(), capsule.height()) / 2f : radius;
            canvas.drawRoundRect(capsule, round, round, paint);
            paint.clearShadowLayer();
        }
        if (energy > 0 && lit) {
            float place = fraction * length;
            SoftGlow.draw(canvas, vertical ? area.centerX() : area.left + place, vertical ? area.bottom - place : area.centerY(),
                    vertical ? 34 : 46, vertical ? 46 : 26, on, (ControlStyle.light() ? .18f : .42f) * energy);
        }
        paint.setAlpha(255);
    }

    /** Clean line: a thin track, the filled part in the active colour, and a round knob. */
    private void drawLine(Canvas canvas, RectF area, boolean vertical, float fraction, boolean lit,
            int alpha) {
        float thickness = 4f, knob = 7.5f;
        paint.setStyle(Paint.Style.FILL);
        RectF line = vertical
                ? new RectF(area.centerX() - thickness / 2, area.top + knob, area.centerX() + thickness / 2,
                        area.bottom - knob)
                : new RectF(area.left + knob, area.centerY() - thickness / 2, area.right - knob,
                        area.centerY() + thickness / 2);
        tint(ControlStyle.dotOff(), alpha);
        canvas.drawRoundRect(line, thickness, thickness, paint);
        float f = Math.max(0f, Math.min(1f, fraction));
        RectF filled = vertical
                ? new RectF(line.left, line.bottom - line.height() * f, line.right, line.bottom)
                : new RectF(line.left, line.top, line.left + line.width() * f, line.bottom);
        if (lit) {
            tint(fillColor(), alpha);
            canvas.drawRoundRect(filled, thickness, thickness, paint);
        }
        float kx = vertical ? line.centerX() : filled.right, ky = vertical ? filled.top : line.centerY();
        if (alpha >= 255 || lit) { // no knob on an unavailable slider
            tint(lit ? fillColor() : ControlStyle.dotOff(), alpha);
            if (!vertical && area.height() > 40) // a tall tile gets a tall handle
                canvas.drawRoundRect(kx - knob * .6f, area.top, kx + knob * .6f, area.bottom, knob * .6f, knob * .6f, paint);
            else
                canvas.drawCircle(kx, ky, knob, paint);
        }
        paint.setAlpha(255);
    }

    /** RG DDS-style pill: a frosted capsule filled from the bottom (or left) with a glyph inside. */
    private void drawPill(Canvas canvas, RectF area, boolean vertical, float fraction,
            boolean enabled, int alpha) {
        float radius = Math.min(area.width(), area.height()) / 2f;
        if (!vertical)
            radius = Math.min(radius, 22f);
        paint.setStyle(Paint.Style.FILL);
        tint(ControlStyle.RAISED, alpha);
        canvas.drawRoundRect(area, radius, radius, paint);
        float f = Math.max(0f, Math.min(1f, fraction));
        RectF fill = vertical ? new RectF(area.left, area.bottom - area.height() * f, area.right, area.bottom)
                : new RectF(area.left, area.top, area.left + area.width() * f, area.bottom);
        if (enabled && f > 0) {
            canvas.save();
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(area, radius, radius, android.graphics.Path.Direction.CW);
            canvas.clipPath(clip);
            tint(fillColor(), alpha);
            canvas.drawRect(fill, paint);
            canvas.restore();
        }
        if (glyph == GLYPH_NONE)
            return;
        float size = vertical ? Math.min(area.width(), area.height()) * .5f : Math.min(26f, Math.min(area.width(), area.height()) * .56f);
        float gx = vertical ? area.centerX() : area.left + radius;
        float gy = vertical ? area.bottom - radius : area.centerY();
        // Text colour over the empty part, accent where the fill covers it, split at the fill edge.
        drawGlyph(canvas, gx, gy, size, enabled ? ControlStyle.TEXT : ControlStyle.DIM, alpha);
        if (enabled && f > 0) {
            canvas.save();
            canvas.clipRect(fill);
            drawGlyph(canvas, gx, gy, size, ControlStyle.RED, alpha);
            canvas.restore();
        }
    }

    private void drawGlyph(Canvas canvas, float cx, float cy, float size, int color, int alpha) {
        tint(color, alpha);
        if (glyph == GLYPH_SUN) {
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, size * .26f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, size * .09f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI / 4 * i;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                canvas.drawLine(cx + c * size * .38f, cy + s * size * .38f, cx + c * size * .5f,
                        cy + s * size * .5f, paint);
            }
        } else {
            paint.setStyle(Paint.Style.FILL);
            android.graphics.Path body = new android.graphics.Path();
            float u = size / 10f;
            body.moveTo(cx - 4.6f * u, cy - 1.6f * u);
            body.lineTo(cx - 2.4f * u, cy - 1.6f * u);
            body.lineTo(cx + .4f * u, cy - 4.2f * u);
            body.lineTo(cx + .4f * u, cy + 4.2f * u);
            body.lineTo(cx - 2.4f * u, cy + 1.6f * u);
            body.lineTo(cx - 4.6f * u, cy + 1.6f * u);
            body.close();
            canvas.drawPath(body, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, u * .9f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(new RectF(cx - 1.4f * u, cy - 2.6f * u, cx + 3.8f * u, cy + 2.6f * u), -50, 100,
                    false, paint);
            canvas.drawArc(new RectF(cx - 1.4f * u, cy - 4.6f * u, cx + 5.8f * u, cy + 4.6f * u), -50, 100,
                    false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
    }

    /** Text-mode slider for the ASCII theme: "[######----]" across, stacked "###" rows up. */
    private void drawAscii(Canvas canvas, RectF area, boolean vertical, float fraction, boolean lit,
            int alpha, float fontScale) {
        paint.setTypeface(ControlStyle.MONO_BOLD);
        paint.setStyle(Paint.Style.FILL);
        float f = Math.max(0f, Math.min(1f, fraction));
        if (vertical) {
            paint.setTextSize(10f * fontScale);
            paint.setTextAlign(Paint.Align.CENTER);
            float line = paint.getFontSpacing() * .82f;
            int rows = Math.max(2, (int) (area.height() / line));
            float top = area.bottom - rows * line;
            int filled = Math.round(f * (rows - 2));
            for (int r = 0; r < rows; r++) {
                String cell;
                int color;
                if (r == 0 || r == rows - 1) {
                    cell = "+---+";
                    color = ControlStyle.MUTED;
                } else {
                    boolean on = lit && rows - 2 - r < filled;
                    cell = on ? "|###|" : "|...|";
                    color = on ? fillColor() : ControlStyle.DIM;
                }
                tint(color, alpha);
                canvas.drawText(cell, area.centerX(), top + line * (r + 1) - 2, paint);
            }
        } else {
            paint.setTextSize(11f * fontScale);
            paint.setTextAlign(Paint.Align.LEFT);
            float cw = paint.measureText("#");
            int cells = Math.max(3, (int) (area.width() / cw) - 2);
            int filled = lit ? Math.round(f * cells) : 0;
            float baseline = area.centerY() + paint.getTextSize() * .35f;
            float x = area.left;
            tint(ControlStyle.MUTED, alpha);
            canvas.drawText("[", x, baseline, paint);
            x += cw;
            StringBuilder on = new StringBuilder(), off = new StringBuilder();
            for (int i = 0; i < cells; i++)
                (i < filled ? on : off).append(i < filled ? '#' : '-');
            tint(fillColor(), alpha);
            canvas.drawText(on.toString(), x, baseline, paint);
            x += cw * on.length();
            tint(ControlStyle.DIM, alpha);
            canvas.drawText(off.toString(), x, baseline, paint);
            x += cw * off.length();
            tint(ControlStyle.MUTED, alpha);
            canvas.drawText("]", x, baseline, paint);
        }
        paint.setAlpha(255);
    }

    private String fit(String text, float width) {
        if (text == null || width <= 0)
            return "";
        if (paint.measureText(text) <= width)
            return text;
        int count = paint.breakText(text, true, Math.max(0, width - paint.measureText("…")), null);
        if (count > 0 && Character.isHighSurrogate(text.charAt(count - 1)))
            count--;
        return count == 0 ? "" : text.substring(0, count) + "…";
    }

    private boolean sliderTouchZone(float x, float y) {
        float density = getResources().getDisplayMetrics().density, px = x / density,
              py = y / density;
        if (horizontal) {
            float inset = Math.min(10, track.left);
            return px >= track.left - inset && px <= track.right + 10;
        }
        return px >= track.left - 8 && px <= track.right + 8 && py >= track.top - 8
                && py <= track.bottom + 8;
    }

    private void setParentScrollInterception(boolean disallow) {
        if (parentScrollInterceptDisallowed == disallow)
            return;
        ViewParent parent = getParent();
        if (parent == null) {
            parentScrollInterceptDisallowed = false;
            return;
        }
        parent.requestDisallowInterceptTouchEvent(disallow);
        parentScrollInterceptDisallowed = disallow;
    }

    private void releaseParentScrollInterception() {
        setParentScrollInterception(false);
    }

    @Override
    protected void onDetachedFromWindow() {
        releaseParentScrollInterception();
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                releaseParentScrollInterception();
                if (interaction.isEditing()
                        && ControlLogic.inRemoveBadge(event.getX(), event.getY(), getWidth(),
                                getHeight(), dp(REMOVE_BADGE_TARGET_DP))) {
                    badgeCaptured = true;
                    return true;
                }
                badgeCaptured = false;
                touchStartX = event.getX();
                touchStartY = event.getY();
                touchStartValue = value;
                touchMoved = false;
                longPressTriggered = false;
                previewActive = false;
                trackGesture = sliderTouchZone(event.getX(), event.getY());
                setParentScrollInterception(!interaction.isEditing() && available && trackGesture);
                longPressAction = null;
                if (interaction.isEditing()) {
                    longPressAction = () -> {
                        if (!touchMoved) {
                            longPressTriggered = true;
                            dragging = false;
                            interaction.startMove(this);
                        }
                    };
                    postDelayed(longPressAction, ViewConfiguration.getLongPressTimeout());
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (badgeCaptured)
                    return true;
                if (!touchMoved
                        && Math.hypot(event.getX() - touchStartX, event.getY() - touchStartY)
                                > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                    touchMoved = true;
                    if (longPressAction != null)
                        removeCallbacks(longPressAction);
                }
                if (interaction.isEditing()) {
                    releaseParentScrollInterception();
                    return true;
                }
                if (available && trackGesture && touchMoved) {
                    dragging = true;
                    setParentScrollInterception(true);
                    updateFromTouch(event.getX(), event.getY(), true);
                }
                return true;
            case MotionEvent.ACTION_UP:
                releaseParentScrollInterception();
                if (badgeCaptured) {
                    boolean remove = ControlLogic.shouldRemoveBadge(true,
                            ControlLogic.inRemoveBadge(event.getX(), event.getY(), getWidth(),
                                    getHeight(), dp(REMOVE_BADGE_TARGET_DP)));
                    badgeCaptured = false;
                    if (remove) {
                        interaction.remove(this);
                    }
                    return true;
                }
                if (longPressAction != null)
                    removeCallbacks(longPressAction);
                if (interaction.isEditing()) {
                    if (!longPressTriggered)
                        interaction.finishEditing();
                    return true;
                }
                if (longPressTriggered)
                    return true;
                if (!trackGesture)
                    return true;
                if (!available) {
                    interaction.unavailable(this, unavailableDescription);
                    return true;
                }
                dragging = false;
                updateFromTouch(event.getX(), event.getY(), false);
                interaction.valueCommitted(this);
                performClick();
                sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
                return true;
            case MotionEvent.ACTION_CANCEL:
                releaseParentScrollInterception();
                badgeCaptured = false;
                if (longPressAction != null)
                    removeCallbacks(longPressAction);
                if (previewActive) {
                    value = touchStartValue;
                    mixed = false;
                    listener.changed(value);
                    previewActive = false;
                    invalidate();
                }
                dragging = false;
                trackGesture = false;
                touchMoved = false;
                longPressTriggered = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void updateFromTouch(float x, float y) {
        updateFromTouch(x, y, false);
    }

    private void updateFromTouch(float x, float y, boolean preview) {
        if (track.height() <= 0 || track.width() <= 0)
            return;
        float density = getResources().getDisplayMetrics().density;
        float fraction = horizontal ? (x / density - track.left) / track.width()
                                    : 1 - (y / density - track.top) / track.height();
        changeValue(Math.round(100 * fraction), preview);
    }

    private void changeValue(int next) {
        changeValue(next, false);
    }

    private void changeValue(int next, boolean preview) {
        int bounded = Math.max(minimum, Math.min(100, next));
        if (bounded == value && !mixed) {
            if (!preview && previewListener != null && previewActive) {
                listener.changed(value);
                previewActive = false;
            }
            return;
        }
        if (bounded / 5 != value / 5)
            Haptics.slide(this);
        value = bounded;
        exact = -1;
        mixed = false;
        if (preview && previewListener != null) {
            previewActive = true;
            previewListener.changed(value);
        } else {
            listener.changed(value);
            previewActive = false;
        }
        invalidate();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    static final String BRIGHTNESS_STEP = "brightnessStep", VOLUME_STEP = "volumeStep";

    /** D-pad increment: Settings → Display (brightness) or Settings → Audio (volume), 5% by default. */
    int step() {
        boolean brightness = subtitle != null && subtitle.startsWith("screen");
        return Math.max(1, Math.min(25, getContext().getSharedPreferences("ui", Context.MODE_PRIVATE)
                .getInt(brightness ? BRIGHTNESS_STEP : VOLUME_STEP, 5)));
    }

    /**
     * The value one press away. Master volume moves in Android's whole levels, from the level it
     * is on now, so every press moves exactly as far as the volume hotkeys do.
     */
    int stepped(int direction) {
        if ("volume".equals(subtitle)) {
            android.media.AudioManager audio = (android.media.AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            if (audio != null && FineVolume.active(getContext()))
                return VolumeStepPolicy.fineStep(value, direction, step());
            if (audio != null) {
                int max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                int min = audio.getStreamMinVolume(android.media.AudioManager.STREAM_MUSIC);
                int level = VolumeStepPolicy.indexForPercent(value, min, max);
                return VolumeStepPolicy.percentForIndex(level + direction * VolumeStepPolicy.levelsForStep(step(), min, max), min, max);
            }
        }
        return value + direction * step();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (interaction.isControllerNavigationEnabled()) {
            // With a controller the D-pad moves between controls; holding A turns it into the
            // slider's own up/down (and left/right) keys.
            int direction = 0;
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_LEFT)
                direction = -1;
            else if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
                direction = 1;
            if (direction != 0) {
                controllerAdjustmentKeys.add(keyCode);
                if (available)
                    press(direction);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MOVE_HOME || keyCode == KeyEvent.KEYCODE_MOVE_END) {
                controllerAdjustmentKeys.add(keyCode);
                if (available)
                    changeValue(keyCode == KeyEvent.KEYCODE_MOVE_HOME ? minimum : 100);
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }
        if (available) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                press(1);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                press(-1);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MOVE_HOME) {
                changeValue(minimum);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MOVE_END) {
                changeValue(100);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (interaction.isControllerNavigationEnabled() && controllerAdjustmentKeys.remove(keyCode))
            return true;
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setEnabled(available);
        String reading = mixed
                ? "mixed, main " + mixedMain + " percent, external " + mixedUpper + " percent"
                : value + " percent";
        info.setContentDescription(available
                        ? title + (subtitle.isEmpty() ? "" : " " + subtitle) + ", " + reading
                        : unavailableDescription);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, minimum, 100, value));
        if (available) {
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (available) {
            if (action == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()
                    && arguments != null) {
                float progress = arguments.getFloat(
                        AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, value);
                if (Float.isNaN(progress) || Float.isInfinite(progress))
                    return false;
                changeValue(Math.round(progress));
                return true;
            }
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
                press(1);
                return true;
            }
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                press(-1);
                return true;
            }
        }
        return super.performAccessibilityAction(action, arguments);
    }
}
