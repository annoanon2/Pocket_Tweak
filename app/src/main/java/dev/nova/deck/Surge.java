package dev.nova.deck;

import android.os.SystemClock;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * How a slider fills when its feature is switched on: energy shoots in from the left, swells the
 * lights, runs a little past the value and snaps back to it. The curves are plain functions of
 * time. The page may be rebuilt while this runs, so the start times are kept here by slider name
 * and a new slider simply carries on where the old one was.
 */
final class Surge {
    static final int SHOOT_MS = 700, SETTLE_MS = 1100, LENGTH_MS = SHOOT_MS + SETTLE_MS, STAGGER_MS = 110;
    /** How far it runs past the value, as a part of the whole bar. */
    static final float OVER = .15f;
    /** A page rebuilt this long after a switch still belongs to it. */
    private static final int LINK_MS = 1500;

    private Surge() {}

    /** Where the front is (0-1 of the bar) this long after the start, for a slider that ends at {@code value}. */
    static float front(long elapsed, float value) {
        if (elapsed <= 0) return 0;
        float over = Math.min(OVER, value * .6f);
        if (elapsed < SHOOT_MS) {
            float t = elapsed / (float) SHOOT_MS;
            t = t < .5f ? 4 * t * t * t : 1 - (float) Math.pow(2 - 2 * t, 3) / 2;
            return Math.min(1, t * (value + over));
        }
        if (elapsed >= LENGTH_MS) return value;
        float after = (elapsed - SHOOT_MS) / 1000f, end = Math.min(1, (LENGTH_MS - elapsed) / 250f);
        return Math.max(0, Math.min(1, value + (float) (over * Math.exp(-after * 4.5) * Math.cos(after * 13)) * end));
    }

    /** How strong the energy is right now: 0 at rest, 1 while it shoots. */
    static float strength(long elapsed) {
        if (elapsed <= 0 || elapsed >= LENGTH_MS) return 0;
        if (elapsed < 120) return elapsed / 120f;
        if (elapsed <= SHOOT_MS) return 1;
        float after = (elapsed - SHOOT_MS) / 1000f;
        return (float) Math.exp(-after * 2.6) * Math.min(1, (LENGTH_MS - elapsed) / 250f);
    }

    /** How much a light swells (0-1) at this place on the bar, both as a part of the bar. */
    static float swell(float place, float front, float strength) {
        float away = (place - front) / .125f;
        return strength * (float) Math.exp(-away * away);
    }

    // ---- Which sliders are surging ---------------------------------------------------------------
    private static final Map<String, Long> starts = new HashMap<>();
    private static final Set<String> before = new HashSet<>();
    private static long switchedOn = -LINK_MS;
    private static boolean wholePage;

    /** A feature's own switch went on: every slider of its page follows, one after the other. */
    static void page() {
        starts.clear();
        before.clear();
        switchedOn = SystemClock.uptimeMillis();
        wholePage = true;
    }

    /** A switch inside a page went on: only sliders that were not there before will follow. */
    static void appearing(Set<String> present) {
        starts.clear();
        before.clear();
        before.addAll(present);
        switchedOn = SystemClock.uptimeMillis();
        wholePage = false;
    }

    /** A slider that belongs to the switch above it starts right away. */
    static long follow(String name, int order) {
        long start = SystemClock.uptimeMillis() + (long) order * STAGGER_MS;
        starts.put(name, start);
        return start;
    }

    static void stop() {
        starts.clear();
        switchedOn = -LINK_MS;
    }

    /** When the slider with this name started, or 0 when it has nothing to do with the last switch. */
    static long startOf(String name, int order) {
        long now = SystemClock.uptimeMillis();
        if (now - switchedOn > LINK_MS + LENGTH_MS) return 0;
        Long known = starts.get(name);
        if (known != null) return known;
        if (now - switchedOn > LINK_MS || !wholePage && before.contains(name)) return 0;
        // The first ones start with the switch itself; one that only appears later starts when it does.
        long start = (wholePage && starts.isEmpty() && now - switchedOn < 120 ? switchedOn : now) + (long) order * STAGGER_MS;
        starts.put(name, start);
        return start;
    }
}
