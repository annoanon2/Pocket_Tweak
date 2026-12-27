package dev.nova.deck;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds settings by what people type: whole and half words, small typos, and words that mean
 * something near ("power" also finds charging). Pure data, so every rule can be tested.
 */
final class SettingsSearch {
    static final class Hit {
        /** Settings tab to open, what the setting is called there, and a score (higher is better). */
        final String tab, title;
        final int score;
        Hit(String tab, String title, int score) { this.tab = tab; this.title = title; this.score = score; }
    }

    /** {tab, title, other words for it} */
    private static final String[][] ENTRIES = {
        {"widgets", "Add or remove widgets", "tiles buttons controls dashboard"}, {"dashboard", "Dashboard layouts", "preset music compact sliders size edit"},
        {"behaviour", "Opening and closing", "speed fade slide launcher icon touch only"}, {"widgetoptions", "Clock and weather", "time place town celsius fahrenheit media player"},
        {"animation", "Top screen animation", "second screen background"},
        {"performance", "Performance mode", "power speed cpu gpu clock high standard"}, {"performance", "Fan", "cooling heat temperature noise quiet"},
        {"performance", "Battery saver", "power energy save"},
        {"lights", "Stick LEDs", "lights rgb joystick colour rainbow breathing ambient music"}, {"lights", "LED brightness", "lights dim"}, {"lights", "Calibrate the LEDs", "stick lights position ring"}, {"lights", "Tilt lights", "led stick follow"},
        {"ledlab", "LED Lab", "lights mix match combine music screen tilt rainbow comet profile"},
        {"power", "Charging limit", "power battery charge separation stop 80 percent bypass direct"}, {"power", "Charge again at", "power battery resume"}, {"power", "Top up", "battery charge full limit direct always"},
        {"screen", "Screen colour", "saturation contrast white balance vivid gamma tint display"}, {"equalizer", "Equalizer", "sound audio bass treble speaker profile jdsp"},
        {"output", "Refresh rate", "hz fps 60 120 smooth display"}, {"output", "Resolution", "720p 1080p display size"}, {"output", "Brightness", "display dim light screen"},
        {"displayoptions", "Night light", "warm blue eyes evening display"}, {"displayoptions", "Dark theme", "black android"}, {"displayoptions", "Rotation", "landscape portrait turn"},
        {"displayoptions", "Keep the screen on", "awake sleep timeout"}, {"displayoptions", "Invert colours", "negative"},
        {"second", "Second screen", "dual screen tv monitor external hdmi desktop"}, {"second", "Launch apps on the top screen", "dual external"},
        {"second", "Lock the controller to a screen", "input gamepad dual"}, {"second", "Remember brightness per display", "tv external volume"},
        {"burnin", "Pocket_Protect", "burn in oled screensaver black clock idle ghosting"}, {"burnin", "Mute during the screensaver", "sound audio quiet music"},
        {"audio", "Volume", "sound loud quiet step"}, {"audio", "Volume of each app", "mixer sound audio"}, {"audio", "Do not disturb", "silent notifications quiet"},
        {"gameaudio", "Game and music", "sound duck pause theme"}, {"feedback", "Click sounds", "buttons audio tick"}, {"feedback", "Haptics", "vibration rumble strength tap feedback"},
        {"shortcuts", "Dashboard shortcut", "buttons open controller combo"}, {"hotkeys", "Hotkeys", "brightness volume buttons combo step"},
        {"gamepad", "Controller style", "xbox nintendo retro abxy mouse"}, {"gamepad", "Triggers", "analog digital l2 r2"}, {"padtest", "Controller test", "stick drift deadzone buttons"},
        {"gamemode", "Pocket_Focus", "game mode focus notifications distraction"},
        {"wireless", "Wi-Fi", "wlan internet network"}, {"wireless", "Bluetooth", "headphones controller wireless"}, {"wireless", "Airplane mode", "flight offline"},
        {"wireless", "Clear recent apps", "close ram memory"},
        {"appearance", "Themes", "colour look dark light album art"}, {"style", "Font", "text letters"}, {"style", "Slider style", "glyph dots pill line"},
        {"connection", "Pairing", "wireless debugging adb helper system controls connect"}, {"connection", "Redo setup", "again start wizard permissions"},
        {"reset", "Reset Pocket_Tweak", "wipe erase delete clear factory default start over fresh setup"},
        {"configuration", "Backup and restore", "export import config save share"}, {"obtainium", "Updates", "version new release obtainium"},
        {"output", "Backlight test", "black screen bleed lcd light edges"}, {"second", "Switch screens automatically", "dual screen tv add-on own copy mirror detect"},
        {"burnin", "60 Hz during the screensaver", "refresh rate battery"}, {"burnin", "Pause the app behind the screensaver", "freeze suspend game battery"},
        {"about", "CPU and GPU", "processor graphics cores clock governor chip vulkan opengl temperature"}, {"about", "Memory and storage", "ram zram ufs chip wear free space"},
        {"about", "Android version", "software kernel build patch firmware root selinux"}, {"about", "Battery health", "capacity cycles voltage wear"},
        {"about", "About this device", "hardware specs processor memory storage battery health information"}, {"about", "Test storage speed", "benchmark ufs"},
        {"privacy", "Privacy", "data collection account"}, {"credits", "Credits", "thanks authors music"}, {"licensing", "Licences", "open source gpl"},
    };

    private SettingsSearch() {}

    /** The hand-picked ones know other words for things; the rest are the options by their own names. */
    private static List<String[]> entries() {
        List<String[]> all = new ArrayList<>(java.util.Arrays.asList(ENTRIES));
        Set<String> known = new HashSet<>();
        for (String[] entry : ENTRIES) known.add((entry[0] + entry[1]).toLowerCase(Locale.ROOT));
        for (String[] tab : SettingsLabels.ALL)
            for (int i = 1; i < tab.length; i++)
                if (known.add((tab[0] + tab[i]).toLowerCase(Locale.ROOT))) all.add(new String[] {tab[0], tab[i], ""});
        return all;
    }

    /** How well a line on a page fits what was searched, 0 to 100; for finding the option to point at. */
    static int fits(String title, String line) {
        String[] wanted = words(title), there = words(line);
        if (wanted.length == 0 || there.length == 0) return 0;
        if (java.util.Arrays.equals(wanted, there)) return 100;
        int hits = 0;
        for (String word : wanted) hits += match(word, there, 100);
        // A long sentence that happens to hold the words is not the option itself.
        return Math.max(0, hits / wanted.length - 10 - 4 * Math.max(0, there.length - wanted.length));
    }

    static List<Hit> find(String query, List<SettingsCatalog.Page> pages) {
        List<Hit> hits = new ArrayList<>();
        String[] words = words(query);
        if (words.length == 0) return hits;
        Set<String> seen = new HashSet<>();
        for (String[] entry : entries()) {
            SettingsCatalog.Page page = SettingsCatalog.pageOf(pages, entry[0]);
            if (page == null) continue;
            int total = 0;
            for (String word : words) {
                int best = Math.max(match(word, words(entry[1]), 100), Math.max(match(word, words(page.label.replace('_', ' ')), 80), match(word, words(entry[2]), 60)));
                // Every typed word has to fit somewhere.
                if (best == 0) { total = 0; break; }
                total += best;
            }
            if (total > 0 && seen.add(entry[0] + entry[1])) hits.add(new Hit(entry[0], entry[1], total / words.length));
        }
        hits.sort((a, b) -> b.score - a.score);
        return hits;
    }

    static String[] words(String text) {
        String clean = text == null ? "" : text.toLowerCase(Locale.ROOT).replace("wi-fi", "wifi").replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return clean.isEmpty() ? new String[0] : clean.split(" ");
    }

    /** How well a typed word fits one of these: whole, beginning, inside, or with a small typo. */
    private static int match(String typed, String[] words, int weight) {
        int best = 0;
        for (String word : words) {
            int score = 0;
            if (word.equals(typed)) score = weight;
            else if (word.startsWith(typed)) score = weight * 9 / 10;
            else if (typed.length() >= 3 && word.contains(typed)) score = weight * 6 / 10;
            else if (typed.length() >= 4 && typed.startsWith(word) && word.length() >= 4) score = weight * 6 / 10;
            else if (typed.length() >= 3) {
                int allowed = typed.length() >= 7 ? 2 : 1;
                // Compared with the start of the word too, so a typo shows while still typing.
                String start = word.length() > typed.length() ? word.substring(0, typed.length()) : word;
                int wrong = Math.min(distance(typed, word), typed.length() >= 4 ? distance(typed, start) : 9);
                if (wrong <= allowed) score = weight * (wrong == 1 ? 5 : 4) / 10;
            }
            best = Math.max(best, score);
        }
        return best;
    }

    /** Wrong, missing, extra or swapped letters between two words. */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++)
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        return d[a.length()][b.length()];
    }
}
