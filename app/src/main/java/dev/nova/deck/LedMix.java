package dev.nova.deck;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A named stack of layers from the LED Lab, bottom layer first. Pure maths, no Android. */
final class LedMix {
    static final int MOST = 12, LAYERS = 8;

    String name = "Mix";
    final List<LedLayer> layers = new ArrayList<>();

    /** What is going on right now. */
    static final class Now {
        float time;
        int battery = -1;
        boolean charging;
        /** Screen colours {left, right}, or null. */
        int[] screen;
        /** {level, bass, treble} 0-1, or null when nothing plays. */
        float[] levels;
        /** width: of the Tilt effect; layers have their own. */
        float width = .45f, softness = .3f;
    }

    static LedMix of(String name, LedLayer... layers) {
        LedMix mix = new LedMix();
        mix.name = clean(name);
        mix.layers.addAll(List.of(layers));
        return mix;
    }

    String encode() {
        StringBuilder text = new StringBuilder("name=").append(URLEncoder.encode(name, StandardCharsets.UTF_8));
        for (LedLayer layer : layers) text.append('|').append(layer.encode());
        return text.toString();
    }

    static LedMix decode(String text) {
        String[] parts = text.split("\\|");
        LedMix mix = new LedMix();
        for (String part : parts[0].split(";"))
            if (part.startsWith("name=")) try { mix.name = clean(URLDecoder.decode(part.substring(5), StandardCharsets.UTF_8)); } catch (RuntimeException damaged) { /* keeps the default */ }
        for (int i = 1; i < parts.length && mix.layers.size() < LAYERS; i++) if (!parts[i].isEmpty()) mix.layers.add(LedLayer.decode(parts[i]));
        if (parts.length == 1 && parts[0].contains("source=")) fromTest(mix, parts[0]);
        return mix;
    }

    /** Mixes from the first test build had four fixed parts; they become layers. */
    private static void fromTest(LedMix mix, String text) {
        Map<String, String> old = new HashMap<>();
        for (String part : text.split(";")) { int eq = part.indexOf('='); if (eq > 0) old.put(part.substring(0, eq), part.substring(eq + 1)); }
        String shared = "cycle=" + old.getOrDefault("cycle", "") + ";gradient=" + old.getOrDefault("gradient", "") + ";speed=" + old.getOrDefault("speed", "")
                + ";spread=" + old.getOrDefault("spread", "") + ";width=" + old.getOrDefault("width", "") + ";react=" + old.getOrDefault("react", "");
        int source = number(old.get("source")), move = number(old.get("move")), tilt = number(old.get("tilt"));
        int[] effects = {LedLayer.STATIC, LedLayer.CYCLE, LedLayer.RAINBOW, LedLayer.SCREEN, LedLayer.BATTERY}, moves = {0, LedLayer.COMET, LedLayer.BREATHE, LedLayer.PULSE};
        int effect = move == 0 ? effects[Math.min(4, source)] : moves[Math.min(3, move)], paint = source == 2 ? LedLayer.WHEEL : source == 3 ? LedLayer.AMBIENT : LedLayer.OWN;
        mix.layers.add(LedLayer.decode(shared + ";effect=" + effect + ";paint=" + paint + ";colour=" + old.getOrDefault("colour", "")));
        if (tilt > 0) mix.layers.add(LedLayer.decode(shared + ";effect=" + (tilt == 4 ? LedLayer.SPOTLIGHT : LedLayer.TILT)
                + ";paint=" + (tilt == 2 ? LedLayer.AMBIENT : tilt == 3 ? LedLayer.OPPOSITE : LedLayer.OWN) + ";colour=" + old.getOrDefault("tiltColour", "")));
        if ("1".equals(old.get("music"))) mix.layers.add(LedLayer.decode(shared + ";effect=" + LedLayer.MUSIC));
    }

    private static int number(String text) {
        try { return Math.max(0, Integer.parseInt(text)); } catch (RuntimeException none) { return 0; }
    }

    static String clean(String name) {
        String text = name == null ? "" : name.replaceAll("\\s+", " ").trim();
        if (text.equals("Screen party")) return "Ambient/Reactive";
        return text.isEmpty() ? "Mix" : text.length() > 20 ? text.substring(0, 20).trim() : text;
    }

    static String encodeAll(List<LedMix> mixes) {
        StringBuilder text = new StringBuilder();
        for (LedMix mix : mixes) text.append(text.length() == 0 ? "" : "\n").append(mix.encode());
        return text.toString();
    }

    static List<LedMix> decodeAll(String text) {
        List<LedMix> mixes = new ArrayList<>();
        if (text != null) for (String line : text.split("\n")) if (!line.isEmpty() && mixes.size() < MOST) mixes.add(decode(line));
        return mixes;
    }

    /** An empty Lab: plain white, no name yet. */
    static LedMix blank() {
        LedLayer white = LedLayer.of(LedLayer.STATIC);
        white.colour = 0xFFFFFFFF;
        return of(UNNAMED, white);
    }
    static final String UNNAMED = "Unsaved";

    /** Examples that are saved from the start. */
    static List<LedMix> starters() {
        LedLayer other = LedLayer.of(LedLayer.TILT), white = LedLayer.of(LedLayer.COMET), slow = LedLayer.of(LedLayer.CYCLE), opposite = LedLayer.of(LedLayer.TILT), deep = LedLayer.of(LedLayer.STATIC), ember = LedLayer.of(LedLayer.BREATHE);
        other.paint = LedLayer.AMBIENT;
        white.colour = 0xFFFFFFFF;
        white.speed = 130;
        slow.cycle = new ArrayList<>(List.of(0xFF8000FF, 0xFF0030FF, 0xFF00FFE0));
        slow.gradient = 100;
        slow.spread = 40;
        slow.speed = 50;
        opposite.paint = LedLayer.OPPOSITE;
        deep.colour = 0xFF300000;
        ember.colour = 0xFFFF5000;
        List<LedMix> mixes = new ArrayList<>();
        mixes.add(of("Ambient/Reactive", LedLayer.of(LedLayer.SCREEN), other, LedLayer.of(LedLayer.MUSIC)));
        mixes.add(of("Rainbow comet", LedLayer.of(LedLayer.RAINBOW), white, opposite));
        mixes.add(of("Spotlight", slow, LedLayer.of(LedLayer.SPOTLIGHT)));
        mixes.add(of("Campfire", deep, ember, LedLayer.of(LedLayer.MUSIC)));
        return mixes;
    }

    boolean animated() { for (LedLayer layer : layers) if (layer.animated()) return true; return false; }
    boolean usesScreen() { for (LedLayer layer : layers) if (layer.usesScreen()) return true; return false; }
    boolean usesTilt() { for (LedLayer layer : layers) if (layer.usesTilt()) return true; return false; }
    boolean uses(int effect) { for (LedLayer layer : layers) if (layer.on && layer.effect == effect) return true; return false; }

    /** The first colour in the stack, for the dashboard's small picture. */
    int colour() {
        for (LedLayer layer : layers) if (layer.on && layer.effect != LedLayer.SPOTLIGHT && layer.effect != LedLayer.MUSIC) return layer.effect == LedLayer.CYCLE ? layer.cycle.get(0) : layer.colour;
        return 0xFFFFFFFF;
    }

    /** One LED through the whole stack. */
    int led(int side, float place, float x, float y, Now now) {
        int colour = 0xFF000000;
        for (LedLayer layer : layers) colour = layer.over(colour, side, place, x, y, now);
        return colour;
    }

    /** The colour across the wheel, just as bright. Grey has no opposite: light turns dark, dark turns white. */
    static int opposite(int colour) {
        int r = LedConfig.red(colour), g = LedConfig.green(colour), b = LedConfig.blue(colour);
        int high = Math.max(r, Math.max(g, b)), low = Math.min(r, Math.min(g, b));
        if (high - low < 24) return high > 100 ? 0xFF000000 : 0xFFFFFFFF;
        return LedConfig.rgb(high + low - r, high + low - g, high + low - b);
    }
}
