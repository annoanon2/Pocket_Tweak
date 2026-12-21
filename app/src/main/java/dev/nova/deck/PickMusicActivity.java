package dev.nova.deck;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;

/** Invisible helper: lets the user pick an audio file for background music and keeps access to it. */
public final class PickMusicActivity extends Activity {
    private static final int PICK = 41;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null)
            return;
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*");
        try {
            startActivityForResult(pick, PICK);
        } catch (RuntimeException noPicker) {
            Toast.makeText(this, "No file picker is available", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = data == null ? null : data.getData();
        if (request == PICK && result == RESULT_OK && uri != null) {
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException notPersistable) {
                // Still usable this session; it may need picking again after a reboot.
            }
            String name = "Chosen track";
            try (Cursor cursor = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0))
                    name = cursor.getString(0);
            } catch (RuntimeException ignored) {
            }
            BackgroundMusic.prefs(this).edit().putString(BackgroundMusic.URI, uri.toString())
                    .putString(BackgroundMusic.NAME, name).putBoolean(BackgroundMusic.ENABLED, true).apply();
            Toast.makeText(this, "Background music: " + name, Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
