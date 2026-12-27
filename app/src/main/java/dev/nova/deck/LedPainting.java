package dev.nova.deck;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;

/**
 * A midsummer bonfire as an LED picture, to judge colours by while tuning the screen: deep blue
 * and fire, dark grass, white, red and skin. Drawn for this app after Nikolai Astrup's paintings
 * (1880-1928, public domain). It fills whatever part of its place is on screen: the ground stays
 * at the bottom and the night sky reaches as high as there is room. The fire burns while someone
 * is there and rests after a minute.
 */
final class LedPainting extends View {
    /** The whole picture in LEDs; the sheet holds the moving part, everything above it stands still. */
    static final int ACROSS = 128, DOWN = 168, MOVING = 64, FRAMES = 24, COLUMNS = 6;
    private static final long STEP = 90, REST = 60_000;
    private final Bitmap sheet, sky;
    private final Paint plain = new Paint(), soft = new Paint(Paint.FILTER_BITMAP_FLAG), dots = new Paint();
    private final Rect from = new Rect();
    private final RectF to = new RectF(), window = new RectF();
    private final Path corners = new Path();
    private final Matrix grid = new Matrix();
    private final int[] own = new int[2], outer = new int[2];
    private final ViewTreeObserver.OnScrollChangedListener follow = this::invalidate;
    private BitmapShader tiles;
    private long woken = SystemClock.uptimeMillis();
    private int cell = 1, frame;

    LedPainting(Context context) {
        super(context);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        sheet = BitmapFactory.decodeResource(getResources(), R.drawable.midsummer_night, options);
        sky = BitmapFactory.decodeResource(getResources(), R.drawable.midsummer_sky, options);
        plain.setFilterBitmap(false);
        soft.setBlendMode(BlendMode.PLUS);
        soft.setAlpha(80);
        setContentDescription("Midsummer night bonfire, a picture for judging colours");
    }

    /** The sliders were touched: the fire burns again. */
    void wake() {
        woken = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) wake();
        return super.onTouchEvent(event);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(follow);
    }

    @Override protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnScrollChangedListener(follow);
        super.onDetachedFromWindow();
    }

    @Override protected void onMeasure(int width, int height) {
        // As tall as the sliders beside it; alone it asks for a small picture.
        setMeasuredDimension(MeasureSpec.getSize(width), MeasureSpec.getMode(height) == MeasureSpec.EXACTLY
                ? MeasureSpec.getSize(height) : ControlStyle.dp(getContext(), 130));
    }

    /** LED size: whole pixels, wide enough to fill the width and tall enough for the height. */
    static int cell(int width, int height) {
        return Math.max(1, Math.max((width + ACROSS - 9) / (ACROSS - 8), (height + DOWN - 1) / DOWN));
    }

    /**
     * The part of the column to fill: what is on screen, but never less than half of the smallest
     * useful picture, and never outside the column. hidden is how far the column's top is above
     * the screen's (negative: below), all in pixels.
     */
    static int[] visible(int hidden, int screen, int column, int least, int gap) {
        int top = hidden <= 0 ? 0 : hidden + gap, bottom = Math.min(column, hidden + screen - gap);
        if (bottom - top < least) {
            if (hidden > 0) top = Math.max(0, bottom - least);
            bottom = Math.min(column, Math.max(bottom, top + least));
            top = Math.max(0, Math.min(top, bottom - least));
        }
        return new int[] {top, bottom};
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        cell = cell(width, height);
        // One LED: a clear rounded square in a dark frame, repeated over the picture.
        Bitmap tile = Bitmap.createBitmap(cell, cell, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(tile);
        canvas.drawColor(0xE6050505);
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        float gap = Math.max(.5f, cell * .08f);
        canvas.drawRoundRect(gap, gap, cell - gap, cell - gap, cell * .22f, cell * .22f, clear);
        tiles = new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        dots.setShader(tiles);
    }

    private void place() {
        View scroll = this;
        while (scroll != null && !(scroll instanceof ScrollView)) scroll = scroll.getParent() instanceof View ? (View) scroll.getParent() : null;
        int[] part = {0, getHeight()};
        if (scroll != null) {
            getLocationInWindow(own);
            scroll.getLocationInWindow(outer);
            part = visible(outer[1] - own[1], scroll.getHeight(), getHeight(), ControlStyle.dp(getContext(), 120), ControlStyle.dp(getContext(), 8));
        }
        window.set(0, part[0], getWidth(), part[1]);
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        boolean burning = ValueAnimator.areAnimatorsEnabled() && now - woken < REST;
        if (burning) frame = (int) (now / STEP % FRAMES);
        place();
        float round = ControlStyle.dp(getContext(), 14), left = Math.round(getWidth() / 2f - cell * ACROSS / 2f), ground = window.bottom;
        corners.reset();
        corners.addRoundRect(window, round, round, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(corners);
        paint(canvas, left, ground, plain);
        grid.setTranslate(left, ground);
        tiles.setLocalMatrix(grid);
        canvas.drawRect(window, dots);
        // Its light spills over the gaps.
        paint(canvas, left, ground, soft);
        canvas.restore();
        if (burning) postInvalidateDelayed(STEP - now % STEP);
    }

    private void paint(Canvas canvas, float left, float ground, Paint paint) {
        int x = frame % COLUMNS * ACROSS, y = frame / COLUMNS * MOVING;
        float middle = ground - cell * MOVING;
        from.set(x, y, x + ACROSS, y + MOVING);
        to.set(left, middle, left + cell * ACROSS, ground);
        canvas.drawBitmap(sheet, from, to, paint);
        from.set(0, 0, ACROSS, DOWN - MOVING);
        to.set(left, ground - cell * DOWN, left + cell * ACROSS, middle);
        canvas.drawBitmap(sky, from, to, paint);
    }
}
