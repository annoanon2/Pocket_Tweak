package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class LedPaintingTest {
    @Test public void itFillsWhatIsOnScreen() {
        // Below the page's heading: from its top to the bottom of the screen.
        assertArrayEquals(new int[] {0, 640}, LedPainting.visible(-300, 948, 920, 270, 8));
        // Scrolled past the heading: the whole column fits.
        assertArrayEquals(new int[] {58, 920}, LedPainting.visible(50, 950, 920, 270, 8));
        assertArrayEquals(new int[] {0, 920}, LedPainting.visible(0, 1950, 920, 270, 8));
    }

    @Test public void itNeverLeavesItsColumn() {
        for (int hidden = -1200; hidden <= 1200; hidden += 7) {
            int[] part = LedPainting.visible(hidden, 700, 920, 270, 8);
            assertTrue(part[0] >= 0 && part[1] <= 920 && part[1] - part[0] >= 270);
        }
    }

    @Test public void thePictureAlwaysCoversTheSpace() {
        for (int width = 60; width < 2000; width += 13)
            for (int height = 60; height < 2000; height += 37) {
                int cell = LedPainting.cell(width, height);
                assertTrue(cell * LedPainting.ACROSS >= width && cell * LedPainting.DOWN >= height);
            }
    }
}
