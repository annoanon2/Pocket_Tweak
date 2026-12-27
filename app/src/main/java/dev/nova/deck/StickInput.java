package dev.nova.deck;

import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Where the sticks are, also while a game has the controller. It only listens to what Retroid's
 * controller reports: nothing is taken away from the game and nothing is stored.
 */
final class StickInput {
    static final String CONTROLLER = "Retroid Pocket Controller";
    /** left x, left y, right x, right y: -1 to 1, y points down. */
    static final float[] sticks = new float[4];
    static volatile boolean listening;
    private static volatile int generation;

    private StickInput() {}

    static void start(Runnable moved) {
        int mine = ++generation;
        Thread thread = new Thread(() -> {
            while (generation == mine) {
                try {
                    listen(mine, moved);
                } catch (Exception gone) {
                    // The controller is created anew when its mode changes; look again soon.
                }
                listening = false;
                if (generation != mine) return;
                rest(moved);
                try { Thread.sleep(1500); } catch (InterruptedException stopped) { return; }
            }
        }, "pockettweak-sticks");
        thread.setDaemon(true);
        thread.start();
    }

    static void stop() {
        generation++;
        listening = false;
        rest(null);
    }

    private static void rest(Runnable moved) {
        java.util.Arrays.fill(sticks, 0);
        if (moved != null) moved.run();
    }

    private static String device() {
        for (int i = 0; i < 32; i++) {
            File name = new File("/sys/class/input/event" + i + "/device/name");
            try (BufferedReader reader = new BufferedReader(new FileReader(name))) {
                String line = reader.readLine();
                if (line != null && line.trim().equals(CONTROLLER)) return "/dev/input/event" + i;
            } catch (Exception next) { /* no such device, or not readable */ }
        }
        return null;
    }

    private static void listen(int mine, Runnable moved) throws Exception {
        String path = device();
        if (path == null) return;
        FileDescriptor file = Os.open(path, OsConstants.O_RDONLY | OsConstants.O_NONBLOCK, 0);
        try {
            listening = true;
            byte[] bytes = new byte[24 * 64];
            StructPollfd wait = new StructPollfd();
            wait.fd = file;
            wait.events = (short) OsConstants.POLLIN;
            while (generation == mine) {
                wait.revents = 0;
                if (Os.poll(new StructPollfd[] {wait}, 1000) == 0) continue;
                if ((wait.revents & (OsConstants.POLLERR | OsConstants.POLLHUP)) != 0) return;
                int count = Os.read(file, bytes, 0, bytes.length);
                if (count <= 0) return;
                if (decode(bytes, count, sticks)) moved.run();
            }
        } finally {
            Os.close(file);
        }
    }

    /** Linux input events, 24 bytes each: time (16), type (2), code (2), value (4). True when a stick moved. */
    static boolean decode(byte[] bytes, int count, float[] into) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes, 0, count).order(ByteOrder.LITTLE_ENDIAN);
        boolean moved = false;
        for (int at = 0; at + 24 <= count; at += 24) {
            if (buffer.getShort(at + 16) != 3) continue;
            int code = buffer.getShort(at + 18), axis = code == 0 ? 0 : code == 1 ? 1 : code == 2 ? 2 : code == 5 ? 3 : -1;
            if (axis < 0) continue;
            into[axis] = Math.max(-1, Math.min(1, buffer.getInt(at + 20) / 32767f));
            moved = true;
        }
        return moved;
    }
}
