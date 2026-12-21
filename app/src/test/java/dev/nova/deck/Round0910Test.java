package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.Arrays;
import org.junit.Test;

public class Round0910Test {
    @Test
    public void theAppIsCalledPocketTweakWithAnUnderscore() {
        assertEquals("Pocket_Tweak", ControlStyle.APP_NAME);
    }

    @Test
    public void lowVolumeIsTheQuietestLevelNeverMute() {
        // 15 levels: 1–4 % used to round down to level 0, which is mute.
        for (int percent = 1; percent <= 4; percent++)
            assertEquals(1, VolumeStepPolicy.indexForPercent(percent, 0, 15));
        assertEquals(0, VolumeStepPolicy.indexForPercent(0, 0, 15));
        assertEquals(15, VolumeStepPolicy.indexForPercent(100, 0, 15));
    }

    @Test
    public void everyVolumePressMovesTheSameWholeNumberOfLevels() {
        assertEquals(1, VolumeStepPolicy.levelsForStep(5, 0, 15));
        assertEquals(1, VolumeStepPolicy.levelsForStep(1, 0, 15));
        assertEquals(2, VolumeStepPolicy.levelsForStep(10, 0, 15));
        assertEquals(4, VolumeStepPolicy.levelsForStep(25, 0, 15));
        // Stepping from each level's percentage lands exactly one level further, all the way up.
        for (int level = 0; level < 15; level++) {
            int percent = VolumeStepPolicy.percentForIndex(level, 0, 15);
            int next = VolumeStepPolicy.indexForPercent(VolumeStepPolicy.percentForIndex(level + 1, 0, 15), 0, 15);
            assertEquals(level + 1, next);
            assertEquals(level == 0 ? 0 : level, VolumeStepPolicy.indexForPercent(percent, 0, 15));
        }
    }

    @Test
    public void maintainHighRefreshRestoresInsteadOfLettingGo() {
        assertTrue(RefreshTogglePolicy.restoreAfterDrop(true, true, false, 5000));
        assertFalse("no fight while it is already high", RefreshTogglePolicy.restoreAfterDrop(true, true, true, 5000));
        assertFalse("not while 60 Hz was chosen", RefreshTogglePolicy.restoreAfterDrop(true, false, false, 5000));
        assertFalse("switched off: Android's choice wins", RefreshTogglePolicy.restoreAfterDrop(false, true, false, 5000));
        assertFalse("restores are spaced out", RefreshTogglePolicy.restoreAfterDrop(true, true, false, 200));
    }

    private static int[] fill(int w, int h, int colour) {
        int[] pixels = new int[w * h];
        Arrays.fill(pixels, colour);
        return pixels;
    }

    private static boolean reddish(int c) {
        return ((c >> 16) & 0xFF) > 150 && (c & 0xFF) < 100;
    }

    @Test
    public void aDarkScreenHoldsTheColourInsteadOfBlinking() {
        AmbientColour.Tracker tracker = new AmbientColour.Tracker();
        int w = 32, h = 18;
        int[] red = fill(w, h, 0xFFD02020), black = fill(w, h, 0xFF000000);
        assertTrue(reddish(tracker.pick(red, w, h)[0]));
        // Alternating dark and lit frames (the old flicker case) keep the same colour throughout.
        for (int i = 0; i < 20; i++) {
            int left = tracker.pick(i % 2 == 0 ? black : red, w, h)[0];
            assertTrue("frame " + i, reddish(left));
        }
        // Dark for good: after a short hold it goes out, and reports dark.
        int last = 0;
        for (int i = 0; i < AmbientColour.Tracker.DARK_HOLD + 2; i++)
            last = tracker.pick(black, w, h)[0];
        assertEquals(0xFF000000, last);
        assertTrue(tracker.dark());
    }

    @Test
    public void itStaysOnTheColourItPickedWhileThatColourIsStillThere() {
        AmbientColour.Tracker tracker = new AmbientColour.Tracker();
        int w = 32, h = 18;
        int[] mostlyRed = fill(w, h, 0xFFD02020);
        assertTrue(reddish(tracker.pick(mostlyRed, w, h)[0]));
        // A bit more blue than red now: red is still clearly on screen, so the stick stays red.
        int[] mixed = fill(w, h, 0xFF000000);
        for (int i = 0; i < mixed.length; i++)
            mixed[i] = (i % 32) < 5 ? 0xFFD02020 : 0xFF2020D0; // left half: 5 red, 11 blue
        for (int i = 0; i < 10; i++)
            assertTrue(reddish(tracker.pick(mixed, w, h)[0]));
        // Red gone: blue takes over after a few frames, and then stays.
        int[] blue = fill(w, h, 0xFF2020D0);
        int left = 0;
        for (int i = 0; i < AmbientColour.Tracker.SWITCH_FRAMES + 1; i++)
            left = tracker.pick(blue, w, h)[0];
        assertTrue((left & 0xFF) > 150);
    }

    @Test
    public void privacyPageCoversEveryPermissionItExplains() {
        String all = Arrays.deepToString(AboutPages.PRIVACY);
        for (String topic : new String[] {"Wireless debugging", "restricted settings", "32 × 18", "never records audio", "collects no logs"})
            assertTrue(topic, all.contains(topic));
    }
}
