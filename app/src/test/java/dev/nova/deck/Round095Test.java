package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class Round095Test {
    @Test
    public void hapticsGrowFasterAtTheTop() {
        // Stronger everywhere than the old straight line, and full force well before 100 %.
        assertTrue(Haptics.amplitude(30, 1f) > Math.round(255f * .3f));
        assertEquals(255, Haptics.amplitude(90, 1f));
        assertEquals(0, Haptics.amplitude(0, 1f));
        // Length rises with the square of the setting.
        int low = Haptics.duration(12, 30), mid = Haptics.duration(12, 60), top = Haptics.duration(12, 100);
        assertTrue(mid - low < top - mid);
        assertTrue(top >= 28);
    }

    @Test
    public void audioBandsFromARawReading() {
        assertTrue(AudioBands.silent(AudioBands.measure(-9600, null, 44_100_000)));
        float[] loud = AudioBands.measure(-600, null, 44_100_000);
        assertFalse(AudioBands.silent(loud));
        byte[] fft = new byte[512];
        // A strong low bin (~86 Hz at 44.1 kHz with 512 bytes) registers as bass, not treble.
        fft[2] = 100;
        fft[3] = 100;
        float[] bass = AudioBands.measure(-3000, fft, 44_100_000);
        assertTrue(bass[1] > -20f);
        assertEquals(AudioBands.SILENT_DB, bass[2], 1e-6);
    }

    @Test
    public void superEuTitleYellowStaysGolden() {
        ThemePalette superEu = ThemePalette.builtIn("super_eu");
        int yellow = superEu.rainbowLogo(1, 0);
        int red = (yellow >> 16) & 0xff, green = (yellow >> 8) & 0xff, blue = yellow & 0xff;
        // Still a saturated yellow (blue near zero, red above green), just a touch deeper.
        assertTrue(blue < 20);
        assertTrue(red > green);
        assertTrue(red > 0xb0);
        assertTrue(ThemePalette.contrast(yellow, superEu.background) >= 1.5);
    }

    @Test
    public void hearingReadout() {
        assertTrue(LedSettings.hearingText(AudioLevel.SOURCE_HELPER, .5f).contains("▮▮▮▮▮▯"));
        assertTrue(LedSettings.hearingText(AudioLevel.SOURCE_BEAT, 0f).contains("breathe slowly"));
    }
}
