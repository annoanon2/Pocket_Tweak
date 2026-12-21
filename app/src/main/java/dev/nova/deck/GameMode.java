package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

/**
 * Game Mode (called Focus Mode on the Music first dashboard): one tap for fewer interruptions.
 * Each part can be switched off in its sheet (hold the tile). Turning it off puts every setting
 * back exactly as it was. Changes go through the helper (Android's shell rights).
 */
final class GameMode {
    static final String ID = "game_mode";
    static final String[] OPTIONS = {"dnd", "alerts", "sounds", "brightness", "awake"};
    static final String[] LABELS = {"Do Not Disturb", "Block pop-up alerts", "Silence touch and system sounds",
            "Hold brightness (no auto-brightness)", "Keep the screen on"};
    private static final boolean[] DEFAULTS = {true, true, true, false, false};

    private GameMode() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("game_mode", Context.MODE_PRIVATE);
    }

    static boolean active(Context context) {
        return prefs(context).getBoolean("active", false);
    }

    /** "Focus Mode" with the Music first dashboard, "Game Mode" otherwise. */
    static String name(Context context) {
        return DashboardPresets.MUSIC.equals(DashboardPresets.chosen(context)) ? "Focus Mode" : "Game Mode";
    }

    static String description(Context context) {
        return DashboardPresets.MUSIC.equals(DashboardPresets.chosen(context))
                ? "Fewer interruptions while you focus." : "Fewer interruptions while you play.";
    }

    static boolean option(Context context, String id) {
        int index = java.util.Arrays.asList(OPTIONS).indexOf(id);
        return prefs(context).getBoolean("option." + id, index >= 0 && DEFAULTS[index]);
    }

    /** The Android settings one option changes, as the helper names them, and their values while on. */
    static JSONObject settingsFor(String option) throws org.json.JSONException {
        JSONObject apply = new JSONObject();
        switch (option) {
            case "dnd": apply.put("dnd", "priority"); break;
            case "alerts": apply.put("global:heads_up_notifications_enabled", "0"); break;
            case "sounds": apply.put("system:sound_effects_enabled", "0"); break;
            case "brightness": apply.put("system:screen_brightness_mode", "0"); break;
            case "awake": apply.put("system:screen_off_timeout", "1800000"); break;
            default: break;
        }
        return apply;
    }

    static void toggle(Context context, DeckController controller) {
        set(context, controller, !active(context));
    }

    static void set(Context context, DeckController controller, boolean on) {
        if (controller == null || !controller.state.bridgeReady) {
            OverlayService service = OverlayService.current;
            if (service != null)
                service.message("Connect system controls to use " + name(context));
            return;
        }
        try {
            if (on) {
                JSONObject apply = new JSONObject();
                for (String option : OPTIONS)
                    if (option(context, option))
                        merge(apply, settingsFor(option));
                prefs(context).edit().putBoolean("active", true).apply();
                send(context, controller, apply, true);
            } else {
                JSONObject restore = new JSONObject(prefs(context).getString("previous", "{}"));
                prefs(context).edit().putBoolean("active", false).remove("previous").apply();
                send(context, controller, restore, false);
            }
        } catch (org.json.JSONException ignored) {
        }
        controller.refreshView();
    }

    /** While it's on, switching one part off puts that setting back; switching one on applies it. */
    static void setOption(Context context, DeckController controller, String option, boolean on) {
        prefs(context).edit().putBoolean("option." + option, on).apply();
        if (!active(context) || controller == null || !controller.state.bridgeReady)
            return;
        try {
            if (on)
                send(context, controller, settingsFor(option), true);
            else {
                JSONObject previous = new JSONObject(prefs(context).getString("previous", "{}"));
                JSONObject restore = new JSONObject();
                java.util.Iterator<String> keys = settingsFor(option).keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    if (previous.has(key)) {
                        restore.put(key, previous.get(key));
                        previous.remove(key);
                    }
                }
                prefs(context).edit().putString("previous", previous.toString()).apply();
                send(context, controller, restore, false);
            }
        } catch (org.json.JSONException ignored) {
        }
    }

    private static void merge(JSONObject into, JSONObject from) throws org.json.JSONException {
        java.util.Iterator<String> keys = from.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            into.put(key, from.get(key));
        }
    }

    private static void send(Context context, DeckController controller, JSONObject apply, boolean remember)
            throws org.json.JSONException {
        if (apply.length() == 0)
            return;
        controller.helperRequest("game_mode", new JSONObject().put("apply", apply), result -> {
            if (!remember || result == null)
                return;
            // Keep what each setting was before, so turning it off restores it (first value wins).
            try {
                JSONObject previous = new JSONObject(prefs(context).getString("previous", "{}"));
                JSONObject before = result.optJSONObject("previous");
                if (before != null) {
                    java.util.Iterator<String> keys = before.keys();
                    while (keys.hasNext()) {
                        String key = keys.next();
                        if (!previous.has(key))
                            previous.put(key, before.get(key));
                    }
                }
                prefs(context).edit().putString("previous", previous.toString()).apply();
            } catch (org.json.JSONException ignored) {
            }
        });
    }
}
