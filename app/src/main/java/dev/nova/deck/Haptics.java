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
 * PocketTweak's haptics with an adjustable strength (Settings → Dashboard). Strength 0 turns
 * them off; otherwise short one-shot pulses are scaled by it. Devices whose motor has no
 * amplitude control fall back to Android's standard feedback.
 */
final class Haptics {
    static final String PREFS = "ui", STRENGTH = "hapticStrength";
    static final int DEFAULT_STRENGTH = 60;

    private Haptics() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int strength(Context context) {
        return Math.max(0, Math.min(100, prefs(context).getInt(STRENGTH, DEFAULT_STRENGTH)));
    }

    static void setStrength(Context context, int percent) {
        prefs(context).edit().putInt(STRENGTH, Math.max(0, Math.min(100, percent))).apply();
    }

    /** A light tick: slider steps, D-pad moves. */
    static void tick(View view) {
        pulse(view, 12, .7f, HapticFeedbackConstants.CLOCK_TICK);
    }

    static boolean navigationOn(Context context) {
        return prefs(context).getBoolean("hapticNavigation", true);
    }

    static void setNavigation(Context context, boolean on) {
        prefs(context).edit().putBoolean("hapticNavigation", on).apply();
    }

    /** Moving between controls with the D-pad (Settings → Dashboard → Haptic navigation). */
    static void navigate(View view) {
        if (view != null && navigationOn(view.getContext()))
            pulse(view, 14, .75f, HapticFeedbackConstants.CLOCK_TICK);
    }

    /** A press: tiles, buttons, switches. */
    static void click(View view) {
        pulse(view, 12, 1f, HapticFeedbackConstants.VIRTUAL_KEY);
    }

    /** A hold. */
    static void longPress(View view) {
        pulse(view, 28, 1f, HapticFeedbackConstants.LONG_PRESS);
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
     * buzzes for about 50 ms (like a keyboard's medium setting), 100 % for about 90 ms, 10 % for
     * about 14 ms. Ticks and holds keep their proportions (ms is the length at the old scale,
     * 12 for a tap).
     */
    static int duration(int ms, int strength) {
        float c = Math.max(0, Math.min(100, strength)) / 100f;
        float tap = 6f + 68f * c + 16f * c * c;
        return Math.max(6, Math.round(tap * ms / 12f));
    }

    private static void pulse(View view, int ms, float weight, int fallback) {
        if (view == null)
            return;
        Context context = view.getContext();
        int strength = strength(context);
        int amplitude = amplitude(strength, weight);
        if (amplitude == 0)
            return;
        int length = duration(ms, strength);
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
