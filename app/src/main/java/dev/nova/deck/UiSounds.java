package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;

/**
 * The dashboard's button sounds. A press (touch or the controller's A button) plays the chosen
 * click; moving around the dashboard with the D-pad plays a lighter version of it ("Dashboard
 * Click sounds"). Choice, volume and both switches live in Settings → Audio. The sounds are their
 * own player, so muting or fading the game never silences them.
 */
final class UiSounds {
    static final String PREFS = "ui", ENABLED = "buttonSounds", VOLUME = "buttonSoundVolume",
                        NAVIGATION = "dashboardClickSounds", SOUND = "buttonSound";
    static final int DEFAULT_VOLUME = 55;
    static final String[] SOUNDS = {"thock", "tick", "pop", "blip", "clack", "soft", "frost", "dust", "felt"};
    static final String[] SOUND_LABELS = {"Thock", "Tick", "Pop", "Blip", "Clack", "Soft", "Frost", "Dust", "Felt"};
    private static final int[] RESOURCES = {R.raw.ui_thock, R.raw.ui_tick, R.raw.ui_pop,
                                            R.raw.ui_blip, R.raw.ui_clack, R.raw.ui_soft,
                                            R.raw.ui_frost, R.raw.ui_dust, R.raw.ui_felt};
    private static SoundPool pool;
    private static final int[] soundIds = new int[RESOURCES.length];
    private static final boolean[] loaded = new boolean[RESOURCES.length];
    private static long lastPlayed;
    private static int variant;

    private UiSounds() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(ENABLED, true);
    }

    static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(ENABLED, enabled).apply();
    }

    /** D-pad moves around the dashboard click too (on unless turned off in Settings → Audio). */
    static boolean navigationEnabled(Context context) {
        return prefs(context).getBoolean(NAVIGATION, true);
    }

    static void setNavigationEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(NAVIGATION, enabled).apply();
    }

    static int volume(Context context) {
        return Math.max(0, Math.min(100, prefs(context).getInt(VOLUME, DEFAULT_VOLUME)));
    }

    static void setVolume(Context context, int percent) {
        prefs(context).edit().putInt(VOLUME, Math.max(0, Math.min(100, percent))).apply();
    }

    static int soundIndex(Context context) {
        String chosen = prefs(context).getString(SOUND, SOUNDS[0]);
        for (int i = 0; i < SOUNDS.length; i++)
            if (SOUNDS[i].equals(chosen))
                return i;
        return 0;
    }

    static void setSound(Context context, int index) {
        prefs(context).edit().putString(SOUND, SOUNDS[Math.max(0, Math.min(SOUNDS.length - 1, index))]).apply();
    }

    /** Loads the sounds ahead of the first tap so they are never late. */
    static synchronized void preload(Context context) {
        if (pool != null)
            return;
        pool = new SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        pool.setOnLoadCompleteListener((p, id, status) -> {
            for (int i = 0; i < soundIds.length; i++)
                if (soundIds[i] == id)
                    loaded[i] = status == 0;
        });
        Context app = context.getApplicationContext();
        for (int i = 0; i < RESOURCES.length; i++)
            soundIds[i] = pool.load(app, RESOURCES[i], 1);
    }

    /** Plays the click for a press if sounds are on. Rapid repeats are thinned so holding a key never buzzes. */
    static synchronized void click(Context context) {
        if (context == null || !enabled(context))
            return;
        // Tiny pitch variation keeps repeated presses from sounding mechanical.
        play(context, 1f, new float[] {1f, .97f, 1.03f}[variant++ % 3]);
    }

    /** A lighter, slightly higher click for moving focus with the D-pad. */
    static synchronized void navigate(Context context) {
        if (context == null || !enabled(context) || !navigationEnabled(context))
            return;
        play(context, .55f, 1.12f);
    }

    private static void play(Context context, float scale, float rate) {
        preload(context);
        int index = soundIndex(context);
        long now = SystemClock.uptimeMillis();
        if (!loaded[index] || now - lastPlayed < 45)
            return;
        lastPlayed = now;
        float level = volume(context) / 100f;
        if (level <= 0f)
            return;
        float gain = level * level * scale; // perceptual curve: the slider feels even across its range
        pool.play(soundIds[index], gain, gain, 1, 0, rate);
    }

    /** Plays one sample at a given volume, for the settings slider and sound picker. */
    static synchronized void preview(Context context, int percent) {
        preload(context);
        int index = soundIndex(context);
        if (!loaded[index])
            return;
        float gain = (percent / 100f) * (percent / 100f);
        pool.play(soundIds[index], gain, gain, 1, 0, 1f);
    }
}
