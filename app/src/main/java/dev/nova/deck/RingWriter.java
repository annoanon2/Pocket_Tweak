package dev.nova.deck;

import android.util.Log;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.util.Arrays;

/**
 * Talks to the two LED chips directly, so an animation costs next to nothing. Retroid's root
 * service gives this app the two connections once per start (they belong to the LED chips alone;
 * a restart takes them back). Without that, RingLights sends each picture through the service.
 */
final class RingWriter {
    private static final String TAG = "RingLights", DEVICES = "/sys/bus/i2c/devices/";
    private static final String[] CHIPS = {"htr3212l", "htr3212r"};
    private final int[] files = {-1, -1};
    private final byte[][] last = new byte[2][];

    private RingWriter() {}

    private static native int open0(String path);
    private static native int paint0(int file, byte[] values);
    private static native void close0(int file);

    /** The bus of a chip, by the kernel's name for it, or -1. */
    static int bus(File devices, String chip) {
        for (int bus = 0; bus < 16; bus++)
            try (BufferedReader reader = new BufferedReader(new FileReader(new File(devices, bus + "-003c/name")))) {
                if (chip.equals(reader.readLine())) return bus;
            } catch (Exception next) { /* nothing there */ }
        return -1;
    }

    /** Null when this Retroid has no such chips or they can't be reached. */
    static RingWriter open() {
        RingWriter writer = new RingWriter();
        try {
            int left = bus(new File(DEVICES), CHIPS[0]), right = bus(new File(DEVICES), CHIPS[1]);
            if (left < 0 || right < 0 || left == right) return null;
            System.loadLibrary("pocketled");
            String[] paths = {"/dev/i2c-" + left, "/dev/i2c-" + right};
            for (int i = 0; i < 2; i++) writer.files[i] = open0(paths[i]);
            if (writer.files[0] < 0 || writer.files[1] < 0) {
                writer.close();
                RootShell.exec("chown " + android.os.Process.myUid() + " " + paths[0] + " " + paths[1]);
                for (int i = 0; i < 2; i++) writer.files[i] = open0(paths[i]);
            }
            if (writer.files[0] >= 0 && writer.files[1] >= 0) return writer;
            Log.w(TAG, "no direct connection: " + Arrays.toString(writer.files));
        } catch (Exception | LinkageError unavailable) {
            Log.w(TAG, "no direct connection", unavailable);
        }
        writer.close();
        return null;
    }

    /** @param all also switches the chips on and sends sticks that did not change */
    void paint(int[] values, boolean all, boolean on) throws java.io.IOException {
        if (all && on)
            for (char side : new char[] {'l', 'r'})
                try (FileOutputStream out = new FileOutputStream("/sys/class/sn3112" + side + "/led/enable")) {
                    out.write('1');
                }
        for (int stick = 0; stick < 2; stick++) {
            byte[] bytes = new byte[12];
            for (int i = 0; i < 12; i++) bytes[i] = (byte) values[stick * 12 + i];
            if (!all && Arrays.equals(bytes, last[stick])) continue;
            int failed = paint0(files[stick], bytes);
            if (failed < 0) throw new java.io.IOException("LED chip did not answer (" + -failed + ")");
            last[stick] = bytes;
        }
    }

    void close() {
        for (int i = 0; i < 2; i++) {
            if (files[i] >= 0) close0(files[i]);
            files[i] = -1;
        }
    }
}
