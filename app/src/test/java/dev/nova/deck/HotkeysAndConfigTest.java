package dev.nova.deck;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HotkeysAndConfigTest {
    @Test public void hotkeyActionsAreRecognised() {
        assertTrue(Hotkeys.isAction(Hotkeys.BRIGHTER));
        assertTrue(Hotkeys.isAction(Hotkeys.QUIETER + "1"));
        assertTrue(Hotkeys.isAction("hk.0.96.wifi"));
        assertEquals("wifi", Hotkeys.inner("hk.0.96.wifi"));
        assertFalse(Hotkeys.isAction("hk.0.96.not_a_control"));
        assertFalse(Hotkeys.isAction("wifi"));
    }

    @Test public void shortcutPlusDirectionBeatsTheShortcutAlone() {
        // THUMBR (107) alone toggles the dashboard on release; THUMBR + right is a hotkey.
        ShortcutMatcher matcher = new ShortcutMatcher("107", Hotkeys.BRIGHTER + "=107,22;" + Hotkeys.LOUDER + "=107,19");
        assertEquals(null, matcher.event(107, true, false).action);
        assertEquals(Hotkeys.BRIGHTER, matcher.event(22, true, false).action);
        matcher.event(22, false, false);
        assertEquals(null, matcher.event(107, false, false).action);
        // A plain tap still toggles.
        assertEquals(null, matcher.event(107, true, false).action);
        assertEquals(ShortcutBindings.TOGGLE, matcher.event(107, false, false).action);
    }

    @Test public void hotkeyChordsSurviveBindingParsing() {
        ShortcutBindings bindings = new ShortcutBindings("107", Hotkeys.DIMMER + "=107,21;hk.0.96.wifi=107,96");
        assertEquals("21,107", bindings.shortcuts(Hotkeys.DIMMER));
        assertEquals("96,107", bindings.shortcuts("hk.0.96.wifi"));
    }

    @Test public void deviceAndBackupRules() {
        assertTrue(DeviceCheck.isRetroidPocket5("Retroid", "Retroid Pocket 5", "kona"));
        assertTrue(DeviceCheck.isRetroidPocket5("Moorechip", "RP5", "rp5"));
        assertFalse(DeviceCheck.isRetroidPocket5("AYN", "AYN Thor", "thor"));
        assertTrue(ConfigBackup.skipped("setup_readiness"));
        assertTrue(ConfigBackup.skipped("bridge_activation"));
        assertFalse(ConfigBackup.skipped("ui"));
        assertFalse(ConfigBackup.skipped("themes"));
    }
}
