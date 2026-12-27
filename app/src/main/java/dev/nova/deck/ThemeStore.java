package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Saves the selected theme and the user's custom themes, and applies the selection. */
final class ThemeStore {
    private static final String PREFS = "themes", ACTIVE = "active", CUSTOM = "custom",
                                NEXT = "nextCustom";
    private ThemeStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Applies the saved theme to {@link ControlStyle}. Cheap enough to call on every start. */
    static void applySaved(Context context) {
        applyTheme(context, active(context));
    }

    /** Applies a theme to {@link ControlStyle} without saving it (previews). */
    static void applyTheme(Context context, ThemePalette theme) {
        if (AlbumTheme.ID.equals(theme.id))
            theme = AlbumTheme.current();
        ControlStyle.apply(theme, transparent(context, theme), transparency(context),
                sliderStyle(context), widgetsTransparent(context));
        // Body font for the whole app (Settings → Appearance → Font).
        Typeface[] faces = Fonts.faces(context, Fonts.chosen(context), theme.style);
        ControlStyle.REGULAR = faces[0];
        ControlStyle.MEDIUM = faces[1];
        ControlStyle.VALUE = Fonts.value(context);
        ControlStyle.FONT_SCALE = Fonts.scaleFor(Fonts.chosen(context), ThemePalette.STYLE_ASCII.equals(theme.style));
    }

    /** "Transparent" is remembered per theme; Liquid Glass is always see-through. */
    static boolean transparent(Context context, ThemePalette theme) {
        return ThemePalette.glassFamily(theme.style)
                || prefs(context).getBoolean("transparent:" + theme.id, false);
    }

    static void setTransparent(Context context, String themeId, boolean transparent) {
        prefs(context).edit().putBoolean("transparent:" + themeId, transparent).apply();
        applySaved(context);
    }

    /** Whether widgets follow the panel's transparency (on by default) or stay solid. */
    static boolean widgetsTransparent(Context context) {
        return prefs(context).getBoolean("widgetsTransparent", true);
    }

    static void setWidgetsTransparent(Context context, boolean transparent) {
        prefs(context).edit().putBoolean("widgetsTransparent", transparent).apply();
        applySaved(context);
    }

    static int transparency(Context context) {
        return Math.max(0, Math.min(90, prefs(context).getInt("transparency", 45)));
    }

    static void setTransparency(Context context, int percent) {
        prefs(context).edit().putInt("transparency", Math.max(0, Math.min(90, percent))).apply();
        applySaved(context);
    }

    /** "auto" follows the theme (dots, pills for Liquid Glass, characters for ASCII). */
    static String sliderStyle(Context context) {
        return prefs(context).getString("sliderStyle", ControlStyle.SLIDER_AUTO);
    }

    static void setSliderStyle(Context context, String style) {
        prefs(context).edit().putString("sliderStyle", style).apply();
        applySaved(context);
    }

    static ThemePalette active(Context context) {
        String id = prefs(context).getString(ACTIVE, ThemePalette.DEFAULT_ID);
        if ("dmg".equals(id))
            id = "sand"; // 0.9.0's DMG theme became Sand
        ThemePalette palette = find(context, id);
        return palette == null ? ThemePalette.NOTHING : palette;
    }

    /** Theme option: battery icon and wattage turn green while charging. */
    static boolean greenWhenCharging(Context context) {
        return prefs(context).getBoolean("greenWhenCharging", false);
    }

    static void setGreenWhenCharging(Context context, boolean green) {
        prefs(context).edit().putBoolean("greenWhenCharging", green).apply();
    }

    static List<ThemePalette> custom(Context context) {
        return ThemePalette.decodeAll(prefs(context).getString(CUSTOM, ""));
    }

    static List<ThemePalette> all(Context context) {
        List<ThemePalette> themes = new ArrayList<>(ThemePalette.builtIns());
        // A theme that is no longer offered stays in the list for as long as it is in use.
        ThemePalette active = active(context);
        if (active.builtIn && ThemePalette.find(themes, active.id) == null)
            themes.add(active);
        themes.addAll(custom(context));
        return themes;
    }

    static ThemePalette find(Context context, String id) {
        ThemePalette builtIn = ThemePalette.builtIn(id);
        return builtIn != null ? builtIn : ThemePalette.find(custom(context), id);
    }

    static void select(Context context, String id) {
        if (find(context, id) == null)
            return;
        SharedPreferences.Editor edit = prefs(context).edit().putString(ACTIVE, id);
        // The ASCII theme brings its character sliders with it.
        if (ThemePalette.STYLE_ASCII.equals(find(context, id).style))
            edit.putString("sliderStyle", ControlStyle.SLIDER_AUTO);
        edit.apply();
        applySaved(context);
    }

    /** Adds or replaces a custom theme. Built-in themes cannot be overwritten. */
    static void save(Context context, ThemePalette theme) {
        if (theme == null || theme.builtIn || !ThemePalette.validId(theme.id))
            return;
        List<ThemePalette> themes = custom(context);
        boolean replaced = false;
        for (int i = 0; i < themes.size(); i++)
            if (themes.get(i).id.equals(theme.id)) {
                themes.set(i, theme);
                replaced = true;
            }
        if (!replaced)
            themes.add(theme);
        prefs(context).edit().putString(CUSTOM, ThemePalette.encodeAll(themes)).apply();
        if (theme.id.equals(prefs(context).getString(ACTIVE, "")))
            applySaved(context);
    }

    static void delete(Context context, String id) {
        List<ThemePalette> themes = custom(context);
        themes.removeIf(theme -> theme.id.equals(id));
        SharedPreferences.Editor edit =
                prefs(context).edit().putString(CUSTOM, ThemePalette.encodeAll(themes));
        if (id.equals(prefs(context).getString(ACTIVE, "")))
            edit.putString(ACTIVE, ThemePalette.DEFAULT_ID);
        edit.apply();
        applySaved(context);
    }

    /** A fresh id and a readable default name for a new custom theme. */
    static ThemePalette newCustomFrom(Context context, ThemePalette base) {
        SharedPreferences prefs = prefs(context);
        int next = Math.max(1, prefs.getInt(NEXT, 1));
        List<ThemePalette> existing = custom(context);
        String id;
        do {
            id = String.format(Locale.ROOT, "custom_%d", next++);
        } while (ThemePalette.find(existing, id) != null);
        prefs.edit().putInt(NEXT, next).apply();
        int number = existing.size() + 1;
        String name = "My theme " + number;
        while (nameTaken(existing, name))
            name = "My theme " + (++number);
        return (base == null ? ThemePalette.NOTHING : base).copy(id, name);
    }

    private static boolean nameTaken(List<ThemePalette> themes, String name) {
        for (ThemePalette theme : themes)
            if (theme.name.equalsIgnoreCase(name))
                return true;
        return false;
    }
}
