package dev.nova.deck;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One stick's LED effect and its settings, plus the pure colour maths for every effect (no
 * Android classes, so it is unit-tested). Stored as a compact "key=value;…" string.
 */
final class LedConfig {
    static final String STATIC = "static", BREATHE = "breathe", PULSE = "pulse", CYCLE = "cycle",
                        RAINBOW = "rainbow", BATTERY = "battery", AMBIENT = "ambient", MUSIC = "music",
                        TILT = "tilt", MIX = "mix", COMET = "comet";
    static final String[] EFFECTS = {STATIC, BREATHE, PULSE, CYCLE, RAINBOW, BATTERY, AMBIENT, MUSIC, TILT, MIX, COMET};
    static final String[] LABELS = {"Static", "Breathe", "Pulse", "Colour cycle", "Rainbow", "Battery", "Ambient", "Audio reactive", "Tilt", "LED Lab", "Comet"};
    /** Comet: in all colours instead of its own. */
    boolean wheel;
    /** Audio reactive styles: brightness follows the beat, bass/treble split, or a spectrum colour. */
    static final int AUDIO_PULSE = 0, AUDIO_SPLIT = 1, AUDIO_SPECTRUM = 2;
    static final String[] AUDIO_STYLES = {"Pulse", "Bass | Treble", "Spectrum"};

    String effect = STATIC;
    int colour = 0xFFFFFFFF;
    /** Effect speed in percent (100 = normal). */
    int speed = 100;
    /** Colour cycle: the colours it moves through, and how much of each step is a fade (0-100). */
    List<Integer> cycle = new ArrayList<>(List.of(0xFFFF0000, 0xFF00FF20, 0xFF0030FF));
    int gradient = 60;
    /** Battery: colours and thresholds. */
    int batteryNormal = 0xFF00E040, batteryLow = 0xFFFF1000, batteryCharging = 0xFFFF7A00;
    int lowBelow = 20, blinkBelow = 10;

    static String label(String effect) {
        for (int i = 0; i < EFFECTS.length; i++)
            if (EFFECTS[i].equals(effect))
                return LABELS[i];
        return LABELS[0];
    }

    static boolean known(String effect) {
        for (String e : EFFECTS)
            if (e.equals(effect))
                return true;
        return false;
    }

    LedConfig copy() {
        return decode(encode());
    }

    String encode() {
        StringBuilder c = new StringBuilder();
        for (int value : cycle) {
            if (c.length() > 0)
                c.append(',');
            c.append(hex(value));
        }
        return "effect=" + effect + ";colour=" + hex(colour) + ";speed=" + speed + ";cycle=" + c
                + ";gradient=" + gradient + ";bNormal=" + hex(batteryNormal) + ";bLow=" + hex(batteryLow)
                + ";bCharging=" + hex(batteryCharging) + ";lowBelow=" + lowBelow + ";blinkBelow=" + blinkBelow + ";wheel=" + (wheel ? 1 : 0);
    }

    static LedConfig decode(String text) {
        LedConfig config = new LedConfig();
        if (text == null || text.isEmpty())
            return config;
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0)
                continue;
            String key = part.substring(0, eq), value = part.substring(eq + 1);
            try {
                switch (key) {
                    case "effect": if (known(value)) config.effect = value; break;
                    case "colour": config.colour = parse(value, config.colour); break;
                    case "speed": config.speed = clamp(Integer.parseInt(value), 25, 300); break;
                    case "cycle": {
                        List<Integer> colours = new ArrayList<>();
                        for (String one : value.split(","))
                            if (!one.isEmpty())
                                colours.add(parse(one, 0xFFFFFFFF));
                        if (!colours.isEmpty())
                            config.cycle = colours;
                        break;
                    }
                    case "gradient": config.gradient = clamp(Integer.parseInt(value), 0, 100); break;
                    case "bNormal": config.batteryNormal = parse(value, config.batteryNormal); break;
                    case "bLow": config.batteryLow = parse(value, config.batteryLow); break;
                    case "bCharging": config.batteryCharging = parse(value, config.batteryCharging); break;
                    case "wheel": config.wheel = "1".equals(value); break;
                    case "lowBelow": config.lowBelow = clamp(Integer.parseInt(value), 5, 60); break;
                    case "blinkBelow": config.blinkBelow = clamp(Integer.parseInt(value), 0, 50); break;
                    default: break;
                }
            } catch (RuntimeException ignored) {
                // keep the default for a malformed value
            }
        }
        return config;
    }

    static String hex(int colour) {
        return String.format(Locale.ROOT, "%06X", colour & 0xFFFFFF);
    }

    static int parse(String text, int fallback) {
        if (text == null)
            return fallback;
        String hex = text.trim();
        if (hex.startsWith("#"))
            hex = hex.substring(1);
        if (hex.length() == 8)
            hex = hex.substring(2);
        if (hex.length() == 3)
            hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
        if (hex.length() != 6 || !hex.matches("[0-9a-fA-F]{6}"))
            return fallback;
        return 0xFF000000 | Integer.parseInt(hex, 16);
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /**
     * This stick's colour at time t (seconds). side 0 = left, 1 = right; rainbowOffset is the
     * right stick's hue offset in degrees (0 keeps both sticks in step). ambient may be null.
     */
    int frame(float t, int side, float rainbowOffset, int battery, boolean charging, int[] ambient) {
        return frame(t, side, rainbowOffset, battery, charging, ambient, -1f);
    }

    /** @param audio playback loudness 0–1 for the Music effect, or -1 when unknown */
    int frame(float t, int side, float rainbowOffset, int battery, boolean charging, int[] ambient, float audio) {
        Audio input = new Audio();
        input.levels = audio < 0 ? null : new float[] {audio, audio, audio};
        input.musicReact = 1f;
        return frame(t, side, rainbowOffset, battery, charging, ambient, input);
    }

    /** What the music is doing and how strongly each effect should follow it. */
    static final class Audio {
        /** {level, bass, treble} 0–1, or null when unknown. */
        float[] levels;
        int style = AUDIO_PULSE;
        /** Reactivity 0–1 for the Audio reactive effect. */
        float musicReact = .7f;
        /** Reactivity 0–1 for Ambient's "Pulse with music", or -1 when that's off. */
        float ambientReact = -1f;
    }

    /** Louder at higher reactivity, so beats reach full brightness more often. */
    static float boost(float level, float reactivity) {
        return clamp(clamp(level) * (.6f + 1.6f * clamp(reactivity)));
    }

    /** How dim the quiet parts get: barely at low reactivity, almost dark at the top. */
    static float floor(float reactivity) {
        return .8f - .76f * clamp(reactivity);
    }

    /**
     * Brightness follows the level (already boosted); above 60 % reactivity the loudest hits
     * also flash brighter, toward white.
     */
    static int pulse(int colour, float level, float reactivity) {
        float low = floor(reactivity);
        int lit = scale(colour, low + (1f - low) * level);
        float overdrive = reactivity <= .6f ? 0f : (reactivity - .6f) / .4f * Math.max(0f, level - .7f) / .3f * .35f;
        return overdrive <= 0f ? lit : blend(lit, 0xFFFFFFFF, Math.min(.35f, overdrive));
    }

    int frame(float t, int side, float rainbowOffset, int battery, boolean charging, int[] ambient, Audio audio) {
        float s = speed / 100f;
        float[] levels = audio == null ? null : audio.levels;
        switch (effect) {
            case MUSIC: {
                if (levels == null)
                    return scale(cycleColour(t * s * .5f + side * .15f, cycle, gradient), .25f);
                float react = audio.musicReact;
                float level = boost(levels[0], react), band = boost(side == 0 ? levels[1] : levels[2], react);
                switch (audio.style) {
                    case AUDIO_SPLIT: {
                        // Left stick: the bass; right stick: the treble. Louder moves along your colours.
                        int steps = cycle == null ? 1 : Math.max(1, cycle.size() - 1);
                        int base = cycleColour(band * steps * .999f, cycle, 100);
                        return pulse(base, band, react);
                    }
                    case AUDIO_SPECTRUM:
                        // Both sticks: deep blue when quiet, through green and yellow to red on the hits.
                        return pulse(hue(240f - 240f * level), level, react);
                    default: {
                        // Both sticks together, like smart lights: your colours drift at the speed
                        // set and the brightness flashes with every beat.
                        int base = cycleColour(t * s * .5f, cycle, gradient);
                        return pulse(base, level, react);
                    }
                }
            }
            case BREATHE: {
                float k = .06f + .94f * (.5f - .5f * (float) Math.cos(2 * Math.PI * t * s / 3.5));
                return scale(colour, k);
            }
            case PULSE: {
                float p = ((t * s) % 1.4f) / 1.4f;
                float k = p < .18f ? (float) Math.sin(Math.PI * p / .18f) : .05f;
                return scale(colour, Math.max(.05f, k));
            }
            case CYCLE:
                return cycleColour(t * s, cycle, gradient);
            case RAINBOW:
                return hue(t * s * 50f + (side == 1 ? rainbowOffset : 0f));
            case BATTERY:
                return batteryColour(t, battery, charging);
            case AMBIENT: {
                int base = ambient == null ? scale(colour, .15f) : ambient[Math.min(side, ambient.length - 1)];
                // "Pulse with music": the screen's colour, with the music setting its brightness.
                if (ambient == null || levels == null || audio.ambientReact < 0)
                    return base;
                return pulse(base, boost(levels[0], audio.ambientReact), audio.ambientReact);
            }
            default:
                return colour;
        }
    }

    /** Charging: charging colour. Below blinkBelow: low colour, blinking. Below lowBelow: low colour. Else normal. */
    int batteryColour(float t, int battery, boolean charging) {
        if (charging)
            return batteryCharging;
        if (battery >= 0 && battery < blinkBelow)
            return ((int) (t * 2.5f)) % 2 == 0 ? batteryLow : 0xFF000000;
        if (battery >= 0 && battery <= lowBelow)
            return batteryLow;
        return batteryNormal;
    }

    /**
     * Colour cycle: each colour holds for one second (at 100% speed); the last gradient% of
     * that second fades into the next colour (0 = hard switch, 100 = continuous blend).
     */
    static int cycleColour(float t, List<Integer> colours, int gradient) {
        if (colours == null || colours.isEmpty())
            return 0xFFFFFFFF;
        int n = colours.size();
        if (n == 1)
            return colours.get(0);
        float position = Math.max(0f, t) % n;
        int index = (int) position;
        float within = position - index;
        float fade = Math.max(0, Math.min(100, gradient)) / 100f;
        int from = colours.get(index), to = colours.get((index + 1) % n);
        if (fade <= 0f || within < 1f - fade)
            return from;
        float k = (within - (1f - fade)) / fade;
        return blend(from, to, k);
    }

    static int blend(int a, int b, float k) {
        k = Math.max(0f, Math.min(1f, k));
        return rgb(Math.round(red(a) + (red(b) - red(a)) * k), Math.round(green(a) + (green(b) - green(a)) * k),
                Math.round(blue(a) + (blue(b) - blue(a)) * k));
    }

    static int hue(float h) {
        h = ((h % 360f) + 360f) % 360f;
        float x = 1f - Math.abs((h / 60f) % 2f - 1f);
        float r, g, b;
        if (h < 60) { r = 1; g = x; b = 0; }
        else if (h < 120) { r = x; g = 1; b = 0; }
        else if (h < 180) { r = 0; g = 1; b = x; }
        else if (h < 240) { r = 0; g = x; b = 1; }
        else if (h < 300) { r = x; g = 0; b = 1; }
        else { r = 1; g = 0; b = x; }
        return rgb(Math.round(r * 255), Math.round(g * 255), Math.round(b * 255));
    }

    static int scale(int colour, float k) {
        k = Math.max(0f, Math.min(1f, k));
        return rgb(Math.round(red(colour) * k), Math.round(green(colour) * k), Math.round(blue(colour) * k));
    }

    static int red(int c) { return (c >> 16) & 0xFF; }
    static int green(int c) { return (c >> 8) & 0xFF; }
    static int blue(int c) { return c & 0xFF; }
    static int rgb(int r, int g, int b) {
        return 0xFF000000 | (Math.max(0, Math.min(255, r)) << 16) | (Math.max(0, Math.min(255, g)) << 8) | Math.max(0, Math.min(255, b));
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
