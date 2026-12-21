package dev.nova.deck;

/**
 * Turns one Visualizer reading into decibels: {overall (RMS), bass, treble}, with SILENT_DB
 * where nothing plays. Shared by PocketTweak's own measurement and the helper's. Envelope then
 * turns a stream of those into 0–1 levels that follow the music's peaks the way smart lights do:
 * each signal is measured against its own recent quiet and loud, so a steady hum stays dark and
 * every kick drum flashes, at any volume. Pure, so it can be unit tested.
 */
public final class AudioBands {
    public static final float SILENT_DB = -96f;

    private AudioBands() {}

    /** @param fft Visualizer FFT bytes (may be null); samplingRate in milli-hertz */
    public static float[] measure(int rmsMillibels, byte[] fft, int samplingRate) {
        float overall = Math.max(SILENT_DB, rmsMillibels / 100f);
        float bass = SILENT_DB, treble = SILENT_DB;
        if (fft != null && fft.length >= 4 && samplingRate > 0) {
            float rate = samplingRate / 1000f;
            int bins = fft.length / 2;
            float binHz = rate / fft.length;
            float bassSum = 0, trebleSum = 0;
            int bassCount = 0, trebleCount = 0;
            for (int i = 1; i < bins; i++) {
                float hz = i * binHz, re = fft[2 * i], im = fft[2 * i + 1];
                float magnitude = (float) Math.hypot(re, im) / 128f;
                if (hz >= 30 && hz <= 180) {
                    bassSum += magnitude;
                    bassCount++;
                } else if (hz >= 2500 && hz <= 10_000) {
                    trebleSum += magnitude;
                    trebleCount++;
                }
            }
            bass = decibels(bassCount == 0 ? 0 : bassSum / bassCount);
            treble = decibels(trebleCount == 0 ? 0 : trebleSum / trebleCount);
        }
        return new float[] {overall, bass, treble};
    }

    static float decibels(float magnitude) {
        return magnitude <= 1e-5f ? SILENT_DB : Math.max(SILENT_DB, 20f * (float) Math.log10(magnitude));
    }

    public static boolean silent(float[] raw) {
        return raw == null || raw[0] <= -88f && raw[1] <= -88f && raw[2] <= -88f;
    }

    /**
     * Beats rather than loudness: how far a reading jumps above its own average of the last
     * ~0.35 s (6 dB above = full). Rises instantly and falls away in about a tenth of a second,
     * so every kick drum is a clear flash and steady sound stays dark, however loud it is.
     */
    static final class Onset {
        private float average = Float.NaN, value;

        float update(float db, float elapsedMs) {
            float dt = Math.max(1f, Math.min(200f, elapsedMs));
            float fall = (float) Math.exp(-dt / 110f);
            if (db <= -80f) {
                value *= fall;
                return value;
            }
            if (Float.isNaN(average))
                average = db;
            float target = Math.max(0f, Math.min(1f, (db - average) / 6f));
            average += (db - average) * (1f - (float) Math.exp(-dt / 350f));
            value = Math.max(target, value * fall);
            return value;
        }

        void reset() {
            average = Float.NaN;
            value = 0f;
        }
    }

    /**
     * One signal's 0–1 level. Its quiet floor drops fast and creeps back up slowly; its loud peak
     * jumps up fast and eases down; the level is where the reading sits between them (with at
     * least 9 dB of room). Flashes up quickly and fades out more slowly.
     */
    static final class Envelope {
        float floor = Float.NaN, peak = Float.NaN, value;

        float update(float db) {
            if (db <= -80f) {
                value += (0f - value) * .3f;
                return value;
            }
            if (Float.isNaN(floor)) {
                floor = db;
                peak = db;
            }
            floor += (db - floor) * (db < floor ? .5f : .012f);
            peak = db > peak ? peak + (db - peak) * .65f : peak - .08f;
            if (peak < floor)
                peak = floor;
            float range = Math.max(9f, peak - floor);
            float target = Math.max(0f, Math.min(1f, (db - floor) / range));
            value += (target - value) * (target > value ? .7f : .22f);
            return value;
        }

        void reset() {
            floor = peak = Float.NaN;
            value = 0f;
        }
    }
}
