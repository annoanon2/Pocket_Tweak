package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class SmallPoliciesTest {
    @Test public void onlyOrdinaryAppsArePaused() {
        assertTrue(AppPause.allowed("org.ppsspp.ppsspp", "com.launcher"));
        for (String no : new String[] {null, "", "android", "com.android.systemui", "com.launcher", "dev.nova.other", "a; rm -rf /", "com.google.android.gms"})
            assertFalse(String.valueOf(no), AppPause.allowed(no, "com.launcher"));
        assertTrue(AppPause.pause("org.x.y", "p1").contains("kill -CONT $p"));
    }

    @Test public void outputsPickTheirOwnMode() {
        assertTrue(OutputSwitch.addon(OutputNamePolicy.suggestion("LONTIUM LT8911", "DP Screen")));
        assertFalse(OutputSwitch.addon(OutputNamePolicy.suggestion("", "LG TV")));
        assertTrue(OutputSwitch.own(true, true, false));
        assertFalse(OutputSwitch.own(false, true, false));
    }

    @Test public void specsCanBePinnedAndFound() {
        assertEquals(java.util.List.of("gpu", "ram"), AboutDeviceView.toggled("gpu", "ram"));
        assertEquals(java.util.List.of("ram"), AboutDeviceView.toggled("gpu,ram", "gpu"));
        assertTrue(AboutDeviceView.matches("gpu temp", "GPU temperature", "41"));
        assertFalse(AboutDeviceView.matches("gpu temp", "CPU temperature", "41"));
    }
}
