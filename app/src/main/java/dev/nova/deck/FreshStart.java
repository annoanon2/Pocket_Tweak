package dev.nova.deck;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;
import android.widget.LinearLayout;

/**
 * Settings → Reset: as if Pocket_Tweak had just been installed. What it changed on the device goes
 * back first (charging, screen colour, stick lights, helper), because afterwards nothing remembers it.
 */
final class FreshStart {
    /** Runs on after the app is gone, and opens it again. Has to fit Retroid's command length. */
    static final String REOPEN = "(sleep 3; am start -n dev.nova.deck/.MainActivity) >/dev/null 2>&1 &";
    static final String END_HELPER = "for p in $(pidof pockettweak_helper); do kill $p; done";
    private static volatile boolean running;

    private FreshStart() {}

    static void settings(OverlayService host, LinearLayout content) {
        host.sectionLabel(content, "Start over");
        android.widget.Button reset = new android.widget.Button(content.getContext());
        reset.setText("Reset Pocket_Tweak");
        reset.setAllCaps(false);
        host.styleSettingsButton(reset);
        reset.setOnClickListener(v -> ask(host));
        content.addView(reset, new LinearLayout.LayoutParams(-1, Math.round(52 * content.getResources().getDisplayMetrics().density)));
        SettingsKit.note(content, "Erases every setting, layout, theme, LED mix, permission and the pairing, then starts setup from the beginning. "
                + "Screen colour, charging and stick LEDs go back to normal first.\n\n"
                + "Screenshots, recordings and exported backups stay, and so do PocketJDSP and its presets. To keep your settings, export them in Backup & restore first.");
    }

    private static void ask(OverlayService host) {
        DashSheet sheet = new DashSheet(host.dialogContext(), "Erase everything?");
        sheet.note("All settings, layouts, themes, permissions and the pairing are deleted. This can't be undone. "
                + (RootShell.available() ? "Pocket_Tweak closes and opens again with setup." : "Pocket_Tweak closes; open it again to start setup."));
        // Cancel first: a second press on A must not erase anything.
        sheet.option("Cancel", false, true, v -> sheet.dialog.dismiss());
        sheet.option("Erase everything", false, true, v -> { sheet.dialog.dismiss(); start(host); });
        host.showSheet(sheet, 440);
    }

    private static void start(OverlayService host) {
        if (running) return;
        running = true;
        host.message("Resetting…");
        Context app = host.getApplicationContext();
        host.restoreMainScreen();
        Thread worker = new Thread(() -> {
            step("Charging", ChargeSeparation::restoreNow);
            step("Stick lights", () -> StickLights.handBack(app));
            step("Screen colour", () -> ScreenColour.handBack(app));
            // Told to stop, the helper takes its own layers and power settings back.
            step("Helper", () -> RootShell.exec(END_HELPER));
            // Erasing the data doesn't put the second launcher icon back.
            step("Launcher icon", () -> app.getPackageManager().setComponentEnabledSetting(new ComponentName(app.getPackageName(), LauncherIcons.ALIAS),
                    PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP));
            // Retroid's service answers only once the command is over, "&" or not. Waiting for it opened
            // the app before the erasing, which then closed it. It carries on after this app has ended.
            new Thread(() -> step("Reopen", () -> RootShell.exec(REOPEN)), "pockettweak-reopen").start();
            android.os.SystemClock.sleep(300);
            // Same as "Clear storage" in Android's settings; ends the app.
            boolean erased = app.getSystemService(ActivityManager.class).clearApplicationUserData();
            running = false;
            if (!erased) new android.os.Handler(app.getMainLooper()).post(() -> host.message("Android refused. Use App info → Storage → Clear storage."));
        }, "pockettweak-reset");
        worker.start();
    }

    private interface Step { void run() throws Exception; }

    /** One thing that can't be put back must not stop the rest. */
    private static void step(String name, Step step) {
        try {
            step.run();
        } catch (Exception failed) {
            Log.w("NovaDeck", "Reset, " + name + ": " + failed.getMessage());
        }
    }
}
