package dev.nova.deck;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * A short line of guidance at the bottom of the screen over another app (the file picker,
 * Android's Developer options), repeated so it stays up long enough to read and act on.
 */
final class BottomHint {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int generation;
    private static Toast showing;

    private BottomHint() {}

    /** Shows the text now and again every few seconds, times in all. */
    static void show(Context context, String text, int times) {
        Context app = context.getApplicationContext();
        int mine = ++generation;
        for (int i = 0; i < times; i++)
            MAIN.postDelayed(() -> {
                if (mine != generation)
                    return;
                showing = Toast.makeText(app, text, Toast.LENGTH_LONG);
                showing.show();
            }, 350L + i * 3400L);
    }

    /** The user got there: stop repeating (and take down the one showing). */
    static void cancel() {
        generation++;
        MAIN.post(() -> {
            if (showing != null)
                showing.cancel();
            showing = null;
        });
    }
}
