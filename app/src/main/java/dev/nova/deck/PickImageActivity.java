package dev.nova.deck;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import java.io.FileOutputStream;
import java.io.InputStream;

/** Picks an image for the floating button, shrinks it and stores it as a PNG. */
public final class PickImageActivity extends Activity {
    private static final int PICK = 41;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null)
            return;
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK);
        } catch (RuntimeException noPicker) {
            Toast.makeText(this, "No image picker available", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri uri = data == null ? null : data.getData();
        if (request == PICK && result == RESULT_OK && uri != null) {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                Bitmap picked = BitmapFactory.decodeStream(in);
                if (picked == null)
                    throw new IllegalArgumentException("not an image");
                float scale = Math.min(1f, 384f / Math.max(picked.getWidth(), picked.getHeight()));
                Bitmap small = scale < 1f ? Bitmap.createScaledBitmap(picked, Math.round(picked.getWidth() * scale),
                        Math.round(picked.getHeight() * scale), true) : picked;
                try (FileOutputStream out = new FileOutputStream(FloatingImage.file(this))) {
                    small.compress(Bitmap.CompressFormat.PNG, 100, out);
                }
                Toast.makeText(this, "Floating button image set", Toast.LENGTH_SHORT).show();
                if (OverlayService.current != null)
                    OverlayService.current.floatingImageChanged();
            } catch (Exception failed) {
                Toast.makeText(this, "Couldn't use that image", Toast.LENGTH_LONG).show();
            }
        }
        finish();
    }
}
