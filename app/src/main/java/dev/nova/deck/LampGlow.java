package dev.nova.deck;

/**
 * The indicator lights behave like a small lamp: the white parts of a control react first, the red
 * light fades in a moment later, and then it glows with a slow, very soft, uneven rise and fall.
 * Pure timing, no Android classes, so it can be tested.
 */
final class LampGlow {
    /** How long the white has the stage to itself, and how long the red takes to fade in. */
    static final int DELAY_MS = 140, FADE_MS = 1200;
    /** Time between redraws while lit: the movement is slow, so 15 a second is smooth. */
    static final int FRAME_MS = 66;

    private LampGlow() {}

    /** 0 right after switching on, 1 once the light is fully up. */
    static float fade(long sinceOn) {
        float t = (sinceOn - DELAY_MS) / (float) FADE_MS;
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    /** After switching off the glass cools down: 1 at first, 0 once {@link #COOL_MS} have passed. */
    static float cool(long sinceOff) {
        float t = Math.max(0, Math.min(1, sinceOff / (float) COOL_MS));
        return (1 - t) * (1 - t) * (1 - t);
    }
    static final int COOL_MS = 1100;

    /** How many sparks drift in each light. */
    static final int SPARKS = 2;

    /**
     * Where a spark is and how strongly it glows. Each one rises a little while it glows up and
     * fades, then starts again somewhere else. Writes across (-.5 to .5 of the width), up (0-1 of
     * the height) and brightness (0-1).
     */
    static void spark(int index, long time, int seed, float[] out) {
        double life = 3.4 + 2.6 * chance(seed, index, 1), turn = time / 1000.0 / life + 9 * chance(seed, index, 2);
        int round = (int) Math.floor(turn);
        double part = turn - round, t = time / 1000.0;
        out[0] = (float) (.24 * (chance(seed, index, 3 + round) - .5) + .08 * Math.sin(t * 1.1 + index * 2.6));
        out[1] = (float) (.12 + .64 * chance(seed, index + 5, 3 + round) + .13 * part);
        out[2] = (float) (.62 * Math.pow(Math.sin(Math.PI * part), 2.4)) * liveliness(time);
    }

    private static double chance(int seed, int index, int round) {
        int mixed = (seed * 31 + index) * 0x9E3779B1 + round * 0x85EBCA6B;
        mixed ^= mixed >>> 15;
        mixed *= 0x2C1B3C6D;
        mixed ^= mixed >>> 13;
        return (mixed >>> 8) / (double) (1 << 24);
    }

    /** The level the glow settles around, and how much of the movement is left while calm. */
    static final float REST = .6f, CALM = .12f;
    static final int SETTLE_MS = 2500;
    private static volatile boolean calm;
    private static volatile long calmChanged = -SETTLE_MS;

    /**
     * Burn-in protection calls this once nobody has touched anything for a while. The glow then
     * shrinks to a movement too small for its screen comparison to notice, so the lights can never
     * keep the screensaver away; the next touch brings the full glow back.
     */
    static void calm(boolean on, long now) {
        if (calm == on) return;
        calm = on;
        calmChanged = now;
    }

    /** How much of the movement is shown right now, between {@link #CALM} and 1. */
    static float liveliness(long now) {
        float t = Math.max(0, Math.min(1, (now - calmChanged) / (float) SETTLE_MS));
        t = t * t * (3 - 2 * t);
        return calm ? 1 + (CALM - 1) * t : CALM + (1 - CALM) * t;
    }

    /**
     * The flame's height, 0-1. Three slow waves that never line up, so it doesn't look like a
     * pulse. The seed gives every light its own place in time and its own pace.
     */
    static float flame(long time, int seed) {
        int mixed = seed * 0x9E3779B1;
        double pace = .7 + .35 * ((mixed >>> 24) / 255.0);
        double t = time / 1000.0 * pace + (mixed >>> 8 & 0xffff) * .0021;
        double wave = .56 * Math.sin(t * 1.45) + .30 * Math.sin(t * 2.53 + 1.3) + .14 * Math.sin(t * 4.9 + .4);
        float flame = (float) (.5 + .5 * wave);
        return REST + (flame - REST) * liveliness(time);
    }

    /** How bright the light itself is: it only dips a little, the halo around it moves more. */
    static float brightness(float flame) {
        return .86f + .14f * flame;
    }

    /** Strength of the halo, 0-1. */
    static float halo(float flame) {
        return .5f + .5f * flame;
    }
}
