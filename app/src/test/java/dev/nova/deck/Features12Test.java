package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class Features12Test {
    @Test public void pollingRateFromReports() {
        StickTrail trail = new StickTrail();
        for (int i = 0; i <= 125; i++) trail.add((float) Math.cos(i / 9.0), (float) Math.sin(i / 9.0), 1000 + i * 4);
        assertEquals(250, trail.rate(1500));
        assertEquals(250, trail.best(), 5);
        assertEquals(0, trail.rate(3000));
        trail.add(9, 9, 4000); int size = trail.size(); trail.add(9, 9, 4004);
        assertEquals("a stick held still sends nothing new", size, trail.size());
        trail.reset(); assertEquals(0, trail.best());
    }
    @Test public void trailKeepsTheNewestWhenFull() {
        StickTrail trail = new StickTrail();
        for (int i = 0; i < 3000; i++) trail.add(i, 0, i);
        assertEquals(1024, trail.size());
        assertEquals(2999f, trail.x[trail.index(0)], 0f);
    }
    @Test public void versionsCompareByNumber() {
        assertTrue(UpdateCheck.newer("1.2", "1.1"));
        assertTrue(UpdateCheck.newer("1.10", "1.9"));
        assertFalse(UpdateCheck.newer("1.1", "1.1"));
        assertFalse(UpdateCheck.newer("1.1", "1.1.0"));
        assertTrue(UpdateCheck.newer("1.1", "1.0.0"));
        assertFalse(UpdateCheck.newer("", "1.0"));
        assertFalse(UpdateCheck.newer("1.2", "1.2-dev"));
        assertEquals("1.2", UpdateCheck.clean("v1.2"));
        assertEquals("", UpdateCheck.clean("nightly"));
    }
    @Test public void reportHoldsOnlyWhatIsNeeded() {
        String body = ProblemReport.body("1.2", "Moorechip Retroid Pocket 5", "13", "RP5_HV1.0.0.312", "leds", false, true);
        assertTrue(body.contains("Pocket_Tweak: 1.2") && body.contains("RP5_HV1.0.0.312") && body.contains("Setup log"));
        assertFalse(ProblemReport.body("1.2", "d", "13", "f", "", true, false).contains("Setup log"));
    }
    @Test public void widgetsKnowTheirFeature() {
        assertEquals(Features.CHARGING, ControlCatalog.feature("charging"));
        assertEquals(Features.LEDS, ControlCatalog.feature("lights"));
        assertEquals(Features.SYSTEM, ControlCatalog.feature("fan"));
        assertNull(ControlCatalog.feature("clock"));
    }
}
