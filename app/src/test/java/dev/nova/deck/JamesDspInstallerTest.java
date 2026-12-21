package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class JamesDspInstallerTest {
    @Test public void picksAReleaseApkNeverDebug() {
        assertEquals(1, JamesDspInstaller.pickApk(new String[] {"notes.txt", "RetroidJamesDSP-v1.2-release.apk"}));
        assertEquals(0, JamesDspInstaller.pickApk(new String[] {"RetroidJamesDSP-v1.2.apk", "RetroidJamesDSP-v1.2-debug.apk"}));
        assertEquals(1, JamesDspInstaller.pickApk(new String[] {"Other-release.apk", "RetroidJamesDSP-release.apk"}));
        assertEquals(-1, JamesDspInstaller.pickApk(new String[] {"source.zip"}));
        assertEquals(-1, JamesDspInstaller.pickApk(new String[0]));
    }
}
