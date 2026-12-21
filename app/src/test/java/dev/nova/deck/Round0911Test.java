package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.Arrays;
import org.junit.Test;

public class Round0911Test {
    @Test
    public void threeGlyphPresets() {
        assertArrayEquals(new String[] {"Music first", "Metrics", "The Works"}, DashboardPresets.NAMES);
        assertEquals(DashboardPresets.IDS.length, DashboardPresets.DESCRIPTIONS.length);
        String[] music = DashboardPresets.layout(DashboardPresets.MUSIC);
        for (String id : new String[] {"player", "clock", "weather"})
            assertFalse(id, Arrays.asList(music[1].split(",")).contains(id));
        String[] metrics = DashboardPresets.layout(DashboardPresets.METRICS);
        for (String id : new String[] {"fps", "temp", "cpu", "gpu"})
            assertFalse(id, Arrays.asList(metrics[1].split(",")).contains(id));
    }

    @Test
    public void oldPresetsMapToTheClosestNewOne() {
        assertEquals(DashboardPresets.MUSIC, DashboardPresets.normalize("lifestyle"));
        assertEquals(DashboardPresets.METRICS, DashboardPresets.normalize("performance"));
        assertEquals(DashboardPresets.WORKS, DashboardPresets.normalize("default"));
        assertEquals(DashboardPresets.MUSIC, DashboardPresets.normalize(null));
    }

    @Test
    public void glyphCapsulesAreTheDefaultSliders() {
        assertEquals(ControlStyle.SLIDER_GLYPH,
                ControlStyle.resolveSliderStyle(ControlStyle.SLIDER_AUTO, ThemePalette.STYLE_STANDARD));
        assertEquals(ControlStyle.SLIDER_DOTS,
                ControlStyle.resolveSliderStyle(ControlStyle.SLIDER_DOTS, ThemePalette.STYLE_STANDARD));
    }

    @Test
    public void segmentDigitsHaveACalculatorShape() {
        // Digits are about half as wide as they are tall; the label clears the light strip.
        assertEquals(26f, SegmentDigits.digitWidth(50f), .01f);
        assertTrue(GlyphTile.contentInset(1f) >= 26);
    }
}
