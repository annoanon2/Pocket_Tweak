package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Teaching the hotkeys once: the first time the dashboard closes, a notification suggests trying
 * shortcut + D-pad; the first time a brightness or volume hotkey works, a line at the bottom says
 * well done and where to change them.
 */
final class HotkeyTips {
    private HotkeyTips() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("ui", Context.MODE_PRIVATE);
    }

    static void dashboardClosed(Context context) {
        SharedPreferences ui = prefs(context);
        if (ui.getBoolean("hotkeyTipShown", false) || !Hotkeys.enabled(ui) || !SetupReadiness.hasCompletedSetup(context))
            return;
        ui.edit().putBoolean("hotkeyTipShown", true).apply();
        SetupHints.hotkeys(context, shortcutName(ui));
    }

    static void hotkeyUsed(Context context) {
        SharedPreferences ui = prefs(context);
        if (ui.getBoolean("hotkeyTipDone", false))
            return;
        ui.edit().putBoolean("hotkeyTipDone", true).putBoolean("hotkeyTipShown", true).apply();
        SetupHints.cancel(context, SetupHints.HOTKEYS);
        BottomHint.show(context, "Nice! Hotkeys can be changed in Settings → Hotkeys.", 1);
    }

    static String shortcutName(SharedPreferences ui) {
        String chords = ShortcutMatcher.normalize(ui.getString("shortcuts", ""));
        for (String chord : chords.split(";"))
            if (!chord.isEmpty())
                try {
                    return ShortcutLabels.label(chord);
                } catch (RuntimeException unreadable) {
                    break;
                }
        return "your dashboard shortcut";
    }
}
