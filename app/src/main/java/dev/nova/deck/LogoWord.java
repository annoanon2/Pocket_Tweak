package dev.nova.deck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** "pocket tweak" in the pixel letters of the app icon, softly glowing. Drawn once, then only copied. */
final class LogoWord extends View {
    static final int LINE = 0, STACKED = 1, UNDERSCORE = 2, CORNER = 3;
    /** Which arrangement the dashboard uses. */
    static int style = LINE;

    private static final String[] POCKET = {
            "...............#..........#.", "...............#..........#.", "###...##...###.#..#..##..###",
            "#..#.#..#.#....###..####..#.", "#..#.#..#.#....#.#..#.....#.", "###...##...###.#..#..###..##",
            "#...........................", "#..........................."};
    private static final String[] TWEAK = {
            ".#..................#...", ".#..................#...", "###.#...#..##...###.#..#",
            ".#..#.#.#.####.#..#.###.", ".#..#.#.#.#....#..#.#.#.", ".##..#.#...###..###.#..#"};
    private static final String[] UNDER = {"#######"};

    private final int look = style;
    private final float cell;
    private Bitmap picture;
    private int paintedWhite, paintedRed;

    LogoWord(Context context) {
        super(context);
        cell = getResources().getDisplayMetrics().density * (look == CORNER ? 1.62f : look == STACKED ? 2.3f : 2.4f);
        setContentDescription("Pocket_Tweak, dashboard menu");
    }

    private int columns() {
        return look == STACKED ? 28 : look == CORNER ? 36 : look == UNDERSCORE ? 61 : 55;
    }

    private int rows() {
        return look == STACKED ? 15 : look == CORNER ? 24 : 8;
    }

    /** Room around the letters for the glow. */
    private float edge() {
        return cell * (look == CORNER ? 1.2f : 2.5f);
    }

    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(resolveSize(Math.round(columns() * cell + 2 * edge()), width),
                resolveSize(Math.round(rows() * cell + 2 * edge()), height));
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        picture = null;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (getWidth() == 0 || getHeight() == 0)
            return;
        if (picture == null || paintedWhite != ControlStyle.TEXT || paintedRed != ControlStyle.LIGHT)
            picture = paint();
        canvas.drawBitmap(picture, 0, 0, null);
        if (isFocused()) {
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(cell * .6f);
            ring.setColor(ControlStyle.TEXT);
            canvas.drawRoundRect(cell, cell, getWidth() - cell, getHeight() - cell, 5 * cell, 5 * cell, ring);
        }
    }

    private Bitmap paint() {
        Bitmap bitmap = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(edge(), (getHeight() - rows() * cell) / 2f);
        int white = ControlStyle.TEXT, red = ControlStyle.LIGHT;
        paintedWhite = white;
        paintedRed = red;
        // Dark letters on a light theme get no glow: it would only look smudged.
        for (int pass = ControlStyle.light() ? 1 : 0; pass < 2; pass++) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            if (pass == 0) {
                paint.setMaskFilter(new BlurMaskFilter(cell * 1.7f, BlurMaskFilter.Blur.NORMAL));
            }
            word(canvas, POCKET, 0, 0, false, white, paint, pass);
            if (look == LINE)
                word(canvas, TWEAK, 31, 0, false, red, paint, pass);
            else if (look == STACKED)
                word(canvas, TWEAK, 4, 9, false, red, paint, pass);
            else if (look == UNDERSCORE) {
                word(canvas, UNDER, 29, 5, false, red, paint, pass);
                word(canvas, TWEAK, 37, 0, false, white, paint, pass);
            } else
                word(canvas, TWEAK, 30, 0, true, red, paint, pass);
        }
        return bitmap;
    }

    private void word(Canvas canvas, String[] letters, int left, int top, boolean turned, int color, Paint paint, int pass) {
        paint.setColor(pass == 0 ? color & 0xffffff | 0x66000000 : color);
        float gap = cell * .11f;
        for (int y = 0; y < letters.length; y++)
            for (int x = 0; x < letters[y].length(); x++)
                if (letters[y].charAt(x) == '#') {
                    float px = (left + (turned ? letters.length - 1 - y : x)) * cell, py = (top + (turned ? x : y)) * cell;
                    canvas.drawRect(px + gap, py + gap, px + cell - gap, py + cell - gap, paint);
                }
    }
}
