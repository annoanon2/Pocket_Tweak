package dev.nova.deck;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;

/**
 * Music sleep timer (hold the media player). When time is up, the music fades down over 15
 * seconds; at 0 % it pauses, and the volume goes back to where it was for next time.
 */
final class SleepTimer {
    static final int[] MINUTES = {0, 15, 30, 45, 60, 90};
    static final String[] LABELS = {"Off", "15 min", "30 min", "45 min", "1 h", "1.5 h"};
    static final long FADE_MS = 15_000;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long endsAt;
    private static int chosen;
    private static Context app;
    private static int restoreIndex = -1;
    private static Runnable changed;

    private SleepTimer() {}

    static boolean active() {
        return endsAt > 0;
    }

    static int chosenMinutes() {
        return active() ? chosen : 0;
    }

    /** Minutes left, rounded up (0 when off). */
    static int minutesLeft() {
        if (!active())
            return 0;
        return (int) Math.max(1, (endsAt - SystemClock.elapsedRealtime() + 59_999) / 60_000);
    }

    /** "Sleep in 24 min" for the player tile. */
    static String label() {
        if (!active())
            return "";
        return restoreIndex >= 0 ? "Fading out…" : "Sleep in " + minutesLeft() + " min";
    }

    static void onChange(Runnable listener) {
        changed = listener;
    }

    static void start(Context context, int minutes) {
        cancel(context);
        if (minutes <= 0)
            return;
        app = context.getApplicationContext();
        chosen = minutes;
        endsAt = SystemClock.elapsedRealtime() + minutes * 60_000L;
        MAIN.postDelayed(beginFade, Math.max(0, minutes * 60_000L - FADE_MS));
        MAIN.postDelayed(tick, 60_000);
        notifyChanged();
    }

    static void cancel(Context context) {
        MAIN.removeCallbacks(beginFade);
        MAIN.removeCallbacks(fadeStep);
        MAIN.removeCallbacks(tick);
        // Cancelled mid-fade: the volume goes straight back.
        if (restoreIndex >= 0 && app != null) {
            AudioManager audio = app.getSystemService(AudioManager.class);
            if (audio != null)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, restoreIndex, 0);
        }
        restoreIndex = -1;
        endsAt = 0;
        chosen = 0;
        notifyChanged();
    }

    private static final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!active())
                return;
            notifyChanged();
            MAIN.postDelayed(this, 60_000);
        }
    };

    private static final Runnable beginFade = () -> {
        AudioManager audio = app == null ? null : app.getSystemService(AudioManager.class);
        if (audio == null) {
            finish();
            return;
        }
        restoreIndex = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        notifyChanged();
        if (restoreIndex <= 0) {
            finish();
            return;
        }
        MAIN.postDelayed(SleepTimer.fadeStep, FADE_MS / restoreIndex);
    };

    /** One volume level down every (15 s ÷ levels); at 0, pause. */
    private static final Runnable fadeStep = new Runnable() {
        @Override public void run() {
            AudioManager audio = app == null ? null : app.getSystemService(AudioManager.class);
            if (audio == null || restoreIndex < 0) {
                finish();
                return;
            }
            int now = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            if (now <= 0) {
                finish();
                return;
            }
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, now - 1, 0);
            if (now - 1 <= 0)
                MAIN.postDelayed(SleepTimer::finish, 300);
            else
                MAIN.postDelayed(this, FADE_MS / Math.max(1, restoreIndex));
        }
    };

    private static void finish() {
        AudioManager audio = app == null ? null : app.getSystemService(AudioManager.class);
        if (audio != null) {
            long now = SystemClock.uptimeMillis();
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
            int restore = restoreIndex;
            // Back to the volume it had, once the player has paused.
            if (restore > 0)
                MAIN.postDelayed(() -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0), 800);
        }
        restoreIndex = -1;
        endsAt = 0;
        chosen = 0;
        notifyChanged();
    }

    private static void notifyChanged() {
        Runnable listener = changed;
        if (listener != null)
            listener.run();
    }
}
