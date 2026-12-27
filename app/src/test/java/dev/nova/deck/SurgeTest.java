package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class SurgeTest {
    @Test public void startsEmptyRunsPastAndEndsExactlyOnTheValue() {
        for (float value : new float[] {.05f, .3f, .75f, .85f, 1f}) {
            assertEquals(0f, Surge.front(0, value), 0);
            float most = 0;
            for (long t = 0; t <= Surge.LENGTH_MS + 50; t += 8) {
                float front = Surge.front(t, value);
                assertTrue(front >= 0 && front <= 1);
                most = Math.max(most, front);
            }
            assertTrue(most > value - .001f);
            if (value <= .85f) assertTrue(most > value + .02f);
            assertEquals(value, Surge.front(Surge.LENGTH_MS, value), 0);
        }
    }

    @Test public void nothingJumpsAtTheTurnOrAtTheEnd() {
        for (float value : new float[] {.2f, .85f}) {
            for (long edge : new long[] {Surge.SHOOT_MS, Surge.LENGTH_MS}) {
                assertEquals(Surge.front(edge - 1, value), Surge.front(edge, value), .01f);
                assertEquals(Surge.strength(edge - 1), Surge.strength(edge), .02f);
            }
        }
        assertEquals(0f, Surge.strength(0), 0);
        assertEquals(0f, Surge.strength(Surge.LENGTH_MS), 0);
    }

    @Test public void onlyLightsNearTheFrontSwell() {
        assertEquals(1f, Surge.swell(.5f, .5f, 1), .001f);
        assertTrue(Surge.swell(.1f, .6f, 1) < .01f);
        assertEquals(0f, Surge.swell(.5f, .5f, 0), 0);
    }
}
