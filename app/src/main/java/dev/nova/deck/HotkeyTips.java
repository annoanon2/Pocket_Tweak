package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Teaching the hotkeys once: after two minutes of playing with the dashboard closed, a notification
 * suggests trying shortcut + D-pad; the first time a brightness or volume hotkey works, a line at the bottom says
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
        used = 0;
        main.removeCallbacks(watch);
        watching = context.getApplicationContext();
        main.postDelayed(watch, STEP_MS);
    }

    /** How long someone has to be playing before the tip comes: it is no use in the middle of setting up. */
    private static final long STEP_MS = 10_000L, NEEDED_MS = 120_000L;
    private static final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
    private static Context watching;
    private static long used;
    private static final Runnable watch = HotkeyTips::watch;

    /** Counts only time with input while Pocket_Tweak itself is not on screen. */
    static long count(long before, boolean open, long idleMs) {
        return open || idleMs > STEP_MS ? before : before + STEP_MS;
    }

    private static void watch() {
        OverlayService service = OverlayService.current;
        Context context = watching;
        if (service == null || context == null || prefs(context).getBoolean("hotkeyTipShown", false)) return;
        DeckController controller = service.controllerOrNull();
        if (service.panelOpen() || controller == null || !controller.state.bridgeReady) {
            main.postDelayed(watch, STEP_MS);
            return;
        }
        controller.helperRequest("input_idle", new org.json.JSONObject(), reply -> {
            long idle = reply == null || !reply.optBoolean("available", false) ? Long.MAX_VALUE : reply.optLong("idleMs", Long.MAX_VALUE);
            used = count(used, service.panelOpen(), idle);
            if (used < NEEDED_MS) {
                main.postDelayed(watch, STEP_MS);
                return;
            }
            SharedPreferences ui = prefs(context);
            if (ui.getBoolean("hotkeyTipShown", false)) return;
            ui.edit().putBoolean("hotkeyTipShown", true).apply();
            SetupHints.hotkeys(context, shortcutName(ui));
        });
    }

    static void hotkeyUsed(Context context) {
        SharedPreferences ui = prefs(context);
        if (ui.getBoolean("hotkeyTipDone", false))
            return;
        ui.edit().putBoolean("hotkeyTipDone", true).putBoolean("hotkeyTipShown", true).apply();
        SetupHints.cancel(context, SetupHints.HOTKEYS);
        BottomHint.show(context, "Nice! Hotkeys can be changed in Settings → Controls.", 1);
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
