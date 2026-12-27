package dev.nova.deck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Settings → Controller test. While the test runs every button, the D-pad, both sticks and both
 * triggers show live, and each stick's resting position and reach are measured so stick drift
 * or a button that doesn't register is easy to spot. Hold B (or tap the pad) to stop.
 */
final class ControllerTestView extends LinearLayout {
    private static ControllerTestView capture;

    private final Pad pad;
    private final Button start;
    private final TextView status;
    private final Set<Integer> held = new HashSet<>();
    private final Set<Integer> seen = new HashSet<>();
    private final float[] left = new float[2], right = new float[2];
    private float leftTrigger, rightTrigger;
    private int hatX, hatY;
    private final StickStats leftStats = new StickStats(), rightStats = new StickStats();
    private final StickTrail leftTrail = new StickTrail(), rightTrail = new StickTrail();
    private long bDownAt;
    private String device = "";

    ControllerTestView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        TextView intro = SettingsKit.label(context, "Start the test, then press every button and move both sticks all "
                + "the way round. Every green dot is one report from the stick: evenly spaced dots mean steady polling, gaps mean missed reports. "
                + "Hold B for a second (or tap the pad) to stop.", 13, ControlStyle.MUTED);
        intro.setSingleLine(false);
        addView(intro, new LayoutParams(-1, -2));
        start = new Button(context);
        start.setText("Start test");
        start.setAllCaps(false);
        start.setTextColor(ControlStyle.ON_INVERSE);
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(ControlStyle.INVERSE);
        shape.setCornerRadius(dp(24));
        start.setBackground(shape);
        start.setOnClickListener(v -> begin());
        LayoutParams startParams = new LayoutParams(-1, dp(48));
        startParams.topMargin = dp(10);
        addView(start, startParams);
        pad = new Pad(context);
        LayoutParams padParams = new LayoutParams(-1, dp(320));
        padParams.topMargin = dp(10);
        addView(pad, padParams);
        status = SettingsKit.label(context, "", 13, ControlStyle.TEXT);
        status.setSingleLine(false);
        status.setGravity(Gravity.START);
        addView(status, new LayoutParams(-1, -2));
        pad.setOnClickListener(v -> {
            if (capture == this)
                finish();
        });
        refreshStatus();
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    static boolean capturing() {
        return capture != null;
    }

    /** From the accessibility key filter or the Settings window: true when the test took it. */
    static boolean key(KeyEvent event) {
        ControllerTestView view = capture;
        if (view == null)
            return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_POWER)
            return false;
        view.post(() -> view.onKey(event));
        return true;
    }

    /** Sticks, triggers and a hat D-pad (they arrive at the focused window as motion). */
    static boolean motion(MotionEvent event) {
        ControllerTestView view = capture;
        if (view == null || (event.getSource() & (InputDevice.SOURCE_JOYSTICK | InputDevice.SOURCE_GAMEPAD)) == 0)
            return false;
        view.onMotion(event);
        return true;
    }

    private void begin() {
        capture = this;
        held.clear();
        seen.clear();
        leftStats.reset();
        rightStats.reset();
        leftTrail.reset();
        rightTrail.reset();
        start.setText("Testing… hold B to stop");
        start.setEnabled(false);
        Haptics.click(this);
        refreshStatus();
        pad.invalidate();
    }

    private void finish() {
        if (capture == this)
            capture = null;
        start.setText("Start test");
        start.setEnabled(true);
        held.clear();
        hatX = hatY = 0;
        refreshStatus();
        pad.invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (capture == this)
            capture = null;
    }

    private void onKey(KeyEvent event) {
        int code = event.getKeyCode() == KeyEvent.KEYCODE_BACK ? KeyEvent.KEYCODE_BUTTON_B : event.getKeyCode();
        if (event.getDevice() != null)
            device = event.getDevice().getName();
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (event.getRepeatCount() == 0) {
                held.add(code);
                seen.add(code);
                if (code == KeyEvent.KEYCODE_BUTTON_B)
                    bDownAt = SystemClock.uptimeMillis();
            } else if (code == KeyEvent.KEYCODE_BUTTON_B && SystemClock.uptimeMillis() - bDownAt > 1000) {
                finish();
                return;
            }
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            held.remove(code);
            if (code == KeyEvent.KEYCODE_BUTTON_B && bDownAt > 0 && SystemClock.uptimeMillis() - bDownAt > 1000) {
                finish();
                return;
            }
        }
        refreshStatus();
        pad.invalidate();
    }

    private void onMotion(MotionEvent event) {
        if (event.getDevice() != null)
            device = event.getDevice().getName();
        left[0] = event.getAxisValue(MotionEvent.AXIS_X);
        left[1] = event.getAxisValue(MotionEvent.AXIS_Y);
        right[0] = event.getAxisValue(MotionEvent.AXIS_Z);
        right[1] = event.getAxisValue(MotionEvent.AXIS_RZ);
        leftTrigger = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE));
        rightTrigger = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS));
        hatX = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X));
        hatY = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (hatX != 0)
            seen.add(hatX < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
        if (hatY != 0)
            seen.add(hatY < 0 ? KeyEvent.KEYCODE_DPAD_UP : KeyEvent.KEYCODE_DPAD_DOWN);
        if (leftTrigger > .5f)
            seen.add(KeyEvent.KEYCODE_BUTTON_L2);
        if (rightTrigger > .5f)
            seen.add(KeyEvent.KEYCODE_BUTTON_R2);
        // Android bundles reports that arrive between two frames: the earlier ones are the event's history.
        for (int i = 0; i < event.getHistorySize(); i++) {
            long at = event.getHistoricalEventTime(i);
            leftTrail.add(event.getHistoricalAxisValue(MotionEvent.AXIS_X, i), event.getHistoricalAxisValue(MotionEvent.AXIS_Y, i), at);
            rightTrail.add(event.getHistoricalAxisValue(MotionEvent.AXIS_Z, i), event.getHistoricalAxisValue(MotionEvent.AXIS_RZ, i), at);
        }
        leftTrail.add(left[0], left[1], event.getEventTime());
        rightTrail.add(right[0], right[1], event.getEventTime());
        long now = SystemClock.uptimeMillis();
        leftStats.sample(left[0], left[1], now);
        rightStats.sample(right[0], right[1], now);
        refreshStatus();
        pad.invalidate();
    }

    private static final int[] ALL = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
            KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};

    private void refreshStatus() {
        if (capture != this && seen.isEmpty()) {
            status.setText("");
            return;
        }
        int found = 0;
        for (int code : ALL)
            if (seen.contains(code) || code == KeyEvent.KEYCODE_BUTTON_L2 && leftTrigger > .5f
                    || code == KeyEvent.KEYCODE_BUTTON_R2 && rightTrigger > .5f)
                found++;
        StringBuilder text = new StringBuilder();
        text.append("Buttons seen: ").append(found).append(" of ").append(ALL.length);
        text.append("\nLeft stick: ").append(leftStats.describe()).append(polling(leftTrail));
        text.append("\nRight stick: ").append(rightStats.describe()).append(polling(rightTrail));
        if (!device.isEmpty())
            text.append("\nController: ").append(device);
        status.setText(text);
    }

    private static String polling(StickTrail trail) {
        return trail.best() == 0 ? " · move it in circles to measure polling" : " · up to " + trail.best() + " reports a second";
    }

    /** Resting offset (drift) and how far round the edge the stick reaches. */
    static final class StickStats {
        private float restX, restY;
        private boolean rested;
        private float lastX, lastY;
        private long stillSince;
        private final float[] reach = new float[8];

        void reset() {
            rested = false;
            stillSince = 0;
            java.util.Arrays.fill(reach, 0f);
        }

        void sample(float x, float y, long now) {
            float magnitude = (float) Math.hypot(x, y);
            if (magnitude > .5f) {
                int sector = (int) Math.floor(((Math.atan2(y, x) + Math.PI) / (2 * Math.PI)) * 8) % 8;
                reach[sector] = Math.max(reach[sector], Math.min(1f, magnitude));
            }
            // Resting: the stick barely moves for half a second near the centre.
            if (magnitude < .3f && Math.hypot(x - lastX, y - lastY) < .01f) {
                if (stillSince == 0)
                    stillSince = now;
                else if (now - stillSince > 500) {
                    restX = x;
                    restY = y;
                    rested = true;
                }
            } else
                stillSince = 0;
            lastX = x;
            lastY = y;
        }

        float drift() {
            return rested ? (float) Math.hypot(restX, restY) : -1f;
        }

        float averageReach() {
            float sum = 0;
            int count = 0;
            for (float value : reach)
                if (value > 0) {
                    sum += value;
                    count++;
                }
            return count == 0 ? -1f : sum / count;
        }

        int sectorsReached() {
            int count = 0;
            for (float value : reach)
                if (value > .9f)
                    count++;
            return count;
        }

        String describe() {
            float drift = drift(), reached = averageReach();
            StringBuilder text = new StringBuilder();
            text.append(drift < 0 ? "let go to measure rest" : String.format(Locale.ROOT, "rests %.0f%% off centre", drift * 100));
            if (drift >= .08f)
                text.append(" (possible drift)");
            if (reached >= 0)
                text.append(String.format(Locale.ROOT, " · reach %.0f%%, edge reached %d of 8 directions", reached * 100, sectorsReached()));
            else
                text.append(" · roll it round the edge");
            return text.toString();
        }
    }

    private final class Pad extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        Pad(Context context) {
            super(context);
            setClickable(true);
            setFocusable(false);
        }

        private boolean on(int code) {
            if (held.contains(code))
                return true;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: return hatX < 0;
                case KeyEvent.KEYCODE_DPAD_RIGHT: return hatX > 0;
                case KeyEvent.KEYCODE_DPAD_UP: return hatY < 0;
                case KeyEvent.KEYCODE_DPAD_DOWN: return hatY > 0;
                default: return false;
            }
        }

        private int fill(boolean lit, boolean everSeen) {
            if (lit)
                return ControlStyle.palette().rainbowAt(0, ControlStyle.INVERSE);
            return everSeen ? ControlStyle.ELEVATED : ControlStyle.SURFACE;
        }

        private void button(Canvas canvas, float cx, float cy, float r, int code, String label) {
            boolean lit = on(code);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill(lit, seen.contains(code)) | 0xff000000);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(ControlStyle.MUTED);
            canvas.drawCircle(cx, cy, r, paint);
            label(canvas, cx, cy, label, lit);
        }

        private void pill(Canvas canvas, float cx, float cy, float w, float h, int code, String label, float amount) {
            rect.set(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2);
            boolean lit = on(code) || amount > .5f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(fill(lit, seen.contains(code)) | 0xff000000);
            canvas.drawRoundRect(rect, h / 2, h / 2, paint);
            if (amount > 0 && !lit) {
                paint.setColor(ControlStyle.palette().rainbowAt(0, ControlStyle.INVERSE));
                canvas.save();
                canvas.clipRect(rect.left, rect.top, rect.left + rect.width() * Math.min(1f, amount), rect.bottom);
                canvas.drawRoundRect(rect, h / 2, h / 2, paint);
                canvas.restore();
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(ControlStyle.MUTED);
            canvas.drawRoundRect(rect, h / 2, h / 2, paint);
            label(canvas, cx, cy, label, lit);
        }

        private void label(Canvas canvas, float cx, float cy, String text, boolean lit) {
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(11));
            paint.setTypeface(ControlStyle.MEDIUM);
            paint.setColor(lit ? ControlStyle.ON_INVERSE : ControlStyle.TEXT);
            canvas.drawText(text, cx, cy + dp(4), paint);
        }

        private void stick(Canvas canvas, float cx, float cy, float r, float[] axes, int click, String name, StickStats stats, StickTrail trail) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((on(click) ? ControlStyle.palette().rainbowAt(0, ControlStyle.INVERSE) : ControlStyle.SURFACE) | 0xff000000);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(ControlStyle.MUTED);
            canvas.drawCircle(cx, cy, r, paint);
            canvas.drawLine(cx - r, cy, cx + r, cy, paint);
            canvas.drawLine(cx, cy - r, cx, cy + r, paint);
            // Drift warning ring (8 % of the travel).
            paint.setColor(stats.drift() >= .08f ? 0xffe5484d : ControlStyle.DIVIDER);
            canvas.drawCircle(cx, cy, r * .08f, paint);
            // One green dot per report, fading over half a second.
            paint.setStyle(Paint.Style.FILL);
            long now = SystemClock.uptimeMillis();
            boolean fading = false;
            for (int i = 0; i < trail.size(); i++) {
                int at = trail.index(i);
                long age = now - trail.at[at];
                if (age > StickTrail.KEEP_MS) break;
                fading = true;
                paint.setColor(0x003ddc84 | Math.max(0, Math.min(255, Math.round(255 * (1f - age / (float) StickTrail.KEEP_MS)))) << 24);
                canvas.drawCircle(cx + trail.x[at] * r, cy + trail.y[at] * r, dp(2.2f), paint);
            }
            if (fading) postInvalidateOnAnimation();
            int rate = trail.rate(now);
            paint.setColor(ControlStyle.TEXT);
            canvas.drawCircle(cx + axes[0] * r, cy + axes[1] * r, dp(7), paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(11));
            paint.setColor(ControlStyle.MUTED);
            canvas.drawText(String.format(Locale.ROOT, "%s  %+.2f  %+.2f", name, axes[0], axes[1]), cx, cy + r + dp(16), paint);
            if (rate > 0) {
                paint.setColor(0xff3ddc84);
                canvas.drawText(rate + " Hz", cx, cy + r + dp(31), paint);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(ControlStyle.BACKGROUND | 0xff000000);
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, dp(18), dp(18), paint);
            float shoulderY = dp(26);
            pill(canvas, w * .14f, shoulderY, dp(64), dp(24), KeyEvent.KEYCODE_BUTTON_L2, "L2", leftTrigger);
            pill(canvas, w * .30f, shoulderY, dp(64), dp(24), KeyEvent.KEYCODE_BUTTON_L1, "L1", 0);
            pill(canvas, w * .70f, shoulderY, dp(64), dp(24), KeyEvent.KEYCODE_BUTTON_R1, "R1", 0);
            pill(canvas, w * .86f, shoulderY, dp(64), dp(24), KeyEvent.KEYCODE_BUTTON_R2, "R2", rightTrigger);
            // D-pad
            float dx = w * .17f, dy = h * .40f, arm = dp(19);
            button(canvas, dx, dy - arm * 1.6f, arm * .8f, KeyEvent.KEYCODE_DPAD_UP, "↑");
            button(canvas, dx, dy + arm * 1.6f, arm * .8f, KeyEvent.KEYCODE_DPAD_DOWN, "↓");
            button(canvas, dx - arm * 1.6f, dy, arm * .8f, KeyEvent.KEYCODE_DPAD_LEFT, "←");
            button(canvas, dx + arm * 1.6f, dy, arm * .8f, KeyEvent.KEYCODE_DPAD_RIGHT, "→");
            // Face buttons
            float fx = w * .83f, fy = h * .40f, gap = dp(30);
            button(canvas, fx, fy - gap, dp(16), KeyEvent.KEYCODE_BUTTON_X, "X");
            button(canvas, fx, fy + gap, dp(16), KeyEvent.KEYCODE_BUTTON_B, "B");
            button(canvas, fx - gap, fy, dp(16), KeyEvent.KEYCODE_BUTTON_Y, "Y");
            button(canvas, fx + gap, fy, dp(16), KeyEvent.KEYCODE_BUTTON_A, "A");
            // Select / Start
            pill(canvas, w * .43f, h * .30f, dp(58), dp(22), KeyEvent.KEYCODE_BUTTON_SELECT, "Select", 0);
            pill(canvas, w * .57f, h * .30f, dp(58), dp(22), KeyEvent.KEYCODE_BUTTON_START, "Start", 0);
            // Sticks
            float r = Math.min(dp(54), h * .19f);
            stick(canvas, w * .36f, h * .66f, r, left, KeyEvent.KEYCODE_BUTTON_THUMBL, "L", leftStats, leftTrail);
            stick(canvas, w * .64f, h * .66f, r, right, KeyEvent.KEYCODE_BUTTON_THUMBR, "R", rightStats, rightTrail);
            if (capture != ControllerTestView.this) {
                paint.setColor((ControlStyle.BACKGROUND & 0x00ffffff) | 0x99000000);
                paint.setStyle(Paint.Style.FILL);
                rect.set(0, 0, w, h);
                canvas.drawRoundRect(rect, dp(18), dp(18), paint);
                paint.setColor(ControlStyle.TEXT);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(dp(14));
                canvas.drawText("Press Start test", w / 2, h / 2, paint);
            }
        }
    }
}
