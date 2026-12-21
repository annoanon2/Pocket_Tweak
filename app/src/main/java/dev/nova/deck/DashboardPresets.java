package dev.nova.deck;

import android.content.Context;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Starting dashboards offered at the end of setup: Music first, Metrics and The Works. Each preset is the controls it shows, in
 * order, plus a few sizes (6 = a full row, 3 = half; 14 = four quarters wide and two rows tall). Everything else in the catalog is hidden
 * but stays available in Settings → Widgets.
 */
final class DashboardPresets {
    /** The three Glyph presets. */
    static final String MUSIC = "music", METRICS = "metrics", WORKS = "works";
    /** Before 0.9.11: Default, Performance and Lifestyle (mapped to the closest new preset). */
    static final String DEFAULT = "default", PERFORMANCE = "performance", LIFESTYLE = "lifestyle";
    static final String[] IDS = {MUSIC, METRICS, WORKS};
    static final String[] NAMES = {"Music first", "Metrics", "The Works"};
    static final String[] DESCRIPTIONS = {
        "Your music, the clock and the weather up front, with Wi-Fi, Bluetooth, refresh rate, performance, brightness and volume beside them.",
        "Live readouts front and centre: frame rate, load, temperatures, clocks, memory and power, with the performance and fan controls.",
        "Everything a tinkerer reaches for: per-screen brightness and audio, refresh rate, performance and fan, LEDs, Game Mode, night light and controller style."};

    private static final String[][] VISIBLE = {
        {"player", "clock", "weather", "wifi", "bluetooth", "refresh_hz", "performance", "game_mode", "both", "upper", "main", "volume", "mixer"},
        {"fps", "load", "cpu", "gpu", "temp", "fan_speed", "memory", "power", "refresh",
         "performance", "fan", "refresh_hz", "game_mode", "both", "upper", "main", "volume"},
        {"both", "upper", "main", "volume", "audio_main", "audio_upper",
         "refresh_hz", "performance", "fan", "lights", "game_mode", "night", "controller_style",
         "wifi", "bluetooth", "screenshot", "temp", "fps"}};
    // Music first: a two-row player with the clock and weather beside it. Metrics: the readouts lead.
    private static final String[] SIZES = {"player:14,clock:2,weather:2,mixer:3", "performance:6", ""};

    private DashboardPresets() {}

    static int index(String id) {
        int i = Arrays.asList(IDS).indexOf(normalize(id));
        return Math.max(0, i);
    }

    /** Presets saved before 0.9.11 map to the closest new one. */
    static String normalize(String id) {
        if (LIFESTYLE.equals(id)) return MUSIC;
        if (PERFORMANCE.equals(id)) return METRICS;
        if (DEFAULT.equals(id)) return WORKS;
        return id == null ? MUSIC : id;
    }

    /** {order, hidden, sizes} for a preset. */
    static String[] layout(String preset) {
        int index = index(preset);
        List<String> visible = Arrays.asList(VISIBLE[index]);
        LinkedHashSet<String> order = new LinkedHashSet<>(visible);
        for (String id : ControlLogic.DEFAULT_ORDER.split(","))
            if (!id.isEmpty())
                order.add(id);
        List<String> hidden = new ArrayList<>();
        for (ControlCatalog.Entry entry : ControlCatalog.entries())
            if (!visible.contains(entry.id))
                hidden.add(entry.id);
        return new String[] {String.join(",", order), String.join(",", hidden), SIZES[index]};
    }

    static String chosen(Context context) {
        return normalize(context.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("dashboardPreset", MUSIC));
    }

    /** Writes the preset to the saved dashboard and, if PocketTweak is running, shows it now. */
    static void apply(Context context, String preset) {
        String[] layout = layout(preset);
        context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("dashboardPreset", preset).apply();
        ProfileStore profiles = new ProfileStore(context);
        for (String key : new String[] {"handheld"}) {
            profiles.replaceLayout(key, layout[0], layout[1], "", new ArrayList<>());
            profiles.actionSizes(key, "", "", layout[2]);
        }
        OverlayService running = OverlayService.current;
        if (running != null)
            running.applyDashboardPreset(layout);
    }
}
