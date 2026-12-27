package dev.nova.deck;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import io.github.muntashirakon.adb.android.AdbMdns;
import java.net.InetAddress;
import java.util.Set;

/**
 * The setup keypad on a single screen, before the accessibility service is on. While Developer
 * options is open, PocketTweak listens for Android's pairing service, which only exists while
 * the "Pair device with pairing code" dialog is showing. As soon as it appears, the keypad
 * floats over Settings (it needs only "Display over other apps") and already knows the port, so
 * only the six digits are typed.
 */
final class PairingOverlay {
    static PairingOverlay current;

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final long session = SystemClock.elapsedRealtimeNanos();
    private AdbMdns mdns;
    private volatile int port;
    private WindowManager windows;
    private WindowManager.LayoutParams params;
    private PairingStrip panel;
    private final Runnable expire = PairingOverlay::stop;

    private PairingOverlay(Context context) {
        app = context.getApplicationContext();
    }

    private boolean announced;

    /**
     * Starts listening. When the pairing dialog opens, the pairing notification pops up with its
     * keypad, and the floating keypad appears too where "Display over other apps" is allowed.
     */
    static void watch(Context context) {
        stop();
        PairingOverlay overlay = new PairingOverlay(context);
        current = overlay;
        overlay.listen();
    }

    static void stop() {
        PairingOverlay overlay = current;
        current = null;
        if (overlay != null)
            overlay.close();
    }

    boolean owns(long from) {
        return from == session;
    }

    private void listen() {
        Set<InetAddress> local = OnDeviceBridge.wifiAddresses(app);
        try {
            mdns = new AdbMdns(app, AdbMdns.SERVICE_TYPE_TLS_PAIRING, (host, found) -> {
                if (found <= 0 || (!local.isEmpty() && !WifiAddressMatcher.isLocalWifiAddress(host, local)))
                    return;
                port = found;
                main.post(() -> {
                    if (current != this)
                        return;
                    if (!announced) {
                        announced = true;
                        PairingKeypad.codeOnScreen(app);
                    }
                    // One keypad is enough: the floating one only steps in where notifications are off.
                    if (!BridgeActivationService.pairingNotificationsAvailable(app) && android.provider.Settings.canDrawOverlays(app))
                        show();
                });
            });
            mdns.start();
        } catch (RuntimeException unavailable) {
            mdns = null;
        }
        main.postDelayed(expire, 10 * 60_000L);
    }

    private void show() {
        if (current != this || panel != null)
            return;
        try {
            windows = app.getSystemService(WindowManager.class);
            float density = app.getResources().getDisplayMetrics().density;
            Rect screen = windows.getMaximumWindowMetrics().getBounds();
            int width = Math.min(Math.round(PairingStrip.WIDTH * density), Math.round(screen.width() - 16 * density));
            ThemeStore.applySaved(app);
            panel = new PairingStrip(new android.view.ContextThemeWrapper(app, android.R.style.Theme_DeviceDefault),
                    new PairingCodePanel.Host() {
                        @Override public void submit(String reply) {
                            String text = reply == null ? "" : reply.trim();
                            if (text.matches("[0-9]{6}") && port > 0)
                                text = text + " " + port;
                            BridgeActivationService.submitPanelPairing(app, text, session);
                        }

                        @Override public void cancel() {
                            stop();
                        }

                        @Override public void dragBy(float dx, float dy) {
                            move(dx, dy);
                        }
                    });
            params = new WindowManager.LayoutParams(width, Math.round(PairingStrip.HEIGHT * density),
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_SECURE,
                    PixelFormat.TRANSLUCENT);
            android.content.SharedPreferences placement = app.getSharedPreferences("ui", Context.MODE_PRIVATE);
            int[] at = PairingPanelPlacement.position(screen.width(), screen.height(), width, Math.round(PairingStrip.HEIGHT * density),
                    placement.getFloat("pairingStripX", -1), placement.getFloat("pairingStripY", -1));
            if (placement.getFloat("pairingStripX", -1) < 0) {
                // Top centre: Android shows its code just underneath.
                at[0] = (screen.width() - width) / 2;
                at[1] = Math.min(at[1], Math.round(28 * density));
            }
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.x = at[0];
            params.y = at[1];
            params.setTitle("Pocket_Tweak pairing keypad");
            Fonts.apply(panel);
            windows.addView(panel, params);
            MirrorExclusion.apply(panel);
            BottomHint.cancel();
            Haptics.click(panel);
        } catch (RuntimeException failed) {
            panel = null;
        }
    }

    private void move(float dx, float dy) {
        if (panel == null || params == null)
            return;
        try {
            Rect bounds = windows.getMaximumWindowMetrics().getBounds();
            params.x = Math.max(0, Math.min(bounds.width() - panel.getWidth(), Math.round(params.x + dx)));
            params.y = Math.max(0, Math.min(bounds.height() - panel.getHeight(), Math.round(params.y + dy)));
            windows.updateViewLayout(panel, params);
            float[] saved = PairingPanelPlacement.fractions(params.x, params.y, bounds.width(), bounds.height(),
                    panel.getWidth(), panel.getHeight());
            app.getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
                    .putFloat("pairingStripX", saved[0]).putFloat("pairingStripY", saved[1]).apply();
        } catch (RuntimeException ignored) {
        }
    }

    /** A pairing attempt from this keypad finished: on success, back to setup. */
    void result(long from, boolean success, String detail) {
        if (from != session || panel == null)
            return;
        panel.showResult(success, detail);
        if (!success)
            return;
        main.postDelayed(() -> {
            stop();
            try {
                app.startActivity(new Intent(app, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            } catch (RuntimeException ignored) {
                // the "paired" notification still points the way back
            }
        }, 1200);
    }

    private void close() {
        main.removeCallbacks(expire);
        if (mdns != null)
            try {
                mdns.stop();
            } catch (RuntimeException ignored) {
            }
        mdns = null;
        if (panel != null) {
            panel.clearSensitive();
            try {
                windows.removeView(panel);
            } catch (RuntimeException ignored) {
            }
        }
        panel = null;
    }
}
