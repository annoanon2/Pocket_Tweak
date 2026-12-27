package dev.nova.deck;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import java.util.WeakHashMap;

/**
 * Click sounds and haptics for whole surfaces (Settings, dialogs): a tap on anything clickable,
 * the A button, and D-pad moves between controls, the same as on the dashboard.
 */
final class UiFeedback {
    private static final WeakHashMap<View, float[]> downs = new WeakHashMap<>();
    private static final WeakHashMap<View, Long> lastNavigation = new WeakHashMap<>();

    private UiFeedback() {}

    /** Call from the root's dispatchTouchEvent. */
    static void touch(View root, MotionEvent event) {
        LampGlow.calm(false, SystemClock.uptimeMillis());
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downs.put(root, new float[] {event.getRawX(), event.getRawY(), SystemClock.uptimeMillis()});
                break;
            case MotionEvent.ACTION_UP: {
                float[] down = downs.remove(root);
                if (down == null)
                    return;
                int slop = ViewConfiguration.get(root.getContext()).getScaledTouchSlop();
                boolean tap = Math.abs(event.getRawX() - down[0]) < slop && Math.abs(event.getRawY() - down[1]) < slop
                        && SystemClock.uptimeMillis() - down[2] < ViewConfiguration.getLongPressTimeout();
                if (!tap)
                    return;
                View target = clickableAt(root, event.getRawX(), event.getRawY());
                if (target != null && !(target instanceof SettingsKit.DotSlider)) {
                    UiSounds.click(root.getContext());
                    Haptics.click(target);
                } else
                    // After the view itself had its say, so a slider or switch isn't felt twice.
                    root.post(() -> Haptics.tap(root, (long) down[2]));
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                downs.remove(root);
                break;
            default:
                break;
        }
    }

    /** Call from the root's dispatchKeyEvent before it handles the key. */
    static void key(View root, KeyEvent event) {
        LampGlow.calm(false, SystemClock.uptimeMillis());
        if (event.getAction() != KeyEvent.ACTION_DOWN)
            return;
        int key = event.getKeyCode();
        if (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN
                || key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT)
            lastNavigation.put(root, SystemClock.uptimeMillis());
    }

    /** A for "pressed": the focused control is about to be clicked. */
    static void pressed(View target) {
        if (target == null)
            return;
        UiSounds.click(target.getContext());
        Haptics.click(target);
    }

    /** D-pad focus moves inside root make the lighter navigation click. */
    static void installFocusSounds(View root) {
        ViewTreeObserver.OnGlobalFocusChangeListener listener = (oldFocus, newFocus) -> {
            Long at = lastNavigation.get(root);
            if (at == null || SystemClock.uptimeMillis() - at > 300 || newFocus == null || oldFocus == newFocus)
                return;
            if (!isInside(root, newFocus))
                return;
            lastNavigation.remove(root);
            UiSounds.navigate(root.getContext());
            Haptics.navigate(newFocus);
        };
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnGlobalFocusChangeListener(listener);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnGlobalFocusChangeListener(listener);
            }
        });
    }

    private static boolean isInside(View root, View view) {
        for (Object p = view; p instanceof View; p = ((View) p).getParent())
            if (p == root)
                return true;
        return false;
    }

    static View clickableAt(View view, float rawX, float rawY) {
        if (view.getVisibility() != View.VISIBLE || !contains(view, rawX, rawY))
            return null;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View deeper = clickableAt(group.getChildAt(i), rawX, rawY);
                if (deeper != null)
                    return deeper;
            }
        }
        return view.isClickable() && view.isEnabled() && !(view instanceof android.widget.ScrollView)
                && view.getParent() instanceof View ? view : null;
    }

    private static boolean contains(View view, float rawX, float rawY) {
        int[] at = new int[2];
        view.getLocationOnScreen(at);
        return rawX >= at[0] && rawX < at[0] + view.getWidth() && rawY >= at[1] && rawY < at[1] + view.getHeight();
    }
}
