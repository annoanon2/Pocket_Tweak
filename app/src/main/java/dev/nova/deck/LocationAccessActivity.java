package dev.nova.deck;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;

/** Invisible helper: asks for approximate location for the Weather widget, only when the user turns it on. */
public final class LocationAccessActivity extends Activity {
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved == null)
            requestPermissions(new String[] {Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        boolean granted = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
        HomeWidgets.setUseLocation(this, granted);
        finish();
    }
}
