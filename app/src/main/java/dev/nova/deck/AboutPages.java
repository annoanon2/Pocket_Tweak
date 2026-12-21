package dev.nova.deck;

import android.widget.Button;
import android.widget.LinearLayout;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Settings → Privacy, Settings → Credits and Settings → Licensing. */
final class AboutPages {
    /** Where PocketTweak's source lives. Empty until it is published. */
    static final String GITHUB_URL = "https://github.com/annoanon2/Pocket_Tweak";

    private AboutPages() {}

    private static final String[][] CREDITS = {
        {"DuoDash", "by gevky — the dual-screen dashboard Pocket_Tweak grew out of."},
        {"RetroidJamesDSP", "by Andiweli, with Retroid integration from kokoko3k's jdsp4rp5 — PocketJDSP is a fork of it."},
        {"RootlessJamesDSP and JamesDSP", "by Tim Schneeberger and James Fung — the audio engine behind PocketJDSP."},
        {"Jesty RP Charging Separation", "by JestyLabs — the reference for charging separation with Retroid's own charge control."},
        {"OdinTools", "by Maximilian Keller (langerhans) — ideas for per-app controls on handhelds."},
        {"libadb-android", "by Muntashir Akon — wireless debugging pairing and the on-device helper connection."},
        {"AndroidHiddenApiBypass, Bouncy Castle, Conscrypt, AndroidX", "by LSPosed, the Legion of the Bouncy Castle, Google and the Android team."},
        {"Fonts", "Tomorrow, JetBrains Mono, Doto, VT323, Space Mono, Space Grotesk, Share Tech Mono and Press Start 2P, under the SIL Open Font License."},
        {"Design", "Inspired by Nothing OS's dot-matrix look."},
    };

    static void credits(OverlayService host, LinearLayout content) {
        host.sectionLabel(content, "Made possible by");
        SettingsKit.note(content, "Pocket_Tweak stands on open-source work by these people and projects. Thank you!");
        for (String[] credit : CREDITS) {
            android.widget.TextView name = SettingsKit.label(content.getContext(), credit[0], 14, ControlStyle.TEXT);
            name.setPadding(0, ControlStyle.dp(content.getContext(), 10), 0, 0);
            content.addView(name, new LinearLayout.LayoutParams(-1, -2));
            SettingsKit.note(content, credit[1]);
        }
    }

    /** Plain-language privacy notice: what each sensitive permission is for, and what never leaves the device. */
    static final String[][] PRIVACY = {
        {"In short",
         "Pocket_Tweak has no accounts, no ads, no analytics and no crash reporting. It collects no logs and sends nothing about you or your device anywhere. "
         + "Your settings stay on this handheld unless you export them yourself."},
        {"Wireless debugging",
         "Android only lets apps change system settings like refresh rate, per-screen brightness or app placement with shell-level access. "
         + "Pocket_Tweak pairs with Android's own Wireless debugging once to start a small helper on this handheld. The connection never leaves the device; "
         + "the helper runs only Pocket_Tweak's own controls, and its pairing key is kept in Pocket_Tweak's private storage. "
         + "With persistent reconnect on, Pocket_Tweak may switch Wireless debugging on briefly after a restart to start the helper again."},
        {"Restricted settings and accessibility",
         "Android blocks sideloaded apps from accessibility until you allow restricted settings. Pocket_Tweak's accessibility service listens for your "
         + "button shortcut and controller input while the dashboard is open, shows the dashboard over other apps, and takes screenshots only when you ask. "
         + "It cannot read the content of other apps' windows, and no keypresses are stored or sent anywhere."},
        {"Screen colours for Ambient LEDs",
         "When the stick LEDs follow the screen, the helper takes a tiny 32 × 18 pixel snapshot of the screen many times a second, turns it into two colours "
         + "for the sticks and throws it away immediately. Nothing is saved, recorded or sent. It only runs while an Ambient LED effect is on."},
        {"Sound for music-reactive LEDs",
         "Music-reactive LEDs measure how loud the sound playing on the handheld is, using Android's audio visualizer. Android files this under the microphone "
         + "permission, but Pocket_Tweak never uses the microphone and never records audio: it reads a loudness level many times a second and keeps nothing."},
        {"Now playing",
         "Notification access lets the music player widget show the song, artist and cover art and control playback. Pocket_Tweak reads media controls only, "
         + "not your other notifications."},
        {"Internet",
         "Pocket_Tweak goes online only for things you turn on: the weather widget asks Open-Meteo for the forecast for the city you search for, or for your approximate "
         + "location if you allow it. If the bundled PocketJDSP is missing, the installer can look up RetroidJamesDSP's latest release on GitHub."},
        {"Files on your handheld",
         "Screenshots, recordings, configuration exports and the error log are only made when you ask for them, and are saved to your own folders "
         + "(Pictures, Movies, Download). Pocket_Tweak never uploads them. The error log is for you to share if you choose to report a problem."},
    };

    static void privacy(OverlayService host, LinearLayout content) {
        for (String[] item : PRIVACY) {
            host.sectionLabel(content, item[0]);
            SettingsKit.note(content, item[1]);
        }
    }

    static void licensing(OverlayService host, LinearLayout content) {
        host.sectionLabel(content, "Open source");
        SettingsKit.note(content, "Pocket_Tweak © 2026 annoanon2. Free software under the GNU General Public License v3.0: you may use, share and change it, and versions you share must stay under the same licence. "
                + (GITHUB_URL.isEmpty() ? "The source code will be available on GitHub (link coming soon)."
                                        : "The source code is available on GitHub: " + GITHUB_URL));
        host.sectionLabel(content, "Made with AI");
        SettingsKit.note(content, "Pocket_Tweak was made with the help of AI. I only wanted it to exist to fix a whole lot of things I wanted from my own device. "
                + "If you are a programmer, I warmly encourage you to fork it or recreate it in human-written code: any human-coded alternative is welcome and encouraged.");
        host.sectionLabel(content, "Licences");
        SettingsKit.note(content, "PocketJDSP, the bundled equalizer, is licensed under the GNU GPL-3.0 like the JamesDSP projects it comes from. "
                + "The libraries and fonts inside Pocket_Tweak keep their own licences, listed below.");
        Button notices = new Button(content.getContext());
        notices.setText("Show third-party licences");
        notices.setTextSize(13);
        host.styleSettingsButton(notices);
        notices.setOnClickListener(v -> {
            DashSheet sheet = new DashSheet(host.dialogContext(), "Third-party licences");
            sheet.note(read(host, "ThirdPartyNotices.txt"));
            sheet.option("Close", false, true, x -> sheet.dialog.dismiss());
            host.showSheet(sheet, 520);
        });
        content.addView(notices, new LinearLayout.LayoutParams(-1, ControlStyle.dp(content.getContext(), 46)));
    }

    private static String read(OverlayService host, String asset) {
        try (InputStream in = host.getAssets().open(asset)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (Exception missing) {
            return "Licence texts are in the app's assets folder.";
        }
    }
}
