package dev.nova.deck;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.ContextThemeWrapper;
import android.view.View;

/**
 * Pocket_Tweak without the dashboard: Settings as a normal app screen, starting on a Home page
 * with the chosen features. Needs no permissions; the pages are the same ones the dashboard uses.
 */
public final class HomeActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private int waited;
    private boolean attached;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ThemeStore.applySaved(this);
        if (Features.on(this, Features.DASHBOARD) || !SetupReadiness.hasCompletedSetup(this)) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        getWindow().getDecorView().setBackgroundColor(ControlStyle.BACKGROUND);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        startForegroundService(new Intent(this, OverlayService.class).setAction(OverlayService.RESUME));
        attach();
    }

    /** The background service starts within a moment; its settings pages are shown here. */
    private void attach() {
        OverlayService service = OverlayService.current;
        if (service != null && service.controllerOrNull() != null) {
            attached = true;
            setContentView(service.attachHome(this));
        } else if (waited++ < 100 && !isFinishing()) main.postDelayed(this::attach, 50);
    }

    ContextThemeWrapper themed() { return new ContextThemeWrapper(this, ControlStyle.light() ? R.style.SettingsThemeLight : R.style.SettingsTheme); }

    /** A new theme: build the page again in its colours. */
    void rebuild() {
        if (isFinishing() || OverlayService.current == null) return;
        getWindow().getDecorView().setBackgroundColor(ControlStyle.BACKGROUND);
        setContentView(OverlayService.current.attachHome(this));
    }

    @Override protected void onResume() {
        super.onResume();
        if (attached && OverlayService.current != null) OverlayService.current.refreshSettingsPage();
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (OverlayService.current != null) OverlayService.current.detachHome(this);
        super.onDestroy();
    }
}
