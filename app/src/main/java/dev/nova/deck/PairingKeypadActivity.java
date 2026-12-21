package dev.nova.deck;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The pairing keypad as its own screen, for devices with a second screen: Android's Wireless
 * debugging opens on the top screen and this sits on the bottom one, so it needs no overlay or
 * accessibility permission and never covers the code.
 */
public final class PairingKeypadActivity extends Activity {
    static PairingKeypadActivity current;
    private final long session = SystemClock.elapsedRealtimeNanos();
    private PairingCodePanel panel;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ThemeStore.applySaved(this);
        getWindow().setStatusBarColor(ControlStyle.palette().background);
        getWindow().setNavigationBarColor(ControlStyle.palette().background);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ControlStyle.palette().background | 0xff000000);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView hint = SettingsKit.label(this, "On the top screen, tap Pair device with pairing code, then type the code here.",
                13, ControlStyle.MUTED);
        hint.setGravity(Gravity.CENTER);
        int pad = ControlStyle.dp(this, 12);
        hint.setPadding(pad, 0, pad, pad);
        column.addView(hint, new LinearLayout.LayoutParams(ControlStyle.dp(this, 360), -2));
        panel = new PairingCodePanel(this, new PairingCodePanel.Host() {
            @Override public void submit(String reply) {
                BridgeActivationService.submitPanelPairing(PairingKeypadActivity.this, reply, session);
            }
            @Override public void cancel() {
                finish();
            }
            @Override public void dragBy(float dx, float dy) {
            }
        });
        column.addView(panel, new LinearLayout.LayoutParams(ControlStyle.dp(this, 310), -2));
        root.addView(column, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        setContentView(root);
        Fonts.apply(root);
        current = this;
    }

    /** A pairing attempt from this keypad finished. */
    void result(long from, boolean success, String detail) {
        if (from != session || panel == null)
            return;
        panel.showResult(success, detail);
        if (success)
            panel.postDelayed(this::finish, 1200);
    }

    @Override
    protected void onDestroy() {
        if (panel != null)
            panel.clearSensitive();
        if (current == this)
            current = null;
        super.onDestroy();
    }
}
