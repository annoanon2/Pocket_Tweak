package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What the user chose to use. Setup asks for it (everything ticked by default) and the
 * switch on each feature's page in Settings changes it later. An install from before 1.2 has no saved choice: everything
 * counts as on, so nothing changes for it.
 */
final class Features {
    static final String LEDS = "leds", CHARGING = "charging", COLOUR = "colour", DASHBOARD = "dashboard", SYSTEM = "system", EQUALIZER = "equalizer";
    static final List<String> ALL = Collections.unmodifiableList(Arrays.asList(DASHBOARD, SYSTEM, LEDS, CHARGING, COLOUR, EQUALIZER));
    static final String PREFS = "features", CHOSEN = "chosen";

    private Features() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Set<String> chosen(Context context) {
        return parse(prefs(context).getString(CHOSEN, null));
    }

    static boolean on(Context context, String feature) {
        return feature == null || chosen(context).contains(feature);
    }

    static void save(Context context, Collection<String> features) {
        prefs(context).edit().putString(CHOSEN, format(features)).apply();
    }

    static void set(Context context, String feature, boolean on) {
        Set<String> now = chosen(context);
        if (on) now.add(feature); else now.remove(feature);
        save(context, now);
    }

    /** Null (never chosen) means everything. Unknown names are dropped. */
    static Set<String> parse(String saved) {
        Set<String> result = new LinkedHashSet<>();
        if (saved == null) { result.addAll(ALL); return result; }
        for (String id : saved.split(",")) if (ALL.contains(id)) result.add(id);
        return result;
    }

    static String format(Collection<String> features) {
        Set<String> clean = new LinkedHashSet<>();
        for (String id : ALL) if (features.contains(id)) clean.add(id);
        return String.join(",", clean);
    }

    /** Draw-over-apps: the dashboard, and screen tools such as the screensaver and black screen. */
    static boolean needsOverlay(Collection<String> features) { return features.contains(DASHBOARD) || features.contains(SYSTEM); }
    static boolean needsAccessibility(Collection<String> features) { return features.contains(DASHBOARD); }
    static boolean needsPairing(Collection<String> features) { return features.contains(SYSTEM); }

    /** Our own name for a feature. */
    static String label(String id) {
        switch (id) {
            case DASHBOARD: return "Pocket_Dash";
            case SYSTEM: return "Pocket_Control";
            case LEDS: return "Pocket_LED";
            case CHARGING: return "Pocket_Charge";
            case COLOUR: return "Pocket_Colour";
            default: return "Pocket_EQ";
        }
    }

    /** The same in plain words, always shown next to the name. */
    static String plain(String id) {
        switch (id) {
            case DASHBOARD: return "Dashboard & hotkeys";
            case SYSTEM: return "Display & performance";
            case LEDS: return "Stick LED control";
            case CHARGING: return "Charging separation";
            case COLOUR: return "Screen colour";
            default: return "Equalizer";
        }
    }

    /** "Pocket_LED – Stick LED control" */
    static String title(String id) { return label(id) + " – " + plain(id); }

    /** The same on a low screen, where it has to fit one line. */
    static String shortLine(String id) {
        switch (id) {
            case DASHBOARD: return "Over your game.";
            case SYSTEM: return "Brightness, Hz, fan. Needs pairing.";
            case LEDS: return "Colours, tilt, rainbow, music.";
            case CHARGING: return "Stops at the level you set.";
            case COLOUR: return "Saturation, contrast, white.";
            default: return "Speaker profiles. 1 extra app.";
        }
    }

    /** One short line for setup: what it does and, when it needs something, what. */
    static String setupLine(String id) {
        switch (id) {
            case DASHBOARD: return "Opens over your game. 2 permissions.";
            case SYSTEM: return "Brightness, Hz, fan, second screen. Pairing.";
            case LEDS: return "Follow your sticks, the screen or music.";
            case CHARGING: return "Stop at your level, run from the charger.";
            case COLOUR: return "Saturation, contrast and white balance.";
            default: return "Speaker profiles for all sound. 1 extra app.";
        }
    }

    static String description(String id) {
        switch (id) {
            case DASHBOARD: return "A control panel over your game, opened with a button.";
            case SYSTEM: return "Brightness per screen, 60/120 Hz, fan, second screen, burn-in protection.";
            case LEDS: return "Lights that follow your sticks, the screen or music. Mix your own.";
            case CHARGING: return "Stops at a battery level you choose and runs from the charger.";
            case COLOUR: return "Saturation, contrast and white balance.";
            default: return "Speaker profiles and EQ for all sound, with PocketJDSP.";
        }
    }

    /** What the user has to do for it. */
    static String needs(String id) {
        switch (id) {
            case DASHBOARD: return "2 permissions";
            case SYSTEM: return "Pairing, about 2 min";
            case EQUALIZER: return "1 extra app";
            default: return "No setup";
        }
    }
}
