package dev.nova.deck;

import android.os.Build;
import java.util.Locale;

/** Which handheld this is; PocketTweak is only tested on the Retroid Pocket 5. */
final class DeviceCheck {
    private DeviceCheck() {}

    static boolean isRetroidPocket5() {
        return isRetroidPocket5(Build.MANUFACTURER, Build.MODEL, Build.DEVICE);
    }

    static boolean isRetroidPocket5(String maker, String model, String device) {
        String text = ((maker == null ? "" : maker) + " " + (model == null ? "" : model) + " " + (device == null ? "" : device))
                .toLowerCase(Locale.ROOT).replace("_", " ").replace("-", " ");
        return text.contains("pocket 5") || text.contains("pocket5") || text.matches(".*\\brp5\\b.*");
    }

    static String name() {
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        String maker = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        if (model.toLowerCase(Locale.ROOT).startsWith(maker.toLowerCase(Locale.ROOT)))
            return model;
        return (maker + " " + model).trim();
    }
}
