package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class DashboardAmbientTest {
    private static int[] filled(int colour) { int[] p = new int[32 * 18]; java.util.Arrays.fill(p, colour); return p; }

    @Test public void aFullScreenDashboardTakesOver() {
        float[] cover = DashboardAmbient.lay(filled(0xFFFF0000), 0, 0, 1, 1, new int[32 * 18]);
        assertArrayEquals(new float[] {1, 1}, cover, .001f);
        assertArrayEquals(new int[] {0xFFFF0000, 0xFFFF0000}, DashboardAmbient.mix(new int[] {0xFF0000FF, 0xFF0000FF}, new int[] {0xFFFF0000, 0xFFFF0000}, cover));
    }

    @Test public void aPanelOnOneSideOnlyChangesThatStick() {
        int[] screen = new int[32 * 18];
        float[] cover = DashboardAmbient.lay(filled(0xFFFF0000), .5f, 0, 1, 1, screen);
        assertEquals(0f, cover[0], 0);
        assertEquals(1f, cover[1], .001f);
        assertEquals(0, screen[0]);
        assertEquals(0xFFFF0000, screen[31]);
        assertEquals(0xFF0000FF, DashboardAmbient.mix(new int[] {0xFF0000FF, 0xFF0000FF}, new int[] {0, 0xFFFF0000}, cover)[0]);
    }

    @Test public void clearPartsLetTheGameThrough() {
        float[] cover = DashboardAmbient.lay(filled(0x00FF0000), 0, 0, 1, 1, new int[32 * 18]);
        assertEquals(0f, cover[0], 0);
        assertArrayEquals(new int[] {1, 2}, DashboardAmbient.mix(new int[] {1, 2}, null, null));
        assertNull(DashboardAmbient.mix(null, null, null));
    }
}
