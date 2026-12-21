package dev.nova.deck;

import java.util.Arrays;
import java.util.List;

/**
 * "Launch on top screen": which newly opened apps the helper moves to the top screen. System
 * screens (home, Settings, permission and install dialogs, SystemUI) and PocketTweak itself stay
 * where Android opens them.
 */
public final class LaunchTopPolicy {
    private static final List<String> STAY = Arrays.asList("dev.nova.deck", "com.android.systemui",
            "com.android.settings", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller", "android",
            "com.android.documentsui", "com.google.android.documentsui", "com.android.intentresolver");

    private LaunchTopPolicy() {}

    public static boolean shouldMove(String pkg, String homePackage) {
        if (pkg == null || pkg.isEmpty())
            return false;
        if (pkg.equals(homePackage) || STAY.contains(pkg))
            return false;
        return !pkg.endsWith(".launcher") && !pkg.contains("launcher3");
    }

    /** Lock target from the widget's cycle: -1 off, 0 the handheld screen, 1 the top screen. */
    public static int nextLock(int current) {
        return current < 0 ? 1 : current == 1 ? 0 : -1;
    }

    public static String lockLabel(int lock) {
        return lock < 0 ? "Off" : lock == 1 ? "Top screen" : "Handheld screen";
    }
}
