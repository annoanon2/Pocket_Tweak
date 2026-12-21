package dev.nova.deck;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/**
 * The number keypad inside PocketTweak's pairing notification. Expand the notification (or swipe
 * down on it when it pops up) and tap the digits; after the sixth digit it pairs by itself. It
 * pops up as soon as Android's "Pair device with pairing code" dialog is on screen.
 */
final class PairingKeypad {
    static final String ACTION_KEY = "dev.nova.deck.action.PAIRING_KEY";
    static final String CODE_CHANNEL = "pairing_code";
    private static final String[] KEYS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "del", "0", "ok"};
    private static final int[] IDS = {R.id.key_1, R.id.key_2, R.id.key_3, R.id.key_4, R.id.key_5, R.id.key_6,
            R.id.key_7, R.id.key_8, R.id.key_9, R.id.key_del, R.id.key_0, R.id.key_ok};

    private static final StringBuilder typed = new StringBuilder();
    private static String lastMessage = "";

    private PairingKeypad() {}

    static synchronized String typed() {
        return typed.toString();
    }

    static synchronized void clear() {
        typed.setLength(0);
    }

    /** "1 2 3 _ _ _" */
    static String display(String code) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            if (i > 0)
                text.append(' ');
            text.append(i < code.length() ? code.charAt(i) : '_');
        }
        return text.toString();
    }

    /** One key: returns the code to submit when it's complete, else null. */
    static synchronized String press(String key) {
        if ("del".equals(key)) {
            if (typed.length() > 0)
                typed.setLength(typed.length() - 1);
            return null;
        }
        if ("ok".equals(key))
            return typed.length() == 6 ? typed.toString() : null;
        if (key.length() == 1 && Character.isDigit(key.charAt(0)) && typed.length() < 6)
            typed.append(key);
        return typed.length() == 6 ? typed.toString() : null;
    }

    static RemoteViews keypad(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.notification_keypad);
        views.setTextViewText(R.id.keypad_display, display(typed()));
        for (int i = 0; i < KEYS.length; i++) {
            Intent press = new Intent(context, Receiver.class).setAction(ACTION_KEY).putExtra("key", KEYS[i]);
            views.setOnClickPendingIntent(IDS[i], PendingIntent.getBroadcast(context, 700 + i, press,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
        return views;
    }

    /** Adds the keypad to a pairing notification (it shows when the notification is expanded). */
    static Notification.Builder attach(Context context, Notification.Builder builder, String message) {
        lastMessage = message == null ? "" : message;
        return builder.setStyle(new Notification.DecoratedCustomViewStyle()).setCustomBigContentView(keypad(context));
    }

    /** Android's pairing dialog just appeared: pop the notification up so it's one swipe away. */
    static void codeOnScreen(Context context) {
        clear();
        BridgeActivationService.showPairingNotification(context, true,
                "Swipe down from the top of the screen, then type the pairing code on the Pocket_Tweak keypad.");
    }

    /** Taps on the notification keypad. */
    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!ACTION_KEY.equals(intent.getAction()))
                return;
            String code = press(intent.getStringExtra("key"));
            if (code != null) {
                clear();
                BridgeActivationService.showPairingNotification(context, false, "Pairing with " + display(code) + "…");
                BridgeActivationService.submitPanelPairing(context, code, -1);
                return;
            }
            BridgeActivationService.showPairingNotification(context, false,
                    lastMessage.isEmpty() ? "Type the six-digit code Android shows." : lastMessage);
        }
    }

    static void createChannel(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null)
            return;
        NotificationChannel channel = new NotificationChannel(CODE_CHANNEL, "Pairing code keypad",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Pops up when Android shows a Wireless debugging pairing code, with a keypad to type it.");
        channel.setSound(null, null);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }
}
