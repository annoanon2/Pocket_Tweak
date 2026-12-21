package dev.nova.deck;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

/**
 * Invisible trampoline for the Quick Settings tile: Android collapses the shade when a tile
 * starts an activity, and the dashboard opens once the shade is out of the way.
 */
public final class OpenDashboardActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        overridePendingTransition(0, 0);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                startForegroundService(new Intent(this, OverlayService.class).setAction(OverlayService.SHOW));
            } catch (RuntimeException ignored) {
                // service not allowed yet: setup isn't finished
            }
            finish();
            overridePendingTransition(0, 0);
        }, 280);
    }
}
