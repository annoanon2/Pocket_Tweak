package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/**
 * The four single LEDs around each stick. Retroid's own driver paints a whole ring in one colour;
 * the chip behind it (HTR3212, one per stick, alone on its bus) has a brightness register for each
 * of its 12 channels, and those are written here through Retroid's root service. Only the
 * brightness and "take over" registers are ever written, only after the kernel has confirmed the
 * chip's name, and all of it is gone after a restart.
 */
final class RingLights {
    static final String REST = "ringRest", TILT = "ringTilt", SPREAD = "ringSpread", WIDTH = "ringWidth", STYLE = "ringTiltStyle", MIXES = "mixes", MIX = "mixPick", SOFT = "ringSoft",
                        CALM = "ringCalm", PLACES = "ringPlaces", CALIBRATED = "ringCalibrated";
    /** Where the LEDs sit until they are calibrated, in degrees: 0 is right, 90 is down. Left 1-4, right 1-4. */
    static final int[] STANDARD = {342, 250, 134, 64, 19, 309, 206, 117};
    /** Calibration lights one LED red, gently. */
    static final int GUIDE = 51;
    private static final String TAG = "RingLights";

    /**
     * First argument: 1 also switches the chips on. Then 24 values: red, green, blue of LED 1 to 4
     * on the left stick, then the right. Each chip is 0x3c; registers 13 to 24 are the brightnesses
     * and writing 37 makes the chip take them over.
     */
    static final String SCRIPT = "exec 2>&1\n"
            + "read l < /sys/bus/i2c/devices/4-003c/name\n"
            + "read r < /sys/bus/i2c/devices/3-003c/name\n"
            + "[ \"$l $r\" = \"htr3212l htr3212r\" ] || { echo \"No LED chips here: $l $r\"; exit; }\n"
            + "wake=$1; shift\n"
            + "[ $# = 24 ] || { echo \"Expected 24 values, got $#\"; exit; }\n"
            + "[ $wake = 1 ] && { echo 1 > /sys/class/sn3112l/led/enable; echo 1 > /sys/class/sn3112r/led/enable; }\n"
            + "paint() { bus=$1; shift; i2cset -fy $bus 0x3c 13 \"$@\" i; i2cset -fy $bus 0x3c 37 0 b; }\n"
            + "paint 4 $1 $2 $3 $4 $5 $6 $7 $8 $9 ${10} ${11} ${12} &\n"
            + "shift 12\n"
            + "paint 3 $1 $2 $3 $4 $5 $6 $7 $8 $9 ${10} ${11} ${12} &\n"
            + "wait\n";

    private static final Object lock = new Object();
    private static volatile int generation;
    private static volatile boolean dirty, stirred;
    private static volatile long busyUntil;
    /** The LED being calibrated, 0-7, or -1. */
    private static volatile int guide = -1;
    private static volatile float guideShare;

    private RingLights() {}

    // ---- Settings --------------------------------------------------------------------------------

    static SharedPreferences prefs(Context context) {
        return StickLights.prefs(context);
    }

    static int rest(Context context) { return prefs(context).getInt(REST, 0xFF0030FF); }
    static int tilt(Context context) { return prefs(context).getInt(TILT, 0xFFFF0000); }
    /** How far the Rainbow effect spreads around the ring, 0-100. */
    static int spread(Context context) { return prefs(context).getInt(SPREAD, 100); }

    /** The mixes from the LED Lab. They live with the other LED settings, so exports hold them too. */
    static java.util.List<LedMix> mixes(Context context) {
        String saved = prefs(context).getString(MIXES, null);
        return saved == null ? LedMix.starters() : LedMix.decodeAll(saved);
    }

    static int picked(Context context) {
        return Math.max(0, Math.min(Math.max(0, mixes(context).size() - 1), prefs(context).getInt(MIX, 0)));
    }

    static void saveMixes(Context context, java.util.List<LedMix> mixes, int picked) {
        prefs(context).edit().putString(MIXES, LedMix.encodeAll(mixes)).putInt(MIX, picked).apply();
        changed();
    }

    private static final String DRAFT = "labStack";

    /** What the Lab is working on, which is what the sticks show. A new Lab is one plain white layer. */
    static LedMix mix(Context context) {
        String draft = prefs(context).getString(DRAFT, null);
        if (draft != null) return LedMix.decode(draft);
        // Someone who already picked a mix in an earlier version keeps it.
        return !mixes(context).isEmpty() && prefs(context).contains(MIXES) ? mixes(context).get(picked(context)) : LedMix.blank();
    }

    static void saveMix(Context context, LedMix mix) {
        prefs(context).edit().putString(DRAFT, mix.encode()).apply();
        changed();
    }
    static int width(Context context) { return prefs(context).getInt(WIDTH, 45); }
    /** Tilt style: the ring stays dim and lights up in its own colour where the stick points. */
    static boolean spot(Context context) { return prefs(context).getInt(STYLE, 0) == 1; }
    static int softness(Context context) { return prefs(context).getInt(SOFT, 30); }
    static int calm(Context context) { return prefs(context).getInt(CALM, 40); }
    static boolean calibrated(Context context) { return prefs(context).getBoolean(CALIBRATED, false); }

    static int[] places(Context context) {
        return parse(prefs(context).getString(PLACES, null));
    }

    static int[] parse(String saved) {
        String[] parts = saved == null ? new String[0] : saved.split(",");
        int[] places = STANDARD.clone();
        if (parts.length != 8) return places;
        try {
            for (int i = 0; i < 8; i++) places[i] = Math.floorMod(Integer.parseInt(parts[i].trim()), 360);
            return places;
        } catch (NumberFormatException damaged) {
            return STANDARD.clone();
        }
    }

    static String format(int[] places) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 8; i++) text.append(i == 0 ? "" : ",").append(places[i]);
        return text.toString();
    }

    static void savePlaces(Context context, int[] places) {
        prefs(context).edit().putString(PLACES, format(places)).putBoolean(CALIBRATED, true).apply();
        Log.i(TAG, "calibrated " + format(places));
        changed();
    }

    static void standardPlaces(Context context) {
        prefs(context).edit().remove(PLACES).putBoolean(CALIBRATED, false).apply();
        changed();
    }

    /** Settings changed: the next frame uses them. */
    static void changed() {
        synchronized (lock) {
            dirty = true;
            lock.notifyAll();
        }
    }

    static void guide(int led) {
        guideShare = 0;
        guide = led;
        changed();
    }

    /** How long the stick has been held, 0-1: the lit LED goes from red to green with it. */
    static void guideShare(float share) {
        if (Math.abs(share - guideShare) < .02f && (share != 0 || guideShare == 0) && (share != 1 || guideShare == 1)) return;
        guideShare = share;
        synchronized (lock) { lock.notifyAll(); }
    }

    /** {red, green} of the lit LED. Straight from red to green in light, without a dark middle. */
    static int[] guideColour(float share) {
        float s = Math.max(0, Math.min(1, share));
        return new int[] {Math.round(GUIDE * (float) Math.sqrt(1 - s)), Math.round(GUIDE * (float) Math.sqrt(s))};
    }

    // ---- Colours ---------------------------------------------------------------------------------

    /**
     * How much an LED takes the tilt colour. x and y from -1 to 1, y down; place in degrees.
     * width 0 is a spot in the tilted direction, 1 the whole ring; softness widens its edge.
     */
    static float share(float x, float y, float place, float width, float softness) {
        double tilt = Math.hypot(x, y);
        if (tilt < .1) return 0;
        double away = Math.toRadians(place) - Math.atan2(y, x);
        away = Math.toDegrees(Math.abs(Math.atan2(Math.sin(away), Math.cos(away))));
        double edge = 10 + 100 * softness, half = 25 + (155 + edge / 2) * width;
        double near = Math.max(0, Math.min(1, (half + edge / 2 - away) / edge));
        return (float) (Math.min(1, (tilt - .1) / .5) * near * near * (3 - 2 * near));
    }

    /** Mixes two colours as light: halfway between two bright ones stays bright instead of turning brown. */
    static int mixLight(int a, int b, float share) {
        return LedConfig.rgb(light(LedConfig.red(a), LedConfig.red(b), share), light(LedConfig.green(a), LedConfig.green(b), share), light(LedConfig.blue(a), LedConfig.blue(b), share));
    }

    private static int light(int a, int b, float share) {
        return (int) Math.round(Math.sqrt(a * a * (1 - share) + b * b * share));
    }

    /** The eight LEDs, before brightness. x and y of each stick in sticks. */
    static int[] colours(LedConfig[] sides, LedMix mix, int rest, int tilt, boolean spot, float rainbowOffset, int rainbowSpread, int[] places,
            float[] sticks, LedMix.Now now, LedConfig.Audio audio) {
        int[] colours = new int[8];
        for (int led = 0; led < 8; led++) {
            int side = led / 4;
            LedConfig config = sides[side];
            float x = sticks[side * 2], y = sticks[side * 2 + 1];
            switch (config.effect) {
                case LedConfig.TILT: {
                    float share = share(x, y, places[led], now.width, now.softness);
                    colours[led] = spot ? LedConfig.scale(rest, .08f + .92f * share) : mixLight(rest, tilt, share);
                    break;
                }
                case LedConfig.COMET: {
                    float turns = now.time * config.speed / 100f, around = places[led] / 360f;
                    colours[led] = LedConfig.scale(config.wheel ? LedConfig.hue(turns * 50f - around * 360f) : config.colour, .03f + .97f * LedLayer.comet(turns, around));
                    break;
                }
                case LedConfig.MIX: colours[led] = mix.led(side, places[led], x, y, now); break;
                case LedConfig.RAINBOW:
                    colours[led] = LedConfig.hue(now.time * config.speed / 100f * 50f + (side == 1 ? rainbowOffset : 0) - places[led] * rainbowSpread / 100f);
                    break;
                default: colours[led] = led % 4 > 0 ? colours[led - 1] : config.frame(now.time, side, rainbowOffset, now.battery, now.charging, now.screen, audio);
            }
        }
        return colours;
    }

    static int[] values(int[] colours, float level) {
        int[] values = new int[24];
        for (int led = 0; led < 8; led++) {
            int colour = LedConfig.scale(colours[led], level);
            values[led * 3] = LedConfig.red(colour);
            values[led * 3 + 1] = LedConfig.green(colour);
            values[led * 3 + 2] = LedConfig.blue(colour);
        }
        return values;
    }

    /** Does this effect change by itself? */
    static boolean animated(LedConfig config, LedMix mix) {
        switch (config.effect) {
            case LedConfig.STATIC: case LedConfig.TILT: case LedConfig.BATTERY: return false;
            case LedConfig.MIX: return mix.animated();
            default: return true;
        }
    }

    static String command(String script, boolean wake, int[] values) {
        StringBuilder text = new StringBuilder("sh ").append(script).append(wake ? " 1" : " 0");
        for (int value : values) text.append(' ').append(value & 255);
        return text.toString();
    }

    /** For a Retroid without these chips: the whole ring takes the average. */
    static int average(int[] values, int stick) {
        int[] sum = new int[3];
        for (int i = 0; i < 12; i++) sum[i % 3] += values[stick * 12 + i];
        return LedConfig.rgb(sum[0] / 4, sum[1] / 4, sum[2] / 4);
    }

    // ---- Running ---------------------------------------------------------------------------------

    private static volatile boolean alive;
    /** What the LEDs show right now, before brightness: for the preview in the settings. */
    static volatile int[] shown = new int[8];

    /** After a settings change: starts the lights if they aren't running. */
    static void refresh(Context context) {
        if (alive) wake();
        else resume(context);
    }

    static void resume(Context context) {
        Context app = context.getApplicationContext();
        synchronized (lock) {
            int mine = ++generation;
            wake();
            boolean wanted = Features.on(app, Features.LEDS) && StickLights.supported(app);
            if (!wanted) StickInput.stop();
            alive = wanted;
            Thread thread = new Thread(() -> { if (wanted) run(app, mine); else dark(app, mine); }, "pockettweak-rings");
            thread.setDaemon(true);
            thread.start();
        }
    }

    static void stop() {
        synchronized (lock) {
            generation++;
            alive = false;
            lock.notifyAll();
        }
        StickInput.stop();
    }

    /** The firmware paints its own colour after waking or switching on; pictures repeat for a moment. */
    static void wake() {
        busyUntil = System.currentTimeMillis() + 2000;
        changed();
    }

    private static void dark(Context app, int mine) {
        try {
            RingWriter writer = RingWriter.open();
            if (writer != null) {
                if (generation == mine) writer.paint(new int[24], true, false);
                writer.close();
            } else {
                String script = RootShell.script(app.getFilesDir(), "rings.sh", SCRIPT).getPath();
                if (generation == mine) RootShell.exec(command(script, false, new int[24]));
            }
        } catch (Exception unavailable) { /* the firmware switches them off */ }
    }

    private static void run(Context app, int mine) {
        RingWriter writer = null;
        try {
            writer = RingWriter.open();
            Log.i(TAG, "places " + format(places(app)) + (writer == null ? ", through the root service" : ", direct"));
            draw(app, mine, writer);
        } catch (java.io.IOException full) {
            Log.w(TAG, "no script", full);
        } finally {
            if (writer != null) writer.close();
            if (generation == mine) alive = false;
        }
    }

    private static void draw(Context app, int mine, RingWriter writer) throws java.io.IOException {
        String script = RootShell.script(app.getFilesDir(), "rings.sh", SCRIPT).getPath();
        adoptTestPlaces(app);
        StickInput.stop();
        // The firmware's own colour stays black, so it never shows through.
        StickLights.put(app, StickLights.COLOURS, StickLights.formatColours(0, 0), null);
        LedConfig[] sides = new LedConfig[2];
        LedMix mix = null;
        LedMix.Now now = new LedMix.Now();
        LedConfig.Audio audio = new LedConfig.Audio();
        float[] sticks = new float[4], levels = null;
        float[] smooth = null;
        int[] places = STANDARD;
        boolean on = true, spot = false, tilts = false, listening = false, screen = false, music = false, battery = false, animated = false, chips = true, heard = false;
        int rest = 0, tilt = 0, spread = 0;
        float level = 0, calm = 0, offset = 0;
        long lastSettings = 0, lastFull = 0, lastBattery = 0, levelsAt = 0, before = System.currentTimeMillis();
        String last = "";
        while (generation == mine) {
            long began = System.currentTimeMillis();
            boolean fresh = dirty;
            dirty = false;
            stirred = false;
            if (fresh || began < busyUntil || began - lastSettings > 1000) {
                lastSettings = began;
                on = StickLights.on(app);
                sides[0] = StickLights.config(app, 0);
                sides[1] = StickLights.config(app, 1);
                mix = mix(app);
                rest = rest(app);
                tilt = tilt(app);
                spot = spot(app);
                spread = spread(app);
                offset = StickLights.rainbowDegrees(StickLights.rainbowDesync(app), StickLights.rainbowOffset(app));
                level = StickLights.brightness(app) / 100f;
                now.softness = softness(app) / 100f;
                now.width = width(app) / 100f;
                calm = calm(app) / 100f;
                places = places(app);
                boolean mixed = uses(sides, LedConfig.MIX), ambientMusic = uses(sides, LedConfig.AMBIENT) && StickLights.ambientAudio(app);
                tilts = uses(sides, LedConfig.TILT) || mixed && mix.usesTilt();
                screen = uses(sides, LedConfig.AMBIENT) || mixed && mix.usesScreen();
                battery = uses(sides, LedConfig.BATTERY) || mixed && mix.uses(LedLayer.BATTERY);
                music = uses(sides, LedConfig.MUSIC) || ambientMusic || mixed && mix.uses(LedLayer.MUSIC);
                animated = animated(sides[0], mix) || animated(sides[1], mix);
                audio.style = StickLights.audioStyle(app);
                audio.musicReact = StickLights.audioReactivity(app) / 100f;
                audio.ambientReact = ambientMusic ? StickLights.ambientAudioReactivity(app) / 100f : -1f;
            }
            // Sleeping pictures don't make the next step a leap.
            now.time += Math.min(200, began - before) / 1000f;
            before = began;
            int led = guide;
            boolean shows = on || led >= 0, listen = led >= 0 || on && tilts;
            if (listen != listening) {
                listening = listen;
                if (listen) StickInput.start(RingLights::moved);
                else StickInput.stop();
            }
            boolean moving = false;
            for (int i = 0; i < 4; i++) {
                float gap = StickInput.sticks[i] - sticks[i];
                sticks[i] = Math.abs(gap) < .01f ? StickInput.sticks[i] : sticks[i] + gap * (1 - calm);
                moving |= listen && sticks[i] != StickInput.sticks[i];
            }
            if (on && battery && (began - lastBattery > 5000 || lastBattery == 0)) {
                lastBattery = began;
                int[] state = StickLights.battery(app);
                now.battery = state[0];
                now.charging = state[1] == 1;
            }
            now.screen = null;
            if (on && screen && led < 0) {
                StickLights.AmbientSource source = StickLights.ambientSource;
                int[] sample = source == null ? null : source.sample();
                if (sample != null) {
                    float keep = StickLights.ambientSmoothing(app) / 100f * .85f;
                    boolean first = smooth == null;
                    if (first) smooth = new float[6];
                    for (int i = 0; i < 6; i++) {
                        int c = sample[i / 3], channel = i % 3 == 0 ? LedConfig.red(c) : i % 3 == 1 ? LedConfig.green(c) : LedConfig.blue(c);
                        smooth[i] = first ? channel : smooth[i] * keep + channel * (1 - keep);
                    }
                }
                if (smooth != null)
                    now.screen = new int[] {LedConfig.rgb(Math.round(smooth[0]), Math.round(smooth[1]), Math.round(smooth[2])),
                                            LedConfig.rgb(Math.round(smooth[3]), Math.round(smooth[4]), Math.round(smooth[5]))};
            }
            if (on && music && led < 0) {
                heard = true;
                float[] sample = AudioLevel.sample(app, 100);
                if (sample != null) { levels = sample; levelsAt = began; }
                else if (began - levelsAt > 200) levels = null;
            } else if (heard) {
                heard = false;
                levels = null;
                AudioLevel.release();
            }
            now.levels = audio.levels = levels;

            int[] values = new int[24];
            if (led >= 0) { int[] c = guideColour(guideShare); values[led * 3] = c[0]; values[led * 3 + 1] = c[1]; }
            else if (on) {
                int[] colours = colours(sides, mix, rest, tilt, spot, offset, spread, places, sticks, now, audio);
                shown = colours;
                values = values(colours, level);
            } else shown = new int[8];
            boolean busy = began < busyUntil, full = shows && began - lastFull > 2000 || busy && began - lastFull > 150;
            String picture = java.util.Arrays.toString(values);
            if (full || !picture.equals(last)) {
                try {
                    if (writer != null) writer.paint(values, full, shows);
                    else {
                        String answer = RootShell.exec(chips ? command(script, full && shows, values) : StickLights.LedDriver.command(average(values, 0), average(values, 1)));
                        if (answer.startsWith("No LED chips")) chips = false;
                        if (!answer.isEmpty()) Log.i(TAG, answer);
                    }
                    last = picture;
                    if (full) lastFull = began;
                } catch (java.io.IOException silent) {
                    Log.w(TAG, silent.getMessage());
                    writer.close();
                    writer = null;
                    continue;
                } catch (Exception noRoot) {
                    Log.w(TAG, "root service: " + noRoot.getMessage());
                    pause(5000, mine);
                    continue;
                }
            }
            boolean blinks = on && battery && !now.charging && now.battery >= 0 && now.battery < 50;
            boolean runs = moving || on && led < 0 && animated || led >= 0;
            long pace = writer != null ? 33 : 66, spent = System.currentTimeMillis() - began;
            pause(runs ? Math.max(4, pace - spent) : busy || blinks ? 100 : shows ? 1000 : 2000, runs ? -1 : mine);
        }
        if (heard) AudioLevel.release();
    }

    private static boolean uses(LedConfig[] sides, String effect) {
        return sides[0].effect.equals(effect) || sides[1].effect.equals(effect);
    }

    /** Sleeps, but wakes for a moved stick or changed settings (not while a fade sets the pace). */
    private static void pause(long time, int mine) {
        synchronized (lock) {
            if (mine >= 0 && (dirty || stirred || generation != mine)) return;
            try { lock.wait(Math.max(1, time)); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        }
    }

    private static final float[] seen = new float[4];

    /** Only a real move wakes the loop: sticks never rest perfectly still. */
    private static void moved() {
        boolean far = false;
        for (int i = 0; i < 4; i++) far |= Math.abs(StickInput.sticks[i] - seen[i]) > .02f;
        if (!far) return;
        System.arraycopy(StickInput.sticks, 0, seen, 0, 4);
        synchronized (lock) { stirred = true; lock.notifyAll(); }
    }

    /** The places from the LED test builds; the standard ones stay for everybody else. */
    private static void adoptTestPlaces(Context app) {
        String test = app.getSharedPreferences("ledlab", Context.MODE_PRIVATE).getString("places", null);
        if (test == null) return;
        Log.i(TAG, "test places " + test);
        if (prefs(app).getString(PLACES, null) == null) prefs(app).edit().putString(PLACES, format(parse(test))).apply();
    }
}
