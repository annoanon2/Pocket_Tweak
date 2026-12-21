package dev.nova.deck;

import java.util.Locale;

/** Recognises Android's power menu (hold power) so the dashboard can get out of its way. */
final class PowerMenuPolicy {
    private PowerMenuPolicy() { }

    /** Reason passed with ACTION_CLOSE_SYSTEM_DIALOGS and View.onCloseSystemDialogs when the power menu opens. */
    static boolean isPowerMenuReason(String reason) {
        return "globalactions".equals(reason);
    }

    /**
     * Home, Recents and the power menu all close the dashboard (they never open it), so people
     * who leave anything with Home or Back get the same here. Reasons come from
     * ACTION_CLOSE_SYSTEM_DIALOGS / View.onCloseSystemDialogs.
     */
    static boolean closesDashboard(String reason) {
        return "globalactions".equals(reason) || "homekey".equals(reason) || "recentapps".equals(reason)
                || "assist".equals(reason);
    }

    /** SystemUI's power menu dialog class, e.g. GlobalActionsDialogLite$ActionsDialogLite. */
    static boolean isPowerMenuWindow(CharSequence eventClass) {
        if (eventClass == null) return false;
        String name = eventClass.toString().toLowerCase(Locale.ROOT);
        return name.contains("globalactions") || name.contains("poweroff") || name.contains("shutdown");
    }
}
