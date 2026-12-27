package dev.nova.deck;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * PocketJDSP install from setup or Settings → Audio. PocketJDSP (PocketTweak's fork of
 * RetroidJamesDSP) ships inside PocketTweak as an asset and is handed to Android's package
 * installer, which asks the user to confirm (and, the first time, to allow installs from
 * PocketTweak). Older RetroidJamesDSP installs are still recognised.
 */
final class JamesDspInstaller {
    static final String RELEASES = "https://github.com/Andiweli/RetroidJamesDSP/releases/latest";
    private static final String API = "https://api.github.com/repos/Andiweli/RetroidJamesDSP/releases/latest";
    static final String POCKET_JDSP = "dev.nova.pocketjdsp", ASSET = "pocketjdsp.apk";
    static final String[] PACKAGES = {POCKET_JDSP, "james.dsp", "me.timschneeberger.rootlessjamesdsp"};
    static final String SKIPPED = "jamesDspSkipped";

    interface Progress {
        /** Called on the main thread; finished is true for the last message. */
        void update(String message, boolean finished);
    }

    private static volatile boolean running;

    private JamesDspInstaller() {}

    /** Installed RetroidJamesDSP package name, or null. */
    static String installed(Context context) {
        for (String pkg : PACKAGES)
            try {
                context.getPackageManager().getPackageInfo(pkg, 0);
                return pkg;
            } catch (Exception missing) {
                // try the next one
            }
        return null;
    }

    /** "157 1.1": version code and name of the PocketJDSP inside this app, written when it is put in. */
    static final String VERSION_ASSET = "pocketjdsp.txt";

    /**
     * The version name of the bundled PocketJDSP when it is newer than the installed one, else null.
     * Installing it goes over the old one, with its presets and settings kept.
     */
    static String update(Context context) {
        try (java.util.Scanner bundled = new java.util.Scanner(context.getAssets().open(VERSION_ASSET), "UTF-8")) {
            return newer(bundled.nextLine(), context.getPackageManager().getPackageInfo(POCKET_JDSP, 0).getLongVersionCode());
        } catch (Exception notInstalledOrNotBundled) {
            return null;
        }
    }

    static String newer(String bundled, long installed) {
        String[] parts = bundled == null ? new String[0] : bundled.trim().split(" ", 2);
        try {
            return parts.length == 2 && Long.parseLong(parts[0]) > installed ? parts[1] : null;
        } catch (NumberFormatException broken) {
            return null;
        }
    }

    static boolean skipped(Context context) {
        return context.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean(SKIPPED, false);
    }

    static void setSkipped(Context context, boolean skipped) {
        context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean(SKIPPED, skipped).apply();
    }

    static boolean busy() {
        return running;
    }

    /** The asset to install from a release: prefer a Retroid release build, never a debug one. */
    static int pickApk(String[] names) {
        int best = -1, bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < names.length; i++) {
            String name = names[i] == null ? "" : names[i].toLowerCase(Locale.ROOT);
            if (!name.endsWith(".apk"))
                continue;
            int score = 0;
            if (name.contains("retroid")) score += 4;
            if (name.contains("release")) score += 2;
            if (name.contains("debug")) score -= 8;
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    static void openReleases(Context context) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException noBrowser) {
            Toast.makeText(context, "Open " + RELEASES + " in a browser", Toast.LENGTH_LONG).show();
        }
    }

    static void install(Context context, Progress progress) {
        if (running)
            return;
        running = true;
        Context app = context.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        if (bundled(app)) {
            progress.update("Installing PocketJDSP…", false);
            new Thread(() -> {
                String failure = null;
                try (InputStream in = app.getAssets().open(ASSET)) {
                    commit(app, in, -1);
                } catch (Exception error) {
                    failure = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
                }
                running = false;
                String failed = failure;
                main.post(() -> progress.update(failed == null ? "Confirm the install in Android's installer."
                        : "PocketJDSP could not be installed (" + failed + ").", true));
            }, "pockettweak-pocketjdsp").start();
            return;
        }
        progress.update("Finding the latest RetroidJamesDSP…", false);
        new Thread(() -> {
            String failure = null;
            try {
                JSONObject release = new JSONObject(read(API));
                JSONArray assets = release.getJSONArray("assets");
                String[] names = new String[assets.length()];
                for (int i = 0; i < names.length; i++)
                    names[i] = assets.getJSONObject(i).optString("name");
                int pick = pickApk(names);
                if (pick < 0)
                    throw new IllegalStateException("The latest release has no APK");
                JSONObject asset = assets.getJSONObject(pick);
                String version = release.optString("tag_name", "");
                main.post(() -> progress.update("Downloading RetroidJamesDSP " + version + "…", false));
                PackageInstaller installer = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                long size = asset.optLong("size", -1);
                if (size > 0)
                    params.setSize(size);
                int id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    HttpURLConnection connection = open(asset.getString("browser_download_url"));
                    try (InputStream in = connection.getInputStream();
                         OutputStream out = session.openWrite("base.apk", 0, size)) {
                        byte[] buffer = new byte[64 * 1024];
                        for (int n; (n = in.read(buffer)) > 0;)
                            out.write(buffer, 0, n);
                        session.fsync(out);
                    } finally {
                        connection.disconnect();
                    }
                    Intent status = new Intent(app, InstallStatusReceiver.class);
                    PendingIntent pending = PendingIntent.getBroadcast(app, id, status,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                    session.commit(pending.getIntentSender());
                }
            } catch (Exception error) {
                failure = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
            }
            running = false;
            String failed = failure;
            main.post(() -> {
                if (failed == null) {
                    progress.update("Confirm the install in Android's installer.", true);
                } else {
                    progress.update("Could not download it here (" + failed + "). Opening the release page instead.", true);
                    openReleases(app);
                }
            });
        }, "pockettweak-jamesdsp").start();
    }

    static boolean bundled(Context context) {
        try (InputStream ignored = context.getAssets().open(ASSET)) {
            return true;
        } catch (Exception missing) {
            return false;
        }
    }

    /** Streams an APK into a package-installer session and commits it (Android then asks to confirm). */
    private static void commit(Context app, InputStream in, long size) throws Exception {
        PackageInstaller installer = app.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if (size > 0)
            params.setSize(size);
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (OutputStream out = session.openWrite("base.apk", 0, size)) {
                byte[] buffer = new byte[64 * 1024];
                for (int n; (n = in.read(buffer)) > 0;)
                    out.write(buffer, 0, n);
                session.fsync(out);
            }
            Intent status = new Intent(app, InstallStatusReceiver.class);
            PendingIntent pending = PendingIntent.getBroadcast(app, id, status,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            session.commit(pending.getIntentSender());
        }
    }

    private static HttpURLConnection open(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "PocketTweak");
        connection.setRequestProperty("Accept", "application/vnd.github+json, */*");
        int code = connection.getResponseCode();
        if (code / 100 != 2)
            throw new IllegalStateException("HTTP " + code);
        return connection;
    }

    private static String read(String address) throws Exception {
        HttpURLConnection connection = open(address);
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            for (int n; (n = in.read(buffer)) > 0;)
                out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } finally {
            connection.disconnect();
        }
    }

    /** Package installer results: shows Android's confirmation screen, then the outcome. */
    public static final class InstallStatusReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                // Android first sends the user to "Install unknown apps" for PocketTweak.
                if (!context.getPackageManager().canRequestPackageInstalls())
                    SetupHints.unknownSources(context);
                Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirm != null)
                    try {
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (RuntimeException blocked) {
                        openReleases(context);
                    }
                return;
            }
            SetupHints.cancel(context, SetupHints.UNKNOWN_SOURCES);
            if (status == PackageInstaller.STATUS_SUCCESS) {
                EqKeepAlive.start(context);
                Toast.makeText(context, "PocketJDSP installed. Open it once to finish its setup.", Toast.LENGTH_LONG).show();
                return;
            }
            String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Toast.makeText(context, "PocketJDSP was not installed" + (message == null ? "" : ": " + message), Toast.LENGTH_LONG).show();
        }
    }
}
