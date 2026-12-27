package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class SettingsCatalogTest {
    @Test public void tenPagesAndUniqueTabs() {
        List<SettingsCatalog.Page> pages = SettingsCatalog.pages(false, false);
        assertEquals(20, pages.size());
        assertEquals("Reset", pages.get(pages.size() - 1).label);
        Set<String> ids = new HashSet<>();
        for (SettingsCatalog.Page page : pages) for (SettingsCatalog.Tab tab : page.tabs) assertTrue(tab.id, ids.add(tab.id));
        assertEquals("Home", SettingsCatalog.pages(true, false).get(0).label);
    }

    @Test public void everyOldPageStillOpens() {
        List<SettingsCatalog.Page> pages = SettingsCatalog.pages(false, true);
        for (String old : Arrays.asList("widgets", "appearance", "dashboard", "output", "screen", "lights", "audio", "power", "shortcuts", "hotkeys",
                "padtest", "connection", "configuration", "obtainium", "about", "privacy", "credits", "licensing", "developer"))
            assertEquals(old, SettingsCatalog.resolve(pages, old));
        assertEquals("shortcuts", SettingsCatalog.resolve(pages, "controller"));
        assertEquals("widgets", SettingsCatalog.resolve(pages, "features"));
        assertEquals("output", SettingsCatalog.resolve(pages, "gone"));
        assertEquals("home", SettingsCatalog.resolve(SettingsCatalog.pages(true, false), null));
    }

    @Test public void everyPageHasItsOwnIcon() {
        Set<String> icons = new HashSet<>();
        for (SettingsCatalog.Page page : SettingsCatalog.pages(true, true)) {
            assertTrue(page.label, icons.add(page.icon));
            String[] pixels = FeaturePixels.of(page.icon);
            for (int part = FeaturePixels.PLAIN; part <= FeaturePixels.UNLIT; part++) assertEquals(page.icon, 14 * FeaturePixels.SIZE, pixels[part].length());
        }
        for (String feature : Features.ALL) assertNotNull(feature, SettingsCatalog.find(SettingsCatalog.pages(false, false), FeatureCards.tab(feature)));
    }

    @Test public void developerTabOnlyInDeveloperBuilds() {
        assertNull(SettingsCatalog.find(SettingsCatalog.pages(true, false), "developer"));
        assertNotNull(SettingsCatalog.find(SettingsCatalog.pages(false, true), "developer"));
    }

    @Test public void featureChoice() {
        assertEquals(new HashSet<>(Features.ALL), Features.parse(null));
        assertTrue(Features.parse("").isEmpty());
        assertEquals("leds,charging", Features.format(Features.parse("charging,leds,nonsense")));
        assertFalse(Features.needsPairing(Arrays.asList(Features.LEDS, Features.CHARGING)));
        assertFalse(Features.needsOverlay(Collections.singleton(Features.EQUALIZER)));
        assertTrue(Features.needsAccessibility(Features.ALL));
    }

    /** Every on/off widget can also be switched in Settings, on a tab that exists. */
    @Test public void everySwitchHasAPlaceInSettings() {
        List<SettingsCatalog.Page> pages = SettingsCatalog.pages(false, false);
        Set<String> placed = new HashSet<>();
        for (String[] place : DeviceSwitches.PLACES) {
            assertNotNull(place[0], SettingsCatalog.find(pages, place[0]));
            for (int i = 1; i < place.length; i++) { assertNotNull(place[i], ControlCatalog.find(place[i])); assertTrue(place[i], placed.add(place[i])); }
        }
        // Everything the helper switches; "led" is LEDs on/off and the refresh toggle is the refresh rate choice.
        for (String id : Arrays.asList("wifi", "bluetooth", "rotation", "dnd", "keep_awake", "force_landscape", "airplane", "battery_saver",
                "night", "dark", "inversion", "location", "controller_mouse"))
            assertTrue(id, placed.contains(id));
    }
}
