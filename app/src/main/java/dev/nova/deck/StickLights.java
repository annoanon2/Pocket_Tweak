package dev.nova.deck;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.provider.Settings;
import java.util.Locale;

/**
 * Retroid stick LEDs. On/off, and colour and brightness while both sticks are Static, are the
 * firmware's own system settings (the ones Retroid's LED window writes). Every other effect is
 * drawn by PocketTweak: a loop writes each stick's colour to the sn3112 LED driver through
 * Retroid's root service, like Hugminn and Bifrost. While an effect runs PocketTweak never
 * touches the firmware's colour or brightness settings, so the firmware never repaints its own
 * colour in between frames (that was the flash when brightness changed).
 */
final class StickLights {
    static final String ENABLED = "joystick_light_enabled";
    static final String COLOURS = "joystick_led_light_picker_color";
    static final String BRIGHTNESS = "led_light_brightness_percent";
    static final String PREFS = "lights", LEFT = "left", RIGHT = "right", LINKED = "linked",
                        LEVEL = "brightness", DESYNC = "rainbowDesync", OFFSET = "rainbowOffset",
                        AMBIENT_SMOOTH = "ambientSmooth";

    /** Fully saturated colours: pastel tones look washed out on the stick LEDs. */
    static final int[] PALETTE = {0xFFFFFFFF, 0xFFFF0000, 0xFFFF6000, 0xFFFFD000, 0xFF00FF20,
                                  0xFF00FFE0, 0xFF0030FF, 0xFF8000FF, 0xFFFF00A0, 0xFFFF2050};
    static final String[] PALETTE_NAMES = {"White", "Red", "Orange", "Yellow", "Green", "Cyan",
                                           "Blue", "Purple", "Pink", "Coral"};

    /** Settings writes for when Retroid's root service is unavailable (the helper can do them). */
    interface Fallback {
        void put(String key, String value);
    }

    /** Screen colours for the Ambient effect: {left, right}, or null when unavailable. */
    interface AmbientSource {
        int[] sample();
    }

    static volatile AmbientSource ambientSource;
    private static final Object lock = new Object();
    private static volatile int generation;
    private static Thread loop;

    /**
     * The four single LEDs around each stick (RingLights) are the only thing that drives the
     * lights. The older whole-ring effects below stay unused so nothing paints over them.
     */
    static final boolean RINGS = true;

    private StickLights() {}

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String setting(Context context, String key) {
        try {
            return Settings.System.getString(context.getContentResolver(), key);
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    /** Retroid firmware with stick LEDs publishes the on/off setting. */
    static boolean supported(Context context) {
        return setting(context, ENABLED) != null || setting(context, COLOURS) != null;
    }

    /** Whether what the sticks show now reacts to tilting them. */
    static boolean usesTilt(Context context) {
        if (!on(context)) return false;
        for (int side = 0; side < 2; side++) {
            String effect = config(context, side).effect;
            if (LedConfig.TILT.equals(effect) || LedConfig.MIX.equals(effect) && RingLights.mix(context).usesTilt()) return true;
        }
        return false;
    }

    static boolean on(Context context) {
        String value = setting(context, ENABLED);
        return value == null || value.contains("1");
    }

    // ---- Per-stick configuration ---------------------------------------------------------------

    static boolean linked(Context context) {
        return prefs(context).getBoolean(LINKED, true);
    }

    /** The same effect on both sticks, or on one when they differ. */
    static void setEffect(Context context, int side, String effect) {
        LedConfig next = config(context, side);
        next.effect = effect;
        setConfig(context, side, next);
    }

    static void setLinked(Context context, boolean linked) {
        SharedPreferences.Editor edit = prefs(context).edit().putBoolean(LINKED, linked);
        if (linked)
            edit.putString(RIGHT, config(context, 0).encode());
        edit.apply();
        resume(context);
    }

    /** side 0 = left, 1 = right. Linked sticks both use the left stick's settings. */
    static LedConfig config(Context context, int side) {
        SharedPreferences p = prefs(context);
        String key = side == 1 && !linked(context) ? RIGHT : LEFT;
        String saved = p.getString(key, null);
        if (saved != null) {
            LedConfig config = LedConfig.decode(saved);
            config.colour = visible(config.colour);
            return config;
        }
        // First run: start from the firmware's static colours and the old single effect.
        LedConfig config = new LedConfig();
        int[] firmware = firmwareColours(context);
        config.colour = visible(firmware[side == 1 ? 1 : 0]);
        String old = p.getString("effect", LedConfig.STATIC);
        if (LedConfig.known(old))
            config.effect = old;
        config.speed = p.getInt("speed", 100);
        return config;
    }

    /**
     * Black is never a colour someone picked: it is what the firmware's setting holds while the
     * LEDs are off or an effect runs. Taking it over left the sticks dark after switching them on.
     */
    static int visible(int colour) {
        return (colour & 0xFFFFFF) == 0 ? 0xFFFFFFFF : colour;
    }

    static void setConfig(Context context, int side, LedConfig config) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (linked(context)) {
            edit.putString(LEFT, config.encode()).putString(RIGHT, config.encode());
        } else
            edit.putString(side == 1 ? RIGHT : LEFT, config.encode());
        edit.apply();
        apply(context, null);
    }

    static boolean bothStatic(Context context) {
        return LedConfig.STATIC.equals(config(context, 0).effect) && LedConfig.STATIC.equals(config(context, 1).effect);
    }

    /** PocketTweak's LED brightness (0-100), seeded from the firmware's. */
    static int brightness(Context context) {
        SharedPreferences p = prefs(context);
        if (p.contains(LEVEL))
            return p.getInt(LEVEL, 100);
        try {
            String value = setting(context, BRIGHTNESS);
            return value == null ? 100 : Math.round(Math.max(0f, Math.min(1f, Float.parseFloat(value))) * 100);
        } catch (RuntimeException unreadable) {
            return 100;
        }
    }

    /** Someone who never set a brightness here starts gently: the stick LEDs are very bright. */
    static final int FIRST_BRIGHTNESS = 5;
    static void firstUse(Context context) {
        SharedPreferences p = prefs(context);
        if (!p.contains(LEVEL))
            p.edit().putInt(LEVEL, FIRST_BRIGHTNESS).apply();
    }

    static boolean rainbowDesync(Context context) {
        return prefs(context).getBoolean(DESYNC, true);
    }

    static int rainbowOffset(Context context) {
        return prefs(context).getInt(OFFSET, 50);
    }

    static void setRainbow(Context context, boolean desync, int offsetPercent) {
        prefs(context).edit().putBoolean(DESYNC, desync).putInt(OFFSET, Math.max(0, Math.min(100, offsetPercent))).apply();
    }

    /** Hue offset of the right stick in degrees for the Rainbow effect. */
    static float rainbowDegrees(boolean desync, int offsetPercent) {
        return desync ? offsetPercent * 3.6f : 0f;
    }

    static int ambientSmoothing(Context context) {
        return prefs(context).getInt(AMBIENT_SMOOTH, 35);
    }

    /** The firmware's static colours ("#AARRGGBB,#AARRGGBB"). */
    static int[] firmwareColours(Context context) {
        return parseColours(setting(context, COLOURS));
    }

    /** Colours shown on the dashboard widget: each stick's base colour. */
    static int[] colours(Context context) {
        int[] colours = new int[2];
        for (int side = 0; side < 2; side++) {
            LedConfig config = config(context, side);
            LedMix mix = LedConfig.MIX.equals(config.effect) ? RingLights.mix(context) : null;
            colours[side] = LedConfig.TILT.equals(config.effect) ? RingLights.rest(context) : mix == null ? config.colour : mix.colour();
        }
        return colours;
    }

    static String effect(Context context) {
        return config(context, 0).effect;
    }

    static int[] parseColours(String value) {
        int[] result = {0xFFFFFFFF, 0xFFFFFFFF};
        if (value == null)
            return result;
        String[] parts = value.split(",");
        for (int i = 0; i < 2; i++)
            result[i] = LedConfig.parse(parts[Math.min(i, parts.length - 1)], 0xFFFFFFFF);
        return result;
    }

    static String formatColours(int left, int right) {
        return String.format(Locale.ROOT, "#%08x,#%08x", left | 0xFF000000, right | 0xFF000000);
    }

    static String colourName(int colour) {
        for (int i = 0; i < PALETTE.length; i++)
            if ((PALETTE[i] | 0xFF000000) == (colour | 0xFF000000))
                return PALETTE_NAMES[i];
        return "#" + LedConfig.hex(colour);
    }

    /** One line for the dashboard tile. */
    static String summary(Context context) {
        if (!supported(context))
            return "No stick LEDs found";
        if (!on(context))
            return "Off · hold to turn on";
        LedConfig left = config(context, 0), right = config(context, 1);
        String l = describe(context, left), r = describe(context, right);
        return l.equals(r) ? l : l + " · " + r;
    }

    private static String describe(Context context, LedConfig config) {
        if (LedConfig.MIX.equals(config.effect))
            return RingLights.mix(context).name;
        return LedConfig.STATIC.equals(config.effect) ? colourName(config.colour) : LedConfig.label(config.effect);
    }

    // ---- Writes ---------------------------------------------------------------------------------

    static void setOn(Context context, boolean on, Fallback fallback) {
        // Remember the colours before the firmware can change its own setting.
        SharedPreferences p = prefs(context);
        if (!p.contains(LEFT))
            p.edit().putString(LEFT, config(context, 0).encode()).putString(RIGHT, config(context, 1).encode()).apply();
        put(context, ENABLED, on ? "1,1" : "0,0", fallback);
        resume(context);
        if (!RINGS && on && bothStatic(context))
            showStatic(context, fallback);
    }

    /** Static colours after switching on: write them again once the firmware has reacted. */
    private static void showStatic(Context context, Fallback fallback) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                Thread.sleep(350);
            } catch (InterruptedException stopped) {
                return;
            }
            if (!on(app) || !bothStatic(app))
                return;
            int[] c = colours(app);
            float level = brightness(app) / 100f;
            put(app, COLOURS, formatColours(c[0], c[1]), fallback);
            put(app, BRIGHTNESS, String.format(Locale.ROOT, "%.2f", level), fallback);
            try {
                RootShell.exec(LedDriver.command(LedConfig.scale(c[0], level), LedConfig.scale(c[1], level)));
            } catch (Exception noRoot) {
                // the firmware paints the colour from the settings above
            }
        }, "pockettweak-lights-on").start();
    }

    static void setBrightness(Context context, int percent, Fallback fallback) {
        int level = Math.max(0, Math.min(100, percent));
        prefs(context).edit().putInt(LEVEL, level).apply();
        if (RINGS) {
            RingLights.changed();
            return;
        }
        // The firmware's brightness is only written for static colours; effects scale themselves.
        if (bothStatic(context))
            put(context, BRIGHTNESS, String.format(Locale.ROOT, "%.2f", level / 100f), fallback);
    }

    /**
     * Applies the saved configuration: static colours go to the firmware, anything else starts
     * (or keeps) PocketTweak's effect loop.
     */
    static void apply(Context context, Fallback fallback) {
        if (RINGS) {
            if (!on(context))
                put(context, ENABLED, "1,1", fallback);
            RingLights.refresh(context);
            return;
        }
        if (bothStatic(context)) {
            LedConfig left = config(context, 0), right = config(context, 1);
            put(context, COLOURS, formatColours(left.colour, right.colour), fallback);
            put(context, BRIGHTNESS, String.format(Locale.ROOT, "%.2f", brightness(context) / 100f), fallback);
            if (!on(context))
                put(context, ENABLED, "1,1", fallback);
        }
        resume(context);
    }

    static void put(Context context, String key, String value, Fallback fallback) {
        new Thread(() -> {
            try {
                RootShell.exec("settings put system " + key + " '" + value + "'");
            } catch (Exception noRoot) {
                if (fallback != null)
                    fallback.put(key, value);
            }
        }, "pockettweak-lights-setting").start();
    }

    // ---- Effects --------------------------------------------------------------------------------

    /** Starts the chosen effects, or hands the sticks back to the firmware's static colour. */
    static void resume(Context context) {
        if (RINGS) {
            RingLights.resume(context);
            return;
        }
        Context app = context.getApplicationContext();
        synchronized (lock) {
            int mine = ++generation;
            boolean animate = Features.on(app, Features.LEDS) && !bothStatic(app) && supported(app);
            boolean wasRunning = loop != null;
            loop = null;
            if (!animate) {
                if (wasRunning)
                    new Thread(() -> restoreStatic(app), "pockettweak-lights-restore").start();
                return;
            }
            Thread thread = new Thread(() -> run(app, mine), "pockettweak-lights");
            thread.setDaemon(true);
            loop = thread;
            thread.start();
        }
    }

    static void stop() {
        RingLights.stop();
        synchronized (lock) {
            generation++;
            loop = null;
        }
    }

    /** For a reset: ends the effects and gives the firmware a static colour again. */
    static void handBack(Context context) throws InterruptedException {
        Thread last = loop;
        stop();
        if (last != null) last.join(1500);
        restoreStatic(context);
    }

    /** Set when the screen turns on: the loop rewrites every frame for a moment. */
    private static volatile long wakeUntil;

    /**
     * The firmware re-applies its saved static colour when the device wakes, which flashed that
     * colour before an effect took over again. While effects run, the saved colour is black, and
     * right after waking every frame is written straight away.
     */
    static int audioStyle(Context context) {
        return Math.max(0, Math.min(2, prefs(context).getInt("audioStyle", LedConfig.AUDIO_PULSE)));
    }

    /** Audio reactive: how strongly the lights follow the music (0–100 %; higher flashes brighter). */
    static int audioReactivity(Context context) {
        return Math.max(0, Math.min(100, prefs(context).getInt("audioReactivity", 70)));
    }

    /** Ambient: whether the screen's colour also pulses with the music. */
    static boolean ambientAudio(Context context) {
        return prefs(context).getBoolean("ambientAudio", false);
    }

    static int ambientAudioReactivity(Context context) {
        return Math.max(0, Math.min(100, prefs(context).getInt("ambientAudioReactivity", 60)));
    }

    static void wake() {
        if (RINGS)
            RingLights.wake();
        wakeUntil = System.currentTimeMillis() + 1500;
    }

    private static void run(Context context, int mine) {
        put(context, COLOURS, formatColours(0, 0), null);
        long start = System.currentTimeMillis(), lastFull = 0, lastSettings = 0, lastBattery = 0, last = start;
        String lastCommand = "";
        boolean on = true, charging = false, ambient = false;
        LedConfig left = new LedConfig(), right = new LedConfig();
        float level = 1f, offset = 0f, t = 0f;
        int battery = -1;
        float[] smooth = null;
        while (generation == mine) {
            long now = System.currentTimeMillis();
            if (now - lastSettings > 500) {
                lastSettings = now;
                on = on(context);
                left = config(context, 0);
                right = config(context, 1);
                level = brightness(context) / 100f;
                offset = rainbowDegrees(rainbowDesync(context), rainbowOffset(context));
                if (now - lastBattery > 5000 || lastBattery == 0) {
                    // The battery changes slowly; reading it is an IPC, so not every pass.
                    lastBattery = now;
                    int[] status = battery(context);
                    battery = status[0];
                    charging = status[1] == 1;
                }
                ambient = LedConfig.AMBIENT.equals(left.effect) || LedConfig.AMBIENT.equals(right.effect);
                if (LedConfig.STATIC.equals(left.effect) && LedConfig.STATIC.equals(right.effect))
                    break;
            }
            t += (now - last) / 1000f;
            last = now;
            int[] screen = null;
            if (ambient && on) {
                AmbientSource source = ambientSource;
                int[] sample = source == null ? null : source.sample();
                if (sample != null) {
                    // Exponential smoothing: responsive, but no flicker on every frame.
                    float keep = ambientSmoothing(context) / 100f * .85f;
                    if (smooth == null)
                        smooth = new float[] {LedConfig.red(sample[0]), LedConfig.green(sample[0]), LedConfig.blue(sample[0]),
                                              LedConfig.red(sample[1]), LedConfig.green(sample[1]), LedConfig.blue(sample[1])};
                    for (int i = 0; i < 6; i++) {
                        int c = sample[i / 3];
                        int channel = i % 3 == 0 ? LedConfig.red(c) : i % 3 == 1 ? LedConfig.green(c) : LedConfig.blue(c);
                        smooth[i] = smooth[i] * keep + channel * (1 - keep);
                    }
                    screen = new int[] {LedConfig.rgb(Math.round(smooth[0]), Math.round(smooth[1]), Math.round(smooth[2])),
                                        LedConfig.rgb(Math.round(smooth[3]), Math.round(smooth[4]), Math.round(smooth[5]))};
                }
            }
            boolean ambientMusic = ambient && ambientAudio(context);
            boolean music = on && (LedConfig.MUSIC.equals(left.effect) || LedConfig.MUSIC.equals(right.effect) || ambientMusic);
            float[] levels = music ? AudioLevel.sample(context, 100) : null;
            if (!music)
                AudioLevel.release();
            LedConfig.Audio audio = new LedConfig.Audio();
            audio.levels = levels;
            audio.style = audioStyle(context);
            audio.musicReact = audioReactivity(context) / 100f;
            audio.ambientReact = ambientMusic ? ambientAudioReactivity(context) / 100f : -1f;
            int l = on ? left.frame(t, 0, offset, battery, charging, screen, audio) : 0;
            int r = on ? right.frame(t, 1, offset, battery, charging, screen, audio) : 0;
            String command = LedDriver.command(LedConfig.scale(l, level), LedConfig.scale(r, level));
            boolean waking = now < wakeUntil;
            boolean full = waking || now - lastFull > 2000;
            if (full || !command.equals(lastCommand)) {
                try {
                    RootShell.exec(command);
                } catch (Exception noRoot) {
                    return;
                }
                lastCommand = command;
                if (full)
                    lastFull = now;
            }
            // Each frame is a root shell write, so animate at ~15 fps (plenty for LEDs) and idle
            // slowly when nothing moves: off, or battery colours that aren't blinking.
            boolean slow = !on || (isSlow(left.effect) && isSlow(right.effect));
            boolean blinking = on && (LedConfig.BATTERY.equals(left.effect) || LedConfig.BATTERY.equals(right.effect))
                    && !charging && battery >= 0 && battery < Math.max(left.blinkBelow, right.blinkBelow);
            try {
                Thread.sleep(waking ? 40 : !on ? 1000 : slow ? (blinking ? 200 : 1000) : ambient || music ? 50 : 66);
            } catch (InterruptedException stopped) {
                return;
            }
        }
        AudioLevel.release();
    }

    private static boolean isSlow(String effect) {
        return LedConfig.STATIC.equals(effect) || LedConfig.BATTERY.equals(effect);
    }

    private static void restoreStatic(Context context) {
        try {
            boolean on = on(context);
            int[] c = colours(context);
            float level = brightness(context) / 100f;
            // Back to a static colour: the firmware keeps it (and shows it on wake) again.
            put(context, COLOURS, formatColours(c[0], c[1]), null);
            RootShell.exec(on ? LedDriver.command(LedConfig.scale(c[0], level), LedConfig.scale(c[1], level))
                              : LedDriver.command(0, 0));
        } catch (Exception ignored) {
            // the firmware repaints its colour on its own
        }
    }

    /** {percent or -1, 1 when charging}. */
    static int[] battery(Context context) {
        try {
            Intent status = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (status == null)
                return new int[] {-1, 0};
            int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int state = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            boolean charging = state == BatteryManager.BATTERY_STATUS_CHARGING;
            return new int[] {level < 0 || scale <= 0 ? -1 : level * 100 / scale, charging ? 1 : 0};
        } catch (RuntimeException unavailable) {
            return new int[] {-1, 0};
        }
    }

    /** The sn3112 driver's text format: "zone-R:G:B:255" per stick; zone 1 lights the whole ring. */
    static final class LedDriver {
        private LedDriver() {}

        static String command(int left, int right) {
            return part(left, 'l') + "; " + part(right, 'r');
        }

        private static String part(int c, char side) {
            return "echo 1-" + LedConfig.red(c) + ":" + LedConfig.green(c) + ":" + LedConfig.blue(c)
                    + ":255 > /sys/class/sn3112" + side + "/led/brightness";
        }
    }
}
