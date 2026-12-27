package dev.nova.deck;

/**
 * Steps for a dark room. Down to 5 % a press moves by the step chosen in Settings; below that the
 * steps get finer and finer, because the eye notices them so much more.
 */
public final class BrightnessSteps {
    public static final float FINE_BELOW = 5;
    private static final float[] LADDER = {1, 1.5f, 2, 3, 4, 5};

    private BrightnessSteps() {}

    /** The brightness one press away, in percent. */
    public static float next(float now, int direction, int step) {
        int whole = Math.max(1, step);
        if (direction > 0) {
            for (float level : LADDER) if (level > now + .04f) return level;
            return Math.min(100, Math.round(now) + whole);
        }
        if (now > FINE_BELOW + .04f) return Math.max(FINE_BELOW, Math.round(now) - whole);
        for (int i = LADDER.length - 1; i >= 0; i--) if (LADDER[i] < now - .04f) return LADDER[i];
        return LADDER[0];
    }

    /** "1.5", "3" */
    public static String text(float value) {
        return Math.abs(value - Math.round(value)) < .05f ? Integer.toString(Math.round(value)) : String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    /** What a whole-number slider keeps: never 0, that would read as off. */
    public static int whole(float value) { return Math.max(1, Math.min(100, Math.round(value))); }
}
