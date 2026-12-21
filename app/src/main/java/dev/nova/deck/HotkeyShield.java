package dev.nova.deck;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.util.ArrayList;
import java.util.List;

/**
 * While the dashboard shortcut is held, an invisible window takes controller focus on each
 * screen: the game or frontend underneath no longer sees the D-pad and buttons, and the D-pad
 * (keys or hat) changes brightness (←/→) and volume (↑/↓) right away, with a small readout.
 */
final class HotkeyShield {
    /** When a hotkey last ran here; the same chord arriving later from the helper is dropped. */
    static volatile long lastHandled;

    private final AccessibilityService service;
    private final List<Shield> shields = new ArrayList<>();
    private boolean used;

    HotkeyShield(AccessibilityService service) {
        this.service = service;
    }

    boolean showing() {
        return !shields.isEmpty();
    }

    void show() {
        if (showing())
            return;
        used = false;
        DisplayManager displays = service.getSystemService(DisplayManager.class);
        if (displays == null)
            return;
        for (Display display : displays.getDisplays()) {
            if (display.getState() != Display.STATE_ON || (display.getFlags() & Display.FLAG_PRIVATE) != 0)
                continue;
            try {
                Context context = service.createDisplayContext(display)
                        .createWindowContext(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null);
                WindowManager windows = context.getSystemService(WindowManager.class);
                Shield shield = new Shield(context, windows);
                WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1, -1,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT);
                params.gravity = Gravity.TOP | Gravity.LEFT;
                params.setTitle("Pocket_Tweak hotkeys");
                windows.addView(shield, params);
                shield.requestFocus();
                shields.add(shield);
            } catch (RuntimeException unavailable) {
                // that screen can't take an overlay right now
            }
        }
    }

    /** Removes the windows; true when a hotkey was used while the shortcut was held. */
    boolean hide() {
        for (Shield shield : shields)
            try {
                shield.windows.removeView(shield);
            } catch (RuntimeException ignored) {
            }
        shields.clear();
        boolean wasUsed = used;
        used = false;
        return wasUsed;
    }

    /** A D-pad key while the shortcut is held: runs the hotkey and swallows the key. */
    boolean key(KeyEvent event) {
        if (!showing())
            return false;
        int code = event.getKeyCode();
        String action = action(code);
        if (action == null)
            return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN)
            run(action);
        return true;
    }

    static String action(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Hotkeys.BRIGHTER;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Hotkeys.DIMMER;
            case KeyEvent.KEYCODE_DPAD_UP: return Hotkeys.LOUDER;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Hotkeys.QUIETER;
            default: return null;
        }
    }

    private void run(String action) {
        OverlayService overlay = OverlayService.current;
        if (overlay == null)
            return;
        used = true;
        lastHandled = SystemClock.uptimeMillis();
        overlay.runHotkey(action, readout -> {
            for (Shield shield : shields) {
                shield.readout = readout;
                shield.readoutUntil = SystemClock.uptimeMillis() + 1200;
                shield.invalidate();
            }
        });
    }

    private final class Shield extends View {
        final WindowManager windows;
        String readout = "";
        long readoutUntil;
        private int hatX, hatY;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Shield(Context context, WindowManager windows) {
            super(context);
            this.windows = windows;
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        // Everything the controller sends while the shortcut is held stops here.
        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            String action = action(keyCode);
            if (action != null)
                run(action);
            return true;
        }

        @Override
        public boolean onKeyUp(int keyCode, KeyEvent event) {
            return true;
        }

        @Override
        public boolean onGenericMotionEvent(MotionEvent event) {
            if ((event.getSource() & InputDevice.SOURCE_JOYSTICK) == 0 && (event.getSource() & InputDevice.SOURCE_GAMEPAD) == 0)
                return true;
            int x = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X)), y = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
            if (x != hatX && x != 0)
                run(x > 0 ? Hotkeys.BRIGHTER : Hotkeys.DIMMER);
            if (y != hatY && y != 0)
                run(y < 0 ? Hotkeys.LOUDER : Hotkeys.QUIETER);
            hatX = x;
            hatY = y;
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (readout.isEmpty() || SystemClock.uptimeMillis() > readoutUntil)
                return;
            float d = getResources().getDisplayMetrics().density;
            paint.setTextSize(15 * d);
            paint.setTypeface(ControlStyle.MEDIUM);
            float width = paint.measureText(readout) + 32 * d, height = 38 * d;
            RectF pill = new RectF((getWidth() - width) / 2f, 28 * d, (getWidth() + width) / 2f, 28 * d + height);
            paint.setColor(ControlStyle.ELEVATED | 0xff000000);
            canvas.drawRoundRect(pill, height / 2, height / 2, paint);
            paint.setColor(ControlStyle.TEXT | 0xff000000);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(readout, getWidth() / 2f, pill.centerY() + 5.2f * d, paint);
            postInvalidateDelayed(Math.max(16, readoutUntil - SystemClock.uptimeMillis()));
        }
    }
}
