package dev.nova.deck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.DataInputStream;
import java.io.InputStream;
import java.util.ArrayDeque;

/**
 * The logo's entrance before setup: it flies in, its liquid settles, the name falls into place, and
 * then it spins into its corner of the setup page. The pictures are rendered ahead of time (the logo
 * always in the middle); the way into the corner is worked out here, so it lands exactly on the mark
 * whatever the screen. Any tap or button skips it.
 */
final class StartAnimation extends View {
    /** From the scene the pictures were made with, in its 1280 x 720 picture. */
    static final float WIDE = 1280, TALL = 720, PIVOT_X = 634.78f, PIVOT_Y = 385.95f, MARK_X = 590.8f, MARK_Y = 393.62f, MARK_H = 376.13f, MARK_W = 390.87f;
    /** Seconds: the logo leaves the middle, and is in its corner. */
    static final float LEAVE = 2.72f, LAND = 3.38f;
    private static final int AHEAD = 8;

    private static final class Picture { int number, x, y; Bitmap bitmap; }

    private final Runnable done;
    private final View mark;
    private final ArrayDeque<Picture> ready = new ArrayDeque<>();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF place = new RectF();
    private Picture shown;
    private volatile int wanted, count;
    private int fps = 60;
    private long began = -1, leaving = -1;
    private volatile boolean over, failed;

    /** @param mark the small logo in the page's header, or null; it stays hidden until the big one has landed */
    StartAnimation(Context context, View mark, Runnable done) {
        super(context);
        this.done = done;
        this.mark = mark;
        if (mark != null) mark.setAlpha(0);
        paint.setBlendMode(BlendMode.PLUS);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
        setContentDescription("Pocket_Tweak. Tap to skip.");
        Thread reader = new Thread(this::read, "pockettweak-start");
        reader.setDaemon(true);
        reader.start();
    }

    private void read() {
        try (InputStream file = getContext().getAssets().open("start_animation.bin"); DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(file, 1 << 16))) {
            fps = in.readInt();
            count = in.readInt();
            for (int i = 0; i < count && !over; i++) {
                Picture picture = new Picture();
                picture.number = i;
                picture.x = in.readUnsignedShort();
                picture.y = in.readUnsignedShort();
                byte[] data = new byte[in.readInt()];
                in.readFully(data);
                // A slow moment skips pictures instead of slowing the film down.
                if (i < wanted && i < count - 1) continue;
                picture.bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                synchronized (ready) {
                    while (ready.size() >= AHEAD && !over) ready.wait(200);
                    ready.add(picture);
                }
                if (i == 0) postInvalidate();
            }
        } catch (Exception broken) {
            android.util.Log.w("NovaDeck", "Start animation", broken);
            failed = true;
            post(this::finish);
        }
    }

    static float smooth(float v) {
        float c = Math.max(0, Math.min(1, v));
        return c * c * (3 - 2 * c);
    }

    /** 0 in the middle of the screen, 1 in the corner. */
    static float way(float seconds) {
        float u = Math.max(0, Math.min(1, (seconds - LEAVE - .09f) / (LAND - LEAVE - .09f)));
        return (float) Math.pow(smooth((u - .1f) / .9f), 1.15);
    }

    /** {scale, x, y} of the logo's turning point. target is {centre x, centre y, height} of the mark. */
    static float[] pose(float seconds, float width, float height, float[] target) {
        float big = Math.max(width / WIDE, height / TALL), small = target[2] / MARK_H, way = way(seconds);
        float x0 = (width - WIDE * big) / 2 + PIVOT_X * big, y0 = (height - TALL * big) / 2 + PIVOT_Y * big;
        float x1 = target[0] + (PIVOT_X - MARK_X) * small, y1 = target[1] + (PIVOT_Y - MARK_Y) * small;
        return new float[] {(float) Math.exp(Math.log(big) * (1 - way) + Math.log(small) * way),
                x0 + (x1 - x0) * way, y0 + (y1 - y0) * way + (float) Math.sin(way * Math.PI) * height / 18};
    }

    private float[] target() {
        float density = getResources().getDisplayMetrics().density;
        if (mark != null && mark.isShown() && mark.getHeight() > 0) {
            int[] at = new int[2], own = new int[2];
            mark.getLocationInWindow(at);
            getLocationInWindow(own);
            return new float[] {at[0] - own[0] + mark.getWidth() / 2f, at[1] - own[1] + mark.getHeight() / 2f, SetupWizardView.MARK_DP * density};
        }
        return new float[] {40 * density, 35 * density, SetupWizardView.MARK_DP * density};
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        if (began < 0) {
            synchronized (ready) { if (ready.size() >= Math.min(AHEAD, 5)) began = now; }
            canvas.drawColor(0xFF000000);
            postInvalidateDelayed(8);
            return;
        }
        float t = (now - began) / 1000f, fade = leaving < 0 ? 1 : Math.max(0, 1 - (now - leaving) / 180f);
        wanted = (int) (t * fps);
        synchronized (ready) {
            while (!ready.isEmpty() && ready.peek().number <= wanted) shown = ready.poll();
            ready.notifyAll();
        }
        // The page appears as the logo touches down.
        float cover = (1 - smooth((t - LAND + .12f) / .3f)) * fade;
        canvas.drawColor(Math.round(cover * 255) << 24);
        float end = count / (float) fps, last = 1 - smooth((t - end + .05f) / .35f);
        if (mark != null) mark.setAlpha(Math.max(1 - last, 1 - fade));
        if (shown != null && shown.bitmap != null) {
            float[] pose = pose(t, getWidth(), getHeight(), target());
            float x = pose[1] + (shown.x - PIVOT_X) * pose[0], y = pose[2] + (shown.y - PIVOT_Y) * pose[0];
            place.set(x, y, x + shown.bitmap.getWidth() * pose[0], y + shown.bitmap.getHeight() * pose[0]);
            paint.setAlpha(Math.round(255 * fade * last));
            canvas.drawBitmap(shown.bitmap, null, place, paint);
        }
        if (fade <= 0 || t > end + .35f) { post(this::finish); return; }
        postInvalidateOnAnimation();
    }

    private void skip() {
        if (leaving < 0) leaving = SystemClock.uptimeMillis();
        if (began < 0) finish(); else invalidate();
    }

    private void finish() {
        if (over) return;
        over = true;
        synchronized (ready) { ready.clear(); ready.notifyAll(); }
        if (mark != null) mark.setAlpha(1);
        done.run();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        over = true;
        if (mark != null) mark.setAlpha(1);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) skip();
        return true;
    }

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) return super.onKeyDown(code, event);
        skip();
        return true;
    }

    @Override public boolean onKeyUp(int code, KeyEvent event) {
        return code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN || super.onKeyUp(code, event);
    }
}
