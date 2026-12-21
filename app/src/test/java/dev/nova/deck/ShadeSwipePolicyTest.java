package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class ShadeSwipePolicyTest {
    @Test public void onlyATopEdgePullDownCounts() {
        assertTrue(ShadeSwipePolicy.startsAtTopEdge(10f, 2.75f));
        assertFalse(ShadeSwipePolicy.startsAtTopEdge(200f, 2.75f));
        assertTrue(ShadeSwipePolicy.isShadePull(20f, 160f, 2.75f));
        assertFalse(ShadeSwipePolicy.isShadePull(300f, 160f, 2.75f));
        assertFalse(ShadeSwipePolicy.isShadePull(0f, 50f, 2.75f));
    }
}
