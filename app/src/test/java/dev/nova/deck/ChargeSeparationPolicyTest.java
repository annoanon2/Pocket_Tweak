package dev.nova.deck;

import static org.junit.Assert.*;
import static dev.nova.deck.ChargeSeparationPolicy.Action.*;

import org.junit.Test;

public class ChargeSeparationPolicyTest {
    @Test public void pausesAtTheStopLevelAndResumesAtTheResumeLevel(){
        assertEquals(KEEP,ChargeSeparationPolicy.decide(true,84,85,75,false));
        assertEquals(SEPARATE,ChargeSeparationPolicy.decide(true,85,85,75,false));
        assertEquals(KEEP,ChargeSeparationPolicy.decide(true,80,85,75,true));
        assertEquals(RESTORE,ChargeSeparationPolicy.decide(true,75,85,75,true));
        assertEquals(KEEP,ChargeSeparationPolicy.decide(true,80,85,75,false));
    }
    @Test public void switchingOffOrBadReadingsAlwaysRestoreNormalCharging(){
        assertEquals(RESTORE,ChargeSeparationPolicy.decide(false,90,85,75,true));
        assertEquals(KEEP,ChargeSeparationPolicy.decide(false,90,85,75,false));
        assertEquals(RESTORE,ChargeSeparationPolicy.decide(true,-1,85,75,true));
    }
    @Test public void limitsKeepAGapBetweenStopAndResume(){
        assertEquals(50,ChargeSeparationPolicy.clampStop(20));
        assertEquals(80,ChargeSeparationPolicy.clampResume(90,85));
        assertEquals(5,ChargeSeparationPolicy.clampResume(0,85));
    }
}
