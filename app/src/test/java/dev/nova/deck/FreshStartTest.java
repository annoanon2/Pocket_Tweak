package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class FreshStartTest {
    /** Longer commands go through a file in the app's folder, which the reset has just erased. */
    @Test public void commandsSurviveTheErasedFolder() {
        assertTrue(RootShell.fits(FreshStart.REOPEN));
        assertTrue(RootShell.fits(FreshStart.END_HELPER));
        assertTrue(FreshStart.REOPEN.endsWith("&"));
    }
}
