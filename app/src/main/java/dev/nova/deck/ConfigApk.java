package dev.nova.deck;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * This app's own APK with a configuration inside, so a new handheld starts with it. An APK's signing
 * block is a list of numbered entries, and Android skips the ones it doesn't know: the settings go in
 * there, nothing that is signed changes, and the copy installs and updates like the original.
 */
final class ConfigApk {
    private static final int ID = 0x504B5457, PADDING = 0x42726577, END = 0x06054b50, MOST = 8 << 20;
    private static final byte[] MAGIC = "APK Sig Block 42".getBytes(StandardCharsets.US_ASCII);

    private ConfigApk() {}

    /** Where the parts of an APK lie. */
    private static final class Parts {
        long block, directory, end;
        byte[] pairs, tail;
    }

    private static Parts open(RandomAccessFile file) throws IOException {
        Parts parts = new Parts();
        long length = file.length();
        int look = (int) Math.min(length, 65557);
        byte[] last = new byte[look];
        file.seek(length - look);
        file.readFully(last);
        ByteBuffer view = ByteBuffer.wrap(last).order(ByteOrder.LITTLE_ENDIAN);
        int at = look - 22;
        while (at >= 0 && !(view.getInt(at) == END && at + 22 + (view.getShort(at + 20) & 0xFFFF) == look)) at--;
        if (at < 0) throw new IOException("Not an APK");
        parts.end = length - look + at;
        parts.tail = java.util.Arrays.copyOfRange(last, at, look);
        parts.directory = view.getInt(at + 16) & 0xFFFFFFFFL;
        byte[] foot = new byte[24];
        if (parts.directory < 32) throw new IOException("Not signed");
        file.seek(parts.directory - 24);
        file.readFully(foot);
        if (!java.util.Arrays.equals(MAGIC, java.util.Arrays.copyOfRange(foot, 8, 24))) throw new IOException("No signing block");
        long size = ByteBuffer.wrap(foot).order(ByteOrder.LITTLE_ENDIAN).getLong();
        if (size < 24 || size > MOST * 2L || size + 8 > parts.directory) throw new IOException("Damaged signing block");
        parts.block = parts.directory - size - 8;
        parts.pairs = new byte[(int) size - 24];
        file.seek(parts.block + 8);
        file.readFully(parts.pairs);
        return parts;
    }

    /** The settings inside an APK, or null when it has none. */
    static String read(File apk) {
        try (RandomAccessFile file = new RandomAccessFile(apk, "r")) {
            ByteBuffer pairs = ByteBuffer.wrap(open(file).pairs).order(ByteOrder.LITTLE_ENDIAN);
            while (pairs.remaining() >= 12) {
                long length = pairs.getLong();
                if (length < 4 || length > pairs.remaining()) return null;
                int id = pairs.getInt();
                if (id != ID) { pairs.position(pairs.position() + (int) length - 4); continue; }
                byte[] packed = new byte[(int) length - 4];
                pairs.get(packed);
                ByteArrayOutputStream text = new ByteArrayOutputStream();
                try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(packed))) {
                    byte[] part = new byte[8192];
                    for (int n; (n = in.read(part)) > 0; ) {
                        text.write(part, 0, n);
                        if (text.size() > MOST) return null;
                    }
                }
                return new String(text.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException unreadable) {
            // no settings then
        }
        return null;
    }

    static void write(File apk, String settings, OutputStream out) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream zip = new GZIPOutputStream(packed)) { zip.write(settings.getBytes(StandardCharsets.UTF_8)); }
        if (packed.size() > MOST) throw new IOException("Too many settings");
        try (RandomAccessFile file = new RandomAccessFile(apk, "r")) {
            Parts parts = open(file);
            ByteArrayOutputStream pairs = new ByteArrayOutputStream();
            // Settings from an earlier copy are replaced; the padding is worked out again.
            ByteBuffer old = ByteBuffer.wrap(parts.pairs).order(ByteOrder.LITTLE_ENDIAN);
            while (old.remaining() >= 12) {
                int from = old.position();
                long length = old.getLong();
                if (length < 4 || length > old.remaining()) throw new IOException("Damaged signing block");
                int id = old.getInt();
                old.position(from + 8 + (int) length);
                if (id != ID && id != PADDING) pairs.write(parts.pairs, from, 8 + (int) length);
            }
            pair(pairs, ID, packed.toByteArray());
            int whole = 8 + pairs.size() + 24, rest = (4096 - (whole + 12) % 4096) % 4096;
            pair(pairs, PADDING, new byte[rest]);

            long size = pairs.size() + 24;
            copy(file, 0, parts.block, out);
            out.write(number(size));
            pairs.writeTo(out);
            out.write(number(size));
            out.write(MAGIC);
            copy(file, parts.directory, parts.end, out);
            ByteBuffer.wrap(parts.tail).order(ByteOrder.LITTLE_ENDIAN).putInt(16, (int) (parts.block + 8 + size));
            out.write(parts.tail);
        }
    }

    private static void pair(ByteArrayOutputStream out, int id, byte[] value) throws IOException {
        out.write(number(value.length + 4L));
        out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(id).array());
        out.write(value);
    }

    private static byte[] number(long value) {
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array();
    }

    private static void copy(RandomAccessFile file, long from, long to, OutputStream out) throws IOException {
        byte[] part = new byte[1 << 16];
        file.seek(from);
        for (long left = to - from; left > 0; ) {
            int n = file.read(part, 0, (int) Math.min(part.length, left));
            if (n < 0) throw new IOException("APK ended early");
            out.write(part, 0, n);
            left -= n;
        }
    }
}
