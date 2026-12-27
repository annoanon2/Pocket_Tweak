package dev.nova.deck;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.View;
import java.lang.reflect.Field;
import org.lsposed.hiddenapibypass.HiddenApiBypass;

/**
 * Pocket_Tweak's own window is left out of screen captures, so Ambient would keep following the
 * game behind it. This takes the open dashboard's colours from its own surface instead: a tiny
 * copy made by the graphics chip, never kept, a few times a second and only while Ambient asks.
 */
final class DashboardAmbient {
    private static final int W = 32, H = 18;
    private static final long PACE = 120;
    private final AmbientColour.Tracker tracker = new AmbientColour.Tracker();
    private HandlerThread thread;
    private Handler worker;
    private Bitmap copy;
    private boolean busy, broken;
    private long asked;
    /** {left, right} and how much of each half of the screen the dashboard covers. */
    private int[] colours;
    private float[] cover;

    /** The dashboard closed: the screen counts alone again. */
    synchronized void clear() {
        colours = null;
        cover = null;
    }

    /** What the sticks follow: the screen, the dashboard over it, or null when neither is known. */
    synchronized int[] over(int[] screen, View root) {
        if (root == null || !root.isAttachedToWindow() || root.getWidth() == 0) {
            clear();
            return screen;
        }
        request(root);
        return mix(screen, colours, cover);
    }

    static int[] mix(int[] screen, int[] dashboard, float[] cover) {
        if (dashboard == null) return screen;
        int[] result = new int[2];
        for (int side = 0; side < 2; side++) {
            float share = Math.min(1, cover[side] * 1.5f);
            result[side] = screen == null ? LedConfig.scale(dashboard[side], share) : LedConfig.blend(screen[side], dashboard[side], share);
        }
        return result;
    }

    private void request(View root) {
        long now = System.currentTimeMillis();
        if (broken || busy && now - asked < 2000 || now - asked < PACE) return;
        asked = now;
        busy = true;
        if (thread == null) {
            thread = new HandlerThread("pockettweak-ambient");
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        if (copy == null) copy = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        int[] at = new int[2];
        root.getLocationOnScreen(at);
        Rect window = new Rect(at[0], at[1], at[0] + root.getWidth(), at[1] + root.getHeight());
        DisplayMetrics metrics = new DisplayMetrics();
        root.getDisplay().getRealMetrics(metrics);
        try {
            Surface surface = surface(root);
            if (surface == null || !surface.isValid()) { busy = false; return; }
            PixelCopy.request(surface, null, copy, result -> done(result, window, metrics.widthPixels, metrics.heightPixels), worker);
        } catch (Exception | LinkageError blocked) {
            broken = true;
            busy = false;
            Log.w("RingLights", "the dashboard's colours can't be read", blocked);
        }
    }

    private static Surface surface(View root) throws Exception {
        Object window = HiddenApiBypass.invoke(View.class, root, "getViewRootImpl");
        if (window == null) return null;
        for (Object field : HiddenApiBypass.getInstanceFields(window.getClass()))
            if (((Field) field).getName().equals("mSurface")) {
                ((Field) field).setAccessible(true);
                return (Surface) ((Field) field).get(window);
            }
        throw new NoSuchFieldException("mSurface");
    }

    private synchronized void done(int result, Rect window, int width, int height) {
        busy = false;
        if (result != PixelCopy.SUCCESS || width <= 0 || height <= 0) return;
        int[] pixels = new int[W * H];
        copy.getPixels(pixels, 0, W, 0, 0, W, H);
        int[] screen = new int[W * H];
        cover = lay(pixels, window.left / (float) width, window.top / (float) height, window.right / (float) width, window.bottom / (float) height, screen);
        colours = tracker.pick(screen, W, H);
    }

    /** Puts the window's picture where it is on the screen; returns how much of each half it covers. */
    static float[] lay(int[] window, float left, float top, float right, float bottom, int[] screen) {
        float[] cover = new float[2];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                float u = ((x + .5f) / W - left) / (right - left), v = ((y + .5f) / H - top) / (bottom - top);
                if (u < 0 || u >= 1 || v < 0 || v >= 1) continue;
                int colour = window[(int) (v * H) * W + (int) (u * W)], alpha = colour >>> 24;
                cover[x < W / 2 ? 0 : 1] += alpha / 255f;
                if (alpha >= 64) screen[y * W + x] = colour | 0xFF000000;
            }
        cover[0] /= W * H / 2f;
        cover[1] /= W * H / 2f;
        return cover;
    }
}
