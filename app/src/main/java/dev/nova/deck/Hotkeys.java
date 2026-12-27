package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Hotkeys: tap the dashboard shortcut to open the dashboard; hold it and press
 * ←/→ for brightness, ↑/↓ for system volume, or another button for an action of your choice
 * (Settings → Hotkeys). They are extra chords (shortcut + button) handed to the same shortcut
 * matcher, so the shortcut alone still fires on release only when no hotkey was used.
 */
final class Hotkeys {
    static final String BRIGHTER = "hk_bright_up", DIMMER = "hk_bright_down", LOUDER = "hk_vol_up", QUIETER = "hk_vol_down";
    private static final String CUSTOM = "hk.";
    static final int[] BUTTONS = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
            KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT};
    static final String[] BUTTON_LABELS = {"A", "B", "X", "Y", "L1", "R1", "L2", "R2", "Start", "Select"};
    static final String[] TARGETS = {"main", "external", "both"};
    static final String[] TARGET_LABELS = {"Main", "Top", "Both"};

    private Hotkeys() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("ui", Context.MODE_PRIVATE);
    }

    static boolean enabled(SharedPreferences ui) {
        return ui.getBoolean("hotkeysOn", true);
    }

    /** The same steps as the dashboard sliders (Settings → Display / Audio). */
    static int brightnessStep(SharedPreferences ui) {
        return Math.max(1, Math.min(50, ui.getInt(ControlSlider.BRIGHTNESS_STEP, 5)));
    }

    static int volumeStep(SharedPreferences ui) {
        return Math.max(1, Math.min(50, ui.getInt(ControlSlider.VOLUME_STEP, 5)));
    }

    static String target(SharedPreferences ui) {
        return ui.getString("hotkeyTarget", "main");
    }

    static String assigned(SharedPreferences ui, int button) {
        return ui.getString("hotkey." + button, "");
    }

    static boolean isAction(String action) {
        if (action == null)
            return false;
        String base = action.replaceAll("\\d+$", "");
        if (base.equals(BRIGHTER) || base.equals(DIMMER) || base.equals(LOUDER) || base.equals(QUIETER))
            return true;
        String inner = inner(action);
        return inner != null && (ShortcutActions.valid(inner, null) || ControlCatalog.isApp(inner));
    }

    /** "hk.0.96.wifi" → "wifi"; null for anything else. */
    static String inner(String action) {
        if (action == null || !action.startsWith(CUSTOM))
            return null;
        String[] parts = action.split("\\.", 4);
        return parts.length == 4 ? parts[3] : null;
    }

    /** The hotkey chords to add to the saved control shortcuts, in ShortcutBindings' format. */
    static String controls(SharedPreferences ui, String toggles) {
        if (!enabled(ui))
            return "";
        List<String> items = new ArrayList<>();
        String[] chords = ShortcutMatcher.normalize(toggles).split(";");
        for (int i = 0; i < chords.length; i++) {
            String chord = chords[i];
            if (chord.isEmpty())
                continue;
            List<String> keys = java.util.Arrays.asList(chord.split(","));
            if (keys.size() >= 3)
                continue;
            add(items, keys, KeyEvent.KEYCODE_DPAD_RIGHT, i == 0 ? BRIGHTER : BRIGHTER + i);
            add(items, keys, KeyEvent.KEYCODE_DPAD_LEFT, i == 0 ? DIMMER : DIMMER + i);
            add(items, keys, KeyEvent.KEYCODE_DPAD_UP, i == 0 ? LOUDER : LOUDER + i);
            add(items, keys, KeyEvent.KEYCODE_DPAD_DOWN, i == 0 ? QUIETER : QUIETER + i);
            for (int button : BUTTONS) {
                String action = assigned(ui, button);
                if (!action.isEmpty())
                    add(items, keys, button, CUSTOM + i + "." + button + "." + action);
            }
        }
        return String.join(";", items);
    }

    private static void add(List<String> items, List<String> toggle, int key, String action) {
        if (toggle.contains(Integer.toString(key)))
            return;
        items.add(action + "=" + String.join(",", toggle) + "," + key);
    }

    /** Saved control shortcuts plus the hotkeys. */
    static String merged(SharedPreferences ui) {
        String saved = ui.getString(ShortcutBindings.PREF, ""), extra = controls(ui, ui.getString("shortcuts", ""));
        return extra.isEmpty() ? saved : saved.isEmpty() ? extra : saved + ";" + extra;
    }

    /** Runs a hotkey; false when it isn't one. */
    static boolean perform(Context context, DeckController controller, String action) {
        if (controller == null || !isAction(action))
            return false;
        SharedPreferences ui = prefs(context);
        UiState state = controller.state;
        String base = action.replaceAll("\\d+$", "");
        if (base.equals(BRIGHTER) || base.equals(DIMMER)) {
            // Every connected screen, kept at the same level (the main screen's, plus the step).
            float next = BrightnessSteps.next(state.exactMain(), base.equals(BRIGHTER) ? 1 : -1, brightnessStep(ui));
            if (state.externalConnected)
                controller.stepBoth(next);
            else
                controller.stepMain(next);
            HotkeyTips.hotkeyUsed(context);
            return true;
        }
        if (base.equals(LOUDER) || base.equals(QUIETER)) {
            controller.stepVolume(base.equals(LOUDER) ? 1 : -1, volumeStep(ui));
            HotkeyTips.hotkeyUsed(context);
            return true;
        }
        String inner = inner(action);
        if (inner == null || ShortcutActions.requiresExternal(inner) && !state.externalConnected)
            return true;
        ShortcutActions.perform(controller, state, inner);
        return true;
    }
}
