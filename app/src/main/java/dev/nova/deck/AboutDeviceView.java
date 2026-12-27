package dev.nova.deck;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.hardware.display.DisplayManager;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileDescriptor;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.json.JSONObject;

/**
 * Settings → About device: processor, graphics, memory, storage (with a speed test), screens,
 * battery and software. Values the app cannot read itself (storage chip, battery wear) come from
 * the helper when it is connected.
 */
final class AboutDeviceView extends LinearLayout {
    private final OverlayService host;
    private final DeckController controller;
    private final Map<String, TextView> values = new HashMap<>();
    private TextView speedResult;
    private Button speedButton;
    private boolean testing;
    static final String PINS = "aboutPins";
    private final Map<String, TextView> pinned = new HashMap<>();
    private final Map<String, String> labels = new java.util.LinkedHashMap<>();
    private LinearLayout pins, found;
    private android.widget.EditText search;

    AboutDeviceView(Context context, OverlayService host, DeckController controller) {
        super(context);
        this.host = host;
        this.controller = controller;
        setOrientation(VERTICAL);
        build();
        showPins();
        loadSlowValues();
    }

    private int dp(float value) {
        return ControlStyle.dp(getContext(), value);
    }

    private void build() {
        Context context = getContext();
        search = new android.widget.EditText(context);
        search.setSingleLine(true);
        search.setHint("Search specs");
        search.setTextSize(14);
        search.setTag(SettingsCards.PLAIN);
        host.styleSettingsEditText(search);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) { filter(s.toString()); }
        });
        addView(search, new LayoutParams(-1, dp(48)));
        found = new LinearLayout(context);
        found.setOrientation(VERTICAL);
        found.setTag(SettingsCards.PLAIN);
        found.setVisibility(GONE);
        addView(found, new LayoutParams(-1, -2));
        pins = new LinearLayout(context);
        pins.setOrientation(VERTICAL);
        pins.setTag(SettingsCards.PLAIN);
        addView(pins, new LayoutParams(-1, -2));
        host.sectionLabel(this, "Device");
        row("model", "Model", (Build.MANUFACTURER + " " + Build.MODEL).trim());
        row("codename", "Codename", Build.DEVICE);
        row("firmware", "Firmware", Build.DISPLAY);

        host.sectionLabel(this, "Processor");
        row("soc", "Chip", socName());
        row("cores", "Cores", cores());
        row("abi", "Architecture", Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "Unknown");
        row("governor", "CPU governor", "—");
        row("cpuTemp", "CPU temperature", "—");

        host.sectionLabel(this, "Graphics");
        row("gpu", "GPU", "Reading…");
        row("gles", "OpenGL ES", "Reading…");
        row("vulkan", "Vulkan", vulkan(context));
        row("gpuMax", "GPU clock range", "—");
        row("gpuGovernor", "GPU governor", "—");
        row("gpuTemp", "GPU temperature", "—");

        host.sectionLabel(this, "Memory");
        ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager != null)
            manager.getMemoryInfo(memory);
        row("ram", "RAM", memory.totalMem > 0 ? nominalGb(memory.totalMem) + " GB (" + gb(memory.totalMem) + " usable)" : "Unknown");
        row("ramFree", "Available now", memory.availMem > 0 ? gb(memory.availMem) : "Unknown");
        row("ddr", "Type", AboutDevice.storageType("", Build.MODEL).startsWith("UFS 3.1") ? "LPDDR4X (spec sheet)" : "—");
        row("zram", "ZRAM swap", "—");

        host.sectionLabel(this, "Storage");
        StatFs data = new StatFs(Environment.getDataDirectory().getPath());
        row("storage", "Internal", gb(data.getTotalBytes()) + " (" + gb(data.getAvailableBytes()) + " free)");
        row("chip", "Chip", "—");
        row("wear", "Wear", "—");
        row("scheduler", "I/O scheduler", "—");
        LinearLayout test = new LinearLayout(context);
        test.setOrientation(LinearLayout.VERTICAL);
        speedButton = new Button(context);
        speedButton.setText("Test storage speed");
        speedButton.setTextSize(13);
        host.styleSettingsButton(speedButton);
        speedButton.setOnClickListener(v -> speedTest());
        test.addView(speedButton, new LayoutParams(-1, dp(52)));
        speedResult = SettingsKit.label(context, "", 13, ControlStyle.TEXT);
        speedResult.setPadding(0, dp(4), 0, dp(4));
        test.addView(speedResult, new LayoutParams(-1, -2));
        addView(test, new LayoutParams(-1, -2));
        SettingsKit.note(this, "Writes and reads a 256 MB test file, then deletes it. Takes a few seconds; "
                + "close games first for a fair result.");

        host.sectionLabel(this, "Screens");
        DisplayManager displays = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        Display[] all = displays == null ? new Display[0] : displays.getDisplays();
        int index = 0;
        for (Display display : all) {
            index++;
            row("screen" + index, display.getDisplayId() == Display.DEFAULT_DISPLAY ? "Main screen" : "Screen " + index, screen(display));
        }
        if (all.length == 0)
            row("screen", "Screens", "Unknown");
        row("refreshPin", "Refresh rate (helper)", "—");

        host.sectionLabel(this, "Battery");
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        row("battery", "Now", batteryNow(battery));
        row("health", "Health", batteryHealth(battery));
        row("design", "Design capacity", "—");
        row("full", "Full charge now", "—");
        row("cycles", "Charge cycles", "—");
        row("batteryTemp", "Temperature", batteryTemperature(battery));
        row("voltage", "Voltage", batteryVoltage(battery));
        row("skinTemp", "Device temperature", "—");

        host.sectionLabel(this, "Software");
        row("android", "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        row("patch", "Security patch", Build.VERSION.SECURITY_PATCH);
        row("kernel", "Kernel", String.valueOf(System.getProperty("os.version")));
        row("build", "Build", Build.ID);
        row("selinux", "SELinux", "—");
        row("root", "Root shell", "Checking…");
        row("vndk", "Treble / VNDK", "—");
        row("bootloader", "Bootloader", Build.BOOTLOADER);
        row("fingerprint", "Fingerprint", Build.FINGERPRINT);
        row("app", "Pocket_Tweak", version(context, context.getPackageName()));
        row("helper", "Helper", controller != null && controller.state.bridgeReady ? "Connected (build " + BridgeClient.EXPECTED_BRIDGE_BUILD + ")" : "Not connected");
        row("pocketjdsp", "PocketJDSP", version(context, JamesDspInstaller.POCKET_JDSP));
        row("uptime", "Uptime", uptime(SystemClock.elapsedRealtime()));
        if (controller == null || !controller.state.bridgeReady)
            SettingsKit.note(this, "Connect the helper (Settings → System controls) to fill in the storage chip, battery wear and memory type.");
    }

    /** A focusable label/value row, so the D-pad can scroll through the page. Tapping pins it. */
    private void row(String key, String label, String value) {
        labels.put(key, label);
        values.put(key, line(this, key, label, value));
    }

    private TextView line(LinearLayout parent, String key, String label, String value) {
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.setFocusable(true);
        row.setClickable(true);
        row.setMinimumHeight(dp(40));
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(ControlStyle.ELEVATED);
        focused.setCornerRadius(dp(12));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[] {}, new android.graphics.drawable.ColorDrawable(0));
        row.setBackground(states);
        TextView name = SettingsKit.label(getContext(), label, 13.5f, ControlStyle.TEXT);
        row.addView(name, new LayoutParams(0, -2, 1));
        TextView shown = SettingsKit.label(getContext(), value == null || value.trim().isEmpty() ? "Unknown" : value.trim(), 13, ControlStyle.MUTED);
        shown.setGravity(Gravity.END);
        row.addView(shown, new LayoutParams(0, -2, 1.6f));
        row.setContentDescription(label + ": " + shown.getText());
        row.setOnClickListener(v -> pin(key));
        parent.addView(row, new LayoutParams(-1, -2));
        return shown;
    }

    // ---- Pinned specs and search ---------------------------------------------------------------

    private static android.content.SharedPreferences prefs(Context context) { return context.getSharedPreferences("ui", Context.MODE_PRIVATE); }

    /** Kept with the other settings, so a configuration export takes them to another handheld. */
    static List<String> toggled(String saved, String key) {
        List<String> keys = new ArrayList<>();
        for (String one : saved.split(",")) if (!one.isEmpty()) keys.add(one);
        if (!keys.remove(key)) keys.add(key);
        return keys;
    }

    private void pin(String key) {
        List<String> keys = toggled(prefs(getContext()).getString(PINS, ""), key);
        prefs(getContext()).edit().putString(PINS, String.join(",", keys)).apply();
        host.message(keys.contains(key) ? labels.get(key) + " pinned to the top" : labels.get(key) + " unpinned");
        showPins();
        filter(search.getText().toString());
    }

    private void showPins() {
        pins.removeAllViews();
        pinned.clear();
        LinearLayout card = card();
        for (String key : prefs(getContext()).getString(PINS, "").split(","))
            if (labels.containsKey(key)) pinned.put(key, line(card, key, key.equals("battery") ? "Battery now" : labels.get(key), values.get(key).getText().toString()));
        if (card.getChildCount() == 0) {
            SettingsKit.note(pins, "Tap any line to pin it up here.");
            return;
        }
        pins.addView(SettingsKit.label(getContext(), "PINNED", 11.5f, ControlStyle.MUTED), new LayoutParams(-2, -2));
        pins.addView(card, new LayoutParams(-1, -2));
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(getContext());
        card.setOrientation(VERTICAL);
        card.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable back = new GradientDrawable();
        back.setColor(ControlStyle.SURFACE);
        back.setCornerRadius(dp(20));
        card.setBackground(back);
        return card;
    }

    static boolean matches(String query, String label, String value) {
        String text = (label + " " + value).toLowerCase(Locale.ROOT);
        for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!text.contains(word)) return false;
        return true;
    }

    /** While something is typed, only what fits is shown; everything else steps aside. */
    private void filter(String query) {
        boolean searching = !query.trim().isEmpty();
        for (int i = 0; i < getChildCount(); i++) {
            android.view.View child = getChildAt(i);
            if (child != search && child != found) child.setVisibility(searching ? GONE : VISIBLE);
        }
        found.setVisibility(searching ? VISIBLE : GONE);
        found.removeAllViews();
        if (!searching) return;
        LinearLayout card = card();
        for (Map.Entry<String, String> entry : labels.entrySet()) {
            String value = values.get(entry.getKey()).getText().toString();
            if (matches(query, entry.getValue(), value)) line(card, entry.getKey(), entry.getValue(), value);
        }
        if (card.getChildCount() == 0) SettingsKit.note(found, "Nothing here matches \u201c" + query.trim() + "\u201d.");
        else found.addView(card, new LayoutParams(-1, -2));
    }

    private void set(String key, String value) {
        TextView view = values.get(key);
        if (view == null || value == null || value.trim().isEmpty())
            return;
        view.setText(value.trim());
        TextView copy = pinned.get(key);
        if (copy != null) copy.setText(value.trim());
        if (view.getParent() instanceof android.view.View) {
            TextView label = (TextView) ((LinearLayout) view.getParent()).getChildAt(0);
            ((android.view.View) view.getParent()).setContentDescription(label.getText() + ": " + value.trim());
        }
    }

    private void loadSlowValues() {
        Thread worker = new Thread(() -> {
            String[] gl = glStrings();
            JSONObject helper = controller == null ? null : controller.helperRequestNow("device_info", new JSONObject());
            boolean root = RootShell.available();
            post(() -> {
                if (!isAttachedToWindow() && getParent() == null)
                    return;
                set("gpu", gl[0] == null ? "Unknown" : gl[0]);
                set("gles", gl[1] == null ? "Unknown" : gl[1]);
                set("root", root ? "Available (Retroid service)" : "Not available");
                if (helper != null)
                    applyHelper(helper);
            });
        }, "about-device");
        worker.setDaemon(true);
        worker.start();
    }

    private void applyHelper(JSONObject info) {
        set("chip", info.optString("storage"));
        String wear = AboutDevice.wear(info.optString("wear"));
        if (!wear.isEmpty())
            set("wear", wear);
        String gpu = info.optString("gpu");
        TextView current = values.get("gpu");
        if (!gpu.isEmpty() && current != null && "Unknown".contentEquals(current.getText()))
            set("gpu", gpu);
        long max = AboutDevice.number(info.optString("gpuMax")), min = AboutDevice.number(info.optString("gpuMin"));
        if (max > 0)
            set("gpuMax", (min > 0 && min < max ? Math.round(min / 1_000_000d) + "–" : "") + Math.round(max / 1_000_000d) + " MHz");
        set("gpuGovernor", info.optString("gpuGovernor"));
        set("governor", info.optString("governor"));
        String[] temps = AboutDevice.temperatures(info.optString("temps"));
        set("cpuTemp", temps[0]);
        set("gpuTemp", temps[1]);
        set("skinTemp", temps[3]);
        set("zram", AboutDevice.size(AboutDevice.number(info.optString("zram"))));
        set("scheduler", AboutDevice.selected(info.optString("scheduler")));
        set("selinux", info.optString("selinux"));
        String vndk = info.optString("vndk");
        if (!vndk.isEmpty())
            set("vndk", "VNDK " + vndk);
        set("bootloader", info.optString("bootloader"));
        String settings = info.optString("refreshSettings").replace("null", "unset");
        set("refreshPin", info.optString("refreshPin") + (settings.isEmpty() ? "" : " · settings " + settings));
        set("ddr", AboutDevice.ddr(info.optString("ddr")));
        long design = AboutDevice.number(info.optString("design")), full = AboutDevice.number(info.optString("full"));
        if (design > 0)
            set("design", AboutDevice.mah(design));
        if (full > 0)
            set("full", AboutDevice.mah(full) + (design > 0 ? String.format(Locale.ROOT, " (%d%%)", Math.round(full * 100d / design)) : ""));
        String cycles = info.optString("cycles");
        if (!cycles.isEmpty())
            set("cycles", cycles);
        String firmware = info.optString("firmware");
        if (!firmware.isEmpty())
            set("firmware", firmware);
    }

    // ---- Storage speed test -------------------------------------------------------------------

    private void speedTest() {
        if (testing)
            return;
        testing = true;
        speedButton.setEnabled(false);
        speedResult.setText("Testing…");
        File dir = getContext().getCacheDir();
        Thread worker = new Thread(() -> {
            String result;
            try {
                double[] speed = storageSpeed(dir, 256);
                result = String.format(Locale.ROOT, "Write %d MB/s · Read %d MB/s%s", Math.round(speed[0]), Math.round(speed[1]),
                        speed[2] > 0 ? "" : " (cached)");
            } catch (Exception failed) {
                result = "Test failed: " + (failed.getMessage() == null ? failed.getClass().getSimpleName() : failed.getMessage());
            }
            String shown = result;
            post(() -> {
                testing = false;
                speedButton.setEnabled(true);
                speedResult.setText(shown);
            });
        }, "storage-speed");
        worker.setDaemon(true);
        worker.start();
    }

    /** {write MB/s, read MB/s, 1 if the read bypassed the page cache}. */
    static double[] storageSpeed(File dir, int megabytes) throws Exception {
        File file = new File(dir, "pockettweak-speed.bin");
        int chunk = 4 << 20, chunks = Math.max(1, megabytes / 4);
        ByteBuffer buffer = ByteBuffer.allocateDirect(chunk);
        java.util.Random random = new java.util.Random(7);
        byte[] fill = new byte[chunk];
        random.nextBytes(fill);
        buffer.put(fill);
        try {
            long start = System.nanoTime();
            try (RandomAccessFile out = new RandomAccessFile(file, "rw"); FileChannel channel = out.getChannel()) {
                for (int i = 0; i < chunks; i++) {
                    buffer.clear();
                    while (buffer.hasRemaining())
                        channel.write(buffer);
                }
                channel.force(true);
            }
            double write = chunks * 4 / ((System.nanoTime() - start) / 1e9);
            double read;
            boolean direct = false;
            try {
                // O_DIRECT so the read comes from the chip, not from memory.
                int oDirect = Build.SUPPORTED_ABIS.length > 0 && Build.SUPPORTED_ABIS[0].startsWith("arm") ? 0x10000 : 0x4000;
                FileDescriptor fd = android.system.Os.open(file.getPath(), android.system.OsConstants.O_RDONLY | oDirect, 0);
                try {
                    ByteBuffer raw = ByteBuffer.allocateDirect(chunk + 4096);
                    ByteBuffer aligned = raw.alignedSlice(4096);
                    long total = 0;
                    start = System.nanoTime();
                    while (true) {
                        aligned.clear();
                        aligned.limit(chunk);
                        int n = android.system.Os.read(fd, aligned);
                        if (n <= 0)
                            break;
                        total += n;
                    }
                    read = total / 1048576d / ((System.nanoTime() - start) / 1e9);
                    direct = total > 0;
                } finally {
                    android.system.Os.close(fd);
                }
                if (!direct)
                    throw new java.io.IOException("empty read");
            } catch (Exception noDirect) {
                long total = 0;
                start = System.nanoTime();
                try (RandomAccessFile in = new RandomAccessFile(file, "r"); FileChannel channel = in.getChannel()) {
                    while (true) {
                        buffer.clear();
                        int n = channel.read(buffer);
                        if (n <= 0)
                            break;
                        total += n;
                    }
                }
                read = total / 1048576d / ((System.nanoTime() - start) / 1e9);
            }
            return new double[] {write, read, direct ? 1 : 0};
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    // ---- Readers ------------------------------------------------------------------------------

    private static String socName() {
        String model = Build.SOC_MODEL, maker = Build.SOC_MANUFACTURER;
        String known = AboutDevice.socMarketing(model);
        if (!known.isEmpty())
            return known + " (" + model + ")";
        String hardware = Build.HARDWARE;
        if (model == null || model.isEmpty() || Build.UNKNOWN.equals(model))
            return hardware;
        return (maker == null || Build.UNKNOWN.equals(maker) ? "" : maker + " ") + model;
    }

    private static String cores() {
        TreeMap<Long, Integer> clusters = new TreeMap<>();
        int count = Runtime.getRuntime().availableProcessors();
        for (int i = 0; i < 16; i++) {
            File max = new File("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq");
            if (!max.canRead())
                continue;
            try {
                long khz = Long.parseLong(new String(Files.readAllBytes(max.toPath()), StandardCharsets.UTF_8).trim());
                clusters.merge(khz, 1, Integer::sum);
            } catch (Exception ignored) {
                // skip
            }
        }
        return AboutDevice.clusters(count, clusters);
    }

    private static String vulkan(Context context) {
        PackageManager pm = context.getPackageManager();
        FeatureInfo[] features = pm.getSystemAvailableFeatures();
        if (features != null)
            for (FeatureInfo feature : features)
                if (PackageManager.FEATURE_VULKAN_HARDWARE_VERSION.equals(feature.name))
                    return AboutDevice.vulkanVersion(feature.version);
        return "Not supported";
    }

    /** {renderer, version} from an off-screen GL context; nulls if unavailable. */
    private static String[] glStrings() {
        String[] result = new String[2];
        EGLDisplay display = null;
        EGLContext context = null;
        EGLSurface surface = null;
        try {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
            int[] version = new int[2];
            if (display == null || !EGL14.eglInitialize(display, version, 0, version, 1))
                return result;
            int[] attributes = {EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE,
                    EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE};
            EGLConfig[] configs = new EGLConfig[1];
            int[] count = new int[1];
            if (!EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) || count[0] == 0)
                return result;
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT,
                    new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
            surface = EGL14.eglCreatePbufferSurface(display, configs[0],
                    new int[] {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
            if (context == null || surface == null || !EGL14.eglMakeCurrent(display, surface, surface, context))
                return result;
            result[0] = GLES20.glGetString(GLES20.GL_RENDERER);
            result[1] = AboutDevice.glesVersion(GLES20.glGetString(GLES20.GL_VERSION));
        } catch (Throwable unavailable) {
            // emulator / test environment
        } finally {
            try {
                if (display != null) {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
                    if (surface != null)
                        EGL14.eglDestroySurface(display, surface);
                    if (context != null)
                        EGL14.eglDestroyContext(display, context);
                    EGL14.eglTerminate(display);
                }
            } catch (Throwable ignored) {
                // nothing to clean
            }
        }
        return result;
    }

    private static String screen(Display display) {
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        Display.Mode mode = display.getMode();
        int w = mode != null ? mode.getPhysicalWidth() : metrics.widthPixels;
        int h = mode != null ? mode.getPhysicalHeight() : metrics.heightPixels;
        List<Integer> rates = new ArrayList<>();
        for (Display.Mode each : display.getSupportedModes()) {
            if (each.getPhysicalWidth() != w || each.getPhysicalHeight() != h)
                continue;
            int hz = Math.round(each.getRefreshRate());
            if (!rates.contains(hz))
                rates.add(hz);
        }
        java.util.Collections.sort(rates);
        double inches = metrics.xdpi > 0 && metrics.ydpi > 0
                ? Math.hypot(metrics.widthPixels / metrics.xdpi, metrics.heightPixels / metrics.ydpi) : 0;
        StringBuilder text = new StringBuilder();
        text.append(Math.max(w, h)).append('×').append(Math.min(w, h));
        if (!rates.isEmpty()) {
            text.append(" · ");
            for (int i = 0; i < rates.size(); i++)
                text.append(i == 0 ? "" : "/").append(rates.get(i));
            text.append(" Hz");
        }
        if (inches > 1.5 && inches < 20)
            text.append(String.format(Locale.ROOT, " · %.1f\"", inches));
        text.append(" · ").append(metrics.densityDpi).append(" dpi");
        String name = display.getName();
        if (name != null && !name.isEmpty())
            text.append("\n").append(name);
        return text.toString();
    }

    private static String batteryTemperature(Intent battery) {
        int tenths = battery == null ? Integer.MIN_VALUE : battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        return tenths == Integer.MIN_VALUE ? "Unknown" : String.format(Locale.ROOT, "%.1f °C", tenths / 10f);
    }

    private static String batteryVoltage(Intent battery) {
        int mv = battery == null ? -1 : battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
        return mv <= 0 ? "Unknown" : String.format(Locale.ROOT, "%.2f V", mv / 1000f);
    }

    private static String batteryNow(Intent battery) {
        if (battery == null)
            return "Unknown";
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int temp = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        int volts = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        StringBuilder text = new StringBuilder();
        if (level >= 0 && scale > 0)
            text.append(Math.round(level * 100f / scale)).append('%');
        if (temp != Integer.MIN_VALUE)
            text.append(String.format(Locale.ROOT, " · %.1f °C", temp / 10f));
        if (volts > 0)
            text.append(String.format(Locale.ROOT, " · %.2f V", volts / 1000f));
        String tech = battery.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        if (tech != null && !tech.isEmpty())
            text.append(" · ").append(tech);
        return text.toString();
    }

    private static String batteryHealth(Intent battery) {
        if (battery == null)
            return "Unknown";
        switch (battery.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            case BatteryManager.BATTERY_HEALTH_GOOD: return "Good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT: return "Overheating";
            case BatteryManager.BATTERY_HEALTH_DEAD: return "Dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE: return "Over voltage";
            case BatteryManager.BATTERY_HEALTH_COLD: return "Cold";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE: return "Failure";
            default: return "Unknown";
        }
    }

    private static String version(Context context, String pkg) {
        try {
            return context.getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (Exception missing) {
            return "Not installed";
        }
    }

    static String gb(long bytes) {
        return String.format(Locale.ROOT, "%.1f GB", bytes / 1073741824d);
    }

    static int nominalGb(long bytes) {
        return AboutDevice.nominalGb(bytes);
    }

    static String uptime(long ms) {
        long minutes = ms / 60000, hours = minutes / 60, days = hours / 24;
        if (days > 0)
            return days + " d " + hours % 24 + " h";
        if (hours > 0)
            return hours + " h " + minutes % 60 + " min";
        return minutes + " min";
    }
}
