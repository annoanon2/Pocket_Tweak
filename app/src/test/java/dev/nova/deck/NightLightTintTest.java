package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class NightLightTintTest {
    // AOSP's default config_nightDisplayColorTemperatureCoefficients.
    private static final float[] AOSP = {0f, 0f, 1f,
            -0.00000000962353339f, 0.000153045476f, 0.390782778f,
            -0.0000000189359041f, 0.000302412211f, -0.198650895f};

    @Test
    public void warmTintMatchesAndroidsFormula() {
        float[] tint = DisplayColorMath.nightTint(2850, AOSP);
        assertNotNull(tint);
        assertEquals(1f, tint[0], 1e-4);
        assertTrue("green " + tint[1], tint[1] > .6f && tint[1] < .9f);
        assertTrue("blue " + tint[2], tint[2] > .4f && tint[2] < .65f);
        assertTrue(tint[2] < tint[1]);
    }

    @Test
    public void unusableCoefficientsGiveNoTint() {
        assertNull(DisplayColorMath.nightTint(2850, null));
        assertNull(DisplayColorMath.nightTint(2850, new float[] {1f, 2f}));
        assertNull(DisplayColorMath.nightTint(2850, new float[9]));
    }

    @Test
    public void tintScalesEachOutputChannelIncludingOffset() {
        float[] m = DisplayColorMath.matrix(100, 80, 100, 90, 100);
        float[] tint = {1f, .5f, .25f};
        float[] out = DisplayColorMath.tinted(m, tint);
        for (int c = 0; c < 4; c++)
            for (int r = 0; r < 3; r++)
                assertEquals(m[c * 4 + r] * tint[r], out[c * 4 + r], 1e-6);
        assertEquals(1f, out[15], 0f);
        assertSame(m, DisplayColorMath.tinted(m, null));
    }
}
