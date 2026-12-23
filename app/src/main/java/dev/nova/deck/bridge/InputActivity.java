package dev.nova.deck.bridge;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * When anyone last touched a screen or pressed a button, on any screen or controller (burn-in
 * protection). Reads every input device through getevent, but only counts what a person does:
 * key presses, touches and the D-pad. Analog sticks are ignored (they can drift by themselves),
 * and so are motion and light sensors that some devices register as input devices.
 */
final class InputActivity {
    private volatile long lastInputAt = android.os.SystemClock.uptimeMillis();
    private volatile boolean available, running = true;
    private Process process;

    InputActivity() {
        Thread thread = new Thread(this::listen, "pockettweak-input-activity");
        thread.setDaemon(true);
        thread.start();
        // Don't leave getevent running behind when the helper is stopped (it is restarted on updates).
        try { Runtime.getRuntime().addShutdownHook(new Thread(this::close)); } catch (Exception ignored) {}
    }

    boolean available() { return available; }

    long idleMillis() { return Math.max(0, android.os.SystemClock.uptimeMillis() - lastInputAt); }

    /** Pure parsing, kept separate for tests: does this getevent -l line count as a person's input? */
    static boolean countsAsInput(String line, Set<String> devices) {
        int colon = line.indexOf(':');
        if (colon <= 0) return false;
        if (devices != null && !devices.contains(line.substring(0, colon).trim())) return false;
        String rest = line.substring(colon + 1).trim();
        String[] parts = rest.split("\\s+");
        if (parts.length < 3) return false;
        if (parts[0].equals("EV_KEY")) return true;
        return parts[0].equals("EV_ABS") && (parts[1].startsWith("ABS_MT_") || parts[1].startsWith("ABS_HAT"));
    }

    static boolean ignoredDevice(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.contains("sensor") || n.contains("accel") || n.contains("gyro") || n.contains("motion")
                || n.contains("imu") || n.contains("light") || n.contains("proximity") || n.contains("hall")
                || n.contains("fingerprint") || n.contains("uinput") || n.contains("virtual");
    }

    private void listen() {
        try {
            Set<String> devices = new HashSet<>();
            try (DirectoryStream<Path> paths = Files.newDirectoryStream(Paths.get("/sys/class/input"), "event*")) {
                for (Path path : paths) {
                    try {
                        String name = new String(Files.readAllBytes(path.resolve("device/name")), StandardCharsets.UTF_8).trim();
                        if (!ignoredDevice(name)) devices.add("/dev/input/" + path.getFileName());
                    } catch (Exception unreadable) {
                    }
                }
            }
            if (devices.isEmpty()) return;
            process = new ProcessBuilder("getevent", "-l", "-q").redirectErrorStream(true).start();
            available = true;
            try (BufferedReader input = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                for (String line; running && (line = input.readLine()) != null; )
                    if (countsAsInput(line, devices)) lastInputAt = android.os.SystemClock.uptimeMillis();
            }
        } catch (Exception failure) {
            android.util.Log.w("NovaDeckBridge", "Input activity unavailable: " + failure.getClass().getSimpleName());
        } finally {
            available = false;
            if (process != null) process.destroy();
        }
    }

    void close() {
        running = false;
        if (process != null) process.destroy();
    }
}
