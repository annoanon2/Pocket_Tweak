package dev.nova.deck;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import android.os.Build;

/** "Report a problem": opens a new GitHub issue with the device details filled in. The user reviews and posts it. */
final class ProblemReport {
    private ProblemReport() {}

    static String body(String app, String device, String android, String firmware, String features, boolean connected, boolean hasLog) {
        return "**What happened?**\n\n\n**What did you expect?**\n\n\n**How can it be repeated?**\n1. \n\n---\n"
                + "- Pocket_Tweak: " + app + "\n- Device: " + device + "\n- Android: " + android + "\n- Firmware: " + firmware
                + "\n- Features on: " + (features.isEmpty() ? "none" : features) + "\n- System controls: " + (connected ? "connected" : "not connected") + "\n"
                + (hasLog ? "\n**Setup log** (it is on your clipboard, paste it here)\n\n" : "");
    }

    static Uri link(String body) { return Uri.parse(AboutPages.GITHUB_URL + "/issues/new?body=" + Uri.encode(body)); }

    static void open(OverlayService host) {
        String log = OnDeviceBridge.setupLog(host);
        DeckController controller = host.controllerOrNull();
        String body = body(UpdateCheck.installed(host), (Build.MANUFACTURER + " " + Build.MODEL).trim(), Build.VERSION.RELEASE, Build.DISPLAY,
                Features.format(Features.chosen(host)), controller != null && controller.state.bridgeReady, log != null);
        if (log != null) {
            ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Pocket_Tweak setup log", log));
        }
        if (host.openUri(link(body))) host.message(log != null ? "Setup log copied. Paste it into the report" : "Describe the problem, then submit");
        else host.message("No browser found. Report problems at github.com/annoanon2/Pocket_Tweak/issues");
    }
}
