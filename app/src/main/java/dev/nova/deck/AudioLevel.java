package dev.nova.deck;

import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.media.audiofx.Visualizer;
import java.util.ArrayDeque;

/**
 * What's playing right now, for the Audio reactive LEDs and Ambient's "Pulse with music":
 * {pulse, bass, treble}, each 0–1. Pulse follows the beat (the bass, or the overall level when
 * there's little bass), so both sticks flash together on every hit. Sources, in order:
 * <ol>
 * <li>PocketTweak's Visualizer on the output mix (level and a coarse spectrum only; nothing is
 * recorded or kept);</li>
 * <li>the playing app's own audio session, for players that announce it (equalizer support);</li>
 * <li>the helper's Visualizer, which Android doesn't silence when PocketTweak is in the
 * background;</li>
 * <li>when music plays but none of these hear it, a slow breathing glow.</li>
 * </ol>
 */
final class AudioLevel {
    static final String SOURCE_APP = "Pocket_Tweak", SOURCE_SESSION = "session", SOURCE_HELPER = "helper",
            SOURCE_BEAT = "beat", SOURCE_NONE = "none", SOURCE_PERMISSION = "permission";

    private static Visualizer visualizer, sessionVisualizer;
    private static int visualizerSession = -1;
    private static byte[] fft, sessionFft;
    private static final AudioBands.Envelope overall = new AudioBands.Envelope(), bass = new AudioBands.Envelope(),
            treble = new AudioBands.Envelope();
    private static long retryAfter, sessionRetryAfter, appSilentSince, helperRetryAfter;
    private static volatile String source = SOURCE_NONE;
    private static volatile float lastLevel;
    /** Audio sessions players announced (newest last). */
    private static final ArrayDeque<Integer> sessions = new ArrayDeque<>();

    private AudioLevel() {}

    static boolean permitted(Context context) {
        return context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    static String source() {
        return source;
    }

    static float lastLevel() {
        return lastLevel;
    }

    /** A player opened an audio session for effects (ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION). */
    static synchronized void sessionOpened(int session) {
        if (session <= 0)
            return;
        sessions.remove(session);
        sessions.addLast(session);
        while (sessions.size() > 4)
            sessions.removeFirst();
        sessionRetryAfter = 0;
    }

    static synchronized void sessionClosed(int session) {
        sessions.remove(session);
        if (session == visualizerSession)
            releaseSession();
    }

    private static boolean musicActive(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
        return audio != null && audio.isMusicActive() || HomeWidgets.playing();
    }

    // Readings run on their own thread about 40 times a second, so short beats aren't missed
    // between LED frames; each LED frame gets the strongest moment since the last one.
    private static final AudioBands.Onset beatBass = new AudioBands.Onset(), beatAll = new AudioBands.Onset(),
            beatHigh = new AudioBands.Onset();
    private static Thread sampler;
    private static volatile long lastAsked;
    private static float[] held;
    private static boolean available;
    private static long lastRead, lastHelper;
    private static float[] lastHelperRaw;

    /** {pulse, bass, treble} 0–1, or null when nothing can be measured. */
    static float[] sample(Context context, int unused) {
        lastAsked = System.currentTimeMillis();
        synchronized (AudioLevel.class) {
            if (sampler == null) {
                Context app = context.getApplicationContext();
                sampler = new Thread(() -> run(app), "pockettweak-audio");
                sampler.setDaemon(true);
                sampler.start();
            }
            if (!available || held == null)
                return null;
            float[] result = held.clone();
            held = null;
            return result;
        }
    }

    private static void run(Context context) {
        while (System.currentTimeMillis() - lastAsked < 1500) {
            long started = System.currentTimeMillis();
            try {
                read(context);
            } catch (RuntimeException ignored) {
            }
            long spent = System.currentTimeMillis() - started;
            try {
                Thread.sleep(Math.max(5, 25 - spent));
            } catch (InterruptedException stop) {
                break;
            }
        }
        synchronized (AudioLevel.class) {
            sampler = null;
        }
        release();
    }

    private static synchronized void read(Context context) {
        boolean music = musicActive(context);
        long now = System.currentTimeMillis();
        float elapsed = lastRead == 0 ? 25f : now - lastRead;
        lastRead = now;
        boolean allowed = permitted(context);
        float[] raw = allowed ? appRaw(now) : null;
        String from = raw == null ? (allowed ? SOURCE_NONE : SOURCE_PERMISSION) : SOURCE_APP;
        boolean appSilent = AudioBands.silent(raw);
        if (!appSilent || !music)
            appSilentSince = 0;
        else if (appSilentSince == 0)
            appSilentSince = now;
        boolean deaf = music && (raw == null || appSilent && now - appSilentSince > 1200);
        // The player's own session, when it announced one.
        if (deaf && allowed && !sessions.isEmpty() && now >= sessionRetryAfter) {
            float[] own = sessionRaw(now);
            if (own != null && !AudioBands.silent(own)) {
                raw = own;
                from = SOURCE_SESSION;
                deaf = false;
            }
        }
        // The helper's measurement (asked at most 20 times a second).
        if (deaf && now >= helperRetryAfter) {
            if (now - lastHelper >= 50) {
                lastHelper = now;
                lastHelperRaw = helperRaw();
            }
            float[] helper = lastHelperRaw;
            if (helper == null)
                helperRetryAfter = now + 10_000;
            else if (!AudioBands.silent(helper)) {
                raw = helper;
                from = SOURCE_HELPER;
                deaf = false;
            } else
                helperRetryAfter = now + 3_000;
        }
        float[] values;
        if (deaf) {
            // This player keeps its sound from Android: breathe slowly while it plays.
            float glow = .5f - .5f * (float) Math.cos(2 * Math.PI * (now % 2400) / 2400.0);
            source = SOURCE_BEAT;
            values = new float[] {glow, glow, glow};
        } else if (raw == null) {
            source = from;
            values = music ? null : new float[3];
        } else {
            // Beats: bass hits first (kick drums), the whole mix for music with little bass.
            float low = beatBass.update(raw[1], elapsed), all = beatAll.update(raw[0], elapsed),
                    high = beatHigh.update(raw[2], elapsed);
            overall.update(raw[0]);
            float pulse = Math.max(low, all * .8f);
            source = AudioBands.silent(raw) ? SOURCE_NONE : from;
            values = new float[] {pulse, low, high};
        }
        available = values != null;
        lastLevel = values == null ? 0f : values[0];
        if (values == null)
            return;
        if (held == null)
            held = values.clone();
        else
            for (int i = 0; i < 3; i++)
                held[i] = Math.max(held[i], values[i]);
    }

    private static Visualizer open(int session) {
        Visualizer created = new Visualizer(session);
        created.setEnabled(false);
        int[] range = Visualizer.getCaptureSizeRange();
        created.setCaptureSize(Math.max(range[0], Math.min(range[1], 512)));
        created.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);
        created.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED);
        created.setEnabled(true);
        return created;
    }

    private static float[] read(Visualizer from, byte[] buffer) {
        Visualizer.MeasurementPeakRms measurement = new Visualizer.MeasurementPeakRms();
        int rms = from.getMeasurementPeakRms(measurement) == Visualizer.SUCCESS ? measurement.mRms : -9600;
        boolean spectrum = from.getFft(buffer) == Visualizer.SUCCESS;
        return AudioBands.measure(rms, spectrum ? buffer : null, from.getSamplingRate());
    }

    private static float[] appRaw(long now) {
        if (visualizer == null) {
            if (now < retryAfter)
                return null;
            try {
                visualizer = open(0);
                fft = new byte[visualizer.getCaptureSize()];
            } catch (RuntimeException unavailable) {
                visualizer = null;
                retryAfter = now + 10_000;
                return null;
            }
        }
        try {
            return read(visualizer, fft);
        } catch (RuntimeException failed) {
            releaseVisualizer();
            retryAfter = now + 5_000;
            return null;
        }
    }

    private static float[] sessionRaw(long now) {
        int session = sessions.peekLast();
        if (sessionVisualizer == null || visualizerSession != session) {
            releaseSession();
            try {
                sessionVisualizer = open(session);
                sessionFft = new byte[sessionVisualizer.getCaptureSize()];
                visualizerSession = session;
            } catch (RuntimeException unavailable) {
                sessionVisualizer = null;
                sessions.remove(session);
                sessionRetryAfter = now + 5_000;
                return null;
            }
        }
        try {
            return read(sessionVisualizer, sessionFft);
        } catch (RuntimeException failed) {
            releaseSession();
            sessionRetryAfter = now + 5_000;
            return null;
        }
    }

    private static float[] helperRaw() {
        OverlayService service = OverlayService.current;
        DeckController controller = service == null ? null : service.deckController();
        if (controller == null)
            return null;
        org.json.JSONObject reply = controller.helperRequestNow("audio_level", new org.json.JSONObject());
        if (reply == null || !reply.has("level"))
            return null;
        return new float[] {(float) reply.optDouble("level", AudioBands.SILENT_DB),
                (float) reply.optDouble("bass", AudioBands.SILENT_DB), (float) reply.optDouble("treble", AudioBands.SILENT_DB)};
    }

    private static void releaseVisualizer() {
        if (visualizer == null)
            return;
        try {
            visualizer.setEnabled(false);
            visualizer.release();
        } catch (RuntimeException ignored) {
        }
        visualizer = null;
    }

    private static void releaseSession() {
        if (sessionVisualizer != null)
            try {
                sessionVisualizer.setEnabled(false);
                sessionVisualizer.release();
            } catch (RuntimeException ignored) {
            }
        sessionVisualizer = null;
        visualizerSession = -1;
    }

    static synchronized void release() {
        releaseVisualizer();
        releaseSession();
        overall.reset();
        bass.reset();
        treble.reset();
        beatBass.reset();
        beatAll.reset();
        beatHigh.reset();
        held = null;
        available = false;
        lastRead = 0;
        appSilentSince = 0;
        helperRetryAfter = 0;
        source = SOURCE_NONE;
        lastLevel = 0f;
    }

    static boolean silentWhilePlaying() {
        return SOURCE_BEAT.equals(source);
    }
}
