package dev.nova.deck;

import static org.junit.Assert.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;

public class RingLightsTest {
    @Test public void onlyTheTiltedSideChanges() {
        assertEquals(1f, RingLights.share(1, 0, 0, .45f, .3f), .01f);
        assertEquals(0f, RingLights.share(1, 0, 180, .45f, .3f), .01f);
        assertEquals(0f, RingLights.share(.05f, .05f, 45, .45f, .3f), 0f);
        assertEquals(RingLights.share(0, -1, 200, .3f, .5f), RingLights.share(0, -1, 340, .3f, .5f), .001f);
    }

    @Test public void widthReachesFromASpotToTheWholeRing() {
        for (int soft = 0; soft <= 10; soft++) {
            for (int place = 0; place < 360; place += 30) assertEquals(1f, RingLights.share(0, 1, place, 1, soft / 10f), .001f);
            assertTrue(RingLights.share(1, 0, 90, 0, soft / 10f) < .1f);
            float before = 0;
            for (int width = 0; width <= 100; width++) {
                float now = RingLights.share(1, 0, 90, width / 100f, soft / 10f);
                assertTrue(now >= before);
                before = now;
            }
        }
    }

    @Test public void mixedLightStaysBright() {
        int half = RingLights.mixLight(0xFF0000FF, 0xFFFF6000, .5f);
        assertEquals(180, LedConfig.red(half), 1);
        assertEquals(180, LedConfig.blue(half), 1);
        assertEquals(0xFF0000FF, RingLights.mixLight(0xFF0000FF, 0xFFFF6000, 0));
        assertEquals(0xFFFF6000, RingLights.mixLight(0xFF0000FF, 0xFFFF6000, 1));
    }

    private static LedConfig effect(String name) { LedConfig c = new LedConfig(); c.effect = name; return c; }

    private static int[] show(String name, LedMix mix, LedMix.Now now, float... sticks) {
        LedConfig c = effect(name);
        return RingLights.colours(new LedConfig[] {c, c}, mix, 0xFF0000FF, 0xFFFF0000, false, 0, 100, new int[] {0, 90, 180, 270, 0, 90, 180, 270}, sticks, now, new LedConfig.Audio());
    }

    @Test public void sticksOnlyChangeTheirOwnRing() {
        int[] c = show(LedConfig.TILT, new LedMix(), new LedMix.Now(), 1, 0, 0, 0);
        assertEquals(0xFFFF0000, c[0]);
        assertEquals(0xFF0000FF, c[2]);
        for (int led = 4; led < 8; led++) assertEquals(0xFF0000FF, c[led]);
    }

    @Test public void brightnessReachesEveryChannel() {
        int[] v = RingLights.values(new int[] {0xFFFF0000, 0, 0, 0, 0, 0, 0, 0xFF0000FF}, .2f);
        assertEquals(51, v[0]);
        assertEquals(51, v[23]);
        assertEquals(0, v[1]);
    }

    @Test public void theRainbowUsesTheWholeRing() {
        int[] c = show(LedConfig.RAINBOW, new LedMix(), new LedMix.Now(), 0, 0, 0, 0);
        assertNotEquals(c[0], c[1]);
        assertNotEquals(c[1], c[2]);
        assertEquals(c[0], c[4]);
    }

    @Test public void screenTiltAndMusicWorkTogether() {
        LedMix mix = LedMix.starters().get(0);
        LedMix.Now now = new LedMix.Now();
        now.screen = new int[] {0xFFFF0000, 0xFF0000FF};
        now.levels = new float[] {1, 1, 1};
        int[] loud = show(LedConfig.MIX, mix, now, 1, 0, 0, 0);
        assertTrue(LedConfig.blue(loud[0]) > 200 && LedConfig.red(loud[0]) < 60);
        assertTrue(LedConfig.red(loud[2]) > 200 && LedConfig.blue(loud[2]) < 60);
        assertTrue(LedConfig.blue(loud[4]) > 200);
        now.levels = new float[] {0, 0, 0};
        int[] quiet = show(LedConfig.MIX, mix, now, 1, 0, 0, 0);
        assertTrue(LedConfig.red(quiet[2]) < LedConfig.red(loud[2]) / 2);
        // Both halves the same: tilting still shows.
        now.screen = new int[] {0xFFFF0000, 0xFFFF0000};
        now.levels = new float[] {1, 1, 1};
        int[] same = show(LedConfig.MIX, mix, now, 1, 0, 0, 0);
        assertNotEquals(same[0], same[2]);
    }

    @Test public void mixesSurviveSaving() {
        java.util.List<LedMix> mixes = LedMix.starters();
        mixes.get(0).name = "A;b=c|\u00fc";
mixes.get(0).layers.get(1).cycle = new java.util.ArrayList<>(java.util.List.of(0xFF123456, 0xFFABCDEF));
        String saved = LedMix.encodeAll(mixes);
        assertEquals(saved, LedMix.encodeAll(LedMix.decodeAll(saved)));
        assertEquals("A;b=c|\u00fc", LedMix.decodeAll(saved).get(0).name);
        assertEquals(0, LedMix.decodeAll(null).size());
        assertEquals("Mix", LedMix.decode("name=%;source=99").name);
    }

    @Test public void everyLayerWorksOverEveryOther() {
        LedMix.Now now = new LedMix.Now();
        for (int below = 0; below < LedLayer.NAMES.length; below++) for (int top = 0; top < LedLayer.NAMES.length; top++) for (int paint = 0; paint < 4; paint++) {
            LedLayer upper = LedLayer.of(top);
            upper.paint = paint;
            upper.add = paint % 2 == 1;
            LedMix mix = LedMix.of("x", LedLayer.of(below), upper);
            for (int t = 0; t < 30; t++) { now.time = t * .37f; for (int led = 0; led < 4; led++) assertEquals(0xFF, mix.led(led % 2, led * 90, .7f, -.7f, now) >>> 24); }
        }
    }

    @Test public void layersShowOrLetThrough() {
        LedMix.Now now = new LedMix.Now();
        LedLayer blue = LedLayer.of(LedLayer.STATIC), red = LedLayer.of(LedLayer.STATIC);
        blue.colour = 0xFF0000FF;
        red.colour = 0xFFFF0000;
        LedMix mix = LedMix.of("x", blue, red);
        assertEquals(0xFFFF0000, mix.led(0, 0, 0, 0, now));
        red.on = false;
        assertEquals(0xFF0000FF, mix.led(0, 0, 0, 0, now));
        red.on = true;
        red.sides = LedLayer.RIGHT;
        assertEquals(0xFF0000FF, mix.led(0, 0, 0, 0, now));
        assertEquals(0xFFFF0000, mix.led(1, 0, 0, 0, now));
        red.sides = LedLayer.BOTH;
        red.add = true;
        assertEquals(0xFFFF00FF, mix.led(0, 0, 0, 0, now));
        red.add = false;
        red.opacity = 0;
        assertEquals(0xFF0000FF, mix.led(0, 0, 0, 0, now));
        // Tilt above lets the ring show where the stick does not point.
        LedMix tilt = LedMix.of("x", blue, LedLayer.of(LedLayer.TILT));
        assertEquals(0xFFFF0000, tilt.led(0, 0, 1, 0, now));
        assertEquals(0xFF0000FF, tilt.led(0, 180, 1, 0, now));
        assertEquals(0xFF000000, LedMix.of("empty").led(0, 0, 0, 0, now));
    }

    @Test public void mixesFromTheFirstTestBecomeLayers() {
        LedMix mix = LedMix.decode("name=Old;source=3;move=0;tilt=2;colour=0030FF;tiltColour=FF0000;music=1;react=70;width=30");
        assertEquals("Old", mix.name);
        assertEquals(3, mix.layers.size());
        assertEquals(LedLayer.SCREEN, mix.layers.get(0).effect);
        assertEquals(LedLayer.TILT, mix.layers.get(1).effect);
        assertEquals(LedLayer.AMBIENT, mix.layers.get(1).paint);
        assertEquals(30, mix.layers.get(1).width);
        assertEquals(LedLayer.MUSIC, mix.layers.get(2).effect);
        assertEquals(70, mix.layers.get(2).reactivity);
        assertEquals(LedLayer.COMET, LedMix.decode("name=C;source=2;move=1").layers.get(0).effect);
    }

    @Test public void theCometRunsAndKeepsItsPlace() {
        assertEquals(1f, LedLayer.comet(0, 0), .001f);
        assertTrue(LedLayer.comet(0, .75f) > LedLayer.comet(0, .5f));
        assertEquals(0f, LedLayer.comet(0, .1f), .001f);
        LedConfig c = LedConfig.decode("effect=comet;wheel=1");
        assertTrue(c.wheel && LedConfig.decode(c.encode()).wheel);
    }

    @Test public void chipsAreFoundByName() throws Exception {
        java.io.File folder = java.nio.file.Files.createTempDirectory("i2c").toFile();
        for (String[] chip : new String[][] {{"2-003c", "fts"}, {"4-003c", "htr3212l"}}) {
            new java.io.File(folder, chip[0]).mkdir();
            java.nio.file.Files.write(new java.io.File(folder, chip[0] + "/name").toPath(), (chip[1] + "\n").getBytes());
        }
        assertEquals(4, RingWriter.bus(folder, "htr3212l"));
        assertEquals(-1, RingWriter.bus(folder, "htr3212r"));
    }

    @Test public void theCommandFitsTheRootService() {
        int[] full = new int[24];
        java.util.Arrays.fill(full, 255);
        assertTrue(RootShell.fits(RingLights.command("/data/user/0/dev.nova.deck/files/rings.sh", true, full)));
    }

    @Test public void placesSurviveSavingAndDamage() {
        int[] places = {1, 2, 3, 4, 5, 6, 7, 359};
        assertArrayEquals(places, RingLights.parse(RingLights.format(places)));
        assertArrayEquals(RingLights.STANDARD, RingLights.parse(null));
        assertArrayEquals(RingLights.STANDARD, RingLights.parse("1,2,x,4,5,6,7,8"));
    }

    @Test public void readsStickEvents() {
        ByteBuffer b = ByteBuffer.allocate(72).order(ByteOrder.LITTLE_ENDIAN);
        b.putShort(16, (short) 3).putShort(18, (short) 1).putInt(20, -32767);
        b.putShort(40, (short) 3).putShort(42, (short) 5).putInt(44, 16384);
        float[] sticks = new float[4];
        assertTrue(StickInput.decode(b.array(), 72, sticks));
        assertArrayEquals(new float[] {0, -1, 0, .5f}, sticks, .001f);
        assertFalse(StickInput.decode(new byte[24], 24, sticks));
    }

    @Test public void aHoldCountsOnceAndNeedsAReturn() {
        RingCalibration.Hold hold = new RingCalibration.Hold();
        int found = -1;
        long t = 0;
        for (; t <= RingCalibration.Hold.TIME + 100 && found < 0; t += 16) found = hold.step(0, 1, t);
        assertEquals(90, found);
        for (int i = 0; i < 100; i++) assertEquals(-1, hold.step(0, 1, t += 16));
        hold.step(0, 0, t += 16);
        // Wandering around never counts.
        for (int i = 0; i < 200; i++) assertEquals(-1, hold.step((float) Math.cos(i * .1), (float) Math.sin(i * .1), t += 16));
        found = -1;
        hold.step(0, 0, t += 16);
        for (int i = 0; i < 120 && found < 0; i++) found = hold.step((float) Math.cos(i % 2 == 0 ? -.05 : .05), (float) Math.sin(i % 2 == 0 ? -.05 : .05), t += 16);
        assertTrue(found == 0 || found >= 357 || found <= 3 && found >= 0);
    }

    @Test public void theGuideTurnsFromRedToGreen() {
        assertArrayEquals(new int[] {RingLights.GUIDE, 0}, RingLights.guideColour(0));
        assertArrayEquals(new int[] {0, RingLights.GUIDE}, RingLights.guideColour(1));
        int[] half = RingLights.guideColour(.5f);
        assertTrue(half[0] > RingLights.GUIDE / 2 && half[0] == half[1]);
    }

    @Test public void aNewLabIsPlainWhite() {
        LedMix blank = LedMix.blank();
        assertEquals(1, blank.layers.size());
        assertEquals(0xFFFFFFFF, blank.led(0, 0, 0, 0, new LedMix.Now()));
        assertEquals("Ambient/Reactive", LedMix.decode(LedMix.of("Screen party", blank.layers.get(0)).encode()).name);
    }
}
