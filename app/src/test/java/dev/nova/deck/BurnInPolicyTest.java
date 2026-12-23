package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class BurnInPolicyTest {
    private static String map(char fill) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 576; i++) b.append(fill);
        return b.toString();
    }

    @Test
    public void smallChangesLikeAClockDontCount() {
        String before = map('8');
        char[] after = before.toCharArray();
        for (int i = 0; i < 8; i++) after[i] = 'f';
        assertFalse(BurnInPolicy.changed(before, new String(after)));
        assertFalse(BurnInPolicy.changed(before, map('9')));
    }

    @Test
    public void realMotionCounts() {
        String before = map('8');
        char[] after = before.toCharArray();
        for (int i = 0; i < 60; i++) after[i] = '2';
        assertTrue(BurnInPolicy.changed(before, new String(after)));
        assertTrue(BurnInPolicy.changed(null, before));
    }

    @Test
    public void darkScreensNeverNeedProtection() {
        assertTrue(BurnInPolicy.dark(map('0')));
        assertTrue(BurnInPolicy.dark(map('1')));
        assertFalse(BurnInPolicy.dark(map('5')));
        assertTrue(BurnInPolicy.dark(null));
    }

    @Test
    public void waitsForBothIdleAndStillScreen() {
        assertFalse(BurnInPolicy.shouldShow(4 * 60_000L, 4 * 60_000L, 5));
        assertFalse(BurnInPolicy.shouldShow(5 * 60_000L, 60_000L, 5));
        assertTrue(BurnInPolicy.shouldShow(5 * 60_000L, 4 * 60_000L, 5));
        assertTrue(BurnInPolicy.shouldShow(2 * 60_000L, 60_000L, 2));
        assertEquals(15, BurnInPolicy.minutes(99));
        assertEquals(2, BurnInPolicy.minutes(-1));
    }

    @Test
    public void inputLinesThatCount() {
        Set<String> devices = new HashSet<>();
        devices.add("/dev/input/event3");
        assertTrue(dev.nova.deck.bridge.InputActivityProbe.counts("/dev/input/event3: EV_KEY       BTN_SOUTH            DOWN", devices));
        assertTrue(dev.nova.deck.bridge.InputActivityProbe.counts("/dev/input/event3: EV_ABS       ABS_MT_POSITION_X    00000123", devices));
        assertTrue(dev.nova.deck.bridge.InputActivityProbe.counts("/dev/input/event3: EV_ABS       ABS_HAT0X            00000001", devices));
        assertFalse(dev.nova.deck.bridge.InputActivityProbe.counts("/dev/input/event3: EV_ABS       ABS_X                00000080", devices));
        assertFalse(dev.nova.deck.bridge.InputActivityProbe.counts("/dev/input/event3: EV_SYN       SYN_REPORT           00000000", devices));
        assertFalse(dev.nova.deck.bridge.InputActivityProbe.counts("/dev/input/event9: EV_KEY       KEY_VOLUMEUP         DOWN", devices));
        assertTrue(dev.nova.deck.bridge.InputActivityProbe.ignored("Retroid Pocket Controller Motion Sensors"));
        assertFalse(dev.nova.deck.bridge.InputActivityProbe.ignored("fts_ts"));
    }
}
