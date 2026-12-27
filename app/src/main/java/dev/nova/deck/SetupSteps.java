package dev.nova.deck;

import java.util.Collection;

/** Which setup steps a choice of features needs, in order. */
final class SetupSteps {
    private SetupSteps() {}

    /** @param single one feature is being turned on from Settings: only what is still missing */
    static int[] order(Collection<String> wanted, boolean single, boolean permissionsDone, boolean systemReady) {
        int[] steps = new int[SetupWizardView.STEPS];
        int n = 0;
        if (!single) { steps[n++] = SetupWizardView.WELCOME; steps[n++] = SetupWizardView.FEATURES; }
        if (Features.needsOverlay(wanted) && !(single && permissionsDone)) steps[n++] = SetupWizardView.PERMISSIONS;
        if (Features.needsPairing(wanted) && !(single && systemReady)) steps[n++] = SetupWizardView.PAIRING;
        if (Features.needsAccessibility(wanted)) { steps[n++] = SetupWizardView.RESTRICTED; steps[n++] = SetupWizardView.SHORTCUT; }
        if (wanted.contains(Features.EQUALIZER)) steps[n++] = SetupWizardView.EQUALIZER;
        if (wanted.contains(Features.DASHBOARD) && !single) { steps[n++] = SetupWizardView.LOOK; steps[n++] = SetupWizardView.PROFILE; }
        if (n == 0) steps[n++] = SetupWizardView.FEATURES;
        return java.util.Arrays.copyOf(steps, n);
    }
}
