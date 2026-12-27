package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.view.HapticFeedbackConstants;
import android.view.View;

/**
 * Pocket_Tweak's haptics: short pulses with a fixed strength for each kind of touch. Scrolling with a
 * finger is not felt. Devices whose motor has no
 * amplitude control fall back to Android's standard feedback.
 */
final class Haptics {
    static final String PREFS = "ui";

    private Haptics() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Strengths in percent, chosen by feel on the Retroid Pocket 5. */
    static final int TAPS = 80, SLIDERS = 65, MOVING = 90;

    /** One switch for all of it. A strength of 0 in an earlier version meant off. */
    static boolean on(Context context) {
        SharedPreferences saved = prefs(context);
        return saved.getBoolean("haptics", saved.getInt("hapticStrength", TAPS) > 0);
    }

    static void setOn(Context context, boolean on) {
        prefs(context).edit().putBoolean("haptics", on).apply();
    }

    /** A light tick: slider steps, D-pad moves. */
    static void tick(View view) {
        pulse(view, 12, .7f, HapticFeedbackConstants.CLOCK_TICK, false, SLIDERS);
    }

    /** A step while dragging a slider: stays clear however fast the finger moves. */
    static void slide(View view) {
        pulse(view, 12, 1f, HapticFeedbackConstants.CLOCK_TICK, true, SLIDERS);
    }

    /** A finished tap that nothing answered with a pulse of its own (empty space, plain text). */
    static void tap(View view, long downTime) {
        if (view != null && lastPulse < downTime)
            pulse(view, 12, .9f, HapticFeedbackConstants.VIRTUAL_KEY, false, TAPS);
    }

    /** Moving between controls with the D-pad. */
    static void navigate(View view) {
        pulse(view, 12, .75f, HapticFeedbackConstants.CLOCK_TICK, false, MOVING);
    }

    /** A press: tiles, buttons, switches. */
    static void click(View view) {
        pulse(view, 12, 1f, HapticFeedbackConstants.VIRTUAL_KEY, false, TAPS);
    }

    /** A hold. */
    static void longPress(View view) {
        pulse(view, 28, 1f, HapticFeedbackConstants.LONG_PRESS, false, TAPS);
    }

    /**
     * Amplitude (1-255) for a strength and pulse weight; 0 means off. A curve, not a straight
     * line: even low settings are felt, and the top of the slider reaches the motor's full force.
     */
    static int amplitude(int strength, float weight) {
        if (strength <= 0)
            return 0;
        // Full force from about 45 % up; below that it fades in, so 10 % is still felt.
        float curve = (float) Math.pow(Math.min(100, strength) / 100f, .5f) * 1.5f;
        return Math.max(1, Math.min(255, Math.round(255f * curve * Math.max(.85f, weight))));
    }

    /**
     * Pulse length for a strength, measured against keyboard haptics people know: a tap at 50 %
     * buzzes for about 50 ms (like a keyboard's medium setting), 100 % for about 120 ms, 10 % for
     * about 13 ms. Ticks and holds keep their proportions (ms is the length at the old scale,
     * 12 for a tap).
     */
    static int duration(int ms, int strength) {
        float c = Math.max(0, Math.min(100, strength)) / 100f;
        float tap = 6f + 60f * c + 54f * c * c;
        return Math.max(6, Math.round(tap * ms / 12f));
    }

    private static volatile long lastPulse;
    /** Below this gap (ms) pulses run into each other; above {@link #COLD} the motor stands still. */
    static final long RAPID = 170, COLD = 450, CLOSEST = 45;

    /**
     * How a pulse is changed by how long ago the last one was: {length factor, strength factor}.
     * A motor at rest needs a longer push before a single tap is felt at all, while pulses in quick
     * succession add up to one strong buzz. So single taps get more and fast scrolling gets less.
     */
    static float[] pace(long gap, boolean slider) {
        if (gap >= COLD) return new float[] {slider ? 1.15f : 1.5f, 1f};
        if (gap >= RAPID) return new float[] {1f, 1f};
        float f = Math.max(0, gap) / (float) RAPID;
        return slider ? new float[] {.55f + .45f * f, .8f + .2f * f} : new float[] {.3f + .7f * f, .4f + .6f * f};
    }

    private static void pulse(View view, int ms, float weight, int fallback, boolean slider, int strength) {
        if (view == null || !on(view.getContext()))
            return;
        Context context = view.getContext();
        int amplitude = amplitude(strength, weight);
        if (amplitude == 0)
            return;
        long now = android.os.SystemClock.uptimeMillis(), gap = now - lastPulse;
        if (gap < CLOSEST)
            return;
        lastPulse = now;
        float[] pace = pace(gap, slider);
        int length = Math.max(6, Math.round(duration(ms, strength) * pace[0]));
        amplitude = Math.max(1, Math.round(amplitude * pace[1]));
        try {
            Vibrator vibrator = Build.VERSION.SDK_INT >= 31
                    ? ((VibratorManager) context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator()
                    : (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                // Motors without strength control get a shorter or longer buzz instead; very short
                // pulses (and Android's "tick" effect) don't register on every handheld.
                if (vibrator.hasAmplitudeControl())
                    vibrator.vibrate(VibrationEffect.createOneShot(length, amplitude));
                else
                    vibrator.vibrate(VibrationEffect.createOneShot(Math.max(8, length), VibrationEffect.DEFAULT_AMPLITUDE));
                return;
            }
        } catch (RuntimeException unavailable) {
            // fall through to the view's standard feedback
        }
        view.performHapticFeedback(fallback);
    }
}
