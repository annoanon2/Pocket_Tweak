package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Charging separation at a battery level: see {@link ChargeSeparationPolicy} for the rules. It uses
 * Retroid's firmware controls through its privileged PServerBinder service:
 * battery/charge_control_limit pauses charging while USB keeps powering the device (the control
 * Jesty RP Charging Separation uses), and battery/input_suspend cuts the charger off so the
 * battery can come down to the limit. Turning the feature off always restores normal charging.
 */
final class ChargeSeparation {
    static final String PREFS = "power", ENABLED = "separationEnabled", STOP = "separationStop",
                        RESUME = "separationResume", TOP_UP = "separationTopUp", DRAIN_FAILED = "drainFailed";
    static final int DEFAULT_STOP = 85, DEFAULT_RESUME = 75;
    private static final String BATTERY = "/sys/class/power_supply/battery/", USB = "/sys/class/power_supply/usb/",
                                LIMIT = BATTERY + "charge_control_limit", LIMIT_MAX = LIMIT + "_max", SUSPEND = BATTERY + "input_suspend",
                                TOKEN = "/data/local/tmp/pockettweak-drain";
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "pockettweak-charging");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile String status = "Off";
    private static volatile boolean busy;
    private static volatile long drainStartedAt;
    /** Told on a worker thread when the status text may have changed. */
    static volatile Runnable onChange;

    private ChargeSeparation() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return Features.on(context, Features.CHARGING) && prefs(context).getBoolean(ENABLED, false);
    }

    static int stopAt(Context context) {
        return ChargeSeparationPolicy.clampStop(prefs(context).getInt(STOP, DEFAULT_STOP));
    }

    static int resumeAt(Context context) {
        return ChargeSeparationPolicy.clampResume(prefs(context).getInt(RESUME, DEFAULT_RESUME), stopAt(context));
    }

    /** Always charge up to the limit, instead of waiting until the battery is down to "charge again at". */
    static boolean topUp(Context context) {
        return prefs(context).getBoolean(TOP_UP, false);
    }

    static void configure(Context context, boolean enabled, int stop, int resume) {
        int cleanStop = ChargeSeparationPolicy.clampStop(stop);
        // Switching it on gives draining another chance (a firmware update may have fixed it).
        prefs(context).edit().putBoolean(ENABLED, enabled).putInt(STOP, cleanStop)
                .putInt(RESUME, ChargeSeparationPolicy.clampResume(resume, cleanStop)).remove(DRAIN_FAILED).apply();
    }

    static String status() { return status; }

    /** Whether this firmware exposes the charge-limit control. */
    static boolean supported() { return PowerNodes.number(LIMIT_MAX) > 0; }

    private static boolean canDrain(Context context) {
        return !prefs(context).getBoolean(DRAIN_FAILED, false) && PowerNodes.number(SUSPEND) >= 0;
    }

    /** A cable that is really there, also while the charger is cut off (Android then reports "unplugged"). */
    private static boolean connected(boolean plugged) {
        if (plugged) return true;
        String mode = PowerNodes.text(USB + "typec_mode");
        return mode != null && mode.startsWith("Source");
    }

    /** Called for every battery update (and after settings change). Work runs off the main thread. */
    static void onBattery(Context context, int level, boolean plugged) {
        if (busy) return;
        Context app = context.getApplicationContext();
        busy = true;
        worker.execute(() -> {
            try { update(app, level, plugged); }
            catch (Exception failure) { status = "Charging control unavailable: " + failure.getMessage(); }
            finally {
                busy = false;
                Runnable listener = onChange;
                if (listener != null) listener.run();
            }
        });
    }

    private static void update(Context app, int level, boolean plugged) throws Exception {
        boolean on = enabled(app);
        int stop = stopAt(app), max = (int) PowerNodes.number(LIMIT_MAX);
        if (max <= 0) {
            status = on ? "Not supported on this firmware (no charge limit control)" : "Off";
            return;
        }
        boolean holding = PowerNodes.number(LIMIT) != 0, suspended = PowerNodes.number(SUSPEND) == 1, cable = connected(plugged);
        if (suspended && drainStartedAt > 0) suspended = !drainFailing(app);
        boolean canDrain = canDrain(app);
        ChargeSeparationPolicy.Mode mode = ChargeSeparationPolicy.next(on, level, stop, resumeAt(app), holding && !topUp(app), canDrain);
        // Pause charging first, so the moment the charger comes back the battery is already held.
        boolean hold = mode != ChargeSeparationPolicy.Mode.CHARGE;
        if (hold != holding) writeLimit(hold ? max : 0);
        boolean drain = mode == ChargeSeparationPolicy.Mode.DRAIN && cable;
        if (drain && !suspended) {
            drainStartedAt = android.os.SystemClock.elapsedRealtime();
            RootShell.exec(ChargeSeparationPolicy.drainCommand(BATTERY, USB, TOKEN, "d" + drainStartedAt, stop,
                    "pidof " + app.getPackageName(), 10), "0");
        } else if (!drain && suspended) release();
        status = !on ? "Off" : ChargeSeparationPolicy.describe(mode, level, stop, cable, canDrain);
    }

    /** Half a minute in, the battery must really be giving power; if not, this firmware can't drain. */
    private static boolean drainFailing(Context app) throws Exception {
        long running = android.os.SystemClock.elapsedRealtime() - drainStartedAt;
        if (running < 30_000L) return false;
        if (PowerNodes.number(BATTERY + "current_now") < 100_000L) return false;
        prefs(app).edit().putBoolean(DRAIN_FAILED, true).apply();
        release();
        return true;
    }

    private static void release() throws Exception {
        drainStartedAt = 0;
        RootShell.exec("rm -f " + TOKEN + "; echo 0 > " + SUSPEND, "0");
    }

    /** Restores normal charging right away (feature switched off). */
    static void restore() {
        worker.execute(() -> {
            try {
                if (PowerNodes.number(SUSPEND) == 1) release();
                if (PowerNodes.number(LIMIT) > 0) writeLimit(0);
                status = "Off";
            } catch (Exception failure) {
                status = "Could not restore charging: " + failure.getMessage();
            }
            Runnable listener = onChange;
            if (listener != null) listener.run();
        });
    }

    /** The same, done when this returns; for a reset, after which nobody remembers the limit. */
    static void restoreNow() throws Exception {
        worker.submit(() -> {
            if (PowerNodes.number(SUSPEND) == 1) release();
            if (PowerNodes.number(LIMIT) > 0) writeLimit(0);
            return null;
        }).get(5, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** Pocket_Tweak is stopping: never leave the charger cut off behind it. */
    static void stopDraining() {
        if (drainStartedAt == 0) return;
        worker.execute(() -> { try { release(); } catch (Exception alreadyGone) { /* the cut-off ends by itself */ } });
    }

    private static void writeLimit(int value) throws Exception {
        // Only integers ever reach the shell command.
        RootShell.exec("chmod 644 " + LIMIT, "0");
        RootShell.exec("echo " + Math.max(0, value) + " > " + LIMIT, "0");
        RootShell.exec("chmod 444 " + LIMIT, "0");
    }
}
