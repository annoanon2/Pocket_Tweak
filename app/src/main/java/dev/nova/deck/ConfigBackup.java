package dev.nova.deck;

import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.Button;
import android.widget.LinearLayout;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Settings → Configuration: every PocketTweak setting (themes, layouts, LEDs, hotkeys…), the
 * floating button image and PocketJDSP's own profiles, in one file in Downloads; and back.
 * Pairing keys and setup progress stay out: they belong to this device.
 */
final class ConfigBackup {
    static final String FORMAT = "pockettweak-config";
    private static final Uri JDSP = Uri.parse("content://dev.nova.pocketjdsp.backup");

    private ConfigBackup() {}

    static void settings(OverlayService host, LinearLayout content) {
        host.sectionLabel(content, "Back up");
        SettingsKit.note(content, "Export saves all your Pocket_Tweak settings (themes, dashboards, LEDs, hotkeys, the floating button) "
                + "and PocketJDSP's profiles to a file in Downloads. Import loads such a file, here or on another handheld.");
        Button export = button(host, content, "Export configuration");
        export.setOnClickListener(v -> {
            // Close the dashboard so the notification confirming the export is in view.
            host.closeDashboardForAction();
            try {
                Uri file = exportUri(host);
                notifyExported(host, file, lastName);
            } catch (Exception failed) {
                host.message("Export failed: " + failed.getMessage());
            }
        });
        Button asApp = button(host, content, "Export as an installable app");
        asApp.setOnClickListener(v -> {
            host.closeDashboardForAction();
            host.startActivity(new Intent(host, ConfigImportActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(ConfigImportActivity.EXPORT_APP, true));
        });
        SettingsKit.note(content, "A copy of Pocket_Tweak that starts with these settings. Install it on another handheld, or after a reset before you finish setup. "
                + "Permissions and pairing still go through setup. Anyone you give it to gets your settings with it.");
        Button importButton = button(host, content, "Import configuration");
        importButton.setOnClickListener(v -> {
            host.closeDashboardForAction();
            Intent pick = new Intent(host, ConfigImportActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            host.startActivity(pick);
            BottomHint.show(host, "Please select your profile export", 3);
        });
        SettingsKit.note(content, "Importing replaces the settings in the file and restarts the dashboard. Pairing and setup aren't touched.");
    }

    private static Button button(OverlayService host, LinearLayout content, String label) {
        Button button = new Button(content.getContext());
        button.setText(label);
        button.setTextSize(13);
        host.styleSettingsButton(button);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, ControlStyle.dp(content.getContext(), 46));
        params.topMargin = ControlStyle.dp(content.getContext(), 6);
        content.addView(button, params);
        return button;
    }

    static boolean skipped(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("setup_readiness") || lower.equals("bridge_activation") || lower.equals("mainactivity")
                || lower.contains("adb") || lower.contains("token") || lower.contains("crash") || lower.contains("webview");
    }

    private static String lastName = "";

    static Uri exportUri(Context context) throws Exception {
        lastName = export(context);
        return lastUri;
    }

    private static Uri lastUri;

    /** "Exported" notification; tapping it opens the file's folder (Downloads). */
    static void notifyExported(Context context, Uri file, String name) {
        try {
            android.app.NotificationManager manager = context.getSystemService(android.app.NotificationManager.class);
            android.app.NotificationChannel channel = new android.app.NotificationChannel("backup", "Configuration backups",
                    android.app.NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(null, null);
            manager.createNotificationChannel(channel);
            Intent open = new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            android.app.Notification done = new android.app.Notification.Builder(context, "backup").setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle("Configuration exported").setContentText("Saved to Download/" + name)
                    .setAutoCancel(true).setTimeoutAfter(60_000)
                    .setContentIntent(android.app.PendingIntent.getActivity(context, 91, open,
                            android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT))
                    .build();
            manager.notify(91, done);
        } catch (RuntimeException noNotifications) {
            android.widget.Toast.makeText(context, "Saved to Download/" + name, android.widget.Toast.LENGTH_LONG).show();
        }
    }

    /** Writes the backup to Downloads; returns its file name. */
    static String export(Context context) throws Exception {
        String json = build(context).toString(1);
        String name = "PocketTweak-config-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date()) + ".json";
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, name);
        values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
        values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        Uri uri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null)
            throw new IllegalStateException("Downloads isn't available");
        try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
        }
        lastUri = uri;
        return name;
    }

    static String appName(Context context) {
        return "Pocket_Tweak-" + version(context) + "-my-settings.apk";
    }

    /** Writes this app's APK with the configuration inside to the place picked in Android's save dialog. */
    static void exportApp(Context app, Uri target) {
        toast(app, "Saving the app\u2026");
        new Thread(() -> {
            String result;
            try {
                try (OutputStream file = app.getContentResolver().openOutputStream(target, "rwt")) {
                    if (file == null) throw new java.io.IOException("the file can't be opened");
                    OutputStream out = new java.io.BufferedOutputStream(file, 1 << 16);
                    ConfigApk.write(new File(app.getApplicationInfo().sourceDir), build(app).toString(), out);
                    out.flush();
                }
                result = "Saved. It installs Pocket_Tweak with your settings.";
            } catch (Exception failed) {
                android.util.Log.w("NovaDeck", "Export as an app", failed);
                try { android.provider.DocumentsContract.deleteDocument(app.getContentResolver(), target); } catch (Exception stays) { /* an empty file is left */ }
                result = "Export failed: " + (failed.getMessage() == null ? failed.getClass().getSimpleName() : failed.getMessage());
            }
            toast(app, result);
        }, "pockettweak-export-app").start();
    }

    private static void toast(Context app, String text) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show());
    }

    private static File waiting(Context context) { return new File(context.getFilesDir(), "jdsp-waiting.json"); }

    /** Equalizer profiles that came before PocketJDSP was installed. */
    static void deliverWaiting(Context context) {
        File file = waiting(context);
        if (!file.isFile()) return;
        try {
            Bundle extras = new Bundle();
            extras.putString("json", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            if (context.getContentResolver().call(JDSP, "import", null, extras) != null) file.delete();
        } catch (Exception notInstalled) {
            // still waiting
        }
    }

    static JSONObject build(Context context) throws Exception {
        JSONObject root = new JSONObject().put("format", FORMAT).put("version", 1)
                .put("app", version(context)).put("device", DeviceCheck.name());
        JSONObject prefs = new JSONObject();
        File dir = new File(context.getApplicationInfo().dataDir, "shared_prefs");
        File[] files = dir.listFiles();
        if (files != null)
            for (File file : files) {
                String name = file.getName();
                if (!name.endsWith(".xml"))
                    continue;
                name = name.substring(0, name.length() - 4);
                if (skipped(name))
                    continue;
                prefs.put(name, encode(context.getSharedPreferences(name, Context.MODE_PRIVATE).getAll()));
            }
        root.put("prefs", prefs);
        File handle = FloatingImage.file(context);
        if (handle.isFile() && handle.length() < 2_000_000)
            root.put("handleImage", Base64.encodeToString(Files.readAllBytes(handle.toPath()), Base64.NO_WRAP));
        try {
            Bundle reply = context.getContentResolver().call(JDSP, "export", null, null);
            if (reply != null && reply.getString("json") != null)
                root.put("pocketjdsp", new JSONObject(reply.getString("json")));
        } catch (Exception notInstalled) {
            // PocketJDSP missing or too old: the rest still backs up
        }
        return root;
    }

    private static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception unknown) {
            return "";
        }
    }

    static JSONObject encode(Map<String, ?> all) throws Exception {
        JSONObject out = new JSONObject();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            Object value = entry.getValue();
            JSONObject typed = new JSONObject();
            if (value instanceof Boolean) typed.put("t", "b").put("v", value);
            else if (value instanceof Integer) typed.put("t", "i").put("v", value);
            else if (value instanceof Long) typed.put("t", "l").put("v", value);
            else if (value instanceof Float) typed.put("t", "f").put("v", ((Float) value).doubleValue());
            else if (value instanceof String) typed.put("t", "s").put("v", value);
            else if (value instanceof Set) typed.put("t", "ss").put("v", new JSONArray((Set<?>) value));
            else continue;
            out.put(entry.getKey(), typed);
        }
        return out;
    }

    /** Applies a backup: settings in the file replace the current ones. */
    static void restore(Context context, String text) throws Exception {
        JSONObject root = new JSONObject(text);
        if (!FORMAT.equals(root.optString("format")))
            throw new IllegalArgumentException("Not a Pocket_Tweak configuration file");
        JSONObject prefs = root.optJSONObject("prefs");
        if (prefs != null)
            for (Iterator<String> names = prefs.keys(); names.hasNext();) {
                String name = names.next();
                if (skipped(name) || !name.matches("[A-Za-z0-9_.-]+"))
                    continue;
                SharedPreferences.Editor edit = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit();
                JSONObject values = prefs.getJSONObject(name);
                for (Iterator<String> keys = values.keys(); keys.hasNext();) {
                    String key = keys.next();
                    JSONObject typed = values.getJSONObject(key);
                    switch (typed.optString("t")) {
                        case "b": edit.putBoolean(key, typed.getBoolean("v")); break;
                        case "i": edit.putInt(key, typed.getInt("v")); break;
                        case "l": edit.putLong(key, typed.getLong("v")); break;
                        case "f": edit.putFloat(key, (float) typed.getDouble("v")); break;
                        case "s": edit.putString(key, typed.getString("v")); break;
                        case "ss": {
                            JSONArray array = typed.getJSONArray("v");
                            Set<String> set = new HashSet<>();
                            for (int i = 0; i < array.length(); i++)
                                set.add(array.getString(i));
                            edit.putStringSet(key, set);
                            break;
                        }
                        default: break;
                    }
                }
                edit.commit();
            }
        String image = root.optString("handleImage", "");
        if (!image.isEmpty())
            Files.write(FloatingImage.file(context).toPath(), Base64.decode(image, Base64.DEFAULT));
        JSONObject jdsp = root.optJSONObject("pocketjdsp");
        if (jdsp != null)
            try {
                Bundle extras = new Bundle();
                extras.putString("json", jdsp.toString());
                context.getContentResolver().call(JDSP, "import", null, extras);
            } catch (Exception notInstalled) {
                // PocketJDSP isn't installed yet: its part waits for it.
                Files.write(waiting(context).toPath(), jdsp.toString().getBytes(StandardCharsets.UTF_8));
            }
    }
}
