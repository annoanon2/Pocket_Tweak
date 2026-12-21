package dev.nova.deck;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;

/**
 * Body fonts for the whole app (Settings → Appearance → Font). "Theme" follows the theme: the
 * ASCII theme uses the VT323 terminal face everywhere, other themes use Tomorrow (the Glyph look),
 * with JetBrains Mono for numbers and values.
 * Bundled faces are OFL-licensed (licences in assets/fonts/licenses).
 */
final class Fonts {
    static final String THEME = "theme";
    static final String[] IDS = {THEME, "glyph", "sans", "grotesk", "mono", "terminal", "tech", "pixel", "serif", "condensed"};
    static final String[] LABELS = {"Theme", "Tomorrow", "Sans", "Grotesk", "Space Mono", "Terminal", "Tech Mono", "Pixel", "Serif", "Condensed"};
    private static final Map<String, Typeface> cache = new HashMap<>();

    private Fonts() {}

    static String chosen(Context context) {
        return context.getSharedPreferences("themes", Context.MODE_PRIVATE).getString("font", THEME);
    }

    static void choose(Context context, String id) {
        context.getSharedPreferences("themes", Context.MODE_PRIVATE).edit().putString("font", id).apply();
    }

    /** {regular, medium} faces for a font id and theme style. */
    static Typeface[] faces(Context context, String id, String themeStyle) {
        String resolved = THEME.equals(id) ? (ThemePalette.STYLE_ASCII.equals(themeStyle) ? "terminal" : "glyph") : id;
        switch (resolved) {
            case "glyph":
                return new Typeface[] {asset(context, "fonts/Tomorrow-Regular.ttf"), asset(context, "fonts/Tomorrow-Medium.ttf")};
            case "grotesk":
                return new Typeface[] {variable(context, "fonts/SpaceGrotesk.ttf", 420), variable(context, "fonts/SpaceGrotesk.ttf", 620)};
            case "mono":
                return new Typeface[] {asset(context, "fonts/SpaceMono-Regular.ttf"), asset(context, "fonts/SpaceMono-Bold.ttf")};
            case "terminal": {
                Typeface t = asset(context, "fonts/VT323.ttf");
                return new Typeface[] {t, t};
            }
            case "tech": {
                Typeface t = asset(context, "fonts/ShareTechMono.ttf");
                return new Typeface[] {t, Typeface.create(t, Typeface.BOLD)};
            }
            case "pixel": {
                Typeface t = asset(context, "fonts/PressStart2P.ttf");
                return new Typeface[] {t, t};
            }
            case "serif":
                return new Typeface[] {Typeface.create("serif", Typeface.NORMAL), Typeface.create("serif", Typeface.BOLD)};
            case "condensed":
                return new Typeface[] {Typeface.create("sans-serif-condensed", Typeface.NORMAL), Typeface.create("sans-serif-condensed-medium", Typeface.NORMAL)};
            default:
                return new Typeface[] {ControlStyle.SANS_REGULAR, ControlStyle.SANS_MEDIUM};
        }
    }

    /** Numbers and values: JetBrains Mono (the Glyph look's second face). */
    static Typeface value(Context context) {
        return variable(context, "fonts/JetBrainsMono.ttf", 450);
    }

    /** Light Tomorrow for the big clock and track titles. */
    static Typeface light(Context context) {
        return asset(context, "fonts/Tomorrow-Light.ttf");
    }

    /** Text size scale for faces that run large (the pixel face). */
    static float scale(Context context) {
        return scaleFor(chosen(context), ControlStyle.ascii());
    }

    static float scaleFor(String id, boolean asciiTheme) {
        return "pixel".equals(id) ? .64f : "terminal".equals(id) || THEME.equals(id) && asciiTheme ? 1.18f : 1f;
    }

    private static synchronized Typeface asset(Context context, String path) {
        Typeface cached = cache.get(path);
        if (cached != null)
            return cached;
        Typeface face;
        try {
            face = Typeface.createFromAsset(context.getAssets(), path);
        } catch (RuntimeException missing) {
            face = Typeface.MONOSPACE;
        }
        cache.put(path, face);
        return face;
    }

    private static synchronized Typeface variable(Context context, String path, int weight) {
        String key = path + "@" + weight;
        Typeface cached = cache.get(key);
        if (cached != null)
            return cached;
        Typeface face;
        try {
            face = new Typeface.Builder(context.getAssets(), path).setFontVariationSettings("'wght' " + weight).build();
        } catch (RuntimeException missing) {
            face = Typeface.DEFAULT;
        }
        if (face == null)
            face = Typeface.DEFAULT;
        cache.put(key, face);
        return face;
    }

    /**
     * Puts the chosen body font on every TextView under root (buttons and switches included),
     * leaving the dot-matrix headings alone.
     */
    static void apply(View root) {
        if (root == null)
            return;
        Typeface dot = ControlStyle.dot(root.getContext());
        walk(root, dot);
    }

    private static void walk(View view, Typeface dot) {
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            float scale = scale(text.getContext());
            Object done = text.getTag(R.id.font_scaled);
            float applied = done instanceof Float ? (Float) done : 1f;
            if (applied != scale) {
                if (text.getAutoSizeTextType() == TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM) {
                    // Auto-sized labels keep their range, scaled for the face.
                    int min = Math.max(1, Math.round(text.getAutoSizeMinTextSize() / applied * scale));
                    int max = Math.max(min + 1, Math.round(text.getAutoSizeMaxTextSize() / applied * scale));
                    text.setAutoSizeTextTypeUniformWithConfiguration(min, max, 1, android.util.TypedValue.COMPLEX_UNIT_PX);
                } else
                    text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, text.getTextSize() / applied * scale);
                text.setTag(R.id.font_scaled, scale);
            }
            Typeface current = text.getTypeface();
            if (current != dot && current != ControlStyle.VALUE) {
                boolean bold = current != null && (current.isBold() || current == ControlStyle.SANS_MEDIUM
                        || current == ControlStyle.MONO_BOLD || current == ControlStyle.MEDIUM);
                Typeface next = bold ? ControlStyle.MEDIUM : ControlStyle.REGULAR;
                if (current != next)
                    text.setTypeface(next);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                walk(group.getChildAt(i), dot);
        }
    }
}
