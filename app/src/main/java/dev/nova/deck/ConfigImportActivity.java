package dev.nova.deck;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Picks a configuration file, restores it and restarts the dashboard service. */
public final class ConfigImportActivity extends Activity {
    private static final int PICK = 31, SAVE_APP = 32;
    /** Opens the save dialog for the app with settings inside instead of the file picker. */
    static final String EXPORT_APP = "exportApp";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null)
            return;
        if (getIntent().getBooleanExtra(EXPORT_APP, false)) {
            try {
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/vnd.android.package-archive").putExtra(Intent.EXTRA_TITLE, ConfigBackup.appName(this)), SAVE_APP);
            } catch (RuntimeException noPicker) {
                Toast.makeText(this, "No file picker available", Toast.LENGTH_LONG).show();
                finish();
            }
            return;
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"application/json", "text/plain", "application/octet-stream"}), PICK);
        } catch (RuntimeException noPicker) {
            Toast.makeText(this, "No file picker available", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        BottomHint.cancel();
        Uri uri = data == null ? null : data.getData();
        if (request == SAVE_APP) {
            if (result == RESULT_OK && uri != null) ConfigBackup.exportApp(getApplicationContext(), uri);
            finish();
            return;
        }
        if (request != PICK || result != RESULT_OK || uri == null) {
            finish();
            return;
        }
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            ConfigBackup.restore(this, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Toast.makeText(this, "Configuration imported", Toast.LENGTH_LONG).show();
            // A fresh service picks up every restored setting.
            stopService(new Intent(this, OverlayService.class));
            if (DeckAccessibilityService.connected != null)
                DeckAccessibilityService.connected.reloadShortcuts();
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    startForegroundService(new Intent(getApplicationContext(), OverlayService.class).setAction(OverlayService.SHOW));
                } catch (RuntimeException ignored) {
                }
            }, 600);
        } catch (Exception failed) {
            Toast.makeText(this, "Import failed: " + failed.getMessage(), Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
