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

    static final String OBTAINIUM_HOME = "https://github.com/ImranR98/Obtainium";

    /**
     * Obtainium's "add app" link with the settings filled in: Pocket_Tweak's releases also carry the
     * PocketJDSP APK, so the filter makes Obtainium pick the Pocket_Tweak one.
     */
    static String obtainiumLink() {
        String settings = "{\"apkFilterRegEx\":\"Pocket_Tweak\",\"invertAPKFilter\":false}";
        String app = "{\"id\":\"dev.nova.deck\",\"url\":\"" + GITHUB_URL + "\",\"author\":\"annoanon2\",\"name\":\"Pocket_Tweak\","
                + "\"additionalSettings\":" + org.json.JSONObject.quote(settings) + "}";
        return "obtainium://app/" + android.net.Uri.encode(app);
    }

    private static final String[][] CREDITS = {
        {"DuoDash", "by gevky — the dual-screen dashboard Pocket_Tweak grew out of."},
        {"RetroidJamesDSP", "by Andiweli, with Retroid integration from kokoko3k's jdsp4rp5 — PocketJDSP is a fork of it."},
        {"RootlessJamesDSP and JamesDSP", "by Tim Schneeberger and James Fung — the audio engine behind PocketJDSP."},
        {"Jesty RP Charging Separation", "by JestyLabs — the reference for charging separation with Retroid's own charge control."},
        {"OdinTools", "by Maximilian Keller (langerhans) — ideas for per-app controls on handhelds."},
        {"ROCKNIX", "and Teguh Sobirin — their open HTR3212 driver showed how the four LEDs around each stick are wired."},
        {"libadb-android", "by Muntashir Akon — wireless debugging pairing and the on-device helper connection."},
        {"AndroidHiddenApiBypass, Bouncy Castle, Conscrypt, AndroidX", "by LSPosed, the Legion of the Bouncy Castle, Google and the Android team."},
        {"Fonts", "Tomorrow, JetBrains Mono, Doto, VT323, Space Mono, Space Grotesk, Share Tech Mono and Press Start 2P, under the SIL Open Font License."},
        {"Midsummer night", "the picture in Pocket_Colour, drawn after Nikolai Astrup's bonfire paintings (1880–1928)."},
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
         + "location if you allow it. The update notice asks GitHub once a day for the latest release number. If the bundled PocketJDSP is missing, the installer can look up RetroidJamesDSP's latest release on GitHub."},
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

    private static void action(OverlayService host, LinearLayout content, String label, Runnable action) {
        Button button = new Button(content.getContext());
        button.setText(label);
        button.setTextSize(13);
        host.styleSettingsButton(button);
        button.setOnClickListener(v -> action.run());
        content.addView(button, new LinearLayout.LayoutParams(-1, ControlStyle.dp(content.getContext(), 46)));
    }

    static void report(OverlayService host, LinearLayout content) {
        host.sectionLabel(content, "Something not working?");
        action(host, content, "Report a problem", () -> ProblemReport.open(host));
        SettingsKit.note(content, "Opens a new GitHub issue with your device, firmware and app version filled in. You see everything before you post it.");
    }

    /** Settings → System → Updates: the update notice, and Obtainium. */
    static void obtainium(OverlayService host, LinearLayout content) {
        String found = UpdateCheck.available(host);
        host.sectionLabel(content, "Pocket_Tweak " + UpdateCheck.installed(host));
        if (!found.isEmpty()) {
            SettingsKit.note(content, "Version " + found + " is available. Install it over this one and your settings are kept.");
            action(host, content, "Open the " + found + " release", () -> host.openUri(android.net.Uri.parse(UpdateCheck.RELEASES)));
        }
        action(host, content, "Check for updates", () -> UpdateCheck.check(host, message -> { host.message(message); host.refreshSettingsPage(); }));
        host.settingSwitch(content, "Tell me about new versions", UpdateCheck.automatic(host), on -> {
            UpdateCheck.setAutomatic(host, on);
            if (on) UpdateCheck.check(host, message -> { host.message(message); host.refreshSettingsPage(); });
        });
        SettingsKit.note(content, "Asks GitHub for the latest release number once a day. Off by default.");
        host.sectionLabel(content, "Obtainium");
        SettingsKit.note(content, "Obtainium is a free app that installs updates straight from GitHub. Add Pocket_Tweak to it and it tells you when "
                + "a new release is out and installs it for you, with your settings kept.");
        Button add = new Button(content.getContext());
        add.setText("Add Pocket_Tweak to Obtainium");
        add.setTextSize(13);
        host.styleSettingsButton(add);
        add.setOnClickListener(v -> {
            if (host.openUri(android.net.Uri.parse(obtainiumLink())))
                return;
            host.message("Obtainium isn't installed yet: get it first, then tap this again");
            host.openUri(android.net.Uri.parse(OBTAINIUM_HOME));
        });
        content.addView(add, new LinearLayout.LayoutParams(-1, ControlStyle.dp(content.getContext(), 46)));
        SettingsKit.note(content, "Don't have Obtainium? Get it from its GitHub page or F-Droid, then come back and tap the button. "
                + "Obtainium picks the Pocket_Tweak download from each release; PocketJDSP comes bundled inside it.");
        Button get = new Button(content.getContext());
        get.setText("Get Obtainium");
        get.setTextSize(13);
        host.styleSettingsButton(get);
        get.setOnClickListener(v -> host.openUri(android.net.Uri.parse(OBTAINIUM_HOME)));
        content.addView(get, new LinearLayout.LayoutParams(-1, ControlStyle.dp(content.getContext(), 46)));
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
