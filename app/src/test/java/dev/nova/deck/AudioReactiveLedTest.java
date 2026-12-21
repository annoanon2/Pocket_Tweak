package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class AudioReactiveLedTest {
    private static int sum(int colour) {
        return LedConfig.red(colour) + LedConfig.green(colour) + LedConfig.blue(colour);
    }

    private static LedConfig ambient() {
        LedConfig config = new LedConfig();
        config.effect = LedConfig.AMBIENT;
        return config;
    }

    @Test
    public void ambientKeepsTheScreenColourWhenPulseIsOff() {
        int[] screen = {0xFF2050C0, 0xFF2050C0};
        LedConfig.Audio audio = new LedConfig.Audio();
        audio.levels = new float[] {0f, 0f, 0f};
        assertEquals(0xFF2050C0, ambient().frame(0f, 0, 0, 50, false, screen, audio));
    }

    @Test
    public void ambientPulsesWithTheMusic() {
        int[] screen = {0xFF2050C0, 0xFF2050C0};
        LedConfig.Audio quiet = new LedConfig.Audio(), loud = new LedConfig.Audio();
        quiet.levels = new float[] {0f, 0f, 0f};
        loud.levels = new float[] {1f, 1f, 1f};
        quiet.ambientReact = loud.ambientReact = .6f;
        int dim = ambient().frame(0f, 0, 0, 50, false, screen, quiet), bright = ambient().frame(0f, 0, 0, 50, false, screen, loud);
        assertTrue(sum(bright) > 2 * sum(dim));
        // Still the screen's colour (blue stays the strongest channel).
        assertTrue(LedConfig.blue(bright) > LedConfig.red(bright));
    }

    @Test
    public void higherReactivityMeansDarkerQuietAndBrighterFlashes() {
        int colour = 0xFFC02040;
        int lowQuiet = LedConfig.pulse(colour, LedConfig.boost(.05f, .2f), .2f);
        int highQuiet = LedConfig.pulse(colour, LedConfig.boost(.05f, 1f), 1f);
        assertTrue(sum(highQuiet) < sum(lowQuiet));
        int lowLoud = LedConfig.pulse(colour, LedConfig.boost(.9f, .2f), .2f);
        int highLoud = LedConfig.pulse(colour, LedConfig.boost(.9f, 1f), 1f);
        assertTrue(sum(highLoud) > sum(lowLoud));
        // At the top, the loudest hits flash toward white.
        assertTrue(LedConfig.green(highLoud) > LedConfig.green(colour));
    }
}
