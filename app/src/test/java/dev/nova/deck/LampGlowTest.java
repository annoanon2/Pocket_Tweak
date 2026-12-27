package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class LampGlowTest {
    @Test public void redWaitsForTheWhiteThenFadesIn() {
        assertEquals(0f, LampGlow.fade(0), 0);
        assertEquals(0f, LampGlow.fade(LampGlow.DELAY_MS), 0);
        assertTrue(LampGlow.fade(LampGlow.DELAY_MS + 400) > .1f);
        assertEquals(1f, LampGlow.fade(LampGlow.DELAY_MS + LampGlow.FADE_MS), 0);
    }

    @Test public void sparksStayInsideAndNeverJump() {
        float[] at = new float[3], before = new float[3];
        for (int seed = -20; seed < 20; seed++)
            for (int i = 0; i < LampGlow.SPARKS; i++) {
                LampGlow.spark(i, 0, seed, before);
                for (long t = LampGlow.FRAME_MS; t < 60_000; t += LampGlow.FRAME_MS) {
                    LampGlow.spark(i, t, seed, at);
                    assertTrue(Math.abs(at[0]) <= .21f && at[1] > .1f && at[1] < .9f && at[2] >= 0 && at[2] <= .62f);
                    // It only moves elsewhere while it is dark.
                    if (Math.abs(at[1] - before[1]) > .02f) assertTrue(at[2] < .01f && before[2] < .01f);
                    System.arraycopy(at, 0, before, 0, 3);
                }
            }
        assertEquals(1f, LampGlow.cool(0), 0);
        assertEquals(0f, LampGlow.cool(LampGlow.COOL_MS), 0);
    }

    @Test public void theGlowStaysSoft() {
        float low = 1, high = 0, step = 0, before = LampGlow.flame(0, 3);
        for (long t = 0; t < 120_000; t += LampGlow.FRAME_MS) {
            float now = LampGlow.flame(t, 3);
            assertTrue(now >= 0 && now <= 1);
            low = Math.min(low, now); high = Math.max(high, now); step = Math.max(step, Math.abs(now - before)); before = now;
            assertTrue(LampGlow.brightness(now) >= .85f);
        }
        assertTrue(high - low > .7f);
        // Never a visible jump from one frame to the next.
        assertTrue("" + step, step < .08f);
    }

    @Test public void everyFeatureHasABrandNameAndAPlainOne() {
        for (String id : Features.ALL) {
            assertTrue(Features.label(id).startsWith("Pocket_"));
            assertEquals(Features.label(id) + " – " + Features.plain(id), Features.title(id));
        }
    }

    @Test public void lightsAreNeverInStep() {
        String[] ids = Features.ALL.toArray(new String[0]);
        for (int a = 0; a < ids.length; a++)
            for (int b = a + 1; b < ids.length; b++) {
                float apart = 0;
                for (long t = 0; t < 60_000; t += 250)
                    apart += Math.abs(LampGlow.flame(t, ids[a].hashCode()) - LampGlow.flame(t, ids[b].hashCode()));
                assertTrue(ids[a] + " and " + ids[b] + " " + apart / 240, apart / 240 > .12f);
            }
    }

    /**
     * Burn-in protection counts a spot as changed from two brightness steps of 16 on. Once calm, even
     * a white lamp stays below one step, so any number of lights can be on.
     */
    @Test public void calmLightsAreInvisibleToBurnInProtection() {
        try {
            LampGlow.calm(true, 0);
            float low = 1, high = 0;
            for (int seed = 0; seed < 40; seed++)
                for (long t = LampGlow.SETTLE_MS; t < 90_000; t += 200) {
                    float now = LampGlow.flame(t, seed);
                    low = Math.min(low, now); high = Math.max(high, now);
                }
            assertTrue(high > low);
            assertTrue(255 * (LampGlow.halo(high) - LampGlow.halo(low)) < 16);
            assertTrue(255 * (LampGlow.brightness(high) - LampGlow.brightness(low)) < 16);
            LampGlow.calm(false, 100_000);
            assertEquals(1f, LampGlow.liveliness(100_000 + LampGlow.SETTLE_MS), .001f);
        } finally {
            // Leave it fully lively for the other tests, whatever time they use.
            LampGlow.calm(true, -LampGlow.SETTLE_MS);
            LampGlow.calm(false, -LampGlow.SETTLE_MS);
        }
    }
}
