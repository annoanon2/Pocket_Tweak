package dev.nova.deck;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Locale;

/** Small building blocks for settings pages: pill choices and dotted value sliders. */
final class SettingsKit {
    private SettingsKit() {}

    interface IntChoice {
        void picked(int index);
    }

    interface SliderListener {
        /** Called while dragging (done=false) and once when the finger or key lets go (done=true). */
        void changed(int value, boolean done);
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static TextView label(Context context, String text, float size, int color) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    static TextView note(LinearLayout parent, String text) {
        TextView view = label(parent.getContext(), text, 12, ControlStyle.MUTED);
        view.setPadding(0, dp(parent.getContext(), 2), 0, dp(parent.getContext(), 8));
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    /** A title with a row of pill buttons; exactly one is selected. */
    static LinearLayout choice(LinearLayout parent, String title, String[] options, int selected,
            IntChoice listener) {
        Context context = parent.getContext();
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(0, dp(context, 4), 0, dp(context, 6));
        if (title != null && !title.isEmpty())
            group.addView(label(context, title, 14, ControlStyle.TEXT),
                    new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(context, 44));
        rowParams.topMargin = dp(context, 6);
        group.addView(row, rowParams);
        Button[] buttons = new Button[options.length];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            Button button = new Button(context);
            button.setAllCaps(false);
            button.setText(options[i]);
            button.setTextSize(13);
            button.setStateListAnimator(null);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setPadding(dp(context, 6), 0, dp(context, 6), 0);
            buttons[i] = button;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
            if (i > 0)
                params.leftMargin = dp(context, 6);
            row.addView(button, params);
            button.setOnClickListener(v -> {
                paintChoices(buttons, index);
                listener.picked(index);
            });
        }
        paintChoices(buttons, selected);
        parent.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return group;
    }

    private static void paintChoices(Button[] buttons, int selected) {
        for (int i = 0; i < buttons.length; i++) {
            boolean on = i == selected;
            Context context = buttons[i].getContext();
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(context, 22));
            // Super EU: the picked pill takes its own button colour.
            int fill = ControlStyle.palette().rainbowAt(i, ControlStyle.INVERSE);
            shape.setColor(on ? fill : ControlStyle.ELEVATED);
            buttons[i].setBackground(new RippleDrawable(
                    ColorStateList.valueOf(ControlStyle.rippleTint()), shape, null));
            int ink = ControlStyle.palette().hasRainbow() ? (ThemePalette.luminance(fill) > .45 ? 0xff000000 : 0xffffffff)
                    : ControlStyle.ON_INVERSE;
            buttons[i].setTextColor(on ? ink : ControlStyle.TEXT);
            buttons[i].setSelected(on);
        }
    }

    /** A titled dotted slider with a live reading, for values such as volume or transparency. */
    static DotSlider slider(LinearLayout parent, String title, int min, int max, int value,
            String unit, SliderListener listener) {
        Context context = parent.getContext();
        LinearLayout group = new LinearLayout(context);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setPadding(0, dp(context, 4), 0, dp(context, 4));
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(label(context, title, 14, ControlStyle.TEXT),
                new LinearLayout.LayoutParams(0, -2, 1));
        TextView reading = label(context, "", 13, ControlStyle.TEXT);
        reading.setTypeface(ControlStyle.dot(context));
        header.addView(reading, new LinearLayout.LayoutParams(-2, -2));
        group.addView(header, new LinearLayout.LayoutParams(-1, -2));
        DotSlider slider = new DotSlider(context, title, min, max, value, unit);
        slider.reading = reading;
        slider.listener = listener;
        slider.updateReading();
        group.addView(slider, new LinearLayout.LayoutParams(-1, dp(context, 40)));
        parent.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return slider;
    }

    /** Horizontal dot row that lights up to the value, in the dashboard's dotted style. */
    static final class DotSlider extends View {
        final int min, max;
        final String name, unit;
        int value, committed = Integer.MIN_VALUE;
        /** Increment for the D-pad and for snapping a drag (1 by default). */
        int step = 1;
        TextView reading;
        SliderListener listener;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        DotSlider(Context context, String name, int min, int max, int value, String unit) {
            super(context);
            this.name = name;
            this.min = min;
            this.max = Math.max(min + 1, max);
            this.unit = unit == null ? "" : unit;
            this.value = clamp(value);
            setFocusable(true);
            setClickable(true);
            setContentDescription(name);
        }

        private int clamp(int v) {
            return Math.max(min, Math.min(max, v));
        }

        private int snap(int v) {
            if (step <= 1)
                return clamp(v);
            return clamp(min + Math.round((v - min) / (float) step) * step);
        }

        void setValue(int next) {
            value = clamp(next);
            updateReading();
            invalidate();
        }

        void updateReading() {
            if (reading != null)
                reading.setText(String.format(Locale.US, "%d%s", value, unit));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            // Same look as the dashboard's sliders: dots, line, pill or ASCII (Settings → Appearance).
            float d = getResources().getDisplayMetrics().density;
            float left = 10 * d, right = getWidth() - 10 * d, cy = getHeight() / 2f;
            float fraction = (value - min) / (float) (max - min);
            float x = left + (right - left) * fraction;
            String style = ControlStyle.sliderStyle();
            paint.setStyle(Paint.Style.FILL);
            if (ControlStyle.SLIDER_ASCII.equals(style)) {
                paint.setTypeface(ControlStyle.MONO_BOLD);
                paint.setTextSize(15 * d);
                float cell = paint.measureText("#");
                int cells = Math.max(6, (int) ((right - left) / cell) - 2);
                int lit = Math.round(fraction * cells);
                StringBuilder bar = new StringBuilder("[");
                for (int i = 0; i < cells; i++) bar.append(i < lit ? '#' : '-');
                bar.append(']');
                paint.setColor(ControlStyle.TEXT);
                canvas.drawText(bar.toString(), left, cy + 5 * d, paint);
            } else if (ControlStyle.SLIDER_LINE.equals(style)) {
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(3 * d);
                paint.setColor(ControlStyle.dotOff());
                canvas.drawLine(left, cy, right, cy, paint);
                paint.setColor(ControlStyle.INVERSE);
                canvas.drawLine(left, cy, Math.max(left, x), cy, paint);
                canvas.drawCircle(x, cy, 8 * d, paint);
            } else if (ControlStyle.SLIDER_GLYPH.equals(style)) {
                // Glowing capsules, like the dashboard's sliders.
                float h = 8 * d, gap = 4 * d;
                int count = Math.max(8, (int) ((right - left + gap) / (14 * d)));
                float seg = (right - left - gap * (count - 1)) / count, lit = fraction * count;
                for (int i = 0; i < count; i++) {
                    float a = left + i * (seg + gap);
                    boolean on = i < lit;
                    paint.setColor(on ? ControlStyle.INVERSE : ControlStyle.dotOff());
                    if (on) paint.setShadowLayer(7 * d, 0, 0, ControlStyle.withAlpha(ControlStyle.INVERSE, 140));
                    canvas.drawRoundRect(a, cy - h / 2, a + seg, cy + h / 2, h / 2, h / 2, paint);
                    paint.clearShadowLayer();
                }
            } else if (ControlStyle.SLIDER_PILL.equals(style)) {
                float h = 22 * d, r = h / 2f;
                paint.setColor(ControlStyle.dotOff());
                canvas.drawRoundRect(left, cy - r, right, cy + r, r, r, paint);
                paint.setColor(ControlStyle.INVERSE);
                canvas.drawRoundRect(left, cy - r, Math.max(left + h, x + r), cy + r, r, r, paint);
            } else {
                int dots = Math.max(8, (int) ((right - left) / (7 * d)));
                float step = (right - left) / (dots - 1);
                float lit = fraction * (dots - 1);
                for (int i = 0; i < dots; i++) {
                    int color = i <= lit ? ControlStyle.INVERSE
                            : i - 1 < lit ? ThemePalette.blend(ControlStyle.dotOff(), ControlStyle.INVERSE, lit - (i - 1))
                            : ControlStyle.dotOff();
                    paint.setColor(color);
                    canvas.drawCircle(left + step * i, cy, 2.6f * d, paint);
                }
                paint.setColor(ControlStyle.INVERSE);
                canvas.drawCircle(x, cy, 7 * d, paint);
            }
            if (isFocused()) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * d);
                paint.setColor(ControlStyle.RED);
                if (ControlStyle.SLIDER_PILL.equals(style) || ControlStyle.SLIDER_ASCII.equals(style)
                        || ControlStyle.SLIDER_GLYPH.equals(style))
                    canvas.drawRoundRect(left - 4 * d, cy - 15 * d, right + 4 * d, cy + 15 * d, 15 * d, 15 * d, paint);
                else
                    canvas.drawCircle(x, cy, 11 * d, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        /** Haptic tick and a light click as the value moves by a step. */
        private void stepFeedback(int previous) {
            if (previous == value)
                return;
            Haptics.tick(this);
            UiSounds.navigate(getContext());
        }

        private void fromX(float x, boolean done) {
            float d = getResources().getDisplayMetrics().density;
            float left = 10 * d, right = getWidth() - 10 * d;
            float fraction = Math.max(0f, Math.min(1f, (x - left) / (right - left)));
            int next = snap(Math.round(min + fraction * (max - min)));
            boolean changed = next != value;
            int previous = value;
            value = next;
            stepFeedback(previous);
            updateReading();
            invalidate();
            if (done)
                committed = value;
            if (listener != null && (changed || done))
                listener.changed(value, done);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (getParent() != null)
                        getParent().requestDisallowInterceptTouchEvent(true);
                    fromX(event.getX(), false);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    fromX(event.getX(), false);
                    return true;
                case MotionEvent.ACTION_UP:
                    if (getParent() != null)
                        getParent().requestDisallowInterceptTouchEvent(false);
                    fromX(event.getX(), true);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    // Also sent when the page is rebuilt under the finger: never commit twice.
                    if (getParent() != null)
                        getParent().requestDisallowInterceptTouchEvent(false);
                    if (listener != null && isAttachedToWindow() && value != committed)
                        listener.changed(value, true);
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                // One step per press (1 for percentages); held keys repeat.
                int previous = value;
                setValue(value + (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? step : -step));
                stepFeedback(previous);
                if (listener != null && previous != value) {
                    committed = value;
                    listener.changed(value, true);
                }
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        @Override
        protected void onFocusChanged(boolean focused, int direction, Rect previous) {
            super.onFocusChanged(focused, direction, previous);
            invalidate();
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.SeekBar");
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, min, max, value));
        }
    }
}
