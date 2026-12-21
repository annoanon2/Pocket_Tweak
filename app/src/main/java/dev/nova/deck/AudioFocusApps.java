package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashSet;
import java.util.Set;
import org.json.JSONObject;

/**
 * 0.9.0 briefly offered "Don't pause other audio", which set an app's TAKE_AUDIO_FOCUS app-op to
 * ignore. The option is gone; this hands audio focus back to any app it was used on, once.
 */
final class AudioFocusApps {
    private static final String KEY = "audioFocusIgnored";

    private AudioFocusApps() {}

    static void restoreAll(Context context, DeckController controller) {
        if (controller == null || !controller.state.bridgeReady)
            return;
        SharedPreferences prefs = context.getSharedPreferences("ui", Context.MODE_PRIVATE);
        Set<String> apps = new LinkedHashSet<>(prefs.getStringSet(KEY, new LinkedHashSet<>()));
        if (apps.isEmpty())
            return;
        for (String pkg : apps)
            try {
                controller.helperRequest("audio_focus", new JSONObject().put("package", pkg).put("allow", true), null);
            } catch (org.json.JSONException ignored) {
                // never thrown for these keys
            }
        prefs.edit().remove(KEY).apply();
    }
}
