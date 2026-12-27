package dev.nova.deck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The floating pairing keypad as a low, wide strip: the keys left and right for both thumbs, the
 * code in the middle, and Android's own code still readable underneath. The port is known already,
 * so the sixth digit pairs by itself.
 */
final class PairingStrip extends LinearLayout implements PairingPad {
    static final int WIDTH = 500, HEIGHT = 104;

    private final PairingCodePanel.Host host;
    private final StringBuilder code = new StringBuilder(6);
    private final Digits digits;
    private final TextView message;
    private boolean working;
    private float lastX, lastY;

    PairingStrip(Context context, PairingCodePanel.Host host) {
        super(context);
        this.host = host;
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(12), dp(10), dp(8), dp(10));
        setBackground(round(ControlStyle.BACKGROUND, 30));
        setElevation(dp(12));
        setContentDescription("Pocket_Tweak pairing code keypad");
        addView(keys(new String[][] {{"1", "2", "3"}, {"7", "8", "9"}}), new LayoutParams(0, -1, 3));

        LinearLayout middle = new LinearLayout(context);
        middle.setOrientation(VERTICAL);
        middle.setGravity(Gravity.CENTER);
        middle.setContentDescription("Drag to move the keypad");
        digits = new Digits(context);
        middle.addView(digits, new LayoutParams(-1, dp(34)));
        message = new TextView(context);
        message.setTextSize(11);
        message.setMaxLines(6);
        message.setEllipsize(android.text.TextUtils.TruncateAt.END);
        message.setGravity(Gravity.CENTER);
        middle.addView(message, new LayoutParams(-1, -2));
        middle.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE)
                host.dragBy(event.getRawX() - lastX, event.getRawY() - lastY);
            lastX = event.getRawX();
            lastY = event.getRawY();
            return true;
        });
        LayoutParams middleParams = new LayoutParams(dp(122), -1);
        middleParams.leftMargin = middleParams.rightMargin = dp(8);
        addView(middle, middleParams);

        addView(keys(new String[][] {{"4", "5", "6"}, {"0", "⌫"}}), new LayoutParams(0, -1, 3));
        ControlIconView close = new ControlIconView(context, ControlIcon.CLOSE, ControlStyle.TEXT, 16);
        close.setContentDescription("Close the keypad");
        close.setClickable(true);
        close.setOnClickListener(v -> {
            clearSensitive();
            host.cancel();
        });
        addView(close, new LayoutParams(dp(44), dp(44)));
        say("Type the code below", ControlStyle.MUTED);
    }

    private LinearLayout keys(String[][] rows) {
        LinearLayout pad = new LinearLayout(getContext());
        pad.setOrientation(VERTICAL);
        for (int r = 0; r < rows.length; r++) {
            LinearLayout line = new LinearLayout(getContext());
            LayoutParams lineParams = new LayoutParams(-1, 0, 1);
            lineParams.topMargin = r > 0 ? dp(6) : 0;
            pad.addView(line, lineParams);
            for (int i = 0; i < rows[r].length; i++) {
                String key = rows[r][i];
                boolean delete = key.equals("⌫");
                TextView view = new TextView(getContext());
                view.setText(key);
                view.setGravity(Gravity.CENTER);
                view.setTextSize(delete ? 17 : 19);
                view.setTextColor(ControlStyle.TEXT);
                if (!delete)
                    view.setTypeface(ControlStyle.dot(getContext()));
                view.setContentDescription(delete ? "Delete last digit" : "Digit " + key);
                view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66ffffff), round(ControlStyle.ELEVATED, 14), null));
                view.setClickable(true);
                view.setOnClickListener(v -> press(key.charAt(0)));
                LayoutParams keyParams = new LayoutParams(0, -1, delete ? 2 : 1);
                keyParams.leftMargin = i > 0 ? dp(6) : 0;
                line.addView(view, keyParams);
            }
        }
        return pad;
    }

    private void press(char key) {
        if (working)
            return;
        Haptics.click(this);
        digits.setVisibility(VISIBLE);
        if (key == '⌫') {
            if (code.length() > 0)
                code.deleteCharAt(code.length() - 1);
        } else if (code.length() < 6)
            code.append(key);
        digits.invalidate();
        say("Type the code below", ControlStyle.MUTED);
        if (code.length() == 6) {
            working = true;
            say("Pairing…", ControlStyle.TEXT);
            host.submit(code.toString());
        }
    }

    @Override public void showResult(boolean success, String detail) {
        working = false;
        code.setLength(0);
        // A reason can be long: it takes the place of the digits until the next key.
        digits.setVisibility(success || detail == null || detail.isEmpty() ? VISIBLE : GONE);
        digits.invalidate();
        say(success ? "Paired" : detail == null || detail.isEmpty() ? "That didn't work. Try again." : detail,
                success ? ControlStyle.TEXT : ControlStyle.RED_TEXT);
    }

    @Override public void clearSensitive() {
        code.setLength(0);
        digits.invalidate();
    }

    private void say(String text, int color) {
        message.setText(text);
        message.setTextColor(color);
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Six places: a digit where one is typed, a red line under the next one. */
    private final class Digits extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Digits(Context context) {
            super(context);
        }

        @Override protected void onDraw(Canvas canvas) {
            float step = getWidth() / 6f, line = dp(2.5f);
            paint.setTypeface(ControlStyle.dot(getContext()));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(25));
            for (int i = 0; i < 6; i++) {
                float x = step * (i + .5f);
                paint.setColor(ControlStyle.TEXT);
                if (i < code.length())
                    canvas.drawText(code, i, i + 1, x, getHeight() - dp(9), paint);
                paint.setColor(i == code.length() ? ControlStyle.RED : i < code.length() ? ControlStyle.TEXT : ControlStyle.MUTED);
                canvas.drawRect(x - step * .34f, getHeight() - line - dp(1), x + step * .34f, getHeight() - dp(1), paint);
            }
        }
    }
}
