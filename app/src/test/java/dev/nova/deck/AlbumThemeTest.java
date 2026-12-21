package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class AlbumThemeTest {
    private static float hueDistance(float a, float b) {
        float d = Math.abs(a - b);
        return Math.min(d, 360f - d);
    }

    @Test
    public void tintFromTheMainColourActiveFromTheMostVivid() {
        int[] pixels = new int[1024];
        for (int i = 0; i < pixels.length; i++)
            pixels[i] = i < 800 ? 0xff5a1414 : 0xffffd21f; // mostly deep red, some bright yellow
        int[] colours = AlbumTheme.colours(pixels);
        assertNotNull(colours);
        float[] background = AlbumTheme.hsv(colours[0]), active = AlbumTheme.hsv(colours[3]);
        assertTrue(hueDistance(background[0], 0f) < 15f);
        assertTrue("background stays dark", background[2] < .12f);
        assertTrue("text is near white", AlbumTheme.hsv(colours[2])[2] > .9f);
        assertTrue(active[2] > .8f);
        assertTrue(active[1] > .45f);
    }

    @Test
    public void greyCoverStillGivesAReadableTheme() {
        int[] pixels = new int[256];
        for (int i = 0; i < pixels.length; i++)
            pixels[i] = i % 2 == 0 ? 0xff808080 : 0xff202020;
        int[] colours = AlbumTheme.colours(pixels);
        assertNotNull(colours);
        assertTrue(ThemePalette.contrast(colours[2], colours[1]) > 4.5);
        assertNull(AlbumTheme.colours(new int[] {0x00ffffff}));
    }

    @Test
    public void hsvRoundTrip() {
        int colour = AlbumTheme.rgb(200f, .6f, .8f);
        float[] hsv = AlbumTheme.hsv(colour);
        assertEquals(200f, hsv[0], 1.5f);
        assertEquals(.6f, hsv[1], .02f);
        assertEquals(.8f, hsv[2], .02f);
    }
}
