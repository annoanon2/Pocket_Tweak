package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class SetupStepsTest {
    private static final int W = SetupWizardView.WELCOME, F = SetupWizardView.FEATURES, P = SetupWizardView.PERMISSIONS, C = SetupWizardView.PAIRING,
            A = SetupWizardView.RESTRICTED, S = SetupWizardView.SHORTCUT, E = SetupWizardView.EQUALIZER, L = SetupWizardView.LOOK, D = SetupWizardView.PROFILE;

    @Test public void everythingKeepsTheFullSetup() { assertArrayEquals(new int[] {W, F, P, C, A, S, E, L, D}, SetupSteps.order(Features.ALL, false, false, false)); }
    @Test public void ledsAndChargingNeedNoSteps() { assertArrayEquals(new int[] {W, F}, SetupSteps.order(Arrays.asList(Features.LEDS, Features.CHARGING), false, false, false)); }
    @Test public void turningOneFeatureOnOnlyAsksForWhatIsMissing() {
        assertArrayEquals(new int[] {P, C}, SetupSteps.order(Collections.singleton(Features.SYSTEM), true, false, false));
        assertArrayEquals(new int[] {C}, SetupSteps.order(Collections.singleton(Features.SYSTEM), true, true, false));
        assertArrayEquals(new int[] {A, S}, SetupSteps.order(Collections.singleton(Features.DASHBOARD), true, true, true));
    }

    private static SetupReadiness.Status status(boolean overlay, boolean access, boolean paired, int completed, List<String> features) {
        return new SetupReadiness.Status(overlay, access, access, paired, paired, paired, paired, true, true, true, true, true, completed, features);
    }
    @Test public void setupFinishesOnWhatTheChoiceNeeds() {
        assertTrue(status(false, false, false, 0, Arrays.asList(Features.LEDS)).canFinish());
        assertFalse(status(true, true, false, 0, Features.ALL).canFinish());
        assertTrue(status(true, true, true, 0, Features.ALL).canFinish());
        assertTrue(status(true, true, false, 0, Arrays.asList(Features.DASHBOARD, Features.LEDS)).canFinish());
        assertFalse(status(false, false, true, 0, Arrays.asList(Features.SYSTEM)).canFinish());
        assertTrue(status(true, false, true, 0, Arrays.asList(Features.SYSTEM)).canFinish());
    }
    @Test public void withoutTheDashboardTheAppOpensHome() {
        assertTrue(status(false, false, false, 2, Arrays.asList(Features.LEDS)).opensHome());
        assertFalse(status(false, false, false, 2, Arrays.asList(Features.LEDS)).canShowDashboard());
        assertFalse(status(true, true, true, 2, Features.ALL).opensHome());
        assertFalse(status(true, true, false, 2, Arrays.asList(Features.DASHBOARD)).recoveryMode());
    }
}
