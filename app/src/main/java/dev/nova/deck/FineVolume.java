package dev.nova.deck;

import android.content.Context;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * Volume steps finer than Android's own levels.
 *
 * <p>Android's media volume only moves in whole levels (15 on the Retroid Pocket, about 7 % each), so
 * a 2 % step used to jump 7 %. With PocketJDSP running, Pocket_Tweak sets the nearest Android level
 * at or above the volume you asked for and has PocketJDSP take off the small rest as a few dB of
 * output cut, following Android's own speaker loudness curve. Without PocketJDSP (or with it switched
 * off) volume falls back to whole Android levels.
 */
final class FineVolume {
    private FineVolume() {}

    static final String PREF = "fineVolume";
    private static final Uri PROVIDER = Uri.parse("content://dev.nova.pocketjdsp.finevolume");

    /** The volume we last set, and the Android level it sits on; a different level means someone else moved it. */
    private static volatile int targetPercent = -1, targetIndex = -1;
    private static volatile float sentTrim;
    private static volatile boolean available;
    private static volatile long checkedAt;

    static boolean enabled(Context context) {
        return context.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean(PREF, true);
    }

    /** True when PocketJDSP is installed, running and accepts the cut. Cached for a few seconds. */
    static boolean active(Context context) {
        if (!enabled(context))
            return false;
        long now = SystemClock.uptimeMillis();
        if (now - checkedAt > 5000 || checkedAt == 0) {
            checkedAt = now;
            Bundle status = call(context, "status", null);
            available = status != null && status.getBoolean("powered", false);
        }
        return available;
    }

    private static Bundle call(Context context, String method, Bundle extras) {
        try {
            return context.getContentResolver().call(PROVIDER, method, null, extras);
        } catch (RuntimeException missingOrRefused) {
            return null;
        }
    }

    /** AOSP's default speaker volume curve (index percent → dB), the one the Retroid ships. */
    static float speakerDb(float percent) {
        float[][] curve = {{1, -56}, {20, -34}, {60, -11}, {100, 0}};
        if (percent <= curve[0][0])
            return curve[0][1];
        for (int i = 1; i < curve.length; i++)
            if (percent <= curve[i][0]) {
                float t = (percent - curve[i - 1][0]) / (curve[i][0] - curve[i - 1][0]);
                return curve[i - 1][1] + t * (curve[i][1] - curve[i - 1][1]);
            }
        return 0;
    }

    /** The Android level to use for a volume: the nearest one at or above it, never mute above 0 %. */
    static int indexFor(int percent, int min, int max) {
        if (percent <= 0 || max <= min)
            return min;
        int index = min + (int) Math.ceil(percent * (max - min) / 100f - 1e-4f);
        return Math.max(min + 1, Math.min(max, index));
    }

    /** dB to take off a level to land on the requested volume (0 or negative). */
    static float trimFor(int percent, int index, int min, int max) {
        if (percent <= 0 || max <= min)
            return 0;
        float levelPercent = (index - min) * 100f / (max - min);
        if (levelPercent <= percent)
            return 0;
        return Math.max(-12f, speakerDb(percent) - speakerDb(levelPercent));
    }

    /** Sets master volume to a percentage, finely when PocketJDSP can help. Returns the Android level used. */
    static int apply(Context context, AudioManager audio, int percent, int min, int max) {
        if (!active(context)) {
            clearTrim(context);
            int index = VolumeStepPolicy.indexForPercent(percent, min, max);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);
            targetPercent = -1;
            return index;
        }
        int index = indexFor(percent, min, max);
        float trim = trimFor(percent, index, min, max);
        targetPercent = Math.max(0, Math.min(100, percent));
        targetIndex = index;
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);
        sendTrim(context, trim);
        return index;
    }

    /**
     * The volume to show: ours while Android is still on the level we set, otherwise Android's own
     * (hardware keys or another app moved it, so the cut is dropped).
     */
    static int current(Context context, AudioManager audio, int min, int max) {
        int index = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        if (targetPercent >= 0 && index == targetIndex)
            return targetPercent;
        if (targetPercent >= 0 || sentTrim != 0)
            clearTrim(context);
        targetPercent = -1;
        return VolumeStepPolicy.percentForIndex(index, min, max);
    }

    /** How far a step really moves, in percent. */
    static float stepPercent(Context context, int step, int min, int max) {
        return active(context) ? Math.max(1, step) : VolumeStepPolicy.percentPerStep(step, min, max);
    }

    private static void clearTrim(Context context) {
        if (sentTrim != 0)
            sendTrim(context, 0);
    }

    private static void sendTrim(Context context, float trim) {
        if (Math.abs(trim - sentTrim) < .01f)
            return;
        sentTrim = trim;
        Context app = context.getApplicationContext();
        new Thread(() -> {
            Bundle extras = new Bundle();
            extras.putFloat("trim_db", trim);
            if (call(app, "set", extras) == null)
                available = false;
        }, "pockettweak-fine-volume").start();
    }
}
