package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/**
 * System-wide screen colour, applied the moment a slider moves. Saturation is SurfaceFlinger
 * transaction 1022 run as root through Retroid's PServerBinder, exactly as OdinTools does it;
 * brightness, contrast and white balance use transaction 1015's colour matrix. When PServer is
 * missing the PocketTweak helper runs the same calls as the shell user instead.
 */
final class ScreenColour {
    static final String PREFS = "screen", ACTIVE = "active", MATRIX_SET = "matrixSet";
    static final String[] KEYS = {"saturation", "brightness", "contrast", "red", "green", "blue"};

    interface Fallback {
        /** Sends the values to the helper; matrix is "set", "reset" or "keep". */
        /** tint: Night light's per-channel tint to apply on top, or null. */
        void send(int[] values, String matrix, float[] tint);
    }

    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "pockettweak-colour");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicReference<int[]> pending = new AtomicReference<>();
    private static volatile int lastSaturation = -1;
    /**
     * Night light owns SurfaceFlinger's 1015 colour matrix while it is on, and rewrites it whenever
     * it turns on or off. While it is on PocketTweak leaves that matrix alone (saturation still
     * applies); when it turns off, the saved colours are sent again.
     */
    static volatile boolean nightLightOn;

    private ScreenColour() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static int[] saved(Context context) {
        SharedPreferences p = prefs(context);
        int[] values = new int[KEYS.length];
        for (int i = 0; i < KEYS.length; i++)
            values[i] = p.getInt(KEYS[i], 100);
        return values;
    }

    /**
     * Applies values now; while a slider is being dragged only the newest values are sent, so
     * the screen keeps up with the finger without queueing stale calls.
     */
    static void apply(Context context, int[] values, Fallback fallback) {
        Context app = context.getApplicationContext();
        if (pending.getAndSet(values.clone()) != null)
            return;
        worker.execute(() -> {
            int[] next;
            while ((next = pending.getAndSet(null)) != null)
                applyNow(app, next, fallback);
        });
    }

    /** For a reset: neutral colours, set when this returns. */
    static void handBack(Context context) throws Exception {
        pending.set(null);
        worker.submit(() -> applyNow(context, new int[] {100, 100, 100, 100, 100, 100}, null)).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private static void applyNow(Context context, int[] v, Fallback fallback) {
        SharedPreferences p = prefs(context);
        boolean identity = DisplayColorMath.isIdentity(v[1], v[2], v[3], v[4], v[5]);
        // The 1015 matrix is shared with Night light; leave it alone unless PocketTweak set it.
        String matrix = !identity ? "set" : p.getBoolean(MATRIX_SET, false) ? "reset" : "keep";
        // Night light writes the same matrix: while it is on, send PocketTweak's colours with its
        // warm tint folded in, so both show. If the tint can't be worked out, leave Night light alone.
        float[] tint = null;
        if (nightLightOn) {
            tint = NightLightTint.current(context);
            matrix = tint == null ? "keep" : "set";
        }
        try {
            if (v[0] != lastSaturation)
                RootShell.exec("service call SurfaceFlinger 1022 f "
                        + DisplayColorMath.saturationArgument(v[0]));
            lastSaturation = v[0];
            if (matrix.equals("set"))
                RootShell.exec(DisplayColorMath.matrixCommand(
                        DisplayColorMath.tinted(DisplayColorMath.matrix(v[1], v[2], v[3], v[4], v[5]), tint)));
            else if (matrix.equals("reset"))
                RootShell.exec("service call SurfaceFlinger 1015 i32 0");
        } catch (Exception noRoot) {
            lastSaturation = -1;
            if (fallback != null)
                fallback.send(v, matrix, tint);
        }
        if (!nightLightOn)
            p.edit().putBoolean(MATRIX_SET, !identity).apply();
    }

    /** Forget what was sent, e.g. after a restart, so the next apply sends everything again. */
    static void invalidate() {
        lastSaturation = -1;
    }
}
