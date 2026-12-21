package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.LinearLayout;

/**
 * Developer build only (src/developer is never compiled into the standard build). Settings →
 * Developer: preview the dashboard and Settings as they'd look on other handhelds by
 * letterboxing them to another screen shape, separately for the main and the top screen.
 */
final class DevTools {
    static final boolean ENABLED = true;

    static final String[] SHAPES = {"native", "16:10", "3:2", "4:3", "1:1"};
    static final String[] SHAPE_LABELS = {"Native", "16:10", "3:2", "4:3", "1:1"};

    private DevTools() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("developer", Context.MODE_PRIVATE);
    }

    /** Width ÷ height to letterbox to on this display, or 0 for its own shape. */
    static float shape(Context context, int displayId) {
        String shape = prefs(context).getString(displayId == 0 ? "shapeMain" : "shapeTop", "native");
        return ratio(shape);
    }

    static float ratio(String shape) {
        switch (shape) {
            case "16:10": return 16f / 10f;
            case "3:2": return 3f / 2f;
            case "4:3": return 4f / 3f;
            case "1:1": return 1f;
            default: return 0f;
        }
    }

    static void buildSettings(OverlayService host, LinearLayout content) {
        SharedPreferences prefs = prefs(host);
        host.sectionLabel(content, "Screen shape preview");
        int main = java.util.Arrays.asList(SHAPES).indexOf(prefs.getString("shapeMain", "native"));
        SettingsKit.choice(content, "Main screen", SHAPE_LABELS, Math.max(0, main), index -> {
            prefs.edit().putString("shapeMain", SHAPES[index]).apply();
            host.devShapeChanged();
        });
        int top = java.util.Arrays.asList(SHAPES).indexOf(prefs.getString("shapeTop", "native"));
        SettingsKit.choice(content, "Top screen", SHAPE_LABELS, Math.max(0, top), index -> {
            prefs.edit().putString("shapeTop", SHAPES[index]).apply();
            host.devShapeChanged();
        });
        SettingsKit.note(content, "Black bars shrink the dashboard and Settings to the chosen shape, so you can see how "
                + "they lay out on other handhelds (4:3 for most of them, 1:1 for square second screens). "
                + "\"Top screen\" applies when the dashboard opens on the top screen. Only in developer builds; "
                + "the game itself is not affected.");
    }
}
