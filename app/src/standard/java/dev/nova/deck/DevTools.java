package dev.nova.deck;

import android.content.Context;
import android.widget.LinearLayout;

/** Standard (shareable) build: no developer tools. The developer build has its own DevTools. */
final class DevTools {
    static final boolean ENABLED = false;

    private DevTools() {}

    /** Screen shape preview: 0 means the screen's own shape. */
    static float shape(Context context, int displayId) {
        return 0f;
    }

    static void buildSettings(OverlayService host, LinearLayout content) {}
}
