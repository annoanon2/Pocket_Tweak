package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * Dual-screen animation: while the dashboard is open on the handheld, the top screen shows a
 * calm, slowly moving backdrop in the theme's colours, in the spirit of the Wii U menu. The
 * window never takes touches or focus, and its transparency is set in Settings → Dashboard.
 */
final class DualScreenAnimation {
    static final String PREFS = "ui", ENABLED = "dualAnimation", TRANSPARENCY = "dualAnimationTransparency";
    private View view;
    private WindowManager windows;

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(ENABLED, false);
    }

    static void setEnabled(Context context, boolean on) {
        prefs(context).edit().putBoolean(ENABLED, on).apply();
    }

    static int transparency(Context context) {
        return Math.max(0, Math.min(90, prefs(context).getInt(TRANSPARENCY, 20)));
    }

    static void setTransparency(Context context, int percent) {
        prefs(context).edit().putInt(TRANSPARENCY, Math.max(0, Math.min(90, percent))).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    boolean showing() {
        return view != null;
    }

    /** Shows the animation on a display; does nothing if it is already there. */
    void show(Context context, int displayId) {
        if (view != null || displayId <= 0)
            return;
        Display display = ((DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE))
                .getDisplay(displayId);
        if (display == null)
            return;
        try {
            int type = DeckAccessibilityService.connected != null
                    ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                    : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
            Context window = DeckAccessibilityService.connected != null
                    ? DeckAccessibilityService.connected.createWindowContext(display, type, null)
                    : context.getApplicationContext().createDisplayContext(display)
                              .createWindowContext(type, null);
            windows = (WindowManager) window.getSystemService(Context.WINDOW_SERVICE);
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1, -1, type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_FULLSCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.setTitle("Pocket_Tweak dual-screen animation");
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            params.setFitInsetsTypes(0);
            Backdrop backdrop = new Backdrop(window);
            backdrop.setAlpha(1f - transparency(context) / 100f);
            view = backdrop;
            windows.addView(view, params);
        } catch (RuntimeException unavailable) {
            view = null;
        }
    }

    void hide() {
        if (view == null)
            return;
        try {
            windows.removeView(view);
        } catch (RuntimeException ignored) {
        }
        view = null;
    }

    static final String[] STYLES = {"ribbons", "aurora", "dots", "stars", "waves"};
    static final String[] STYLE_LABELS = {"Ribbons", "Aurora", "Dot wave", "Stars", "Waves"};
    static final String[] WEATHER = {"dust", "rain", "snow", "none"};
    static final String[] WEATHER_LABELS = {"Dust", "Rain", "Snow", "None"};

    static String style(Context context) {
        String value = prefs(context).getString("dualAnimationStyle", STYLES[0]);
        return java.util.Arrays.asList(STYLES).contains(value) ? value : STYLES[0];
    }

    static void setStyle(Context context, String value) {
        prefs(context).edit().putString("dualAnimationStyle", value).apply();
    }

    static String weather(Context context) {
        String value = prefs(context).getString("dualAnimationWeather", WEATHER[0]);
        return java.util.Arrays.asList(WEATHER).contains(value) ? value : WEATHER[0];
    }

    static void setWeather(Context context, String value) {
        prefs(context).edit().putString("dualAnimationWeather", value).apply();
    }

    /**
     * The animated scene: a backdrop style plus a weather layer on top. Frames are throttled to
     * about 30 per second, and everything is computed from the clock (no per-frame state), so it
     * stays light and only runs while the dashboard is open.
     */
    static final class Backdrop extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final long start = SystemClock.uptimeMillis();
        private long lastFrame;
        private final float[][] motes = new float[90][4];
        private final String style, weather;

        Backdrop(Context context) {
            super(context);
            style = style(context);
            weather = weather(context);
            java.util.Random random = new java.util.Random(11);
            for (float[] mote : motes) {
                mote[0] = random.nextFloat();
                mote[1] = random.nextFloat();
                mote[2] = .4f + random.nextFloat() * .9f;
                mote[3] = random.nextFloat();
            }
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
            float t = (SystemClock.uptimeMillis() - start) / 1000f;
            ThemePalette p = ControlStyle.palette();
            int base = p.background, card = p.surface;
            // Soft vertical wash that drifts slowly between the background and card colours.
            float drift = (float) (Math.sin(t * .12) * .5 + .5);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, 0, h,
                    ThemePalette.blend(base, card, .35f + .3f * drift),
                    ThemePalette.blend(base, card, .9f - .3f * drift), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            switch (style) {
                case "aurora": aurora(canvas, w, h, t, p); break;
                case "dots": dots(canvas, w, h, t, d, p); break;
                case "stars": stars(canvas, w, h, t, d, p); break;
                case "waves": waves(canvas, w, h, t, p); break;
                default: ribbons(canvas, w, h, t, d, p); break;
            }
            switch (weather) {
                case "rain": rain(canvas, w, h, t, d, p); break;
                case "snow": snow(canvas, w, h, t, d, p); break;
                case "none": break;
                default: dust(canvas, w, h, t, d, p); break;
            }
            long now = SystemClock.uptimeMillis();
            long wait = Math.max(0, 33 - (now - lastFrame));
            lastFrame = now + wait;
            postInvalidateDelayed(wait);
        }

        /** Flowing ribbons, like the Wii U menu's moving lines, tinted by the theme. */
        private void ribbons(Canvas canvas, float w, float h, float t, float d, ThemePalette p) {
            int[] colors = {p.active, p.accent, p.text};
            for (int i = 0; i < 5; i++) {
                int color = colors[i % colors.length];
                float amp = h * (.05f + .025f * i), y0 = h * (.32f + .1f * i);
                float speed = .22f + .07f * i, freq = 1.4f + .35f * i;
                path.reset();
                for (int x = 0; x <= 48; x++) {
                    float fx = x / 48f;
                    float y = y0 + amp * (float) Math.sin(fx * Math.PI * freq + t * speed + i)
                            + amp * .35f * (float) Math.sin(fx * Math.PI * 3.1 - t * speed * .7);
                    if (x == 0)
                        path.moveTo(0, y);
                    else
                        path.lineTo(fx * w, y);
                }
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(d * (10 + 6 * i));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(ControlStyle.withAlpha(color, 16 + 4 * (i % 3)));
                canvas.drawPath(path, paint);
                paint.setStrokeWidth(d * 1.6f);
                paint.setColor(ControlStyle.withAlpha(color, 70));
                canvas.drawPath(path, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        /** Three soft glows drifting slowly across the screen. */
        private void aurora(Canvas canvas, float w, float h, float t, ThemePalette p) {
            int[] colors = {p.active, p.accent, p.text};
            for (int i = 0; i < 3; i++) {
                float cx = w * (.5f + .38f * (float) Math.sin(t * (.05f + .02f * i) + i * 2.1f));
                float cy = h * (.45f + .3f * (float) Math.cos(t * (.04f + .015f * i) + i * 1.3f));
                float r = Math.max(w, h) * (.45f + .08f * (float) Math.sin(t * .3f + i));
                paint.setShader(new android.graphics.RadialGradient(cx, cy, r,
                        ControlStyle.withAlpha(colors[i], i == 2 ? 26 : 70), 0x00000000, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, paint);
            }
            paint.setShader(null);
        }

        /** A dot-matrix field with a wave travelling through it. */
        private void dots(Canvas canvas, float w, float h, float t, float d, ThemePalette p) {
            float pitch = d * 18;
            int columns = (int) (w / pitch) + 1, rows = (int) (h / pitch) + 1;
            for (int y = 0; y < rows; y++)
                for (int x = 0; x < columns; x++) {
                    float fx = x / (float) columns, fy = y / (float) rows;
                    float wave = (float) (Math.sin(fx * 7 + fy * 3 - t * .9) * .5 + .5)
                            * (float) (Math.sin(fy * 5 - t * .4 + fx * 2) * .5 + .5);
                    paint.setColor(ControlStyle.withAlpha(wave > .55f ? p.active : p.text, 18 + Math.round(120 * wave * wave)));
                    canvas.drawCircle(x * pitch + pitch / 2, y * pitch + pitch / 2, d * (1.1f + 2.4f * wave), paint);
                }
        }

        /** Layers of stars drifting sideways, twinkling softly. */
        private void stars(Canvas canvas, float w, float h, float t, float d, ThemePalette p) {
            for (int i = 0; i < motes.length; i++) {
                float[] m = motes[i];
                float layer = .3f + m[2] * .7f;
                float x = (m[0] - t * .006f * layer) % 1f;
                if (x < 0)
                    x += 1f;
                float twinkle = (float) (Math.sin(t * (1.2f + m[3] * 2) + i) * .5 + .5);
                paint.setColor(ControlStyle.withAlpha(i % 7 == 0 ? p.accent : p.text, 40 + Math.round(150 * twinkle * layer)));
                canvas.drawCircle(x * w, m[1] * h, d * (.7f + 1.6f * layer * layer), paint);
            }
        }

        /** Rolling layered waves along the bottom. */
        private void waves(Canvas canvas, float w, float h, float t, ThemePalette p) {
            int[] colors = {p.surface, p.active, p.accent, p.text};
            for (int i = 0; i < 4; i++) {
                float base = h * (.55f + .1f * i), amp = h * (.035f + .01f * i);
                path.reset();
                path.moveTo(0, h);
                for (int x = 0; x <= 40; x++) {
                    float fx = x / 40f;
                    float y = base + amp * (float) Math.sin(fx * Math.PI * (2.2f + i * .4f) + t * (.5f + .15f * i) + i)
                            + amp * .4f * (float) Math.sin(fx * Math.PI * 5 - t * .3f);
                    path.lineTo(fx * w, y);
                }
                path.lineTo(w, h);
                path.close();
                paint.setColor(ControlStyle.withAlpha(colors[i], 34 + 10 * i));
                canvas.drawPath(path, paint);
            }
        }

        /** Dust: specks drifting upwards. */
        private void dust(Canvas canvas, float w, float h, float t, float d, ThemePalette p) {
            for (int i = 0; i < 26; i++) {
                float[] mote = motes[i];
                float y = (mote[1] - t * .02f * mote[2]) % 1f;
                if (y < 0)
                    y += 1f;
                float x = mote[0] + .015f * (float) Math.sin(t * .6 + mote[2] * 9);
                paint.setColor(ControlStyle.withAlpha(p.text, 60 + Math.round(60 * mote[2])));
                canvas.drawCircle(x * w, y * h, d * (1.5f + 2.2f * mote[2]), paint);
            }
        }

        /** Soft rain: thin, slightly slanted streaks. */
        private void rain(Canvas canvas, float w, float h, float t, float d, ThemePalette p) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 70; i++) {
                float[] m = motes[i];
                float speed = .35f + .35f * m[2];
                float y = (m[1] + t * speed) % 1.1f - .05f;
                float x = (m[0] + y * .08f) % 1f;
                float length = h * (.03f + .03f * m[3]);
                paint.setStrokeWidth(d * (.8f + .6f * m[3]));
                paint.setColor(ControlStyle.withAlpha(p.text, 40 + Math.round(50 * m[2])));
                canvas.drawLine(x * w, y * h, x * w - length * .08f, y * h - length, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }

        /** Soft snow: round flakes drifting down and swaying. */
        private void snow(Canvas canvas, float w, float h, float t, float d, ThemePalette p) {
            for (int i = 0; i < 60; i++) {
                float[] m = motes[i];
                float y = (m[1] + t * (.025f + .03f * m[2])) % 1.05f - .025f;
                float x = m[0] + .02f * (float) Math.sin(t * (.5f + m[3]) + i);
                paint.setColor(ControlStyle.withAlpha(0xffffffff, 70 + Math.round(90 * m[2])));
                canvas.drawCircle(x * w, y * h, d * (1.2f + 2.4f * m[2] * m[2]), paint);
            }
        }
    }
}
