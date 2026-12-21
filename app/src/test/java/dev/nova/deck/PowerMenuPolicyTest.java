package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class PowerMenuPolicyTest {
    @Test public void recognisesPowerMenuReason() {
        assertTrue(PowerMenuPolicy.isPowerMenuReason("globalactions"));
        assertFalse(PowerMenuPolicy.isPowerMenuReason("homekey"));
        assertFalse(PowerMenuPolicy.isPowerMenuReason("recentapps"));
        assertFalse(PowerMenuPolicy.isPowerMenuReason(null));
    }
    @Test public void recognisesPowerMenuWindow() {
        assertTrue(PowerMenuPolicy.isPowerMenuWindow("com.android.systemui.globalactions.GlobalActionsDialogLite$ActionsDialogLite"));
        assertFalse(PowerMenuPolicy.isPowerMenuWindow("com.android.systemui.shade.NotificationShadeWindowView"));
        assertFalse(PowerMenuPolicy.isPowerMenuWindow(null));
    }
    @Test public void homeAndRecentsCloseTheDashboard() {
        assertTrue(PowerMenuPolicy.closesDashboard("homekey"));
        assertTrue(PowerMenuPolicy.closesDashboard("recentapps"));
        assertTrue(PowerMenuPolicy.closesDashboard("globalactions"));
        assertFalse(PowerMenuPolicy.closesDashboard(null));
        assertFalse(PowerMenuPolicy.closesDashboard("lock"));
    }
}
