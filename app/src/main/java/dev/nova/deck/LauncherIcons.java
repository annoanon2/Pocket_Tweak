package dev.nova.deck;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;

/**
 * The Pocket_Dash icon in the launcher. With it, Pocket_Dash opens the dashboard and Pocket_Tweak
 * opens Settings; without it, or without the dashboard, there is only Pocket_Tweak, as before 1.2.
 */
final class LauncherIcons {
    static final String PREF = "dashIcon";
    static final String ALIAS = "dev.nova.deck.PocketDash";

    private LauncherIcons() {}

    static boolean wanted(Context context) {
        return context.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean(PREF, true);
    }

    /** Both icons are there, so each opens its own thing. */
    static boolean separate(Context context) {
        return wanted(context) && Features.on(context, Features.DASHBOARD);
    }

    static void set(Context context, boolean on) {
        context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean(PREF, on).apply();
        apply(context);
    }

    /** Shows or hides the icon; does nothing when it already is that way. */
    static void apply(Context context) {
        boolean show = separate(context) && SetupReadiness.hasCompletedSetup(context);
        int state = show ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        try {
            ComponentName icon = new ComponentName(context.getPackageName(), ALIAS);
            PackageManager packages = context.getPackageManager();
            int now = packages.getComponentEnabledSetting(icon);
            if (now == state || !show && now == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) return;
            packages.setComponentEnabledSetting(icon, state, PackageManager.DONT_KILL_APP);
        } catch (RuntimeException unavailable) {
            android.util.Log.w("NovaDeck", "Pocket_Dash icon: " + unavailable.getMessage());
        }
    }
}
