package dev.nova.deck;

import static org.junit.Assert.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

public class ConfigApkTest {
    /** Contents, a signing block with one entry, directory and end record, as in a signed APK. */
    private static File sample() throws Exception {
        ByteBuffer apk = ByteBuffer.allocate(5000).order(ByteOrder.LITTLE_ENDIAN);
        apk.put(new byte[1000]);
        long size = 8 + 4 + 10 + 24;
        apk.putLong(size).putLong(14).putInt(0x7109871a).put(new byte[10]).putLong(size).put("APK Sig Block 42".getBytes(StandardCharsets.US_ASCII));
        int directory = apk.position();
        apk.put(new byte[60]);
        apk.putInt(0x06054b50).put(new byte[12]).putInt(directory).putShort((short) 0);
        File file = File.createTempFile("sample", ".apk");
        Files.write(file.toPath(), java.util.Arrays.copyOf(apk.array(), apk.position()));
        return file;
    }

    private static File with(File apk, String text) throws Exception {
        File out = File.createTempFile("copy", ".apk");
        try (OutputStream stream = new FileOutputStream(out)) { ConfigApk.write(apk, text, stream); }
        return out;
    }

    @Test public void settingsGoInAndComeBack() throws Exception {
        File apk = sample();
        assertNull(ConfigApk.read(apk));
        File once = with(apk, "{\"a\":\"\u00fc\"}");
        assertEquals("{\"a\":\"\u00fc\"}", ConfigApk.read(once));
        // A copy of a copy holds only the newest settings and doesn't grow.
        File twice = with(once, "{\"b\":2}");
        assertEquals("{\"b\":2}", ConfigApk.read(twice));
        assertEquals(once.length(), twice.length());
        assertEquals("The block fills whole pages", 0, (once.length() - 1000 - 60 - 22) % 4096);
    }

    @Test public void realApkWhenThereIsOne() throws Exception {
        String path = System.getenv("POCKET_TWEAK_APK");
        org.junit.Assume.assumeTrue(path != null);
        File out = new File("/tmp/with-settings.apk");
        try (OutputStream stream = new BufferedOutputStream(new FileOutputStream(out))) { ConfigApk.write(new File(path), "{\"format\":\"test\"}", stream); }
        assertEquals("{\"format\":\"test\"}", ConfigApk.read(out));
    }
}
