package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class SettingsSearchTest {
    private final List<SettingsCatalog.Page> pages = SettingsCatalog.pages(false, false);

    private List<String> tabs(String query) {
        List<String> tabs = new ArrayList<>();
        for (SettingsSearch.Hit hit : SettingsSearch.find(query, pages)) tabs.add(hit.tab);
        return tabs;
    }

    @Test public void findsRelatedAndMistypedSettings() {
        assertTrue("power also finds charging", tabs("power").contains("power"));
        assertTrue(tabs("power").contains("performance"));
        assertEquals("wireless", tabs("blutooth").get(0));
        assertEquals("performance", tabs("fna").get(0));
        assertEquals("feedback", tabs("haptcs").get(0));
        assertEquals("output", tabs("refresh rate").get(0));
        assertEquals("burnin", tabs("burn in").get(0));
        assertTrue(tabs("wi-fi").contains("wireless"));
        assertTrue(tabs("xylophone").isEmpty());
        assertTrue(tabs("  ").isEmpty());
    }

    @Test public void countsTyposOnce() {
        assertEquals(1, SettingsSearch.distance("volmue", "volume"));
        assertEquals(1, SettingsSearch.distance("lite", "lites"));
        assertEquals(3, SettingsSearch.distance("", "fan"));
    }

    @Test public void hapticsFollowThePace() {
        assertTrue("A single tap gets more", Haptics.pace(2000, false)[0] > Haptics.pace(300, false)[0]);
        assertTrue("Fast scrolling gets less", Haptics.pace(60, false)[1] < .7f);
        assertTrue("Sliders stay clear", Haptics.pace(60, true)[1] > Haptics.pace(60, false)[1]);
        assertEquals("Only playing counts", 10_000L, HotkeyTips.count(0, false, 500));
        assertEquals(0L, HotkeyTips.count(0, true, 500));
        assertEquals(0L, HotkeyTips.count(0, false, 60_000));
    }

    @Test public void optionsAreFoundByTheirOwnName() {
        SettingsSearch.Hit hit = SettingsSearch.find("floating button", SettingsCatalog.pages(false, false)).get(0);
        assertEquals("behaviour", hit.tab);
        assertEquals("Floating launch button", hit.title);
        assertEquals(100, SettingsSearch.fits("Floating launch button", "Floating launch button"));
        assertTrue(SettingsSearch.fits("Refresh rate", "Maintain high refresh rate") > SettingsSearch.fits("Refresh rate", "Brightness"));
    }

    @Test public void everyLabelBelongsToAPage() {
        for (String[] tab : SettingsLabels.ALL) assertNotNull(tab[0], SettingsCatalog.find(SettingsCatalog.pages(false, false), tab[0]));
    }
}
