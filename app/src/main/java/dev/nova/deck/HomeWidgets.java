package dev.nova.deck;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Dashboard widgets that show live information: a clock (analog or digital), Now playing
 * (Android media sessions) and Weather (Open-Meteo, no account needed). They appear as regular
 * dashboard tiles, so moving, resizing, removing and controller focus work as for any control.
 */
final class HomeWidgets {
    static final String CLOCK = "clock", MEDIA = "media", WEATHER = "weather", LIGHTS = "lights",
                        PLAYER = "player", MIXER = "mixer", LAUNCH_TOP = "launch_top", LOCK_INPUT = "lock_input";
    static final String PREFS = "widgets";
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService network = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "pockettweak-weather");
        thread.setDaemon(true);
        return thread;
    });
    /** Redraws the dashboard; set by the service while the dashboard is open. */
    static Runnable onChange;

    private HomeWidgets() {}

    static boolean isWidget(String id) {
        return CLOCK.equals(id) || MEDIA.equals(id) || WEATHER.equals(id) || LIGHTS.equals(id)
                || PLAYER.equals(id) || MIXER.equals(id);
    }

    static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void changed() {
        Runnable listener = onChange;
        if (listener != null)
            main.post(listener);
    }

    /** Icon drawn in the tile's icon slot; reads live state every time it draws. */
    static Drawable icon(Context context, String id) {
        return new WidgetGlyph(context.getApplicationContext(), id);
    }

    static String title(Context context, String id) {
        switch (id) {
            case CLOCK:
                return android.text.format.DateFormat.getTimeFormat(context).format(new Date());
            case MEDIA:
                return media.title.isEmpty() ? "Nothing playing" : media.title;
            case LIGHTS:
                return "LEDs";
            case PLAYER:
                return media.title.isEmpty() ? "Nothing playing" : media.title;
            case MIXER:
                return "Volume mixer";
            default:
                return weatherTitle(context);
        }
    }

    static String detail(Context context, String id) {
        switch (id) {
            case CLOCK:
                return new SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(new Date());
            case MEDIA:
                if (!media.allowed)
                    return "Tap to allow media access";
                return media.title.isEmpty() ? "Play something to see it here"
                        : (media.playing ? "▶ " : "❚❚ ") + (media.artist.isEmpty() ? media.app : media.artist);
            case LIGHTS:
                return StickLights.summary(context);
            case PLAYER:
                if (!media.allowed)
                    return "Tap to allow media access";
                if (SleepTimer.active())
                    return SleepTimer.label();
                return media.title.isEmpty() ? "Play something to control it here"
                        : media.artist.isEmpty() ? appName(context, media.app) : media.artist;
            case MIXER:
                return "Each app's volume";
            default:
                return weatherDetail(context);
        }
    }

    // ---- Clock ---------------------------------------------------------------------------------

    static boolean analog(Context context) {
        return prefs(context).getBoolean("clockAnalog", false);
    }

    static void setAnalog(Context context, boolean analog) {
        prefs(context).edit().putBoolean("clockAnalog", analog).apply();
        changed();
    }

    // ---- Now playing ---------------------------------------------------------------------------

    private static final class MediaState {
        boolean allowed, playing;
        String title = "", artist = "", app = "";
        MediaController controller;
        android.graphics.Bitmap art;
        long duration = -1, position = -1, positionAt;
        float speed = 1f;
    }

    /** Album art of what is playing, or null. */
    static android.graphics.Bitmap art() {
        return media.art;
    }

    /** Playback progress 0-1, or -1 when unknown. Extrapolated while playing. */
    static float progress() {
        if (media.duration <= 0 || media.position < 0)
            return -1f;
        long now = android.os.SystemClock.elapsedRealtime();
        long position = media.position + (media.playing ? (long) ((now - media.positionAt) * media.speed) : 0);
        return Math.max(0f, Math.min(1f, position / (float) media.duration));
    }

    /** Jumps to a point in the track (0–1), like a media notification's seek bar. */
    static void seek(float fraction) {
        MediaController controller = media.controller;
        if (controller == null || media.duration <= 0)
            return;
        long target = (long) (media.duration * Math.max(0f, Math.min(1f, fraction)));
        try {
            controller.getTransportControls().seekTo(target);
            media.position = target;
            media.positionAt = android.os.SystemClock.elapsedRealtime();
            changed();
        } catch (RuntimeException ignored) {
            // the app doesn't allow seeking
        }
    }

    static long durationMs() {
        return Math.max(0, media.duration);
    }

    /** 83 000 → "1:23"; an hour or more → "1:02:03". */
    static String time(long ms) {
        long seconds = Math.max(0, ms / 1000), minutes = seconds / 60, hours = minutes / 60;
        return hours > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes % 60, seconds % 60)
                : String.format(Locale.ROOT, "%d:%02d", minutes, seconds % 60);
    }

    static boolean playing() {
        return media.playing;
    }

    static boolean hasMedia() {
        return media.controller != null && !media.title.isEmpty();
    }

    private static String appName(Context context, String pkg) {
        try {
            return context.getPackageManager().getApplicationLabel(
                    context.getPackageManager().getApplicationInfo(pkg, 0)).toString();
        } catch (Exception unknown) {
            return pkg == null ? "" : pkg;
        }
    }

    private static MediaState media = new MediaState();
    private static final String SAMPLE_WEATHER = "{\"current\":{\"temperature_2m\":12,\"weather_code\":3,\"is_day\":1},"
            + "\"daily\":{\"temperature_2m_max\":[14],\"temperature_2m_min\":[7]}}";
    private static boolean sample;

    /** Runs a drawing with a made-up song and weather in place of the real ones (main thread). */
    static void withSample(android.graphics.Bitmap cover, Runnable drawing) {
        MediaState real = media;
        MediaState shown = new MediaState();
        shown.allowed = true;
        shown.playing = true;
        shown.title = "Theme";
        shown.artist = "annoanon.bandcamp.com";
        shown.art = cover;
        shown.duration = 273000;
        shown.position = 161000;
        shown.positionAt = android.os.SystemClock.elapsedRealtime();
        media = shown;
        sample = true;
        try {
            drawing.run();
        } finally {
            media = real;
            sample = false;
        }
    }
    private static android.graphics.Bitmap lastRawArt, lastTrimmedArt;
    private static MediaSessionManager sessions;
    private static MediaSessionManager.OnActiveSessionsChangedListener sessionListener;
    private static final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            choose();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            choose();
        }

        @Override
        public void onSessionDestroyed() {
            followed.removeIf(controller -> {
                try {
                    controller.getPlaybackState();
                    return false;
                } catch (RuntimeException gone) {
                    return true;
                }
            });
            choose();
        }
    };
    /** Every active session is followed, so the player switches to whichever one starts playing. */
    private static final List<MediaController> followed = new java.util.ArrayList<>();

    static ComponentName listener(Context context) {
        return new ComponentName(context, MediaListenerService.class);
    }

    /** Starts following media sessions while the dashboard is open. */
    static void startMedia(Context context) {
        stopMedia();
        sessions = (MediaSessionManager) context.getSystemService(Context.MEDIA_SESSION_SERVICE);
        try {
            sessionListener = controllers -> pick(controllers);
            sessions.addOnActiveSessionsChangedListener(sessionListener, listener(context), main);
            media.allowed = true;
            pick(sessions.getActiveSessions(listener(context)));
        } catch (SecurityException notAllowed) {
            media.allowed = false;
            sessionListener = null;
            changed();
        }
    }

    static void stopMedia() {
        if (sessions != null && sessionListener != null)
            try {
                sessions.removeOnActiveSessionsChangedListener(sessionListener);
            } catch (RuntimeException ignored) {
            }
        for (MediaController controller : followed)
            try {
                controller.unregisterCallback(controllerCallback);
            } catch (RuntimeException ignored) {
            }
        followed.clear();
        media.controller = null;
        sessionListener = null;
    }

    static boolean mediaAllowed() {
        return media.allowed;
    }

    private static void pick(List<MediaController> controllers) {
        for (MediaController controller : followed)
            try {
                controller.unregisterCallback(controllerCallback);
            } catch (RuntimeException ignored) {
            }
        followed.clear();
        if (controllers != null)
            for (MediaController controller : controllers) {
                followed.add(controller);
                controller.registerCallback(controllerCallback, main);
            }
        choose();
    }

    /** The session that is playing; otherwise the one already shown; otherwise the newest. */
    private static void choose() {
        MediaController best = null;
        for (MediaController controller : followed) {
            PlaybackState state;
            try {
                state = controller.getPlaybackState();
            } catch (RuntimeException gone) {
                continue;
            }
            if (state != null && state.getState() == PlaybackState.STATE_PLAYING) {
                best = controller;
                break;
            }
        }
        if (best == null && media.controller != null)
            for (MediaController controller : followed)
                if (controller.getSessionToken().equals(media.controller.getSessionToken()))
                    best = controller;
        if (best == null && !followed.isEmpty())
            best = followed.get(0);
        media.controller = best;
        readMedia();
    }

    private static void readMedia() {
        MediaController controller = media.controller;
        media.title = "";
        media.artist = "";
        media.app = "";
        media.playing = false;
        media.art = null;
        media.duration = -1;
        media.position = -1;
        if (controller != null) {
            MediaMetadata data = controller.getMetadata();
            if (data != null) {
                media.title = nonNull(data.getString(MediaMetadata.METADATA_KEY_TITLE));
                media.artist = nonNull(data.getString(MediaMetadata.METADATA_KEY_ARTIST));
                if (media.artist.isEmpty())
                    media.artist = nonNull(data.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST));
                android.graphics.Bitmap art = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null)
                    art = data.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (art == null)
                    art = data.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                // Video thumbnails often arrive letterboxed in a square: cut the bars so the
                // picture fills the cover instead of shrinking inside it.
                if (art != lastRawArt) {
                    lastRawArt = art;
                    lastTrimmedArt = art == null ? null : ArtTrim.trim(art);
                }
                media.art = lastTrimmedArt;
                media.duration = data.getLong(MediaMetadata.METADATA_KEY_DURATION);
            }
            PlaybackState state = controller.getPlaybackState();
            media.playing = state != null && state.getState() == PlaybackState.STATE_PLAYING;
            if (state != null) {
                media.position = state.getPosition();
                media.positionAt = state.getLastPositionUpdateTime();
                media.speed = state.getPlaybackSpeed() == 0 ? 1f : state.getPlaybackSpeed();
            }
            media.app = controller.getPackageName();
        }
        AlbumTheme.artChanged(media.art);
        changed();
    }

    /** What the playing app wants opened (its player screen), or null when nothing is playing. */
    static android.app.PendingIntent sessionActivity() {
        MediaController controller = media.controller;
        try {
            return controller == null ? null : controller.getSessionActivity();
        } catch (RuntimeException gone) {
            return null;
        }
    }

    /** The package of the app the player is following ("" when none). */
    static String playingApp() {
        return media.controller == null ? "" : nonNull(media.controller.getPackageName());
    }

    static void playPause() {
        MediaController controller = media.controller;
        if (controller == null)
            return;
        if (media.playing)
            controller.getTransportControls().pause();
        else
            controller.getTransportControls().play();
    }

    static void next() {
        if (media.controller != null)
            media.controller.getTransportControls().skipToNext();
    }

    static void previous() {
        if (media.controller != null)
            media.controller.getTransportControls().skipToPrevious();
    }

    // ---- Weather -------------------------------------------------------------------------------

    static final class Place {
        final String name;
        final double latitude, longitude;

        Place(String name, double latitude, double longitude) {
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    interface Places {
        void found(List<Place> places, String error);
    }

    static boolean fahrenheit(Context context) {
        return prefs(context).getBoolean("fahrenheit", false);
    }

    static void setFahrenheit(Context context, boolean on) {
        prefs(context).edit().putBoolean("fahrenheit", on).remove("weatherJson").apply();
        refreshWeather(context, true);
    }

    static boolean useLocation(Context context) {
        return prefs(context).getBoolean("useLocation", false);
    }

    static void setUseLocation(Context context, boolean on) {
        prefs(context).edit().putBoolean("useLocation", on).remove("weatherJson").apply();
        refreshWeather(context, true);
    }

    static String placeName(Context context) {
        return prefs(context).getString("placeName", "");
    }

    static void choosePlace(Context context, Place place) {
        prefs(context).edit().putString("placeName", place.name)
                .putString("lat", Double.toString(place.latitude))
                .putString("lon", Double.toString(place.longitude))
                .putBoolean("useLocation", false).remove("weatherJson").apply();
        refreshWeather(context, true);
    }

    /** Looks up places by name with Open-Meteo's geocoding service. */
    static void search(String query, Places result) {
        network.execute(() -> {
            List<Place> places = new ArrayList<>();
            String error = null;
            try {
                String url = "https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&format=json&name="
                        + URLEncoder.encode(query.trim(), "UTF-8");
                JSONArray list = new JSONObject(get(url)).optJSONArray("results");
                if (list != null)
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject item = list.getJSONObject(i);
                        String region = item.optString("admin1", ""), country = item.optString("country", "");
                        String name = item.optString("name") + (region.isEmpty() ? "" : ", " + region)
                                + (country.isEmpty() ? "" : ", " + country);
                        places.add(new Place(name, item.getDouble("latitude"), item.getDouble("longitude")));
                    }
            } catch (Exception failure) {
                error = "Search failed. Check the internet connection.";
            }
            String message = error;
            main.post(() -> result.found(places, message));
        });
    }

    /** Fetches current weather if the cache is older than 30 minutes (or when forced). */
    static void refreshWeather(Context context, boolean force) {
        SharedPreferences p = prefs(context);
        long age = System.currentTimeMillis() - p.getLong("weatherAt", 0);
        if (!force && age < 30 * 60 * 1000L && !p.getString("weatherJson", "").isEmpty())
            return;
        double[] where = coordinates(context);
        if (where == null)
            return;
        boolean f = fahrenheit(context);
        network.execute(() -> {
            try {
                String url = String.format(Locale.ROOT,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                + "&current=temperature_2m,weather_code,is_day"
                                + "&daily=temperature_2m_max,temperature_2m_min&forecast_days=1&timezone=auto%s",
                        where[0], where[1], f ? "&temperature_unit=fahrenheit" : "");
                String body = get(url);
                new JSONObject(body); // validate before caching
                p.edit().putString("weatherJson", body).putLong("weatherAt", System.currentTimeMillis()).apply();
            } catch (Exception failure) {
                p.edit().putLong("weatherAt", System.currentTimeMillis() - 25 * 60 * 1000L).apply();
            }
            changed();
        });
    }

    private static double[] coordinates(Context context) {
        if (useLocation(context)) {
            if (context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED)
                return null;
            try {
                android.location.LocationManager locations = (android.location.LocationManager)
                        context.getSystemService(Context.LOCATION_SERVICE);
                android.location.Location best = null;
                for (String provider : new String[] {android.location.LocationManager.NETWORK_PROVIDER,
                             android.location.LocationManager.PASSIVE_PROVIDER,
                             android.location.LocationManager.GPS_PROVIDER}) {
                    android.location.Location location = locations.getLastKnownLocation(provider);
                    if (location != null && (best == null || location.getTime() > best.getTime()))
                        best = location;
                }
                return best == null ? null : new double[] {best.getLatitude(), best.getLongitude()};
            } catch (SecurityException | IllegalArgumentException unavailable) {
                return null;
            }
        }
        SharedPreferences p = prefs(context);
        try {
            return p.getString("lat", "").isEmpty() ? null
                    : new double[] {Double.parseDouble(p.getString("lat", "0")), Double.parseDouble(p.getString("lon", "0"))};
        } catch (NumberFormatException broken) {
            return null;
        }
    }

    private static JSONObject weather(Context context) {
        try {
            String body = sample ? SAMPLE_WEATHER : prefs(context).getString("weatherJson", "");
            return body.isEmpty() ? null : new JSONObject(body);
        } catch (Exception broken) {
            return null;
        }
    }

    private static String weatherTitle(Context context) {
        JSONObject data = weather(context);
        JSONObject current = data == null ? null : data.optJSONObject("current");
        if (current == null)
            return coordinates(context) == null && !useLocation(context) ? "Weather" : "—°";
        String place = sample ? "Berlin" : useLocation(context) ? "Here" : shortPlace(placeName(context));
        return Math.round(current.optDouble("temperature_2m")) + "° " + place;
    }

    private static String weatherDetail(Context context) {
        if (!sample && !useLocation(context) && placeName(context).isEmpty())
            return "Choose a place in Settings";
        if (!sample && useLocation(context) && context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                != android.content.pm.PackageManager.PERMISSION_GRANTED)
            return "Location access is off";
        JSONObject data = weather(context);
        if (data == null)
            return "Updating…";
        JSONObject current = data.optJSONObject("current"), daily = data.optJSONObject("daily");
        String text = WeatherCodes.describe(current == null ? -1 : current.optInt("weather_code", -1));
        if (daily != null) {
            JSONArray high = daily.optJSONArray("temperature_2m_max"), low = daily.optJSONArray("temperature_2m_min");
            if (high != null && low != null && high.length() > 0 && low.length() > 0)
                text += " · " + Math.round(high.optDouble(0)) + "° / " + Math.round(low.optDouble(0)) + "°";
        }
        return text;
    }

    private static int weatherCode(Context context) {
        JSONObject data = weather(context);
        JSONObject current = data == null ? null : data.optJSONObject("current");
        return current == null ? -1 : current.optInt("weather_code", -1);
    }

    private static boolean weatherDay(Context context) {
        JSONObject data = weather(context);
        JSONObject current = data == null ? null : data.optJSONObject("current");
        return current == null || current.optInt("is_day", 1) == 1;
    }

    static String shortPlace(String name) {
        int comma = name == null ? -1 : name.indexOf(',');
        return name == null ? "" : comma > 0 ? name.substring(0, comma) : name;
    }

    private static String get(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("User-Agent", "PocketTweak");
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = input.read(buffer)) > 0 && out.size() < 262144;)
                out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } finally {
            connection.disconnect();
        }
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    // ---- Icons -----------------------------------------------------------------------------------

    /** Analog clock face, play/pause mark or weather glyph, in the theme's colours. */
    static final class WidgetGlyph extends Drawable {
        private final Context context;
        private final String id;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        WidgetGlyph(Context context, String id) {
            this.context = context;
            this.id = id;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(), r = Math.min(b.width(), b.height()) / 2f;
            int ink = ControlStyle.TEXT;
            paint.setStrokeCap(Paint.Cap.ROUND);
            switch (id) {
                case CLOCK: {
                    // Dot-matrix face: twelve dots, two hands, accent centre.
                    java.util.Calendar now = java.util.Calendar.getInstance();
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(ink);
                    for (int i = 0; i < 12; i++) {
                        double a = Math.PI * 2 * i / 12;
                        canvas.drawCircle(cx + (float) Math.sin(a) * r * .86f, cy - (float) Math.cos(a) * r * .86f,
                                r * (i % 3 == 0 ? .1f : .06f), paint);
                    }
                    float minutes = now.get(java.util.Calendar.MINUTE) + now.get(java.util.Calendar.SECOND) / 60f;
                    float hours = now.get(java.util.Calendar.HOUR) + minutes / 60f;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(r * .14f);
                    hand(canvas, cx, cy, hours / 12f, r * .45f);
                    paint.setStrokeWidth(r * .09f);
                    hand(canvas, cx, cy, minutes / 60f, r * .7f);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(ControlStyle.RED);
                    canvas.drawCircle(cx, cy, r * .1f, paint);
                    break;
                }
                case MEDIA: {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(ink);
                    if (media.playing) {
                        canvas.drawRoundRect(new RectF(cx - r * .55f, cy - r * .6f, cx - r * .15f, cy + r * .6f), r * .1f, r * .1f, paint);
                        canvas.drawRoundRect(new RectF(cx + r * .15f, cy - r * .6f, cx + r * .55f, cy + r * .6f), r * .1f, r * .1f, paint);
                    } else {
                        Path play = new Path();
                        play.moveTo(cx - r * .4f, cy - r * .65f);
                        play.lineTo(cx + r * .65f, cy);
                        play.lineTo(cx - r * .4f, cy + r * .65f);
                        play.close();
                        canvas.drawPath(play, paint);
                    }
                    break;
                }
                case PLAYER: {
                    android.graphics.Bitmap cover = media.art;
                    if (cover != null) {
                        // Album art, rounded.
                        float side = r * 2f;
                        RectF box = new RectF(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
                        android.graphics.BitmapShader shader = new android.graphics.BitmapShader(cover,
                                android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
                        android.graphics.Matrix m = new android.graphics.Matrix();
                        float scale = Math.max(side / cover.getWidth(), side / cover.getHeight());
                        m.setScale(scale, scale);
                        m.postTranslate(box.left + (side - cover.getWidth() * scale) / 2, box.top + (side - cover.getHeight() * scale) / 2);
                        shader.setLocalMatrix(m);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setShader(shader);
                        canvas.drawRoundRect(box, Math.min(r * .18f, b.height() * .09f), Math.min(r * .18f, b.height() * .09f), paint);
                        paint.setShader(null);
                    } else {
                        // Dot-matrix note.
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(ink);
                        canvas.drawCircle(cx - r * .3f, cy + r * .45f, r * .28f, paint);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(r * .14f);
                        canvas.drawLine(cx - r * .05f, cy + r * .45f, cx - r * .05f, cy - r * .7f, paint);
                        canvas.drawLine(cx - r * .05f, cy - r * .7f, cx + r * .55f, cy - r * .45f, paint);
                    }
                    break;
                }
                case MIXER: {
                    // Three faders at different heights.
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(r * .12f);
                    paint.setColor(ink);
                    float[] knobs = {.35f, -.3f, .1f};
                    for (int i = 0; i < 3; i++) {
                        float x = cx + (i - 1) * r * .6f;
                        canvas.drawLine(x, cy - r * .75f, x, cy + r * .75f, paint);
                        paint.setStyle(Paint.Style.FILL);
                        canvas.drawCircle(x, cy + knobs[i] * r, r * .2f, paint);
                        paint.setStyle(Paint.Style.STROKE);
                    }
                    break;
                }
                case LIGHTS: {
                    // Two stick rings in their current colours; hollow when the lights are off.
                    boolean on = StickLights.on(context);
                    int[] colours = StickLights.colours(context);
                    String effect = StickLights.effect(context);
                    if (effect.equals(LedConfig.RAINBOW) || effect.equals(LedConfig.CYCLE) || effect.equals(LedConfig.AMBIENT))
                        colours = new int[] {0xFFFF2040, 0xFF20C0FF};
                    for (int i = 0; i < 2; i++) {
                        float x = cx + (i == 0 ? -r * .45f : r * .45f);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(r * .14f);
                        paint.setColor(on ? colours[i] : ink);
                        canvas.drawCircle(x, cy, r * .38f, paint);
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(ink);
                        canvas.drawCircle(x, cy, r * .14f, paint);
                    }
                    break;
                }
                default:
                    drawWeather(canvas, cx, cy, r, WeatherCodes.glyph(weatherCode(context)), weatherDay(context), ink);
            }
        }

        private void hand(Canvas canvas, float cx, float cy, float turn, float length) {
            double a = Math.PI * 2 * turn;
            canvas.drawLine(cx, cy, cx + (float) Math.sin(a) * length, cy - (float) Math.cos(a) * length, paint);
        }

        private void drawWeather(Canvas canvas, float cx, float cy, float r, int glyph, boolean day, int ink) {
            paint.setStyle(Paint.Style.FILL);
            if (glyph == WeatherCodes.CLEAR || glyph == WeatherCodes.PARTLY) {
                float sx = glyph == WeatherCodes.PARTLY ? cx - r * .25f : cx, sy = glyph == WeatherCodes.PARTLY ? cy - r * .25f : cy;
                paint.setColor(day ? ControlStyle.RED : ink);
                canvas.drawCircle(sx, sy, r * (glyph == WeatherCodes.PARTLY ? .38f : .45f), paint);
                if (day && glyph == WeatherCodes.CLEAR)
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI / 4 * i;
                        canvas.drawCircle(cx + (float) Math.cos(a) * r * .78f, cy + (float) Math.sin(a) * r * .78f, r * .08f, paint);
                    }
                if (glyph == WeatherCodes.CLEAR)
                    return;
            }
            // Cloud made of dots' big cousins: three circles and a base.
            paint.setColor(ink);
            float y = cy + (glyph == WeatherCodes.RAIN || glyph == WeatherCodes.SNOW || glyph == WeatherCodes.STORM ? -r * .2f : r * .05f);
            canvas.drawCircle(cx - r * .38f, y + r * .05f, r * .3f, paint);
            canvas.drawCircle(cx + .02f * r, y - r * .18f, r * .4f, paint);
            canvas.drawCircle(cx + r * .42f, y + r * .08f, r * .27f, paint);
            canvas.drawRoundRect(new RectF(cx - r * .68f, y + r * .02f, cx + r * .7f, y + r * .35f), r * .16f, r * .16f, paint);
            if (glyph == WeatherCodes.RAIN || glyph == WeatherCodes.SNOW || glyph == WeatherCodes.STORM) {
                paint.setColor(glyph == WeatherCodes.STORM ? ControlStyle.RED : ink);
                for (int i = -1; i <= 1; i++)
                    canvas.drawCircle(cx + i * r * .38f, y + r * .62f + (i == 0 ? r * .15f : 0), r * (glyph == WeatherCodes.SNOW ? .1f : .08f), paint);
            } else if (glyph == WeatherCodes.FOG) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(r * .1f);
                canvas.drawLine(cx - r * .6f, y + r * .6f, cx + r * .6f, y + r * .6f, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
