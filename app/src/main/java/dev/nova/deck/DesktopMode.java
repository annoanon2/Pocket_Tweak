package dev.nova.deck;

import android.content.Context;
import android.provider.Settings;

/**
 * Android's "Force desktop mode" (Developer options). Without it the Dual Screen Add-on only mirrors
 * the handheld screen, so nothing PocketTweak puts on the top screen (the dual-screen animation, the
 * dashboard) can appear there. PocketTweak may turn it on itself once system controls have granted
 * it permission to change system settings. On the RP5 it applies straight away.
 */
final class DesktopMode {
    static final String KEY = "force_desktop_mode_on_external_displays";

    private DesktopMode() {}

    static boolean enabled(Context context) {
        try {
            return Settings.Global.getInt(context.getContentResolver(), KEY, 0) == 1;
        } catch (RuntimeException unreadable) {
            return false;
        }
    }

    /** Returns false when Android did not allow the change (system controls not connected yet). */
    static boolean set(Context context, boolean on) {
        try {
            return Settings.Global.putInt(context.getContentResolver(), KEY, on ? 1 : 0)
                    && enabled(context) == on;
        } catch (RuntimeException notAllowed) {
            return false;
        }
    }
}
