package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class RefreshTogglePolicyTest {
    @Test public void panelWithBothModesIsSupported(){
        assertTrue(RefreshTogglePolicy.supported(new TreeSet<>(Arrays.asList(60,120))));
        assertTrue(RefreshTogglePolicy.supported(new TreeSet<>(Arrays.asList(60,90,120))));
    }
    @Test public void sixtyHertzOnlyPanelIsNotSupported(){
        assertFalse(RefreshTogglePolicy.supported(Collections.singleton(60)));
        assertFalse(RefreshTogglePolicy.supported(new TreeSet<>(Arrays.asList(60,90))));
    }
    @Test public void unreadModesKeepTheToggleUsable(){
        assertTrue(RefreshTogglePolicy.supported(Collections.emptySet()));
        assertTrue(RefreshTogglePolicy.supported(null));
    }
    @Test public void pulseStyleWritesReadAsHigh(){
        assertTrue(RefreshTogglePolicy.isHigh("120","120",60f));
        assertTrue(RefreshTogglePolicy.isHigh("120.0","120.0",Float.NaN));
    }
    @Test public void leftoverMinimumOf120StillCountsAsHigh(){
        // A minimum of 120 pins the panel at 120 even when the peak says 60.
        assertTrue(RefreshTogglePolicy.isHigh("60","120",60f));
        assertTrue(RefreshTogglePolicy.isHigh(null,"120",60f));
    }
    @Test public void explicitSixtyIsLowWhateverWasMeasured(){
        assertFalse(RefreshTogglePolicy.isHigh("60","60",120f));
        assertFalse(RefreshTogglePolicy.isHigh("60",null,120f));
    }
    @Test public void unsetSettingsFallBackToTheMeasuredMode(){
        assertTrue(RefreshTogglePolicy.isHigh(null,null,119.88f));
        assertFalse(RefreshTogglePolicy.isHigh(null,null,60f));
        assertFalse(RefreshTogglePolicy.isHigh("null","",Float.NaN));
        assertFalse(RefreshTogglePolicy.isHigh("garbage","0",Float.NaN));
    }
    @Test public void tapSwitchesToTheOtherRate(){
        assertEquals(60,RefreshTogglePolicy.next(true));
        assertEquals(120,RefreshTogglePolicy.next(false));
        assertEquals("120 Hz",RefreshTogglePolicy.label(true));
        assertEquals("60 Hz",RefreshTogglePolicy.label(false));
    }
    @Test public void toggleIsADefaultDashboardActionAndShortcutChoice(){
        ControlCatalog.Entry entry=ControlCatalog.find(RefreshTogglePolicy.CONTROL_ID);
        assertNotNull(entry);
        assertEquals("action",entry.kind);
        assertTrue(entry.defaultShown);
        assertFalse(Arrays.asList(ControlCatalog.defaultHidden().split(",")).contains(RefreshTogglePolicy.CONTROL_ID));
        assertTrue(ShortcutActions.options(null).containsKey(RefreshTogglePolicy.CONTROL_ID));
        // The original native refresh control stays as it was: hidden by default.
        assertTrue(Arrays.asList(ControlCatalog.defaultHidden().split(",")).contains("refresh_mode"));
    }

    @org.junit.Test public void forcedModeKeepsResolution() {
        int[] ids = {0, 1, 2, 3};
        int[] w = {1080, 1080, 720, 720};
        int[] h = {1920, 1920, 1280, 1280};
        float[] r = {60f, 120.00001f, 60f, 120f};
        org.junit.Assert.assertEquals(1, RefreshTogglePolicy.forcedModeId(0, ids, w, h, r, 120));
        org.junit.Assert.assertEquals(0, RefreshTogglePolicy.forcedModeId(1, ids, w, h, r, 60));
        org.junit.Assert.assertEquals(3, RefreshTogglePolicy.forcedModeId(2, ids, w, h, r, 120));
        org.junit.Assert.assertEquals(-1, RefreshTogglePolicy.forcedModeId(0, ids, w, h, r, 90));
    }
}
