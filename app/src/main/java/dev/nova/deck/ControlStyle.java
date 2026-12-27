package dev.nova.deck;
import android.content.Context;
import android.graphics.Typeface;

/**
 * Shared look: by default OLED black, white type, quiet greys and a single red accent, with a
 * dot-matrix face for headings and readings. Every view takes its colours from here; the values
 * follow the selected {@link ThemePalette}. Views read them when they are built or drawn, so a
 * theme change rebuilds the visible views (see OverlayService.themeChanged).
 */
final class ControlStyle {
    private ControlStyle() {}
    static final float REMOVE_BADGE_TARGET_DP = 12f, REMOVE_BADGE_RADIUS_DP = 8f;
    static final String APP_NAME = "Pocket_Tweak";

    // Surfaces, darkest to lightest. BACKGROUND is true black so OLED pixels switch off.
    static int BACKGROUND = 0xff000000, SURFACE = 0xff1a1a1a, ELEVATED = 0xff222222,
               RAISED = 0xff2e2e2e, OUTLINE = 0xff3d3d3d, DIVIDER = 0xff262626;
    // Type and line art.
    static int TEXT = 0xffffffff, MUTED = 0xff9a9a9a, DIM = 0xff5e5e5e;
    // Active controls invert: white fill with black content.
    static int INVERSE = 0xffffffff, ON_INVERSE = 0xff000000, ON_INVERSE_MUTED = 0xff555555;
    // The one accent. RED fills shapes; RED_TEXT is the brighter tone used for small text.
    static int RED = 0xffd71921, RED_TEXT = 0xffff4b52;
    // The small indicator lights: red, unless the theme has a colour of its own for "on".
    static int LIGHT = ThemePalette.INDICATOR;
    // Former accent names, kept so call sites read the same. All resolve to the monochrome set.
    static int AQUA = TEXT, VIOLET = TEXT, BLUE = TEXT;
    static int BOTH_FILL = INVERSE, SLIDER_FILL = INVERSE, MASTER_FILL = INVERSE;
    // Fill of a dashboard tile that is on; see-through with the panel when widgets follow it.
    static int TILE_ON = INVERSE;
    /** Size correction for the chosen body font (wide pixel faces smaller, VT323 larger). */
    static float FONT_SCALE = 1f;
    private static ThemePalette palette = ThemePalette.NOTHING;
    // Presentation options that ride along with the theme (Settings → Appearance).
    static final String SLIDER_DOTS = "dots", SLIDER_LINE = "line", SLIDER_PILL = "pill",
                        SLIDER_ASCII = "ascii", SLIDER_AUTO = "auto", SLIDER_GLYPH = "glyph";
    private static boolean transparent;
    private static int transparency = 45;
    private static String sliderStyle = SLIDER_DOTS;

    static synchronized void apply(ThemePalette next) {
        apply(next, false, 45, SLIDER_AUTO);
    }

    /**
     * Applies a theme. see-through: the panel background lets the screen behind show through
     * (frosted where Android supports blur); percent: how see-through, 0-90.
     */
    static synchronized void apply(ThemePalette next, boolean seeThrough, int percent,
            String sliders) {
        apply(next, seeThrough, percent, sliders, true);
    }

    /**
     * widgetsSeeThrough: tiles and cards, including tiles that are on, are as see-through as the
     * panel; off keeps them solid over a see-through panel.
     */
    static synchronized void apply(ThemePalette next, boolean seeThrough, int percent,
            String sliders, boolean widgetsSeeThrough) {
        ThemePalette p = next == null ? ThemePalette.NOTHING : next;
        palette = p;
        transparent = seeThrough || ThemePalette.glassFamily(p.style);
        transparency = Math.max(0, Math.min(90, percent));
        sliderStyle = resolveSliderStyle(sliders, p.style);
        boolean mono = ThemePalette.STYLE_ASCII.equals(p.style);
        MEDIUM = mono ? MONO_BOLD : SANS_MEDIUM;
        REGULAR = mono ? MONO_REGULAR : SANS_REGULAR;
        BACKGROUND = p.background;
        SURFACE = p.surface;
        ELEVATED = p.elevated;
        RAISED = p.raised;
        OUTLINE = p.outline;
        DIVIDER = p.divider;
        TEXT = p.text;
        MUTED = p.muted;
        DIM = p.dim;
        INVERSE = p.active;
        ON_INVERSE = p.onActive;
        ON_INVERSE_MUTED = p.onActiveMuted;
        RED = p.accent;
        LIGHT = ThemePalette.indicator(p.active, p.accent);
        RED_TEXT = p.accentText;
        AQUA = VIOLET = BLUE = TEXT;
        BOTH_FILL = SLIDER_FILL = MASTER_FILL = INVERSE;
        int panelAlpha = Math.round(255 * (1f - transparency / 100f));
        TILE_ON = INVERSE;
        if (ThemePalette.STYLE_FROST.equals(p.style)) {
            // Frosted Glass: milky, hazy panes over a blurred, lightly tinted panel.
            boolean clear = widgetsSeeThrough;
            SURFACE = clear ? 0x55e8eef6 : 0xf04a5466;
            ELEVATED = clear ? 0x62e8eef6 : 0xf0566174;
            RAISED = clear ? 0x73e8eef6 : 0xf0636e82;
            OUTLINE = 0x80ffffff;
            DIVIDER = 0x30ffffff;
            MUTED = 0xd8ffffff;
            DIM = 0x8cffffff;
            BACKGROUND = ThemePalette.blend(p.background, 0xffdfe8f2, .16f);
        } else if (ThemePalette.STYLE_GLASS.equals(p.style)) {
            // Liquid Glass: white-tinted clear cards over a see-through panel.
            boolean clear = widgetsSeeThrough;
            SURFACE = clear ? 0x2effffff : 0xf0333a4a;
            ELEVATED = clear ? 0x3dffffff : 0xf03d4556;
            RAISED = clear ? 0x4dffffff : 0xf0485164;
            OUTLINE = 0x66ffffff;
            DIVIDER = 0x24ffffff;
            MUTED = 0xc8ffffff;
            DIM = 0x80ffffff;
        } else if (transparent) {
            // Widgets follow the panel (as see-through as the background) unless turned off.
            int cardAlpha = widgetsSeeThrough ? panelAlpha : 255;
            SURFACE = withAlpha(SURFACE, cardAlpha);
            ELEVATED = withAlpha(ELEVATED, cardAlpha);
            RAISED = withAlpha(RAISED, cardAlpha);
        }
        if (transparent && widgetsSeeThrough)
            // On tiles fade too, but keep enough fill to tell on from off.
            TILE_ON = withAlpha(INVERSE, Math.max(0x66, Math.min(0xe0, panelAlpha + 0x20)));
        if (transparent)
            BACKGROUND = withAlpha(BACKGROUND, panelAlpha);
    }

    static String resolveSliderStyle(String chosen, String themeStyle) {
        if (SLIDER_DOTS.equals(chosen) || SLIDER_LINE.equals(chosen) || SLIDER_PILL.equals(chosen)
                || SLIDER_ASCII.equals(chosen) || SLIDER_GLYPH.equals(chosen))
            return chosen;
        if (ThemePalette.STYLE_ASCII.equals(themeStyle))
            return SLIDER_ASCII;
        // The Glyph look: every other theme is a colourway of the same glowing capsules.
        return SLIDER_GLYPH;
    }

    static int withAlpha(int color, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0xffffff);
    }

    /** Panel background is see-through (Transparent option or a glass theme). */
    static boolean transparent() {
        return transparent;
    }

    static int transparency() {
        return transparency;
    }

    static boolean glass() {
        return ThemePalette.glassFamily(palette.style);
    }

    /** Frosted Glass: glass with hazy, milky cards. */
    static boolean frost() {
        return ThemePalette.STYLE_FROST.equals(palette.style);
    }

    static boolean ascii() {
        return ThemePalette.STYLE_ASCII.equals(palette.style);
    }

    static String sliderStyle() {
        return sliderStyle;
    }

    static ThemePalette palette() {
        return palette;
    }

    /** True when the theme is light, so pressed states and system widgets use dark ink. */
    static boolean light() {
        return palette.light();
    }

    /** Translucent wash for touch ripples that shows on both dark and light themes. */
    static int rippleTint() {
        return (TEXT & 0x00ffffff) | 0x28000000;
    }

    /** Green used for the battery while charging, when "Green while charging" is on. */
    static int chargingGreen() {
        return light() ? 0xff1f9d55 : 0xff3ddc84;
    }

    /** Unlit dot of a dotted track: visible on the card without competing with lit dots. */
    static int dotOff() {
        return OUTLINE;
    }

    static final Typeface SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface SANS_REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MONO_REGULAR = Typeface.create("monospace", Typeface.NORMAL);
    static final Typeface MONO_BOLD = Typeface.create("monospace", Typeface.BOLD);
    // Body faces follow the theme: sans-serif normally, monospace for the ASCII theme.
    static Typeface MEDIUM = SANS_MEDIUM;
    static Typeface REGULAR = SANS_REGULAR;
    static final String DOT_FONT_ASSET = "fonts/Doto.ttf";
    /** Numbers and values (JetBrains Mono): readings, slider values, tile details. */
    static Typeface VALUE = MONO_REGULAR;
    private static Typeface dot;

    /** Dot-matrix face (Doto, OFL) with round dots at heavy weight; monospace if it cannot load. */
    static synchronized Typeface dot(Context context) {
        if (ascii())
            return Fonts.faces(context, "terminal", ThemePalette.STYLE_ASCII)[0];
        if (dot != null)
            return dot;
        Typeface loaded = null;
        try {
            loaded = new Typeface.Builder(context.getAssets(), DOT_FONT_ASSET)
                             .setFontVariationSettings("'wght' 900, 'ROND' 100")
                             .setFallback("monospace")
                             .build();
        } catch (RuntimeException ignored) {
        }
        dot = loaded != null ? loaded : Typeface.MONOSPACE;
        return dot;
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
    static String label(String value, String fallback) {
        String text = value == null || value.trim().isEmpty() ? fallback : value;
        return text.replaceAll("(?i)\\bupper (screen|display|app|audio)\\b", "external $1");
    }
}
