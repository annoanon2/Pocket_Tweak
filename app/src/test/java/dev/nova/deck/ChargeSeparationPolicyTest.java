package dev.nova.deck;

import static dev.nova.deck.ChargeSeparationPolicy.Mode.*;
import static org.junit.Assert.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

public class ChargeSeparationPolicyTest {
    private static ChargeSeparationPolicy.Mode next(int level, boolean holding) { return ChargeSeparationPolicy.next(true, level, 85, 75, holding, true); }

    @Test public void chargesUpToTheLimitThenHolds() {
        assertEquals(CHARGE, next(60, false));
        assertEquals(CHARGE, next(84, false));
        assertEquals(HOLD, next(85, false));
        assertEquals(HOLD, next(80, true));
        assertEquals(CHARGE, next(75, true));
    }
    @Test public void aboveTheLimitDrainsToExactlyTheLimit() {
        assertEquals(DRAIN, next(94, false));
        assertEquals(DRAIN, next(86, true));
        assertEquals(HOLD, next(85, true));
        assertEquals(HOLD, ChargeSeparationPolicy.next(true, 94, 85, 75, false, false));
    }
    @Test public void switchingOffOrBadReadingsAlwaysCharge() {
        assertEquals(CHARGE, ChargeSeparationPolicy.next(false, 94, 85, 75, true, true));
        assertEquals(CHARGE, next(-1, true));
        assertEquals(CHARGE, next(101, true));
    }
    @Test public void limitsKeepAGapBetweenStopAndResume() {
        assertEquals(50, ChargeSeparationPolicy.clampStop(20));
        assertEquals(80, ChargeSeparationPolicy.clampResume(90, 85));
        assertEquals(5, ChargeSeparationPolicy.clampResume(0, 85));
    }
    @Test public void saysWhatItIsDoing() {
        assertEquals("Draining to 85%", ChargeSeparationPolicy.describe(DRAIN, 94, 85, true, true));
        assertTrue(ChargeSeparationPolicy.describe(HOLD, 94, 85, true, false).contains("can't drain"));
        assertEquals("Charging to 85%", ChargeSeparationPolicy.describe(CHARGE, 40, 85, true, true));
    }
    @Test public void wattsAreReadApart() {
        assertEquals(12.93f, PowerNodes.watts("4358304", "2967880"), .02f);
        assertEquals("In 12.9 W", PowerNodes.inputLabel(12.93f));
        assertEquals("Bat +10.7 W", PowerNodes.batteryLabel(10.69f));
        assertEquals("Bat −4.2 W", PowerNodes.batteryLabel(-4.2f));
        assertEquals("Bat 0.0 W", PowerNodes.batteryLabel(-.01f));
        assertTrue(Float.isNaN(PowerNodes.watts(null, "1")));
    }

    // ---- The charger cut-off, run for real by a shell on stand-in files -------------------------
    private File dir;
    private void put(String name, String value) throws Exception { Files.write(new File(dir, name).toPath(), (value + "\n").getBytes(StandardCharsets.UTF_8)); }
    private String get(String name) throws Exception { File f = new File(dir, name); return f.exists() ? new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim() : "(gone)"; }
    private void start(String token, String alive) throws Exception {
        String base = dir.getPath() + "/";
        new ProcessBuilder("sh", "-c", ChargeSeparationPolicy.drainCommand(base, base, base + "token", token, 85, alive, 1)).start().waitFor();
        Thread.sleep(400);
    }
    private void ready() throws Exception { dir = Files.createTempDirectory("drain").toFile(); put("input_suspend", "0"); put("capacity", "90"); put("typec_mode", "Source attached (high current)"); }

    @Test public void cutOffEndsAtTheLimit() throws Exception {
        ready(); start("a", "true"); assertEquals("1", get("input_suspend"));
        Thread.sleep(1500); assertEquals("1", get("input_suspend"));
        put("capacity", "85"); Thread.sleep(1800); assertEquals("0", get("input_suspend")); assertEquals("(gone)", get("token"));
    }
    @Test public void cutOffEndsWhenUnpluggedOrTheAppIsGone() throws Exception {
        ready(); start("a", "true"); put("typec_mode", "Nothing attached"); Thread.sleep(1800); assertEquals("0", get("input_suspend"));
        ready(); start("b", "false"); Thread.sleep(1500); assertEquals("0", get("input_suspend"));
        ready(); start("c", "true"); new File(dir, "capacity").delete(); Thread.sleep(1800); assertEquals("0", get("input_suspend"));
    }
    @Test public void aNewCutOffTakesOverAndALostTokenStillRestoresPower() throws Exception {
        ready(); start("a", "true"); start("b", "true"); Thread.sleep(1800);
        assertEquals("1", get("input_suspend")); assertEquals("b", get("token"));
        new File(dir, "token").delete(); Thread.sleep(1800); assertEquals("0", get("input_suspend"));
    }

    @Test public void topUpNeverWaits() {
        // With Top up the policy is told that nothing is being held back.
        assertEquals(CHARGE, next(84, false));
        assertEquals(HOLD, next(85, false));
        assertEquals(HOLD, next(84, true));
    }
}
