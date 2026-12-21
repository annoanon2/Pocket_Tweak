package dev.nova.deck;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Keeps PocketJDSP (the equalizer) running. PocketTweak stays connected to it; when Android's
 * recents "Clear all" closes PocketJDSP the connection breaks, and PocketTweak reconnects a
 * moment later, which starts PocketJDSP again and it turns its equalizer back on. The helper
 * also exempts PocketJDSP from battery optimisation, which Android requires before an app may
 * restart its sound processing from the background.
 */
final class EqKeepAlive {
    static final String PACKAGE = "dev.nova.pocketjdsp";
    private static final ComponentName SERVICE =
            new ComponentName(PACKAGE, "me.timschneeberger.rootlessjamesdsp.retroid.RetroidKeepAliveService");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context app;
    private static boolean bound;
    private static int retries;

    private EqKeepAlive() {}

    private static final ServiceConnection CONNECTION = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            retries = 0;
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            // PocketJDSP was closed: Android reconnects this binding once it restarts it, but
            // after a force stop it won't, so rebind ourselves.
            reconnectSoon();
        }

        @Override public void onBindingDied(ComponentName name) {
            reconnectSoon();
        }

        @Override public void onNullBinding(ComponentName name) {
            stop();
        }
    };

    /** Called by PocketTweak's services when they start; safe to call repeatedly. */
    static synchronized void start(Context context) {
        app = context.getApplicationContext();
        if (bound || !installed(app))
            return;
        bind();
    }

    static boolean installed(Context context) {
        try {
            context.getPackageManager().getPackageInfo(PACKAGE, 0);
            return true;
        } catch (Exception missing) {
            return false;
        }
    }

    private static synchronized void bind() {
        if (app == null)
            return;
        try {
            bound = app.bindService(new Intent().setComponent(SERVICE), CONNECTION,
                    Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT);
        } catch (SecurityException | IllegalArgumentException unavailable) {
            // an older PocketJDSP without the keep-alive service, or not signed like PocketTweak
            bound = false;
        }
    }

    private static synchronized void reconnectSoon() {
        if (app == null)
            return;
        try {
            app.unbindService(CONNECTION);
        } catch (RuntimeException ignored) {
        }
        bound = false;
        long delay = Math.min(30_000L, 1_500L << Math.min(4, retries++));
        MAIN.postDelayed(() -> {
            if (!bound && installed(app))
                bind();
        }, delay);
    }

    static synchronized void stop() {
        if (app != null && bound)
            try {
                app.unbindService(CONNECTION);
            } catch (RuntimeException ignored) {
            }
        bound = false;
    }
}
