package dev.nova.deck;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.json.JSONObject;

/**
 * Asks GitHub whether a newer Pocket_Tweak release is out. Off unless switched on in Settings →
 * System → Updates, then at most once a day; it sends nothing but the request itself.
 */
final class UpdateCheck {
    private static final String LATEST = "https://api.github.com/repos/annoanon2/Pocket_Tweak/releases/latest";
    static final String RELEASES = "https://github.com/annoanon2/Pocket_Tweak/releases/latest";
    private static final long DAY = 24 * 60 * 60 * 1000L;

    private UpdateCheck() {}

    static SharedPreferences prefs(Context context) { return context.getApplicationContext().getSharedPreferences("updates", Context.MODE_PRIVATE); }
    static boolean automatic(Context context) { return prefs(context).getBoolean("automatic", false); }
    static void setAutomatic(Context context, boolean on) { prefs(context).edit().putBoolean("automatic", on).apply(); }

    static String installed(Context context) {
        try { return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName; }
        catch (Exception impossible) { return "0"; }
    }

    /** The newer version found by the last check, or "" when this one is up to date. */
    static String available(Context context) {
        String found = prefs(context).getString("found", "");
        return newer(found, installed(context)) ? found : "";
    }

    /** Once a day while switched on; tells the user once per new version. */
    static void daily(Context context, Consumer<String> newVersion) {
        long last = prefs(context).getLong("checkedAt", 0), now = System.currentTimeMillis();
        if (!automatic(context) || now >= last && now - last < DAY) return;
        check(context, result -> {
            String found = available(context);
            if (found.isEmpty() || found.equals(prefs(context).getString("announced", ""))) return;
            prefs(context).edit().putString("announced", found).apply();
            newVersion.accept(found);
        });
    }

    /** Checks now; the message for the user comes back on the main thread. */
    static void check(Context context, Consumer<String> done) {
        Context app = context.getApplicationContext();
        prefs(app).edit().putLong("checkedAt", System.currentTimeMillis()).apply();
        new Thread(() -> {
            String message;
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(LATEST).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(8000);
                connection.setRequestProperty("User-Agent", "Pocket_Tweak");
                try (InputStream in = connection.getInputStream()) {
                    String tag = new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)).optString("tag_name");
                    prefs(app).edit().putString("found", clean(tag)).apply();
                } finally { connection.disconnect(); }
                String found = available(app);
                message = found.isEmpty() ? "You have the latest version" : "Pocket_Tweak " + found + " is available";
            } catch (Exception offline) { message = "Could not reach GitHub"; }
            String text = message;
            new Handler(Looper.getMainLooper()).post(() -> done.accept(text));
        }, "pockettweak-update-check").start();
    }

    /** "v1.2" to "1.2"; anything that isn't a version number becomes "". */
    static String clean(String tag) {
        String value = tag == null ? "" : tag.trim().replaceFirst("^[vV]", "");
        return value.matches("\\d{1,4}(\\.\\d{1,4}){0,3}") ? value : "";
    }

    static boolean newer(String candidate, String current) {
        if (candidate == null || candidate.isEmpty()) return false;
        String[] a = candidate.split("\\."), b = (current == null ? "" : current).split("[^0-9]+");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int left = part(a, i), right = part(b, i);
            if (left != right) return left > right;
        }
        return false;
    }
    private static int part(String[] parts, int i) { try { return i < parts.length ? Integer.parseInt(parts[i]) : 0; } catch (NumberFormatException none) { return 0; } }
}
