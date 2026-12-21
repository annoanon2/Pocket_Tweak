package dev.nova.deck;

import static org.junit.Assert.*;

import android.view.KeyEvent;
import org.junit.Test;

public class Round098Test {
    @Test
    public void unusedPadButtonsAreSwallowedSoClosingNeverPressesTheFocusedTile() {
        // The default shortcut (right stick) and the other buttons the dashboard has no use for.
        assertTrue(DashboardInputPolicy.strayButton(KeyEvent.KEYCODE_BUTTON_THUMBR));
        assertTrue(DashboardInputPolicy.strayButton(KeyEvent.KEYCODE_BUTTON_THUMBL));
        assertTrue(DashboardInputPolicy.strayButton(KeyEvent.KEYCODE_BUTTON_START));
        assertTrue(DashboardInputPolicy.strayButton(KeyEvent.KEYCODE_BUTTON_SELECT));
        assertTrue(DashboardInputPolicy.strayButton(KeyEvent.KEYCODE_BUTTON_MODE));
    }

    @Test
    public void navigationButtonsStillReachTheDashboard() {
        int[] keys = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_BACK};
        for (int key : keys) {
            assertFalse(DashboardInputPolicy.strayButton(key));
            assertTrue(DashboardInputPolicy.navigationKey(key));
        }
        assertFalse(DashboardInputPolicy.navigationKey(KeyEvent.KEYCODE_BUTTON_THUMBR));
    }
}
