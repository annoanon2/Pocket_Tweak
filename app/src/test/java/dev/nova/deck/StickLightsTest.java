package dev.nova.deck;

import static org.junit.Assert.*;
import java.util.List;
import org.junit.Test;

public class StickLightsTest {
    @Test public void readsAndWritesRetroidColourSetting() {
        int[] c = StickLights.parseColours("#ffff0000,#ff0000ff");
        assertEquals(0xFFFF0000, c[0]);
        assertEquals(0xFF0000FF, c[1]);
        assertEquals("#ffff0000,#ff0000ff", StickLights.formatColours(0xFFFF0000, 0xFF0000FF));
        int[] single = StickLights.parseColours("#00ff00");
        assertEquals(0xFF00FF00, single[0]);
        assertEquals(0xFF00FF00, single[1]);
        assertEquals(0xFFFFFFFF, StickLights.parseColours(null)[0]);
        assertEquals(0xFFFFFFFF, StickLights.parseColours("garbage")[1]);
    }

    @Test public void driverCommandIsShortAndPerStick() {
        assertEquals("echo 1-255:0:0:255 > /sys/class/sn3112l/led/brightness; "
                + "echo 1-0:255:0:255 > /sys/class/sn3112r/led/brightness",
                StickLights.LedDriver.command(0xFFFF0000, 0xFF00FF00));
    }

    @Test public void configRoundTripsAndToleratesJunk() {
        LedConfig config = new LedConfig();
        config.effect = LedConfig.CYCLE;
        config.colour = 0xFF123456;
        config.cycle = List.of(0xFFFF0000, 0xFF00FF00);
        config.gradient = 25;
        config.lowBelow = 30;
        LedConfig back = LedConfig.decode(config.encode());
        assertEquals(LedConfig.CYCLE, back.effect);
        assertEquals(0xFF123456, back.colour);
        assertEquals(2, back.cycle.size());
        assertEquals(25, back.gradient);
        assertEquals(30, back.lowBelow);
        assertEquals(LedConfig.STATIC, LedConfig.decode("effect=nope;speed=x").effect);
        assertEquals(0xFFAABBCC, LedConfig.parse("#abc", 0));
        assertEquals(0xFF00FF7F, LedConfig.parse("00ff7f", 0));
        assertEquals(7, LedConfig.parse("zz", 7));
    }

    @Test public void breatheStaysWithinTheChosenColour() {
        LedConfig config = new LedConfig();
        config.effect = LedConfig.BREATHE;
        config.colour = 0xFFFF0000;
        for (float t = 0; t < 5; t += .1f)
            assertEquals(0, LedConfig.green(config.frame(t, 0, 0, 80, false, null)));
    }

    @Test public void rainbowSyncsOrOffsetsTheRightStick() {
        LedConfig config = new LedConfig();
        config.effect = LedConfig.RAINBOW;
        assertEquals(config.frame(1f, 0, 0, 50, false, null), config.frame(1f, 1, 0, 50, false, null));
        float half = StickLights.rainbowDegrees(true, 50);
        assertEquals(180f, half, .01f);
        assertEquals(0f, StickLights.rainbowDegrees(false, 50), .01f);
        assertEquals(0xFFFF0000, config.frame(0f, 0, half, 50, false, null));
        assertEquals(0xFF00FFFF, config.frame(0f, 1, half, 50, false, null));
    }

    @Test public void batteryShowsChargingLowBlinkAndNormal() {
        LedConfig config = new LedConfig();
        assertEquals(config.batteryCharging, config.batteryColour(0f, 5, true));
        assertEquals(config.batteryNormal, config.batteryColour(0f, 80, false));
        assertEquals(config.batteryLow, config.batteryColour(0f, 15, false));
        assertEquals(config.batteryLow, config.batteryColour(0f, 5, false));
        assertEquals(0xFF000000, config.batteryColour(.5f, 5, false));
    }

    @Test public void colourCycleHoldsThenFades() {
        List<Integer> colours = List.of(0xFFFF0000, 0xFF0000FF);
        assertEquals(0xFFFF0000, LedConfig.cycleColour(.1f, colours, 50));
        assertEquals(0xFF0000FF, LedConfig.cycleColour(1.1f, colours, 50));
        int mid = LedConfig.cycleColour(.75f, colours, 50);
        assertTrue(LedConfig.red(mid) > 0 && LedConfig.blue(mid) > 0);
        assertEquals(0xFFFF0000, LedConfig.cycleColour(.95f, colours, 0));
    }

    @Test public void ambientUsesEachSidesScreenColour() {
        LedConfig config = new LedConfig();
        config.effect = LedConfig.AMBIENT;
        int[] screen = {0xFF112233, 0xFF445566};
        assertEquals(0xFF112233, config.frame(0f, 0, 0, 50, false, screen));
        assertEquals(0xFF445566, config.frame(0f, 1, 0, 50, false, screen));
    }

    @Test public void hueAndScaleArePlainMaths() {
        assertEquals(0xFF00FF00, LedConfig.hue(120f));
        assertEquals(0xFF0000FF, LedConfig.hue(240f));
        assertEquals(0xFF800000, LedConfig.scale(0xFFFF0000, .5f));
        assertEquals(0xFF000000, LedConfig.scale(0xFFFFFFFF, 0f));
    }

    @Test public void blackFromTheFirmwareIsNeverTakenOverAsAColour() {
        assertEquals(0xFFFFFFFF, StickLights.visible(0xFF000000));
        assertEquals(0xFFFFFFFF, StickLights.visible(0));
        assertEquals(0xFF0030FF, StickLights.visible(0xFF0030FF));
    }
}
