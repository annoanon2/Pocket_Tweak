package dev.nova.deck;

/** Pure rules for burn-in protection, kept free of Android so they can be tested. */
final class BurnInPolicy {
    static final int[] MINUTES = {2, 5, 10, 15};
    static final int DEFAULT_MINUTES_INDEX = 1;
    /** Snapshots start once nobody has touched anything for this long. */
    static final long SAMPLE_AFTER_IDLE_MS = 60_000L;

    private BurnInPolicy() {}

    /**
     * Two 32x18 brightness maps (one hex digit per cell) differ when more than 2% of the cells
     * changed by two steps or more: a ticking clock in the status bar doesn't count, a video does.
     */
    static boolean changed(String before, String after) {
        if (before == null || after == null || before.length() != after.length()) return true;
        int moved = 0;
        for (int i = 0; i < before.length(); i++)
            if (Math.abs(Character.digit(before.charAt(i), 16) - Character.digit(after.charAt(i), 16)) >= 2) moved++;
        return moved * 50 > before.length();
    }

    /** A (nearly) black screen can't burn in, and it's also what protected video looks like to a capture. */
    static boolean dark(String map) {
        if (map == null || map.isEmpty()) return true;
        for (int i = 0; i < map.length(); i++)
            if (Character.digit(map.charAt(i), 16) > 1) return false;
        return true;
    }

    /**
     * Show the screensaver once nobody has pressed anything for the chosen time, and the screen has
     * stayed the same since snapshots began (a minute into the idle time).
     */
    static boolean shouldShow(long idleMs, long unchangedMs, int minutes) {
        long wait = minutes * 60_000L;
        return idleMs >= wait && unchangedMs >= Math.max(60_000L, wait - SAMPLE_AFTER_IDLE_MS);
    }

    static int minutes(int index) {
        return MINUTES[Math.max(0, Math.min(MINUTES.length - 1, index))];
    }
}
