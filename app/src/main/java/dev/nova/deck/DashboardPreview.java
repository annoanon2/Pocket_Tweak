package dev.nova.deck;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

/**
 * A scaled-down, non-interactive dashboard with sample readings, used to preview themes, slider
 * layouts and dashboard presets (setup, and holding a theme in Settings → Appearance).
 */
final class DashboardPreview extends FrameLayout {
    static final int WIDTH_DP = 731, HEIGHT_DP = 411;
    private String order, hidden, sizes;
    private boolean horizontal = true;
    private final float scale;
    private final int widthDp, heightDp;

    DashboardPreview(Context context, float scale) {
        this(context, scale, WIDTH_DP, HEIGHT_DP);
    }

    /** @param widthDp the size of the screen it stands for; a larger one shows more, smaller */
    DashboardPreview(Context context, float scale, int widthDp, int heightDp) {
        super(context);
        this.scale = scale;
        this.widthDp = widthDp;
        this.heightDp = heightDp;
        setClipChildren(true);
        setClipToOutline(true);
        setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(14));
            }
        });
    }

    int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Uses a preset's controls; null shows the saved dashboard. */
    void setLayout(String[] layout) {
        if (layout == null) {
            order = hidden = sizes = null;
        } else {
            order = layout[0];
            hidden = layout[1];
            sizes = layout[2];
        }
    }

    void setHorizontal(boolean horizontal) {
        this.horizontal = horizontal;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = Math.round(dp(widthDp) * scale), h = Math.round(dp(heightDp) * scale);
        super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
    }

    /** Builds the dashboard again with the current theme. */
    void refresh() {
        removeAllViews();
        setBackgroundColor(0xff1d2735);
        DashboardActions none = (DashboardActions) java.lang.reflect.Proxy.newProxyInstance(
                DashboardActions.class.getClassLoader(), new Class<?>[] {DashboardActions.class},
                (proxy, method, args) -> {
                    Class<?> type = method.getReturnType();
                    if (type == boolean.class) return false;
                    if (type == int.class) return 0;
                    if (type == String.class) return "";
                    return null;
                });
        DashboardView dashboard = new DashboardView(getContext(), none);
        UiState s = sample();
        if (order == null) {
            try {
                new ProfileStore(getContext()).loadDashboardLayout("handheld", s, "main");
            } catch (RuntimeException ignored) {
                // sample defaults
            }
        } else {
            s.controlOrder = ControlLogic.cleanOrder(order);
            s.hiddenControls = ControlLogic.cleanHidden(hidden);
            s.controlSizes = ControlSizePolicy.normalizeSizes(sizes);
            s.wideControls = "";
            s.smallControls = "";
        }
        s.horizontalSliders = horizontal;
        dashboard.render(s);
        LayoutParams params = new LayoutParams(dp(widthDp), dp(heightDp));
        addView(dashboard, params);
        dashboard.setPivotX(0);
        dashboard.setPivotY(0);
        dashboard.setScaleX(scale);
        dashboard.setScaleY(scale);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    static UiState sample() {
        UiState s = new UiState();
        s.bridgeReady = true;
        s.externalConnected = true;
        s.fullScreen = true;
        s.horizontalSliders = true;
        s.profile = "Preview";
        s.battery = 76;
        s.batteryRuntimeMinutes = 185;
        s.wifiConnected = true;
        s.refreshHz = 120;
        s.main = 62;
        s.upper = 35;
        s.volume = 40;
        s.mainAudio = 80;
        s.upperAudio = 55;
        s.mainAudioAvailable = true;
        s.upperAudioAvailable = true;
        s.mainApp = "RetroArch";
        s.upperApp = "Guide";
        s.mainFps = 60;
        s.temperatureC = 38.5f;
        s.cpuLoadPercent = 23;
        s.gpuLoadPercent = 41;
        s.usedMemoryGb = 5.1f;
        s.totalMemoryGb = 12f;
        s.powerW = 6.4f;
        s.fanPercent = 30;
        s.controls.put("wifi", new UiState.ControlStatus(true, true, ""));
        s.controls.put("bluetooth", new UiState.ControlStatus(true, false, ""));
        s.controls.put("night", new UiState.ControlStatus(true, false, ""));
        s.controls.put("controller_style", new UiState.ControlStatus(true, false, "Xbox"));
        s.controls.put(RefreshTogglePolicy.CONTROL_ID, new UiState.ControlStatus(true, true, "120 Hz"));
        UiState.ControlStatus performance = new UiState.ControlStatus(true, false, "Standard");
        s.controls.put("performance", performance);
        UiState.ControlStatus fan = new UiState.ControlStatus(true, false, "Smart");
        s.controls.put("fan", fan);
        return s;
    }
}
