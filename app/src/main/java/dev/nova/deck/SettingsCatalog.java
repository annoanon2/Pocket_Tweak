package dev.nova.deck;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The Settings menu: every topic is its own page with its own icon, in three groups, laid out like
 * the setup list. A page has one or more tabs. A "category" anywhere in the app is a tab id, so
 * links into Settings name the exact tab and keep working wherever the tab lives. Pure data, so the
 * structure can be tested.
 */
final class SettingsCatalog {
    static final class Tab {
        final String id, label;
        /** The feature this tab belongs to ({@link Features}), or null when it always works. */
        final String feature;
        Tab(String id, String label, String feature) { this.id = id; this.label = label; this.feature = feature; }
    }

    static final class Page {
        final String group, label, icon, about;
        /** For a Pocket feature: the feature its switch turns on and off. */
        final String feature;
        final List<Tab> tabs;
        Page(String group, String label, String icon, String about, String feature, Tab... tabs) {
            this.group = group; this.label = label; this.icon = icon; this.about = about; this.feature = feature;
            this.tabs = Collections.unmodifiableList(Arrays.asList(tabs));
        }
        String firstTab() { return tabs.get(0).id; }
        boolean has(String tab) { for (Tab t : tabs) if (t.id.equals(tab)) return true; return false; }
    }

    static final String HOME = "home", DEFAULT = "output";
    static final String FEATURES = "Pocket features", DEVICE = "Device", APP = "App";

    private SettingsCatalog() {}

    private static Tab tab(String id, String label, String feature) { return new Tab(id, label, feature); }

    private static Page feature(String id, Tab... tabs) { return new Page(FEATURES, Features.label(id), id, Features.plain(id), id, tabs); }

    private static Page page(String group, String label, String icon, String about, Tab... tabs) {
        return new Page(group, label, "page_" + icon, about, null, tabs);
    }

    /** @param home the app runs without the dashboard: a Home page comes first */
    static List<Page> pages(boolean home, boolean developer) {
        List<Page> pages = new ArrayList<>();
        if (home) pages.add(page("", "Home", "home", "What you use", tab(HOME, "Home", null)));
        pages.add(feature(Features.DASHBOARD, tab("widgets", "Add widgets", Features.DASHBOARD), tab("dashboard", "Layout", Features.DASHBOARD),
                tab("behaviour", "Behaviour", Features.DASHBOARD), tab("widgetoptions", "Clock & weather", Features.DASHBOARD),
                tab("animation", "Animation", Features.DASHBOARD)));
        pages.add(feature(Features.SYSTEM, tab("performance", "Performance & battery", Features.SYSTEM)));
        pages.add(feature(Features.LEDS, tab("lights", "LEDs", Features.LEDS), tab("ledlab", "LED Lab", Features.LEDS)));
        pages.add(feature(Features.CHARGING, tab("power", "Charging", Features.CHARGING)));
        pages.add(feature(Features.COLOUR, tab("screen", "Colour", Features.COLOUR)));
        pages.add(feature(Features.EQUALIZER, tab("equalizer", "Equalizer", Features.EQUALIZER)));
        pages.add(page(FEATURES, "Pocket_Protect", "burnin", "Burn-in protection for the screen", tab("burnin", "Pocket_Protect", Features.SYSTEM)));
        pages.add(page(FEATURES, "Pocket_Focus", "game", "Game mode without interruptions", tab("gamemode", "Pocket_Focus", Features.SYSTEM)));

        pages.add(page(DEVICE, "Display", "display", "Brightness, refresh rate, resolution, night light",
                tab("output", "Screen", Features.SYSTEM), tab("displayoptions", "Night light & rotation", Features.SYSTEM)));
        pages.add(page(DEVICE, "Second screen", "second", "Dual Screen Add-on, TV or monitor", tab("second", "Second screen", Features.SYSTEM)));
        pages.add(page(DEVICE, "Sound", "sound", "Volume, app volumes, game and music",
                tab("audio", "Volume", null), tab("gameaudio", "Game & music", Features.DASHBOARD)));
        pages.add(page(DEVICE, "Clicks & haptics", "haptics", "Button sounds and vibration", tab("feedback", "Clicks & haptics", null)));
        pages.add(page(DEVICE, "Controls", "controls", "Shortcuts, hotkeys, triggers, controller test",
                tab("shortcuts", "Shortcuts", Features.DASHBOARD), tab("hotkeys", "Hotkeys", Features.DASHBOARD),
                tab("gamepad", "Controller", Features.SYSTEM), tab("padtest", "Test", null)));
        pages.add(page(DEVICE, "Wireless & tools", "wireless", "Wi-Fi, Bluetooth, recent apps", tab("wireless", "Wireless & tools", Features.SYSTEM)));

        pages.add(page(APP, "Appearance", "appearance", "Themes, fonts and slider style", tab("appearance", "Themes", null), tab("style", "Style", null)));
        pages.add(page(APP, "System controls", "system", "Pairing and connection", tab("connection", "System controls", Features.SYSTEM)));
        pages.add(page(APP, "Backup & restore", "backup", "Save your setup or bring it back", tab("configuration", "Backup & restore", null)));
        pages.add(page(APP, "Updates", "updates", "Versions and Obtainium", tab("obtainium", "Updates", null)));
        if (developer) pages.add(page(APP, "Developer", "developer", "Only in developer builds", tab("developer", "Developer", null)));
        pages.add(page(APP, "About", "about", "Device, privacy, credits, licences", tab("about", "Device", null), tab("privacy", "Privacy", null),
                tab("credits", "Credits", null), tab("licensing", "Licensing", null)));
        // Always the very last.
        pages.add(page(APP, "Reset", "reset", "Erase everything and start over", tab("reset", "Reset", null)));
        return pages;
    }

    static Page pageOf(List<Page> pages, String tab) {
        for (Page page : pages) if (page.has(tab)) return page;
        return null;
    }

    static Tab find(List<Page> pages, String tab) {
        for (Page page : pages) for (Tab t : page.tabs) if (t.id.equals(tab)) return t;
        return null;
    }

    /** A usable tab for any saved or requested value ("controller" is an old name for shortcuts, "features" for the feature list). */
    static String resolve(List<Page> pages, String requested) {
        boolean home = find(pages, HOME) != null;
        String wanted = "controller".equals(requested) ? "shortcuts" : "features".equals(requested) ? (home ? HOME : "widgets") : requested;
        if (find(pages, wanted) != null) return wanted;
        return home ? HOME : DEFAULT;
    }
}
