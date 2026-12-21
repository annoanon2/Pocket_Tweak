package dev.nova.deck;

import android.view.MotionEvent;
import android.view.View;
import java.util.WeakHashMap;

/**
 * A swipe that starts at the very top edge and travels down is Android opening the notification
 * shade. The dashboard sits above the shade, so it closes instead of covering it.
 */
final class ShadeSwipePolicy {
    private static final WeakHashMap<View, float[]> starts = new WeakHashMap<>();

    private ShadeSwipePolicy() {}

    /** Returns true once, when the gesture is recognised. */
    static boolean track(View root, MotionEvent event) {
        float density = root.getResources().getDisplayMetrics().density;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (startsAtTopEdge(event.getRawY(), density))
                    starts.put(root, new float[] {event.getRawX(), event.getRawY()});
                else
                    starts.remove(root);
                return false;
            case MotionEvent.ACTION_MOVE: {
                float[] start = starts.get(root);
                if (start == null)
                    return false;
                if (isShadePull(event.getRawX() - start[0], event.getRawY() - start[1], density)) {
                    starts.remove(root);
                    return true;
                }
                return false;
            }
            default:
                starts.remove(root);
                return false;
        }
    }

    static boolean startsAtTopEdge(float rawY, float density) {
        return rawY <= 24 * density;
    }

    static boolean isShadePull(float dx, float dy, float density) {
        return dy > 40 * density && Math.abs(dx) < dy;
    }
}
