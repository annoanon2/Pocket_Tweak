package dev.nova.deck;

import java.util.Collection;

/**
 * Rules for the dashboard's 60/120 Hz toggle.
 *
 * <p>The toggle writes Android's {@code peak_refresh_rate} and {@code min_refresh_rate} system
 * settings to the same value, which is the method PULSE uses on single-panel handhelds and the one
 * DuoDash's native refresh control already used. Unlike that control it does not need the Nova
 * firmware's own refresh Quick Settings tile, so it also works on Retroid Pocket 5 firmware.
 */
public final class RefreshTogglePolicy {
    private RefreshTogglePolicy() {}

    public static final String CONTROL_ID = "refresh_hz";
    public static final int LOW_HZ = 60, HIGH_HZ = 120;
    /** Settings → Display → Maintain high refresh rate (ui preference). */
    public static final String MAINTAIN_PREF = "maintainHighRefresh";
    /** Restores are spaced at least this far apart, so a fight with the firmware can't spin. */
    public static final long RESTORE_SPACING_MS = 1500;

    /** With Maintain on, a drop to 60 Hz is undone; without it, it is taken as the person's choice. */
    public static boolean restoreAfterDrop(boolean maintain, boolean holding, boolean settingsHigh, long sinceLastRestoreMs) {
        return maintain && holding && !settingsHigh && sinceLastRestoreMs >= RESTORE_SPACING_MS;
    }
    /** Readings at or above this count as the high rate (panels report e.g. 119.9). */
    static final float HIGH_THRESHOLD_HZ = 110f;

    /**
     * Whether the main panel can switch between the two rates. An empty list means the modes could
     * not be read yet; the toggle stays usable and Android ignores a rate the panel lacks.
     */
    public static boolean supported(Collection<Integer> mainPanelRates) {
        if (mainPanelRates == null || mainPanelRates.isEmpty())
            return true;
        return mainPanelRates.contains(LOW_HZ) && mainPanelRates.contains(HIGH_HZ);
    }

    /**
     * Whether the main panel is currently set to the high rate.
     *
     * @param peakSetting raw {@code peak_refresh_rate} value, or null when unset
     * @param minSetting raw {@code min_refresh_rate} value, or null when unset
     * @param measuredHz the main panel's active mode, used only when neither setting is set
     */
    public static boolean isHigh(String peakSetting, String minSetting, float measuredHz) {
        float peak = parse(peakSetting), min = parse(minSetting);
        boolean anySet = !Float.isNaN(peak) || !Float.isNaN(min);
        // A minimum of 120 pins the panel at 120 whatever the peak says, so either value counts.
        if (atLeastHigh(peak) || atLeastHigh(min))
            return true;
        if (anySet)
            return false;
        return atLeastHigh(measuredHz);
    }

    /** The rate a tap should apply: the opposite of the current one. */
    public static int next(boolean currentlyHigh) {
        return currentlyHigh ? LOW_HZ : HIGH_HZ;
    }

    public static String label(boolean high) {
        return (high ? HIGH_HZ : LOW_HZ) + " Hz";
    }

    public static String unsupportedReason() {
        return "Main screen has no " + HIGH_HZ + " Hz mode";
    }

    private static boolean atLeastHigh(float hz) {
        return !Float.isNaN(hz) && hz >= HIGH_THRESHOLD_HZ;
    }

    private static float parse(String value) {
        if (value == null)
            return Float.NaN;
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.equals("null"))
            return Float.NaN;
        try {
            float parsed = Float.parseFloat(trimmed);
            return Float.isInfinite(parsed) || parsed <= 0 ? Float.NaN : parsed;
        } catch (NumberFormatException ignored) {
            return Float.NaN;
        }
    }

    /**
     * SurfaceFlinger mode id that runs the panel at {@code hz} without changing resolution, or -1.
     * Prefers a mode with the active mode's resolution; otherwise the closest rate at any size is
     * not used, since a resolution change would rescale every app.
     */
    public static int forcedModeId(int activeId, int[] ids, int[] widths, int[] heights,
            float[] rates, int hz) {
        int activeIndex = -1;
        for (int i = 0; i < ids.length; i++)
            if (ids[i] == activeId)
                activeIndex = i;
        int best = -1;
        float bestGap = 3f;
        for (int i = 0; i < ids.length; i++) {
            if (activeIndex >= 0
                    && (widths[i] != widths[activeIndex] || heights[i] != heights[activeIndex]))
                continue;
            float gap = Math.abs(rates[i] - hz);
            if (gap < bestGap) {
                bestGap = gap;
                best = ids[i];
            }
        }
        return best;
    }
}
