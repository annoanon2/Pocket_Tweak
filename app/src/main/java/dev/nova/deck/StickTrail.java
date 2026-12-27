package dev.nova.deck;

/**
 * The last half second of reports from one stick, for the controller test: every report that moved
 * the stick, with its time, so the test can draw a dot for each and work out how many arrive per
 * second. Pure logic.
 */
final class StickTrail {
    static final long KEEP_MS = 500;
    private static final int SIZE = 1024;
    final float[] x = new float[SIZE], y = new float[SIZE];
    final long[] at = new long[SIZE];
    private int next, count;
    private float lastX = Float.NaN, lastY = Float.NaN;
    private int best;

    void reset() { next = count = best = 0; lastX = lastY = Float.NaN; }

    /** One report; reports that leave the stick where it was don't count. */
    void add(float px, float py, long time) {
        if (px == lastX && py == lastY) return;
        lastX = px; lastY = py;
        x[next] = px; y[next] = py; at[next] = time;
        next = (next + 1) % SIZE;
        if (count < SIZE) count++;
        int now = rate(time);
        if (now > best) best = now;
    }

    int size() { return count; }
    /** Index of the i-th newest report. */
    int index(int i) { return (next - 1 - i + 2 * SIZE) % SIZE; }

    /** Reports per second over the last half second of movement; 0 while there is too little to go by. */
    int rate(long now) {
        int n = 0;
        long newest = 0, oldest = 0;
        for (int i = 0; i < count; i++) {
            long time = at[index(i)];
            if (now - time > KEEP_MS) break;
            if (n++ == 0) newest = time;
            oldest = time;
        }
        long span = newest - oldest;
        return n < 10 || span < 100 ? 0 : Math.round((n - 1) * 1000f / span);
    }

    /** The highest rate since the test started. */
    int best() { return best; }
}
