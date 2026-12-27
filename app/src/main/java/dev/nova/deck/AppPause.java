package dev.nova.deck;

/**
 * Pauses the app behind the screensaver, so it stops using the processor and the battery. The loop
 * that pauses it is also the one that wakes it: when the screensaver goes, when Pocket_Tweak stops
 * running, or after 12 hours. So an app can never stay paused by accident.
 */
final class AppPause {
    static final String TOKEN = "/data/local/tmp/pockettweak-pause";

    private AppPause() {}

    /** Only ordinary apps: never Android itself, the home screen, or our own. */
    static boolean allowed(String app, String home) {
        return app != null && app.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+") && !app.equals(home) && !app.startsWith("dev.nova.")
                && !app.equals("android") && !app.startsWith("com.android.") && !app.startsWith("com.google.android.");
    }

    static String pause(String app, String token) {
        return "setsid sh -c 'p=$(pidof " + app + "); [ -n \"$p\" ] || exit; echo " + token + " > " + TOKEN + "; kill -STOP $p; n=0; "
                + "while [ $n -lt 43200 ] && [ \"$(cat " + TOKEN + ")\" = " + token + " ] && pidof dev.nova.deck >/dev/null; do sleep 1; n=$((n+1)); done; "
                + "kill -CONT $p' >/dev/null 2>&1 &";
    }

    /** Right away; the loop above sees the missing token and ends too. */
    static String resume(String app) {
        return "rm -f " + TOKEN + "; kill -CONT $(pidof " + app + ")";
    }
}
