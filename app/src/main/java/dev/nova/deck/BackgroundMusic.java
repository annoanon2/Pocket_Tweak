package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

/**
 * Optional music that loops while the dashboard is open (Settings → Audio). The track is a file
 * the user picks once; PocketTweak keeps read access to it. It fades in on open and out on close.
 */
final class BackgroundMusic {
    static final String PREFS = "audio", ENABLED = "musicEnabled", URI = "musicUri",
                        NAME = "musicName", VOLUME = "musicVolume";
    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private float level;
    private Runnable fade;

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        return prefs(context).getBoolean(ENABLED, false);
    }

    static int volume(Context context) {
        return Math.max(0, Math.min(100, prefs(context).getInt(VOLUME, 40)));
    }

    static String trackName(Context context) {
        return prefs(context).getString(NAME, "");
    }

    void start(Context context) {
        if (player != null || !enabled(context))
            return;
        String uri = prefs(context).getString(URI, "");
        if (uri.isEmpty())
            return;
        try {
            MediaPlayer next = new MediaPlayer();
            next.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            next.setDataSource(context.getApplicationContext(), Uri.parse(uri));
            next.setLooping(true);
            next.setVolume(0f, 0f);
            next.setOnPreparedListener(prepared -> {
                if (player != prepared)
                    return;
                prepared.start();
                fadeTo(volume(context) / 100f, 600);
            });
            next.setOnErrorListener((p, what, extra) -> {
                release();
                return true;
            });
            player = next;
            level = 0f;
            next.prepareAsync();
        } catch (Exception unreadable) {
            release();
        }
    }

    /** Changes the volume live while playing. */
    void setVolume(int percent) {
        if (player != null)
            fadeTo(percent / 100f, 150);
    }

    void stop() {
        if (player == null)
            return;
        MediaPlayer leaving = player;
        fadeTo(0f, 400, () -> {
            if (player == leaving)
                release();
        });
    }

    private void fadeTo(float target, int ms) {
        fadeTo(target, ms, null);
    }

    private void fadeTo(float target, int ms, Runnable after) {
        if (fade != null)
            main.removeCallbacks(fade);
        float from = level;
        long start = android.os.SystemClock.uptimeMillis();
        fade = new Runnable() {
            @Override
            public void run() {
                if (player == null)
                    return;
                float t = Math.min(1f, (android.os.SystemClock.uptimeMillis() - start) / (float) Math.max(1, ms));
                level = from + (target - from) * t;
                float gain = level * level;
                try {
                    player.setVolume(gain, gain);
                } catch (IllegalStateException ignored) {
                }
                if (t < 1f)
                    main.postDelayed(this, 30);
                else if (after != null)
                    after.run();
            }
        };
        main.post(fade);
    }

    private void release() {
        if (fade != null)
            main.removeCallbacks(fade);
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
            }
        }
        player = null;
        level = 0f;
    }
}
