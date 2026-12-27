package dev.nova.deck;

import static org.junit.Assert.*;
import android.view.KeyEvent;
import org.junit.Test;

public class DirectionKeysTest {
    @Test public void onePressArrivingTwiceMovesOnce() {
        DashboardInputPolicy.Directions keys = new DashboardInputPolicy.Directions();
        int down = KeyEvent.KEYCODE_DPAD_DOWN;
        assertFalse(keys.repeats(down, false, 1000));
        assertTrue(keys.repeats(down, true, 1010));
        // Holding, and the next press of the same kind, still move.
        assertFalse(keys.repeats(down, false, 1050));
        assertFalse(keys.repeats(down, true, 1400));
        assertFalse(keys.repeats(down, true, 1450));
        assertFalse(keys.repeats(KeyEvent.KEYCODE_DPAD_UP, false, 1460));
    }
}
