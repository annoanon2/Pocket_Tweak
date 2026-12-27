package dev.nova.deck;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * Heads-up hints while setup sends the user into Android Settings or another app, so the next
 * step (and how to get back) stays on screen. Tapping one returns to setup.
 */
final class SetupHints {
    static final int RESTRICTED = 57, PAIRED = 58, EQUALIZER = 59, UNKNOWN_SOURCES = 60, HOTKEYS = 61;
    private static final String CHANNEL = "setup_help";

    private SetupHints() {}

    static void restricted(Context context) {
        post(context, RESTRICTED, "Allow restricted settings",
                "Tap ⋮ (top right) → Allow restricted settings → confirm, then press Back once to return to setup.");
    }

    static void paired(Context context) {
        post(context, PAIRED, "Pocket_Tweak is paired",
                "Tap the back arrow twice to return to Pocket_Tweak and finish setup.");
    }

    static void equalizer(Context context) {
        post(context, EQUALIZER, "Choose your speaker profile",
                "Select your device's profile and press Back to return to the setup process.");
    }

    /** Android asks to allow installs from PocketTweak before it installs PocketJDSP. */
    static void unknownSources(Context context) {
        post(context, UNKNOWN_SOURCES, "Allow Pocket_Tweak to install PocketJDSP",
                "Turn on \"Allow from this source\", then press Back once to continue setup.");
    }

    /** First time the dashboard closes: try the brightness and volume hotkeys. */
    static void hotkeys(Context context, String shortcut) {
        post(context, HOTKEYS, "Try a hotkey",
                "Hold " + shortcut + " and press ↑ or ↓ for volume, ← or → for brightness. No need to open the dashboard.");
    }

    static void cancel(Context context, int id) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null)
            manager.cancel(id);
    }

    private static void post(Context context, int id, String title, String text) {
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null)
                return;
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Setup help", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Step-by-step hints while setup sends you to Android Settings.");
            channel.setSound(null, null);
            channel.setShowBadge(false);
            manager.createNotificationChannel(channel);
            Intent back = new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            Notification hint = new Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true).setTimeoutAfter(5 * 60_000L).setOnlyAlertOnce(true)
                    .setContentIntent(PendingIntent.getActivity(context, id, back,
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                    .build();
            manager.notify(id, hint);
        } catch (RuntimeException ignored) {
            // notifications off: the setup text carries the same steps
        }
    }
}
