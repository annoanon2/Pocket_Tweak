package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Two kinds of second screen want two different things from Android: the Dual Screen Add-on should be
 * a screen of its own, a TV or monitor usually a copy. This picks the right one when one is plugged in.
 */
final class OutputSwitch {
    static final String AUTO = "outputAuto", ADDON = "outputAddonOwn", TV = "outputTvOwn";

    private OutputSwitch() {}

    static SharedPreferences prefs(Context context) { return context.getSharedPreferences("ui", Context.MODE_PRIVATE); }
    static boolean auto(Context context) { return prefs(context).getBoolean(AUTO, false); }

    static boolean addon(String deviceName) { return "Retroid Addon".equals(deviceName); }

    /** Should this output be a screen of its own? */
    static boolean own(boolean addon, boolean addonOwn, boolean tvOwn) { return addon ? addonOwn : tvOwn; }

    /** Returns what changed, or null. */
    static String apply(Context context, String deviceName) {
        if (!auto(context)) return null;
        boolean addon = addon(deviceName), own = own(addon, prefs(context).getBoolean(ADDON, true), prefs(context).getBoolean(TV, false));
        if (DesktopMode.enabled(context) == own || !DesktopMode.set(context, own)) return null;
        return (addon ? "Dual Screen Add-on" : "TV or monitor") + (own ? ": its own screen" : ": copy of this screen");
    }
}
