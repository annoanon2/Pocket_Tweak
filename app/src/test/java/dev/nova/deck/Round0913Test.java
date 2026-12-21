package dev.nova.deck;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 0.9.13: fine volume, Main brightness, top-screen dashboard brightness. */
public class Round0913Test {
    @Test
    public void fineVolumeUsesTheLevelAboveAndCutsTheRest() {
        // 15 levels: 50 % sits between level 7 (46.7 %) and 8 (53.3 %): use 8, cut a little.
        assertEquals(8, FineVolume.indexFor(50, 0, 15));
        float trim = FineVolume.trimFor(50, 8, 0, 15);
        assertTrue(trim < 0 && trim > -3);
        // Exactly on a level: no cut.
        assertEquals(0f, FineVolume.trimFor(60, 9, 0, 15), 0.001f);
        // Never mute above 0 %, and 0 % is silent.
        assertEquals(1, FineVolume.indexFor(1, 0, 15));
        assertEquals(0, FineVolume.indexFor(0, 0, 15));
        // A 2 % step is a real, different volume each time.
        assertTrue(FineVolume.trimFor(50, 8, 0, 15) < FineVolume.trimFor(52, 8, 0, 15));
    }

    @Test
    public void dashboardOnTopFollowsUpperBrightness() {
        assertEquals(48, TvProfilePolicy.effectiveUpperDimPercent(true, true, 48));
        assertEquals(100, TvProfilePolicy.effectiveUpperDimPercent(true, true, 0));
        assertEquals(15, TvProfilePolicy.effectiveUpperDimPercent(true, true, 3));
    }
}
