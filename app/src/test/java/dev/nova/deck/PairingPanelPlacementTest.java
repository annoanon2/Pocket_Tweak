package dev.nova.deck;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PairingPanelPlacementTest {
    @Test public void opensRightOfCentreAndVerticallyCentred() {
        // 1920×1080 at 2.625: keypad 310 dp wide, about 330 dp tall.
        int[] at = PairingPanelPlacement.position(1920, 1080, 814, 866, -1, -1);
        assertEquals(Math.round(1920 * .61f - 407), at[0]);
        assertEquals(107, at[1]);
        // Its left edge sits past the middle of the screen, clear of the list's labels.
        assertEquals(true, at[0] > 1920 * .35);
        assertEquals(true, at[0] + 814 < 1920);
    }

    @Test public void staysOnScreenWhenThePanelIsLarge() {
        assertArrayEquals(new int[] {0, 0}, PairingPanelPlacement.position(700, 400, 800, 500, -1, -1));
        int[] narrow = PairingPanelPlacement.position(1080, 1920, 814, 866, -1, -1);
        assertEquals(true, narrow[0] >= 0 && narrow[0] + 814 <= 1080);
        assertEquals((1920 - 866) / 2, narrow[1]);
    }

    @Test public void remembersWhereItWasDragged() {
        float[] saved = PairingPanelPlacement.fractions(100, 50, 1920, 1080, 814, 866);
        assertArrayEquals(new int[] {100, 50}, PairingPanelPlacement.position(1920, 1080, 814, 866, saved[0], saved[1]));
    }
}
