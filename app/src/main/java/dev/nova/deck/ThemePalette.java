package dev.nova.deck;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A colour theme. Five colours are chosen (background, cards, text, active and accent); every
 * other shade the interface uses is derived from them so custom themes stay consistent.
 * Pure Java so it can be unit tested and stored without Android classes.
 */
final class ThemePalette {
    static final String DEFAULT_ID = "nothing";
    /** Visual families: plain colour themes, frosted Liquid Glass, and the text-mode ASCII look. */
    static final String STYLE_STANDARD = "standard", STYLE_GLASS = "glass", STYLE_ASCII = "ascii",
                        STYLE_FROST = "frost";

    /** Liquid Glass and Frosted Glass: always see-through, pill sliders, glass edges. */
    static boolean glassFamily(String style) {
        return STYLE_GLASS.equals(style) || STYLE_FROST.equals(style);
    }
    static final int ROLE_BACKGROUND = 0, ROLE_SURFACE = 1, ROLE_TEXT = 2, ROLE_ACTIVE = 3,
                     ROLE_ACCENT = 4;
    static final String[] ROLE_LABELS = {"Background", "Cards", "Text and icons",
            "Active controls", "Accent"};
    static final String[] ROLE_HINTS = {"Behind everything", "Tiles, slider cards and panels",
            "Labels, readings and line icons", "Switched-on tiles and lit slider dots",
            "Brand dot, FPS, warnings and the controller focus ring"};

    final String id, name, style;
    final boolean builtIn;
    final int background, surface, text, active, accent;
    /** Built-in only: active tiles take these colours in turn (e.g. the Super EU buttons). */
    int[] rainbow;
    ThemePalette rainbow(int... colours) {
        rainbow = colours;
        return this;
    }

    boolean hasRainbow() {
        return rainbow != null && rainbow.length > 0;
    }

    /** The i-th rainbow colour (wrapping), or fallback when the theme has none. */
    int rainbowAt(int index, int fallback) {
        return hasRainbow() ? rainbow[Math.floorMod(index, rainbow.length)] : fallback;
    }

    /**
     * The i-th rainbow colour made readable as text or line art on the cards: shifted toward the
     * text colour until it has at least 3:1 contrast (the yellow button darkens to mustard).
     */
    int rainbowInk(int index, int fallback) {
        if (!hasRainbow())
            return fallback;
        int colour = rainbowAt(index, fallback);
        for (float amount = 0f; amount <= 1f; amount += .08f) {
            int candidate = blend(colour, text, amount);
            if (contrast(candidate, surface) >= 3.0)
                return candidate;
        }
        return text;
    }

    /**
     * The i-th rainbow colour for big lettering (the PocketTweak title): the real button colour,
     * only darkened as much as needed to stand off the background, keeping it golden rather than
     * muddy (the yellow ends up a little deeper, not brown).
     */
    int rainbowLogo(int index, int fallback) {
        if (!hasRainbow())
            return fallback;
        int colour = rainbowAt(index, fallback);
        for (float k = 1f; k >= .7f; k -= .05f) {
            int candidate = 0xff000000 | (Math.round(((colour >> 16) & 0xff) * k) << 16)
                    | (Math.round(((colour >> 8) & 0xff) * k) << 8) | Math.round((colour & 0xff) * k);
            if (contrast(candidate, background) >= 1.55 || k <= .72f)
                return candidate;
        }
        return colour;
    }

    static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + .05) / (Math.min(la, lb) + .05);
    }
    /** Variants share one tile in theme pickers (Super US / EU): the variant's base id, or null. */
    String variantOf;
    String variantLabel;
    ThemePalette variant(String base, String label) {
        variantOf = base;
        variantLabel = label;
        return this;
    }
    final int elevated, raised, outline, divider, muted, dim, onActive, onActiveMuted, accentText;

    private ThemePalette(String id, String name, boolean builtIn, int background, int surface,
            int text, int active, int accent, int elevated, int raised, int outline, int divider,
            int muted, int dim, int onActive, int onActiveMuted, int accentText) {
        this(id, name, builtIn, STYLE_STANDARD, background, surface, text, active, accent, elevated,
                raised, outline, divider, muted, dim, onActive, onActiveMuted, accentText);
    }

    private ThemePalette(String id, String name, boolean builtIn, String style, int background,
            int surface, int text, int active, int accent, int elevated, int raised, int outline,
            int divider, int muted, int dim, int onActive, int onActiveMuted, int accentText) {
        this.id = id;
        this.name = name;
        this.builtIn = builtIn;
        this.style = normalizeStyle(style);
        this.background = opaque(background);
        this.surface = opaque(surface);
        this.text = opaque(text);
        this.active = opaque(active);
        this.accent = opaque(accent);
        this.elevated = opaque(elevated);
        this.raised = opaque(raised);
        this.outline = opaque(outline);
        this.divider = opaque(divider);
        this.muted = opaque(muted);
        this.dim = opaque(dim);
        this.onActive = opaque(onActive);
        this.onActiveMuted = opaque(onActiveMuted);
        this.accentText = opaque(accentText);
    }

    static String normalizeStyle(String value) {
        return STYLE_GLASS.equals(value) || STYLE_ASCII.equals(value) || STYLE_FROST.equals(value)
                ? value : STYLE_STANDARD;
    }

    /** Builds a palette from its five chosen colours. */
    static ThemePalette derive(String id, String name, boolean builtIn, int background,
            int surface, int text, int active, int accent) {
        return derive(id, name, builtIn, STYLE_STANDARD, background, surface, text, active, accent);
    }

    static ThemePalette derive(String id, String name, boolean builtIn, String style,
            int background, int surface, int text, int active, int accent) {
        int onActive = luminance(active) > .45 ? 0xff000000 : 0xffffffff;
        boolean light = isLight(background);
        int accentText = blend(accent, light ? 0xff000000 : 0xffffffff, light ? .12f : .22f);
        return new ThemePalette(id, name, builtIn, style, background, surface, text, active, accent,
                blend(surface, text, .035f), blend(surface, text, .0873f),
                blend(surface, text, .1528f), blend(background, text, .149f),
                blend(background, text, .604f), blend(background, text, .369f), onActive,
                blend(onActive, active, .333f), accentText);
    }

    /** Same colours under a different identity, for duplicating and renaming. */
    ThemePalette copy(String newId, String newName) {
        return derive(newId, newName, false, style, background, surface, text, active, accent);
    }

    /** Returns a custom copy with one chosen colour replaced. */
    ThemePalette withRole(int role, int color) {
        int[] colors = roles();
        colors[role] = opaque(color);
        return derive(id, name, false, style, colors[0], colors[1], colors[2], colors[3], colors[4]);
    }

    ThemePalette withName(String newName) {
        return derive(id, cleanName(newName, name), false, style, background, surface, text, active,
                accent);
    }

    int[] roles() {
        return new int[] {background, surface, text, active, accent};
    }

    int role(int role) {
        return roles()[role];
    }

    boolean light() {
        return isLight(background);
    }

    /** The original DuoDash Nothing look, kept exactly. */
    static final ThemePalette NOTHING = new ThemePalette(DEFAULT_ID, "Nothing", true, 0xff000000,
            0xff1a1a1a, 0xffffffff, 0xffffffff, 0xffd71921, 0xff222222, 0xff2e2e2e, 0xff3d3d3d,
            0xff262626, 0xff9a9a9a, 0xff5e5e5e, 0xff000000, 0xff555555, 0xffff4b52).variant(DEFAULT_ID, "Dark");

    private static final List<ThemePalette> BUILT_IN = Collections.unmodifiableList(List.of(
            NOTHING,
            derive("nothing_light", "Nothing", true, 0xfff2f2f2, 0xffffffff, 0xff111111,
                    0xff111111, 0xffd71921).variant(DEFAULT_ID, "Light"),
            derive("pocket_lcd", "Pocket LCD", true, 0xff9bbc0f, 0xff8bac0f, 0xff0f380f,
                    0xff0f380f, 0xffa8321e),
            derive("midnight", "Midnight", true, 0xff050a14, 0xff0f1a2e, 0xffe6eeff, 0xff7fb2ff,
                    0xffff4f70),
            derive("sakura", "Sakura", true, 0xff0e0a0c, 0xff21171c, 0xffffeaf2, 0xffffb0cc,
                    0xffff3d7f),
            derive("liquid_glass", "Liquid Glass", true, STYLE_GLASS, 0xff0b1020, 0xff2a3142,
                    0xffffffff, 0xffffffff, 0xff34d399),
            // Like Liquid Glass, but the cards are milky frosted panes with a soft haze.
            derive("frosted_glass", "Frosted Glass", true, STYLE_FROST, 0xff1b2330, 0xff3b4658,
                    0xffffffff, 0xffffffff, 0xff7dd3fc),
            derive("family", "Family", true, 0xfff1ebdc, 0xfffbf7ee, 0xff4a1018, 0xff9b1b2a,
                    0xffc99a1e),
            derive("super", "Super", true, 0xffcfcfd6, 0xffe6e6ec, 0xff26243a, 0xff5546a6,
                    0xffd33a3a).variant("super", "US"),
            derive("super_eu", "Super", true, 0xffd2d2d8, 0xffe8e8ec, 0xff2b2b33, 0xff44444f,
                    0xffd8242b).rainbow(0xffd8242b, 0xfff2c200, 0xff1f9e4a, 0xff2a62c9).variant("super", "EU"),
            derive("advance", "Advance", true, 0xff17123f, 0xff272062, 0xffeceaff, 0xffa59cff,
                    0xff7ee0d0),
            derive("ice_blue", "Ice Blue", true, STYLE_GLASS, 0xff07131f, 0xff1e3a52, 0xffffffff,
                    0xffaee9ff, 0xffffd166),
            // The soft, hazy blue of early-2000s chrome and flip phones.
            derive("y2k", "Y2K", true, 0xffc4d3ec, 0xffe4ecf8, 0xff1e3157, 0xff5c88cf, 0xff7d90b5),
            derive("bubblegum", "Bubblegum", true, 0xfff9dbe7, 0xfffdebf2, 0xff4a1f33, 0xffff5fa2,
                    0xff5cc8f2),
            derive("sand", "Sand", true, 0xffd6d0b8, 0xffe4dfca, 0xff4b473d, 0xff57534a, 0xffa8553e),
            derive("mint", "Mint", true, 0xff0f1f1b, 0xff17302a, 0xffe6fff6, 0xff5cf2c0, 0xffffd36e),
            derive("redline", "Redline", true, 0xff000000, 0xff1a0709,
                    0xffffeeec, 0xffff2a35, 0xffffa24d),
            derive("volt", "Volt", true, 0xff0f1113, 0xff1d2125,
                    0xffeef2f4, 0xffc8ff3d, 0xffff5a36),
            derive("copper", "Copper", true, 0xff0c1413, 0xff182725,
                    0xfff6e8da, 0xffe58d50, 0xff4fc3a1),
            derive("forest", "Forest", true, 0xff0d1510, 0xff1b2a20,
                    0xfff0f4e4, 0xffc9dc6c, 0xffe58f3f),
            // Every control in its own northern-light colour.
            derive("aurora", "Aurora", true, 0xff050d18, 0xff0f2030,
                    0xffeafaff, 0xff6fe9d0, 0xffb08cff).rainbow(0xff5ef2b8, 0xff4cc9f0, 0xffa58bff, 0xffff7ac6),
            derive("arctic", "Arctic", true, 0xffe0eff4, 0xfff7fcfe, 0xff10323d,
                    0xff00b8d9, 0xffff6b4a),
            derive("bee", "B.E.E", true, 0xfff4c300, 0xffffd736, 0xff151515,
                    0xff151515, 0xffd7261e),
            // Takes its colours from the cover in the media player (AlbumTheme); these until one plays.
            derive("album", "Adaptive", true, 0xff101016, 0xff20202c, 0xfff4f4fa, 0xffb7a8ff, 0xffff8a65)));

    /** No longer offered, but whoever uses one keeps it, and saved configurations still find it. */
    private static final List<ThemePalette> RETIRED = Collections.unmodifiableList(List.of(
            derive("glyph_amber", "Glyph Amber", true, 0xff000000, 0xff17130d, 0xfffff4e0,
                    0xffffb547, 0xffff5a1f),
            derive("phosphor", "Phosphor", true, 0xff000000, 0xff07150b, 0xffc8ffd4, 0xff3dff7a,
                    0xffffd23d),
            derive("synthwave", "Synthwave", true, 0xff0a0614, 0xff1b1030, 0xfff6eaff, 0xffff3fa4,
                    0xff29e6ff),
            derive("clear_purple", "Clear Purple", true, STYLE_FROST, 0xff1b1030, 0xff4a2f7a,
                    0xffffffff, 0xffd2bcff, 0xff7cffb2),
            derive("sixteen_bit", "16-Bit", true, 0xff2c2a33, 0xff3c3946, 0xffe9e6f2, 0xffb9b2d9,
                    0xff8f6fe0),
            derive("vapor", "Vapor", true, 0xff1c1033, 0xff2c1a4c, 0xfff4e9ff, 0xffff71ce, 0xff01cdfe),
            derive("sunset", "Sunset", true, 0xff24121b, 0xff3a1d2b, 0xffffeef2, 0xffff8a5c, 0xffffd166),
            derive("ascii", "ASCII", true, STYLE_ASCII, 0xff000000, 0xff0a0a0a, 0xffe8e8e8,
                    0xffffb000, 0xff00e5ff)));

    /** The logo's red, for the indicator lights. */
    static final int INDICATOR = 0xffff2a35;

    /**
     * Indicator light colour: the theme's colour for "on". Where that is black, white or grey, its
     * accent; the Nothing red shines as the logo's red.
     */
    static int indicator(int active, int accent) {
        return coloured(active) ? active : coloured(accent) && accent != NOTHING.accent ? accent : INDICATOR;
    }

    private static boolean coloured(int colour) {
        int r = colour >> 16 & 255, g = colour >> 8 & 255, b = colour & 255;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 24;
    }

    static List<ThemePalette> builtIns() {
        return BUILT_IN;
    }

    static ThemePalette builtIn(String id) {
        for (ThemePalette palette : BUILT_IN)
            if (palette.id.equals(id))
                return palette;
        for (ThemePalette palette : RETIRED)
            if (palette.id.equals(id))
                return palette;
        return null;
    }

    /** One line per theme: id|name|background|cards|text|active|accent[|style]. */
    String encode() {
        return id + "|" + cleanName(name, "Custom theme") + "|" + hex(background) + "|"
                + hex(surface) + "|" + hex(text) + "|" + hex(active) + "|" + hex(accent)
                + (STYLE_STANDARD.equals(style) ? "" : "|" + style);
    }

    static ThemePalette decode(String line) {
        if (line == null)
            return null;
        String[] parts = line.split("\\|", -1);
        if (parts.length != 7 && parts.length != 8 || !validId(parts[0])
                || builtIn(parts[0]) != null)
            return null;
        int[] colors = new int[5];
        for (int i = 0; i < 5; i++) {
            Integer parsed = parseHex(parts[i + 2]);
            if (parsed == null)
                return null;
            colors[i] = parsed;
        }
        return derive(parts[0], cleanName(parts[1], "Custom theme"), false,
                parts.length == 8 ? parts[7] : STYLE_STANDARD, colors[0], colors[1], colors[2],
                colors[3], colors[4]);
    }

    static String encodeAll(List<ThemePalette> themes) {
        StringBuilder out = new StringBuilder();
        for (ThemePalette theme : themes) {
            if (theme.builtIn)
                continue;
            if (out.length() > 0)
                out.append('\n');
            out.append(theme.encode());
        }
        return out.toString();
    }

    static List<ThemePalette> decodeAll(String stored) {
        List<ThemePalette> themes = new ArrayList<>();
        if (stored == null || stored.isEmpty())
            return themes;
        for (String line : stored.split("\n")) {
            ThemePalette theme = decode(line);
            if (theme != null && find(themes, theme.id) == null)
                themes.add(theme);
        }
        return themes;
    }

    static ThemePalette find(List<ThemePalette> themes, String id) {
        for (ThemePalette theme : themes)
            if (theme.id.equals(id))
                return theme;
        return null;
    }

    static boolean validId(String id) {
        return id != null && id.matches("custom_[a-z0-9]{1,24}");
    }

    static String cleanName(String value, String fallback) {
        String cleaned = value == null ? "" : value.replaceAll("[|\\r\\n\\t]", " ").trim();
        if (cleaned.length() > 28)
            cleaned = cleaned.substring(0, 28).trim();
        return cleaned.isEmpty() ? fallback : cleaned;
    }

    static String hex(int color) {
        return String.format(Locale.ROOT, "#%06X", color & 0xffffff);
    }

    /** Accepts RRGGBB or #RRGGBB (three-digit shorthand too); returns an opaque colour. */
    static Integer parseHex(String value) {
        if (value == null)
            return null;
        String digits = value.trim();
        if (digits.startsWith("#"))
            digits = digits.substring(1);
        if (digits.length() == 3)
            digits = "" + digits.charAt(0) + digits.charAt(0) + digits.charAt(1)
                    + digits.charAt(1) + digits.charAt(2) + digits.charAt(2);
        if (!digits.matches("[0-9a-fA-F]{6}"))
            return null;
        return 0xff000000 | Integer.parseInt(digits, 16);
    }

    static int opaque(int color) {
        return 0xff000000 | (color & 0xffffff);
    }

    static int blend(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int r = Math.round(((from >> 16) & 0xff) + (((to >> 16) & 0xff) - ((from >> 16) & 0xff)) * t);
        int g = Math.round(((from >> 8) & 0xff) + (((to >> 8) & 0xff) - ((from >> 8) & 0xff)) * t);
        int b = Math.round((from & 0xff) + ((to & 0xff) - (from & 0xff)) * t);
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }

    /** Relative luminance, 0 (black) to 1 (white). */
    static double luminance(int color) {
        return .2126 * channel((color >> 16) & 0xff) + .7152 * channel((color >> 8) & 0xff)
                + .0722 * channel(color & 0xff);
    }

    static boolean isLight(int color) {
        return luminance(color) > .4;
    }

    private static double channel(int value) {
        double c = value / 255.0;
        return c <= .03928 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }

    /** HSV helpers for the colour editor; hue 0-360, saturation and value 0-1. */
    static float[] toHsv(int color) {
        float r = ((color >> 16) & 0xff) / 255f, g = ((color >> 8) & 0xff) / 255f,
              b = (color & 0xff) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)),
              delta = max - min;
        float hue = 0;
        if (delta > 0) {
            if (max == r)
                hue = 60 * (((g - b) / delta) % 6);
            else if (max == g)
                hue = 60 * ((b - r) / delta + 2);
            else
                hue = 60 * ((r - g) / delta + 4);
        }
        if (hue < 0)
            hue += 360;
        return new float[] {hue, max == 0 ? 0 : delta / max, max};
    }

    static int fromHsv(float hue, float saturation, float value) {
        float h = ((hue % 360) + 360) % 360, s = Math.max(0, Math.min(1, saturation)),
              v = Math.max(0, Math.min(1, value));
        float c = v * s, x = c * (1 - Math.abs((h / 60f) % 2 - 1)), m = v - c;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return 0xff000000 | (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8)
                | Math.round((b + m) * 255);
    }
}
