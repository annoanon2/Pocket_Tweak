package dev.nova.deck;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * A small themed sheet shown over the dashboard (performance profiles, volume mixer…): dot-matrix
 * title, rounded card in the theme's colours, click sounds and haptics like the dashboard.
 */
final class DashSheet {
    final Context context;
    final LinearLayout body;
    final AlertDialog dialog;

    DashSheet(Context context, String title) {
        this.context = context;
        FeedbackFrame root = new FeedbackFrame(context);
        GradientDrawable card = new GradientDrawable();
        card.setColor(ThemePalette.blend(ControlStyle.palette().background, ControlStyle.palette().surface, .25f) | 0xff000000);
        card.setCornerRadius(dp(26));
        card.setStroke(Math.max(1, dp(1)), ControlStyle.OUTLINE);
        root.setBackground(card);
        ScrollView scroll = new ScrollView(context);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(22), dp(18), dp(22), dp(18));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -2));
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setAllCaps(true);
        heading.setTextSize(19);
        heading.setLetterSpacing(.04f);
        heading.setTextColor(ControlStyle.TEXT);
        heading.setTypeface(ControlStyle.dot(context));
        heading.setPadding(0, 0, 0, dp(10));
        body.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        dialog = new AlertDialog.Builder(context).setView(root).create();
        UiFeedback.installFocusSounds(root);
    }

    int dp(float value) {
        return ControlStyle.dp(context, value);
    }

    TextView note(String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(12.5f);
        view.setTextColor(ControlStyle.MUTED);
        view.setTypeface(ControlStyle.REGULAR);
        view.setPadding(0, dp(6), 0, dp(6));
        body.addView(view, new LinearLayout.LayoutParams(-1, -2));
        return view;
    }

    /** A full-width pill row; selected rows are filled. */
    TextView option(String label, boolean selected, boolean enabled, View.OnClickListener click) {
        TextView row = new TextView(context);
        row.setText(label);
        row.setTextSize(15);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), 0, dp(18), 0);
        row.setTypeface(ControlStyle.MEDIUM);
        row.setTextColor(selected ? ControlStyle.ON_INVERSE : ControlStyle.TEXT);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(24));
        shape.setColor(selected ? ControlStyle.INVERSE : ControlStyle.SURFACE | 0xff000000);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()), shape, null));
        row.setFocusable(enabled);
        row.setClickable(enabled);
        row.setEnabled(enabled);
        row.setAlpha(enabled ? 1f : .38f);
        if (enabled && click != null)
            row.setOnClickListener(click);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(50));
        params.topMargin = dp(6);
        body.addView(row, params);
        return row;
    }

    /** A row of equally wide pills that are each on or off, {@code across} per row. */
    void toggles(String[] labels, boolean[] on, int across, java.util.function.IntConsumer click) {
        LinearLayout row = pills(labels, -1, null, click);
        for (int i = 0; i < labels.length; i++) {
            TextView pill = (TextView) row.getChildAt(i);
            pill.setTextSize(13);
            pill.setMaxLines(2);
            pill.setPadding(dp(8), 0, dp(8), 0);
            pill.setContentDescription((on[i] ? "On the dashboard, " : "Not on the dashboard, ") + labels[i]);
            if (!on[i]) continue;
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(24));
            shape.setColor(ControlStyle.INVERSE);
            pill.setTextColor(ControlStyle.ON_INVERSE);
            pill.setBackground(new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()), shape, null));
        }
        for (int i = labels.length; i < across; i++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, 1, 1);
            params.leftMargin = dp(8);
            row.addView(new View(context), params);
        }
    }

    /** Pills side by side (Small | Large, Narrower | Wider); each is tagged with its label. */
    LinearLayout pills(String[] labels, int selected, boolean[] enabled, java.util.function.IntConsumer click) {
        LinearLayout row = new LinearLayout(context);
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            boolean on = enabled == null || enabled[i];
            TextView pill = new TextView(context);
            pill.setText(labels[i]);
            pill.setTag(labels[i]);
            pill.setTextSize(15);
            pill.setGravity(Gravity.CENTER);
            pill.setTypeface(ControlStyle.MEDIUM);
            pill.setTextColor(i == selected ? ControlStyle.ON_INVERSE : ControlStyle.TEXT);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(24));
            shape.setColor(i == selected ? ControlStyle.INVERSE : ControlStyle.SURFACE | 0xff000000);
            pill.setBackground(new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()), shape, null));
            pill.setFocusable(on);
            pill.setClickable(on);
            pill.setEnabled(on);
            pill.setAlpha(on ? 1f : .38f);
            if (on)
                pill.setOnClickListener(v -> click.accept(index));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(50), 1);
            if (i > 0)
                params.leftMargin = dp(8);
            row.addView(pill, params);
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6);
        body.addView(row, params);
        return row;
    }

    /** Root that gives every tap and A press inside the sheet a click sound and haptic. */
    static final class FeedbackFrame extends FrameLayout {
        FeedbackFrame(Context context) {
            super(context);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            UiFeedback.touch(this, event);
            return super.dispatchTouchEvent(event);
        }

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            int key = event.getKeyCode();
            if (DashboardInputPolicy.strayButton(key) && !DashboardInputPolicy.recordingShortcut())
                return true;
            UiFeedback.key(this, event);
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()
                    && (key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER)) {
                View focused = findFocus();
                if (focused != null && focused.isClickable())
                    UiFeedback.pressed(focused);
            }
            return super.dispatchKeyEvent(event);
        }
    }

    static void transparentWindow(AlertDialog dialog) {
        if (dialog.getWindow() != null)
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0));
    }

    static ViewGroup.LayoutParams wrap() {
        return new ViewGroup.LayoutParams(-1, -2);
    }
}
