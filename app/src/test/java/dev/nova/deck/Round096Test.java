package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class Round096Test {
    @Test
    public void steadySoundStaysDarkBeatsFlash() {
        AudioBands.Envelope steady = new AudioBands.Envelope();
        float level = 0;
        for (int i = 0; i < 300; i++)
            level = steady.update(-30f);
        assertTrue("a constant hum doesn't light the sticks", level < .05f);

        AudioBands.Envelope music = new AudioBands.Envelope();
        float peak = 0, trough = 1;
        for (int i = 0; i < 300; i++) {
            boolean hit = i % 8 == 0;
            float value = music.update(hit ? -8f : -28f);
            if (i > 100) {
                if (hit)
                    peak = Math.max(peak, value);
                if (i % 8 == 6)
                    trough = Math.min(trough, value);
            }
        }
        assertTrue("kicks flash", peak > .6f);
        assertTrue("and fade between them", trough < .35f);
        assertEquals(0f, new AudioBands.Envelope().update(AudioBands.SILENT_DB), 1e-6);
    }

    @Test
    public void notificationKeypad() {
        PairingKeypad.clear();
        assertNull(PairingKeypad.press("1"));
        PairingKeypad.press("2");
        PairingKeypad.press("del");
        assertEquals("1", PairingKeypad.typed());
        for (String key : new String[] {"2", "3", "4", "5"})
            assertNull(PairingKeypad.press(key));
        assertEquals("123456", PairingKeypad.press("6"));
        assertEquals("123456", PairingKeypad.press("7")); // already six digits
        assertEquals("1 2 _ _ _ _", PairingKeypad.display("12"));
        PairingKeypad.clear();
        assertNull(PairingKeypad.press("ok"));
    }

    @Test
    public void gameModeOptions() {
        assertEquals(GameMode.OPTIONS.length, GameMode.LABELS.length);
    }

    @Test
    public void hapticsAroundKeyboardLengths() {
        int medium = Haptics.duration(12, 50), top = Haptics.duration(12, 100), low = Haptics.duration(12, 10);
        assertTrue(medium >= 40 && medium <= 55);
        assertTrue(top >= 80);
        assertTrue(low <= 16);
        assertEquals(255, Haptics.amplitude(50, 1f));
    }

    @Test
    public void presetsShowGameModeAndBothScreens() {
        for (String preset : DashboardPresets.IDS) {
            String[] layout = DashboardPresets.layout(preset);
            assertFalse(java.util.Arrays.asList(layout[1].split(",")).contains("game_mode"));
            assertFalse(java.util.Arrays.asList(layout[1].split(",")).contains("both"));
            assertFalse(java.util.Arrays.asList(layout[1].split(",")).contains("upper"));
        }
        // On a single screen the two-screen sliders still hide.
        assertFalse(ControlLogic.visibleOnDisplay("both", false));
        assertTrue(ControlLogic.visibleOnDisplay("both", true));
    }
}
