package dev.nova.deck;

import java.util.ArrayList;
import java.util.List;

/**
 * One layer of an LED Lab mix. Effects like Tilt or Comet are see-through where they don't shine,
 * so the layers below show. Spotlight and Music pulse have no colour of their own: they set how
 * bright everything below them is. Pure maths, no Android.
 */
final class LedLayer {
    static final int STATIC = 0, CYCLE = 1, RAINBOW = 2, BREATHE = 3, PULSE = 4, COMET = 5, SCREEN = 6, BATTERY = 7, TILT = 8, SPOTLIGHT = 9, MUSIC = 10;
    static final String[] NAMES = {"Static", "Colour cycle", "Rainbow", "Breathe", "Pulse", "Comet", "Ambient", "Battery", "Tilt", "Spotlight", "Music pulse"};
    /** Where the colour comes from: its own, a rainbow, the screen, or the opposite of what is below. */
    static final int OWN = 0, WHEEL = 1, AMBIENT = 2, OPPOSITE = 3;
    static final int BOTH = 0, LEFT = 1, RIGHT = 2;

    int effect = STATIC;
    boolean on = true;
    /** Adds its light to the layers below instead of covering them. */
    boolean add;
    int opacity = 100, sides = BOTH;
    int colour = 0xFFFF0000, paint = OWN;
    List<Integer> cycle = new ArrayList<>(List.of(0xFFFF0000, 0xFF00FF20, 0xFF0030FF));
    int gradient = 60, speed = 100, spread = 100, width = 45, reactivity = 60;

    static LedLayer of(int effect) {
        LedLayer layer = new LedLayer();
        layer.effect = effect;
        if (effect == STATIC) layer.colour = 0xFF0030FF;
        return layer;
    }

    String encode() {
        StringBuilder colours = new StringBuilder();
        for (int value : cycle) colours.append(colours.length() == 0 ? "" : ",").append(LedConfig.hex(value));
        return "effect=" + effect + ";on=" + (on ? 1 : 0) + ";add=" + (add ? 1 : 0) + ";opacity=" + opacity + ";sides=" + sides
                + ";colour=" + LedConfig.hex(colour) + ";paint=" + paint + ";cycle=" + colours + ";gradient=" + gradient + ";speed=" + speed
                + ";spread=" + spread + ";width=" + width + ";react=" + reactivity;
    }

    static LedLayer decode(String text) {
        LedLayer layer = new LedLayer();
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String value = part.substring(eq + 1);
            try {
                switch (part.substring(0, eq)) {
                    case "effect": layer.effect = within(value, 0, NAMES.length - 1); break;
                    case "on": layer.on = !"0".equals(value); break;
                    case "add": layer.add = "1".equals(value); break;
                    case "opacity": layer.opacity = within(value, 0, 100); break;
                    case "sides": layer.sides = within(value, 0, 2); break;
                    case "colour": layer.colour = LedConfig.parse(value, layer.colour); break;
                    case "paint": layer.paint = within(value, 0, OPPOSITE); break;
                    case "cycle": {
                        List<Integer> colours = new ArrayList<>();
                        for (String one : value.split(",")) if (!one.isEmpty() && colours.size() < 8) colours.add(LedConfig.parse(one, 0xFFFFFFFF));
                        if (!colours.isEmpty()) layer.cycle = colours;
                        break;
                    }
                    case "gradient": layer.gradient = within(value, 0, 100); break;
                    case "speed": layer.speed = within(value, 25, 300); break;
                    case "spread": layer.spread = within(value, 0, 100); break;
                    case "width": layer.width = within(value, 0, 100); break;
                    case "react": layer.reactivity = within(value, 0, 100); break;
                    default: break;
                }
            } catch (RuntimeException damaged) { /* keeps the default */ }
        }
        return layer;
    }

    private static int within(String value, int low, int high) {
        return Math.max(low, Math.min(high, Integer.parseInt(value)));
    }

    String name() { return NAMES[effect]; }

    /** Effects that shine in a colour which can be chosen. */
    boolean painted() { return effect == BREATHE || effect == PULSE || effect == COMET || effect == TILT; }
    boolean usesScreen() { return on && (effect == SCREEN || painted() && paint == AMBIENT); }
    boolean usesTilt() { return on && (effect == TILT || effect == SPOTLIGHT); }
    boolean animated() {
        return on && (effect == CYCLE && cycle.size() > 1 || effect == RAINBOW || effect == BREATHE || effect == PULSE || effect == COMET || effect == MUSIC || usesScreen());
    }
    boolean reaches(int side) { return sides == BOTH || sides == side + 1; }

    /** Brightness of a light that runs around the ring and drags a tail. around is 0-1, clockwise. */
    static float comet(float t, float around) {
        float behind = (((t * .6f - around) % 1f) + 1f) % 1f, tail = Math.max(0, 1 - behind / .8f);
        return tail * tail;
    }

    static float breathe(float t) { return .5f - .5f * (float) Math.cos(2 * Math.PI * t / 3.5); }

    static float pulse(float t) {
        float p = (t % 1.4f) / 1.4f;
        return p < .18f ? (float) Math.sin(Math.PI * p / .18f) : 0;
    }

    /** This layer laid over what is below. place is where the LED sits in degrees; x and y are its stick. */
    int over(int below, int side, float place, float x, float y, LedMix.Now now) {
        if (!on || !reaches(side)) return below;
        float t = now.time * speed / 100f, around = ((place % 360) + 360) % 360 / 360f, solid = opacity / 100f;
        switch (effect) {
            case SPOTLIGHT: {
                float light = .08f + .92f * RingLights.share(x, y, place, width / 100f, now.softness);
                return LedConfig.scale(below, 1 - solid * (1 - light));
            }
            case MUSIC: {
                float react = reactivity / 100f;
                return LedConfig.blend(below, LedConfig.pulse(below, now.levels == null ? 0 : LedConfig.boost(now.levels[0], react), react), solid);
            }
            default: break;
        }
        int shine;
        float light = 1;
        switch (effect) {
            // Minus: the colours travel clockwise, like the comet.
            case CYCLE: shine = LedConfig.cycleColour(turn(t - around * cycle.size() * spread / 100f, cycle.size()), cycle, gradient); break;
            case RAINBOW: shine = LedConfig.hue(t * 50f - around * 360f * spread / 100f); break;
            case SCREEN: shine = now.screen == null ? 0xFF000000 : now.screen[side]; if (now.screen == null) light = 0; break;
            case BATTERY: shine = new LedConfig().batteryColour(now.time, now.battery, now.charging); break;
            case STATIC: shine = colour; break;
            default:
                shine = painted(below, side, around, t, now);
                light = effect == BREATHE ? breathe(t) : effect == PULSE ? pulse(t) : effect == COMET ? comet(t, around)
                        : RingLights.share(x, y, place, width / 100f, now.softness);
        }
        if (add) {
            int more = LedConfig.scale(shine, light * solid);
            return LedConfig.rgb(LedConfig.red(below) + LedConfig.red(more), LedConfig.green(below) + LedConfig.green(more), LedConfig.blue(below) + LedConfig.blue(more));
        }
        // Light mixes by its square, so the share is squared too: over black this is plain brightness.
        float cover = light * solid;
        return RingLights.mixLight(below, shine, effect == TILT ? cover : cover * cover);
    }

    private int painted(int below, int side, float around, float t, LedMix.Now now) {
        switch (paint) {
            case WHEEL: return LedConfig.hue(t * 50f - around * 360f);
            case OPPOSITE: return LedMix.opposite(below);
            case AMBIENT: {
                if (now.screen == null) return colour;
                if (effect != TILT) return now.screen[side];
                // Tilting borrows the other half of the screen; when both halves look alike, the opposite.
                int other = now.screen[1 - side];
                int apart = Math.abs(LedConfig.red(other) - LedConfig.red(below)) + Math.abs(LedConfig.green(other) - LedConfig.green(below)) + Math.abs(LedConfig.blue(other) - LedConfig.blue(below));
                return apart < 120 ? LedMix.opposite(below) : other;
            }
            default: return colour;
        }
    }

    private static float turn(float value, float by) {
        float rest = value % by;
        return rest < 0 ? rest + by : rest;
    }
}
