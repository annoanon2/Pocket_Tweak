package dev.nova.deck;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * Reads the kernel's battery and USB values. Apps can read them directly on current Retroid
 * firmware; where that is blocked, Retroid's root service reads them instead. Never call this on
 * the main thread for anything but a quick single check.
 */
final class PowerNodes {
    static final class Reading {
        /** Watts from the charger (NaN when nothing is connected), and into (+) or out of (-) the battery. */
        final float input, battery;
        Reading(float input, float battery) { this.input = input; this.battery = battery; }
    }

    private PowerNodes() {}

    static String text(String path) {
        try (BufferedReader reader = new BufferedReader(new FileReader(path))) {
            String line = reader.readLine();
            if (line != null) return line.trim();
        } catch (Exception blocked) { /* try the root service */ }
        // Paths are constants in this app, never user input.
        try {
            String reply = RootShell.exec("cat " + path);
            return reply.isEmpty() || reply.contains("No such file") || reply.contains("ermission denied") ? null : reply.split("\n")[0].trim();
        } catch (Exception unavailable) { return null; }
    }

    /** The value, or -1 when it can't be read. */
    static long number(String path) {
        String value = text(path);
        if (value == null) return -1;
        try { return Long.parseLong(value); } catch (NumberFormatException notANumber) { return -1; }
    }

    static Reading read() {
        String usb = "/sys/class/power_supply/usb/", battery = "/sys/class/power_supply/battery/";
        boolean cable = number(usb + "present") == 1;
        return new Reading(cable ? watts(text(usb + "voltage_now"), text(usb + "input_current_now")) : Float.NaN,
                watts(text(battery + "voltage_now"), text(battery + "current_now")));
    }

    /** Microvolts times microamps, as watts; NaN when either is missing. */
    static float watts(String microvolts, String microamps) {
        try { return (float) (Long.parseLong(microvolts.trim()) / 1e6 * (Long.parseLong(microamps.trim()) / 1e6)); }
        catch (RuntimeException missing) { return Float.NaN; }
    }

    static String inputLabel(float watts) { return Float.isNaN(watts) ? "" : String.format(java.util.Locale.US, "In %.1f W", Math.max(0f, watts)); }

    static String batteryLabel(float watts) {
        if (Float.isNaN(watts)) return "";
        float rounded = Math.round(watts * 10) / 10f;
        return String.format(java.util.Locale.US, "Bat %s%.1f W", rounded > 0 ? "+" : rounded < 0 ? "−" : "", Math.abs(rounded));
    }
}
