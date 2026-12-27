package dev.nova.deck;

/** Maps a 0..100 dashboard value to Android's supported stream-volume steps. */
public final class VolumeStepPolicy {
    private VolumeStepPolicy() { }

    public static int indexForPercent(int percent, int minimum, int maximum) {
        int min = Math.max(0, minimum);
        int max = Math.max(min, maximum);
        if (max == min) return min;
        int clamped = Math.max(0, Math.min(100, percent));
        int index = min + Math.round(clamped * (max - min) / 100f);
        // Only 0 % is silent: a low setting is the quietest audible level, never mute.
        return clamped > 0 ? Math.max(min + 1, index) : index;
    }

    /**
     * Android volume only moves in whole levels (usually 15, about 7 % each), so a step setting is
     * turned into a whole number of levels: every press then moves by exactly the same amount.
     */
    public static int levelsForStep(int stepPercent, int minimum, int maximum) {
        int min = Math.max(0, minimum);
        int max = Math.max(min, maximum);
        if (max == min) return 0;
        return Math.max(1, Math.round(Math.max(1, stepPercent) * (max - min) / 100f));
    }

    /** The step in dashboard percent that equals {@link #levelsForStep} levels. */
    public static float percentPerStep(int stepPercent, int minimum, int maximum) {
        int min = Math.max(0, minimum);
        int max = Math.max(min, maximum);
        if (max == min) return Math.max(1, stepPercent);
        return levelsForStep(stepPercent, min, max) * 100f / (max - min);
    }

    /** With fine volume: the chosen step, but single percents below 5 %, where each one is easy to hear. */
    public static int fineStep(int now, int direction, int step) {
        int whole = Math.max(1, step);
        if (direction > 0) return now < 5 ? now + 1 : Math.min(100, now + whole);
        return now <= 5 ? Math.max(0, now - 1) : Math.max(5, now - whole);
    }

    public static int percentForIndex(int index, int minimum, int maximum) {
        int min = Math.max(0, minimum);
        int max = Math.max(min, maximum);
        if (max == min) return 0;
        int clamped = Math.max(min, Math.min(max, index));
        return Math.round((clamped - min) * 100f / (max - min));
    }

    public static int representedPercent(int requestedPercent, int minimum, int maximum) {
        return percentForIndex(indexForPercent(requestedPercent, minimum, maximum), minimum, maximum);
    }
}
