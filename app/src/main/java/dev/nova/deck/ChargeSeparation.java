package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Charging separation at a battery level: stop charging at "stop at" (USB keeps powering the
 * device) and charge again at "resume at". It uses the same Retroid firmware control as Jesty RP
 * Charging Separation: battery/charge_control_limit, written through Retroid's privileged
 * PServerBinder service. Setting the limit to charge_control_limit_max pauses charging; 0
 * restores normal charging. Turning the feature off always restores normal charging.
 */
final class ChargeSeparation {
    static final String PREFS = "power", ENABLED = "separationEnabled", STOP = "separationStop",
                        RESUME = "separationResume";
    static final int DEFAULT_STOP = 85, DEFAULT_RESUME = 75;
    private static final String BASE = "/sys/class/power_supply/battery/";
    private static final String LIMIT = BASE + "charge_control_limit",
                                LIMIT_MAX = BASE + "charge_control_limit_max";
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "pockettweak-charging");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile String status = "Off";
    private static volatile boolean busy;

    private ChargeSeparation() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(ENABLED, false);
    }

    static int stopAt(Context context) {
        return ChargeSeparationPolicy.clampStop(prefs(context).getInt(STOP, DEFAULT_STOP));
    }

    static int resumeAt(Context context) {
        return ChargeSeparationPolicy.clampResume(prefs(context).getInt(RESUME, DEFAULT_RESUME),
                stopAt(context));
    }

    static void configure(Context context, boolean enabled, int stop, int resume) {
        int cleanStop = ChargeSeparationPolicy.clampStop(stop);
        prefs(context).edit().putBoolean(ENABLED, enabled).putInt(STOP, cleanStop)
                .putInt(RESUME, ChargeSeparationPolicy.clampResume(resume, cleanStop)).apply();
    }

    static String status() {
        return status;
    }

    /** Whether this firmware exposes the charge-limit node. */
    static boolean supported() {
        return readInt(LIMIT_MAX) > 0;
    }

    /** Called for every battery update (and after settings change). Work runs off the main thread. */
    static void onBattery(Context context, int level, boolean plugged) {
        if (busy)
            return;
        boolean on = enabled(context);
        int stop = stopAt(context), resume = resumeAt(context);
        busy = true;
        worker.execute(() -> {
            try {
                int max = readInt(LIMIT_MAX), current = readInt(LIMIT);
                if (max <= 0) {
                    status = on ? "Not supported on this firmware (no charge limit control)" : "Off";
                    return;
                }
                boolean separated = current != 0;
                ChargeSeparationPolicy.Action action =
                        ChargeSeparationPolicy.decide(on, level, stop, resume, separated);
                if (action == ChargeSeparationPolicy.Action.SEPARATE) {
                    write(max);
                    separated = readInt(LIMIT) == max;
                } else if (action == ChargeSeparationPolicy.Action.RESTORE) {
                    write(0);
                    separated = readInt(LIMIT) != 0;
                }
                status = !on ? (separated ? "Restoring normal charging" : "Off")
                        : separated ? "Charging paused at " + level + "%" + (plugged ? " (USB powers the device)" : "")
                        : plugged ? "Charging until " + stop + "%" : "Waiting for USB power";
            } catch (Exception failure) {
                status = "Charging control unavailable: " + failure.getMessage();
            } finally {
                busy = false;
            }
        });
    }

    /** Restores normal charging right away (feature switched off). */
    static void restore() {
        worker.execute(() -> {
            try {
                if (readInt(LIMIT) != 0)
                    write(0);
                status = "Off";
            } catch (Exception failure) {
                status = "Could not restore charging: " + failure.getMessage();
            }
        });
    }

    private static void write(int value) throws Exception {
        // Only integers ever reach the shell command.
        exec("chmod 644 " + LIMIT);
        exec("echo " + Math.max(0, value) + " > " + LIMIT);
        exec("chmod 444 " + LIMIT);
    }

    private static int readInt(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line = reader.readLine();
            return line == null ? -1 : Integer.parseInt(line.trim());
        } catch (Exception unreadable) {
            return -1;
        }
    }

    /** Runs one command through Retroid's PServerBinder service. */
    private static String exec(String command) throws Exception {
        return RootShell.exec(command, "0");
    }
}
