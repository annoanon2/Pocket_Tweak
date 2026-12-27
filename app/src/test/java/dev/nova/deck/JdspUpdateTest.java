package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class JdspUpdateTest {
    @Test public void offersOnlyANewerVersion() {
        assertEquals("1.1", JamesDspInstaller.newer("157 1.1\n", 155));
        assertNull(JamesDspInstaller.newer("157 1.1", 157));
        assertNull(JamesDspInstaller.newer("157 1.1", 200));
        assertNull(JamesDspInstaller.newer("", 1));
        assertNull(JamesDspInstaller.newer("junk 1.1", 1));
        assertNull(JamesDspInstaller.newer(null, 1));
    }
}
