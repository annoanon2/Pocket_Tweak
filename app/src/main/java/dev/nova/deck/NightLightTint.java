package dev.nova.deck;

import android.content.Context;
import android.content.res.Resources;
import android.provider.Settings;

/**
 * Works out the warm tint Android's Night light is using, so PocketTweak can keep its own screen
 * colours while Night light is on (both share SurfaceFlinger's colour matrix). Mirrors
 * ColorDisplayService: the colour temperature from Settings, the device's coefficients from the
 * framework, the "native" set when the screen is in Saturated colour mode.
 */
final class NightLightTint {
    private static final int COLOR_MODE_SATURATED = 2;

    private NightLightTint() {}

    static float[] current(Context context) {
        Resources system = Resources.getSystem();
        int kelvin = setting(context, true, "night_display_color_temperature",
                integer(system, "config_nightDisplayColorTemperatureDefault", 2850));
        int min = integer(system, "config_nightDisplayColorTemperatureMin", 2596);
        int max = integer(system, "config_nightDisplayColorTemperatureMax", 4082);
        kelvin = Math.max(min, Math.min(max, kelvin));
        boolean saturated = setting(context, false, "display_color_mode", -1) == COLOR_MODE_SATURATED;
        float[] coefficients = coefficients(system, saturated
                ? "config_nightDisplayColorTemperatureCoefficientsNative"
                : "config_nightDisplayColorTemperatureCoefficients");
        return DisplayColorMath.nightTint(kelvin, coefficients);
    }

    private static int setting(Context context, boolean secure, String key, int fallback) {
        try {
            return secure ? Settings.Secure.getInt(context.getContentResolver(), key, fallback)
                    : Settings.System.getInt(context.getContentResolver(), key, fallback);
        } catch (RuntimeException unreadable) {
            return fallback;
        }
    }

    private static int integer(Resources system, String name, int fallback) {
        int id = system.getIdentifier(name, "integer", "android");
        try {
            return id == 0 ? fallback : system.getInteger(id);
        } catch (Resources.NotFoundException missing) {
            return fallback;
        }
    }

    private static float[] coefficients(Resources system, String name) {
        int id = system.getIdentifier(name, "array", "android");
        if (id == 0) return null;
        try {
            String[] values = system.getStringArray(id);
            if (values.length < 9) return null;
            float[] out = new float[9];
            for (int i = 0; i < 9; i++) out[i] = Float.parseFloat(values[i].trim());
            return out;
        } catch (RuntimeException unusable) {
            return null;
        }
    }
}
