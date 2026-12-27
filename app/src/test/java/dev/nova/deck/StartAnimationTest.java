package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class StartAnimationTest {
    @Test public void theLogoLandsExactlyOnTheMark() {
        float[] target = {54, 90, 70}, pose = StartAnimation.pose(StartAnimation.LAND, 1920, 1080, target);
        assertEquals(70 / StartAnimation.MARK_H, pose[0], .001f);
        // The centre of the mark, seen from the turning point.
        assertEquals(54, pose[1] + (StartAnimation.MARK_X - StartAnimation.PIVOT_X) * pose[0], .1f);
        assertEquals(90, pose[2] + (StartAnimation.MARK_Y - StartAnimation.PIVOT_Y) * pose[0], .1f);
    }

    @Test public void itStartsInTheMiddleAndNeverJumps() {
        float[] target = {54, 90, 70}, before = StartAnimation.pose(0, 1920, 1080, target);
        assertEquals(1.5f, before[0], .001f);
        for (float t = 0; t < 5; t += 1 / 240f) {
            float[] now = StartAnimation.pose(t, 1920, 1080, target);
            assertTrue(Math.hypot(now[1] - before[1], now[2] - before[2]) < 60);
            before = now;
        }
    }
}
