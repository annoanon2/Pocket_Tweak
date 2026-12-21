package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class AmbientColourTest {
    @Test public void eachHalfFeedsItsStick() {
        int w = 8, h = 4;
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                pixels[y * w + x] = x < w / 2 ? 0xFFC00000 : 0xFF0000C0;
        int[] picked = AmbientColour.pick(pixels, w, h);
        assertTrue(((picked[0] >> 16) & 0xFF) > 200);
        assertTrue((picked[0] & 0xFF) < 40);
        assertTrue((picked[1] & 0xFF) > 200);
        assertTrue(((picked[1] >> 16) & 0xFF) < 40);
    }

    @Test public void vividBeatsGreyAndBlackStaysOff() {
        int w = 4, h = 4;
        int[] pixels = new int[w * h];
        java.util.Arrays.fill(pixels, 0xFF808080);
        pixels[0] = 0xFF00FF00; pixels[1] = 0xFF00FF00;
        int left = AmbientColour.pick(pixels, w, h)[0];
        assertTrue(((left >> 8) & 0xFF) > ((left >> 16) & 0xFF));
        int[] black = new int[16];
        java.util.Arrays.fill(black, 0xFF000000);
        assertEquals(0xFF000000, AmbientColour.pick(black, 4, 4)[0]);
    }
}
