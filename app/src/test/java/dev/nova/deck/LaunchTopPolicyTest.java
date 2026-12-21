package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class LaunchTopPolicyTest {
    @Test public void movesGamesButNotSystemScreens() {
        assertTrue(LaunchTopPolicy.shouldMove("com.retroarch.aarch64", "com.example.home"));
        assertTrue(LaunchTopPolicy.shouldMove("org.ppsspp.ppsspp", "com.example.home"));
        assertFalse(LaunchTopPolicy.shouldMove("com.example.home", "com.example.home"));
        assertFalse(LaunchTopPolicy.shouldMove("dev.nova.deck", "x"));
        assertFalse(LaunchTopPolicy.shouldMove("com.android.settings", "x"));
        assertFalse(LaunchTopPolicy.shouldMove("com.android.launcher3", "x"));
        assertFalse(LaunchTopPolicy.shouldMove("", "x"));
    }
    @Test public void lockCyclesOffTopHandheld() {
        assertEquals(1, LaunchTopPolicy.nextLock(-1));
        assertEquals(0, LaunchTopPolicy.nextLock(1));
        assertEquals(-1, LaunchTopPolicy.nextLock(0));
        assertEquals("Top screen", LaunchTopPolicy.lockLabel(1));
    }
}
