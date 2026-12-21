package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class WidgetSizesTest {
    @Test
    public void playerHasSmallAndLargeTypes() {
        assertFalse(WidgetSizes.isLarge(HomeWidgets.PLAYER, 3, 1));
        assertTrue(WidgetSizes.isLarge(HomeWidgets.PLAYER, 4, 2));
        // A full-width one-row player is still the small type.
        assertFalse(WidgetSizes.isLarge(HomeWidgets.PLAYER, 6, 1));
    }

    @Test
    public void fineTuningStaysInsideTheType() {
        assertNull(WidgetSizes.nudge("wifi", false, 1, 1, -1, 0));
        assertArrayEquals(new int[] {3, 1}, WidgetSizes.nudge("wifi", false, 2, 1, 1, 0));
        assertNull(WidgetSizes.nudge("wifi", false, 3, 1, 1, 0));
        assertArrayEquals(new int[] {3, 3}, WidgetSizes.nudge("clock", true, 3, 2, 0, 1));
        assertNull(WidgetSizes.nudge("clock", true, 3, 3, 0, 1));
        // A size from before is pulled into the range on the first nudge.
        assertArrayEquals(new int[] {3, 1}, WidgetSizes.nudge("wifi", false, 5, 1, 0, 0));
    }

    @Test
    public void setStoresWidthAndHeight() {
        ControlSizePolicy.Sizes sizes = ControlSizePolicy.set("clock", "", "clock", "", 3, 2);
        assertTrue(sizes.changed);
        assertEquals("", sizes.wide);
        assertArrayEquals(new int[] {3, 2}, ControlSizePolicy.current("clock", sizes.small, sizes.wide, sizes.explicit, 3));
        assertFalse(ControlSizePolicy.set("clock", sizes.small, sizes.wide, sizes.explicit, 3, 2).changed);
    }

    @Test
    public void currentConvertsOlderSizes() {
        assertArrayEquals(new int[] {2, 1}, ControlSizePolicy.current("wifi", "", "", "", 3));
        assertArrayEquals(new int[] {4, 1}, ControlSizePolicy.current("wifi", "", "wifi", "", 3));
    }
}
