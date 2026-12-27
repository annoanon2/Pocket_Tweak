package dev.nova.deck;

import static org.junit.Assert.*;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;

public class RootShellTest {
    @Test public void longCommandsAreNotSentAsTheyAre() {
        assertTrue(RootShell.fits("echo 1 > /sys/class/sn3112l/led/enable"));
        assertTrue(RootShell.LONGEST < 256);
        // This one was cut off by Retroid's service.
        assertFalse(RootShell.fits(ChargeSeparationPolicy.drainCommand("/sys/class/power_supply/battery/", "/sys/class/power_supply/usb/",
                "/data/local/tmp/pockettweak-drain", "d123456", 80, "pidof dev.nova.deck", 10)));
    }

    @Test public void theColourCommandAlwaysFits() {
        float[] worst = new float[16];
        java.util.Arrays.fill(worst, -1.2345f);
        assertTrue(RootShell.fits(DisplayColorMath.matrixCommand(worst)));
    }

    @Test public void scriptsHoldTheWholeCommand() throws Exception {
        File folder = Files.createTempDirectory("root").toFile();
        String text = new String(new char[900]).replace('\0', 'x');
        assertEquals(text, new String(Files.readAllBytes(RootShell.script(folder, "a.sh", text).toPath())));
    }
}
