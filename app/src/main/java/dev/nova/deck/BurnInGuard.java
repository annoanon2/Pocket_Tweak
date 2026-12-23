package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.json.JSONObject;

/**
 * Burn-in protection for OLED screens. When nobody has touched anything for the chosen time and the
 * picture hasn't changed, a screensaver covers every screen that shows its own content. Any touch,
 * button or D-pad press removes it, and that first press doesn't reach the app underneath.
 * Needs system controls: the helper reports input on all screens and takes the small snapshots.
 */
final class BurnInGuard {
    static final String PREFS = "burnin", ENABLED = "enabled", MINUTES = "minutesIndex", STYLE = "style";
    static final String[] STYLES = {"Clock", "Black", "Dim"};
    private static final long TICK_MS = 15_000L, SHOWING_TICK_MS = 1_000L;

    private static volatile BurnInGuard current;

    private final OverlayService service;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<View> windows = new ArrayList<>();
    private final Set<Integer> swallowedKeys = new HashSet<>();
    private final Random random = new Random();
    private String[] lastMaps = new String[2];
    private long unchangedSince = SystemClock.uptimeMillis();
    private boolean started, showing, busy;

    BurnInGuard(OverlayService service) {
        this.service = service;
    }

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(ENABLED, false);
    }

    void start() {
        current = this;
        if (started) return;
        started = true;
        main.postDelayed(tick, TICK_MS);
    }

    void stop() {
        started = false;
        main.removeCallbacks(tick);
        hide();
        if (current == this) current = null;
    }

    /** Settings changed: start over, and take down a screensaver if the feature was turned off. */
    void reset() {
        lastMaps = new String[2];
        unchangedSince = SystemClock.uptimeMillis();
        if (!enabled(service)) hide();
    }

    /** From the accessibility key filter: true when the key only woke the screensaver. */
    static boolean consumeKey(KeyEvent event) {
        BurnInGuard guard = current;
        if (guard == null) return false;
        int code = event.getKeyCode();
        if (guard.showing && event.getAction() == KeyEvent.ACTION_DOWN) {
            guard.swallowedKeys.add(code);
            guard.main.post(guard::hide);
            return true;
        }
        if (event.getAction() == KeyEvent.ACTION_UP && guard.swallowedKeys.remove(code)) return true;
        return guard.showing;
    }

    private final Runnable tick = this::tick;

    private void tick() {
        if (!started) return;
        main.removeCallbacks(tick);
        DeckController controller = service.controllerOrNull();
        PowerManager power = (PowerManager) service.getSystemService(Context.POWER_SERVICE);
        boolean screenOn = power == null || power.isInteractive();
        if (!enabled(service) || controller == null || busy || !screenOn) {
            if (!screenOn) hide();
            reset();
            main.postDelayed(tick, TICK_MS);
            return;
        }
        busy = true;
        controller.helperRequest("input_idle", new JSONObject(), reply -> {
            busy = false;
            if (!started) return;
            if (reply == null || !reply.optBoolean("available", false)) {
                main.postDelayed(tick, TICK_MS);
                return;
            }
            long idle = reply.optLong("idleMs", 0);
            if (showing) {
                if (idle < 1_500L) hide();
                main.postDelayed(tick, showing ? SHOWING_TICK_MS : TICK_MS);
                return;
            }
            if (idle < BurnInPolicy.SAMPLE_AFTER_IDLE_MS) {
                lastMaps = new String[2];
                unchangedSince = SystemClock.uptimeMillis();
                main.postDelayed(tick, TICK_MS);
                return;
            }
            sample(controller, idle);
        });
    }

    private void sample(DeckController controller, long idle) {
        boolean external = controller.state.externalConnected;
        busy = true;
        controller.helperRequest("screen_thumb", thumbArgs(0), first -> {
            if (!external) { busy = false; judge(idle, map(first), null); return; }
            controller.helperRequest("screen_thumb", thumbArgs(1), second -> { busy = false; judge(idle, map(first), map(second)); });
        });
    }

    private void judge(long idle, String handheld, String top) {
        if (!started) return;
        String[] maps = {handheld, top};
        boolean changed = false;
        for (int i = 0; i < 2; i++)
            if (maps[i] != null && BurnInPolicy.changed(lastMaps[i], maps[i])) changed = true;
        lastMaps = maps;
        long now = SystemClock.uptimeMillis();
        if (changed) unchangedSince = now;
        boolean allDark = (handheld == null || BurnInPolicy.dark(handheld)) && (top == null || BurnInPolicy.dark(top));
        int minutes = BurnInPolicy.minutes(prefs(service).getInt(MINUTES, BurnInPolicy.DEFAULT_MINUTES_INDEX));
        if (!allDark && (handheld != null || top != null) && BurnInPolicy.shouldShow(idle, now - unchangedSince, minutes))
            show();
        main.postDelayed(tick, showing ? SHOWING_TICK_MS : TICK_MS);
    }

    private static JSONObject thumbArgs(int screen) {
        try { return new JSONObject().put("screen", screen); } catch (Exception impossible) { return new JSONObject(); }
    }

    private static String map(JSONObject reply) {
        String map = reply == null ? null : reply.optString("map", null);
        return map == null || map.isEmpty() ? null : map;
    }

    private void show() {
        if (showing) return;
        int style = Math.max(0, Math.min(STYLES.length - 1, prefs(service).getInt(STYLE, 0)));
        DisplayManager displays = (DisplayManager) service.getSystemService(Context.DISPLAY_SERVICE);
        // The handheld screen always; another screen only when it shows its own content (a mirrored
        // screen already copies the handheld one).
        List<Display> targets = new ArrayList<>();
        Display handheld = displays.getDisplay(Display.DEFAULT_DISPLAY);
        if (handheld != null) targets.add(handheld);
        if (DesktopMode.enabled(service))
            for (Display display : displays.getDisplays())
                if (display.getDisplayId() != Display.DEFAULT_DISPLAY && display.getState() == Display.STATE_ON
                        && (display.getFlags() & Display.FLAG_PRIVATE) == 0) targets.add(display);
        for (Display display : targets) {
            try { windows.add(addWindow(display, style)); } catch (RuntimeException refused) {}
        }
        showing = !windows.isEmpty();
    }

    private View addWindow(Display display, int style) {
        int type = DeckAccessibilityService.connected != null ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
                : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        Context window = DeckAccessibilityService.connected != null
                ? DeckAccessibilityService.connected.createWindowContext(display, type, null)
                : service.getApplicationContext().createDisplayContext(display).createWindowContext(type, null);
        FrameLayout root = new FrameLayout(window);
        root.setBackgroundColor(style == 2 ? Color.argb(222, 0, 0, 0) : Color.BLACK);
        // Any touch wakes it, and the touch stays here.
        root.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) main.post(this::hide);
            return true;
        });
        root.setOnGenericMotionListener((v, event) -> { main.post(this::hide); return true; });
        if (style == 0) {
            TextView clock = new TextView(window);
            clock.setTextColor(Color.argb(110, 255, 255, 255));
            clock.setTextSize(44);
            clock.setTypeface(ControlStyle.MEDIUM);
            root.addView(clock, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
            drift(root, clock);
        }
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1, -1, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, android.graphics.PixelFormat.TRANSLUCENT);
        params.setFitInsetsTypes(0);
        params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        params.setTitle("Pocket_Tweak burn-in protection");
        ((WindowManager) window.getSystemService(Context.WINDOW_SERVICE)).addView(root, params);
        return root;
    }

    /** The clock moves to a new spot every 30 seconds, so it never burns in itself. */
    private void drift(FrameLayout root, TextView clock) {
        if (!showing && !windows.isEmpty() && !windows.contains(root)) return;
        clock.setText(android.text.format.DateFormat.getTimeFormat(service).format(new java.util.Date()));
        root.post(() -> {
            int w = root.getWidth() - clock.getWidth(), h = root.getHeight() - clock.getHeight();
            if (w > 0 && h > 0) {
                clock.setTranslationX(random.nextInt(w));
                clock.setTranslationY(random.nextInt(h));
            }
        });
        main.postDelayed(() -> { if (showing && root.isAttachedToWindow()) drift(root, clock); }, 30_000L);
    }

    void hide() {
        boolean was = showing;
        showing = false;
        for (View view : windows) {
            try { ((WindowManager) view.getContext().getSystemService(Context.WINDOW_SERVICE)).removeView(view); } catch (RuntimeException ignored) {}
        }
        windows.clear();
        if (was) {
            lastMaps = new String[2];
            unchangedSince = SystemClock.uptimeMillis();
            main.removeCallbacks(tick);
            main.postDelayed(tick, TICK_MS);
        }
    }
}
