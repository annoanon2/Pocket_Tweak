package dev.nova.deck;

import static dev.nova.deck.ControlStyle.*;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.*;

/** Native dashboard; controls are selected from the same catalog as its editor. */
public final class DashboardView extends FrameLayout {
    private static final String[] BRIGHTNESS = {"both", "upper", "main"},
                                  AUDIO = {"audio_upper", "audio_main", "volume"};
    private final DashboardActions actions;
    private final ScrollView scroll;
    private final LinearLayout content, banks, brightnessBank, audioBank, metricBand;
    private final ActionGrid actionGrid;
    private final TextView addControlButton;
    private final TextView profileName, refreshRate, batteryTime, clockTime, emptyState,
            headerHeading, editHint, undoEditingButton;
    private final LinearLayout header, headerTitle, statusCluster;
    private final FrameLayout headerActionSlot;
    private final ControlIconView brandButton, settingsButton, moveScreenButton;
    private final LinearLayout brandTray;
    private final TextView doneEditingButton;
    private final BatteryGauge batteryGauge;
    private final LinearLayout batteryGroup;
    private final WifiIndicator wifiIndicator;
    private final Map<String, ControlSlider> faders = new LinkedHashMap<>();
    private final Map<String, BlackButton> blackButtons = new LinkedHashMap<>();
    private final Map<String, AudioMuteButton> audioMuteButtons = new LinkedHashMap<>();
    private final Map<String, ActionTile> tiles = new LinkedHashMap<>();
    private final Map<String, GapView> gapViews = new LinkedHashMap<>();
    private boolean sliderAdjustedWhileHeld;
    /** A different screen size (another display, rotation) re-lays out readings and columns. */
    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        if (oldW != 0 && Math.abs(w - oldW) > dp(24) && state != null) {
            layoutSignature = null;
            UiState current = state;
            post(() -> render(current));
        }
    }
    private TextView sliderHint;
    /** Controller focus on a slider shows how to change it: hold A and press up or down. */
    private void updateSliderHint() {
        if (sliderHint == null)
            return;
        View focused = findFocus();
        if (!controllerNavigation || editing || !(focused instanceof ControlSlider) || !focused.isShown()) {
            sliderHint.setVisibility(GONE);
            return;
        }
        int[] me = new int[2], it = new int[2];
        getLocationInWindow(me);
        focused.getLocationInWindow(it);
        sliderHint.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int hintWidth = sliderHint.getMeasuredWidth(), hintHeight = sliderHint.getMeasuredHeight();
        float x = it[0] - me[0] + focused.getWidth() / 2f - hintWidth / 2f;
        x = Math.max(dp(6), Math.min(getWidth() - hintWidth - dp(6), x));
        float y = it[1] - me[1] + focused.getHeight() + dp(4);
        if (y + hintHeight > getHeight() - dp(4))
            y = it[1] - me[1] - hintHeight - dp(4);
        sliderHint.setX(x);
        sliderHint.setY(Math.max(dp(4), y));
        sliderHint.setVisibility(VISIBLE);
        sliderHint.bringToFront();
    }
    private final Map<String, Metric> metrics = new LinkedHashMap<>();
    private final LinearLayout[] metricRows = new LinearLayout[2];
    private int metricBandHeight = 48;
    private final DashboardEditHistory editHistory = new DashboardEditHistory();
    private UiState state = new UiState();
    private String layoutSignature = "";
    private boolean fullScreen, horizontal = true, compact = true, modeInitialized,
                                renderedExternalConnected;
    private boolean editing, brandTrayOpen, brandTrayDismissGesture;
    private boolean controllerNavigation;
    private int fullscreenScrollViewportHeight;
    private View lastControllerFocus;
    private final Set<Integer> controllerActivationKeys = new HashSet<>(),
                               controllerDismissKeys = new HashSet<>(),
                               controllerTrayDismissKeys = new HashSet<>();
    private final IdentityHashMap<View, Boolean> priorFocusableInTouchMode =
            new IdentityHashMap<>();
    private int actionColumns = 4;
    private boolean pendingRebuild, dragInProgress;
    private String editingSection = "", editingKey = "";
    /** Holding A on a widget opens its size sheet (same as holding it with a finger). */
    private boolean heldTileOpened;
    private final Runnable holdTileForSize = () -> {
        View focused = findFocus();
        if (editing || controllerActivationKeys.isEmpty() || !(focused instanceof ActionTile))
            return;
        heldTileOpened = focused.performLongClick();
    };
    private String renderedLayoutKey = "";

    private final ControlSlider.Interaction sliderInteraction = new ControlSlider.Interaction() {
        public boolean isEditing() {
            return editing;
        }
        public boolean isControllerNavigationEnabled() {
            return controllerNavigation;
        }
        public void startMove(ControlSlider slider) {
            startMoveDrag(slider, idOf(slider));
        }
        public void remove(ControlSlider slider) {
            actions.removeControl(editingKey, idOf(slider));
            hideRemoved(slider);
            refreshEditingLayout(state);
        }
        public void finishEditing() {
            finishMove();
        }
        public void unavailable(ControlSlider slider, String reason) {
            if (!state.bridgeReady && requiresBridge(idOf(slider)))
                actions.connection();
            else
                explain(reason);
        }
        public void valueCommitted(ControlSlider slider) {
            if ("volume".equals(idOf(slider)))
                slider.setValue(state.volume);
        }
    };

    public DashboardView(Context context, DashboardActions actions) {
        super(context);
        this.actions = actions;
        setClickable(true);
        sliderHint = text("Hold A + ↑/↓ to change", 11, TEXT, true);
        sliderHint.setPadding(dp(10), dp(5), dp(10), dp(5));
        sliderHint.setBackground(round(ControlStyle.ELEVATED, 12, 0));
        sliderHint.setElevation(dp(6));
        sliderHint.setVisibility(GONE);
        sliderHint.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        getViewTreeObserver().addOnGlobalFocusChangeListener((before, after) -> updateSliderHint());
        getViewTreeObserver().addOnScrollChangedListener(() -> {
            if (sliderHint.getVisibility() == VISIBLE)
                updateSliderHint();
        });
        scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        addView(scroll,
                new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(sliderHint, new LayoutParams(-2, -2));
        content = column();
        content.setPadding(dp(14), dp(12), dp(14), dp(12));
        scroll.addView(content,
                new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        header = row();
        content.addView(header, lp(-1, 44));
        scroll.setOnScrollChangeListener(
                (View view, int scrollX, int scrollY, int oldScrollX, int oldScrollY) -> {
                    cancelScreenshotHold();
                    if (editing)
                        updateEditHeaderPosition(scrollY);
                });
        brandButton = new ControlIconView(context, ControlIcon.DUAL, AQUA, 25);
        brandButton.setContentDescription("Dashboard menu");
        brandButton.setTooltipText("Dashboard menu");
        brandButton.setFocusable(true);
        brandButton.setClickable(true);
        brandButton.setBackground(
                new InsetDrawable(brandBackground(), dp(4), dp(4), dp(4), dp(4)));
        brandButton.setOnClickListener(v -> {
            if (!editing)
                setBrandTrayOpen(!brandTrayOpen);
        });
        header.addView(brandButton, lp(40, 44));
        headerTitle = row();
        headerTitle.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, -1, 1);
        titleParams.leftMargin = dp(4);
        header.addView(headerTitle, titleParams);
        headerHeading = text(ControlStyle.ascii() ? "> " + APP_NAME.toLowerCase(Locale.ROOT) + "_"
                : APP_NAME, 19, TEXT, true);
        headerHeading.setTypeface(dot(context));
        headerHeading.setAllCaps(true);
        if (ControlStyle.palette().hasRainbow() && !ControlStyle.ascii())
            headerHeading.setText(rainbowWord(APP_NAME.toUpperCase(Locale.ROOT)));
        headerHeading.setLetterSpacing(.02f);
        headerTitle.addView(headerHeading, lp(-2, 44));
        profileName = text("New output", 9, MUTED, false);
        profileName.setAllCaps(true);
        profileName.setLetterSpacing(.1f);
        profileName.setPadding(dp(8), dp(3), 0, 0);
        profileName.setFocusable(false);
        profileName.setClickable(false);
        headerTitle.addView(profileName, new LinearLayout.LayoutParams(0, dp(44), 1));
        editHint = text("Tap left/right side for width, bottom edge for height\nHold and drag to move", 11,
                MUTED, true);
        editHint.setSingleLine(false);
        editHint.setMaxLines(2);
        editHint.setVisibility(GONE);
        headerTitle.addView(editHint, new LinearLayout.LayoutParams(-1, dp(44)));
        statusCluster = row();
        statusCluster.setGravity(Gravity.CENTER_VERTICAL);
        statusCluster.setPadding(dp(4), 0, dp(4), 0);
        statusCluster.setBackground(round(SURFACE, 28, 0));
        header.addView(statusCluster, lp(-2, 44));
        // One-tap way into Settings (widgets, themes and the rest); hidden while editing.
        UiSounds.preload(context);
        settingsButton = new ControlIconView(context, ControlIcon.SETTINGS, TEXT, 20);
        settingsButton.setContentDescription("Settings");
        settingsButton.setTooltipText("Settings");
        settingsButton.setFocusable(true);
        settingsButton.setClickable(true);
        settingsButton.setBackground(ripple(round(SURFACE, 28, 0), TEXT));
        settingsButton.setOnClickListener(v -> {
            if (!editing)
                actions.setup();
        });
        LinearLayout.LayoutParams settingsParams = lp(44, 44);
        settingsParams.leftMargin = dp(6);
        // Moves the dashboard between the handheld and the top (external) screen.
        moveScreenButton = new ControlIconView(context, ControlIcon.UP, TEXT, 20);
        moveScreenButton.setContentDescription("Move dashboard to the top screen");
        moveScreenButton.setTooltipText("Move to the other screen");
        moveScreenButton.setFocusable(true);
        moveScreenButton.setClickable(true);
        moveScreenButton.setBackground(ripple(round(SURFACE, 28, 0), TEXT));
        moveScreenButton.setOnClickListener(v -> {
            if (!editing)
                actions.control("move_dashboard");
        });
        LinearLayout.LayoutParams moveParams = lp(44, 44);
        moveParams.leftMargin = dp(6);
        header.addView(moveScreenButton, moveParams);
        header.addView(settingsButton, settingsParams);
        refreshRate = dotText("— Hz", 13, TEXT);
        refreshRate.setGravity(Gravity.CENTER);
        refreshRate.setPadding(dp(8), 0, dp(8), 0);
        refreshRate.setBackground(new RippleDrawable(ColorStateList.valueOf(rippleTint()),
                new ColorDrawable(Color.TRANSPARENT), round(Color.WHITE, 18, 0)));
        refreshRate.setOnClickListener(v -> {
            if (state.bridgeReady)
                actions.control("refresh_toggle");
            else
                actions.connection();
        });
        refreshRate.setFocusable(true);
        LinearLayout.LayoutParams refreshParams = lp(68, 44);
        refreshParams.rightMargin = dp(4);
        statusCluster.addView(refreshRate, refreshParams);
        wifiIndicator = new WifiIndicator(context);
        statusCluster.addView(wifiIndicator, lp(32, 36));
        batteryGroup = row();
        batteryGroup.setGravity(Gravity.CENTER_VERTICAL);
        batteryGroup.setPadding(dp(2), 0, dp(2), 0);
        statusCluster.addView(batteryGroup, lp(-2, 36));
        batteryGauge = new BatteryGauge(context);
        batteryGroup.addView(batteryGauge, lp(48, 32));
        batteryTime = dotText("—", 12, MUTED);
        batteryTime.setGravity(Gravity.CENTER);
        batteryTime.setSingleLine(true);
        batteryTime.setEllipsize(TextUtils.TruncateAt.END);
        batteryGroup.addView(batteryTime, lp(54, 32));
        clockTime = dotText("", 13, TEXT);
        clockTime.setGravity(Gravity.CENTER);
        clockTime.setSingleLine(true);
        LinearLayout.LayoutParams clockParams = lp(72, 44);
        clockParams.leftMargin = dp(4);
        statusCluster.addView(clockTime, clockParams);
        headerActionSlot = new FrameLayout(context);
        undoEditingButton = text("Undo", 11, TEXT, true);
        undoEditingButton.setGravity(Gravity.CENTER);
        undoEditingButton.setBackground(ripple(round(SURFACE, 31, 0), TEXT));
        undoEditingButton.setContentDescription("Undo last edit");
        undoEditingButton.setFocusable(true);
        undoEditingButton.setClickable(true);
        undoEditingButton.setVisibility(GONE);
        undoEditingButton.setOnClickListener(v -> undoEditing());
        headerActionSlot.addView(
                undoEditingButton, new FrameLayout.LayoutParams(dp(58), -1, Gravity.LEFT));
        doneEditingButton = text("Done", 12, ON_INVERSE, true);
        doneEditingButton.setGravity(Gravity.CENTER);
        doneEditingButton.setBackground(ripple(round(INVERSE, 31, 0), ON_INVERSE));
        doneEditingButton.setContentDescription("Done editing");
        doneEditingButton.setFocusable(true);
        doneEditingButton.setClickable(true);
        doneEditingButton.setVisibility(GONE);
        doneEditingButton.setOnClickListener(v -> finishMove());
        headerActionSlot.addView(
                doneEditingButton, new FrameLayout.LayoutParams(dp(92), -1, Gravity.RIGHT));
        header.addView(headerActionSlot, lp(0, 48));

        banks = row();
        LinearLayout.LayoutParams bankParams = lp(-1, -2);
        bankParams.topMargin = dp(4);
        content.addView(banks, bankParams);
        brightnessBank = column();
        brightnessBank.setBackground(round(SURFACE, 26, 0));
        audioBank = column();
        audioBank.setBackground(round(SURFACE, 26, 0));
        banks.addView(brightnessBank, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams audioParams = new LinearLayout.LayoutParams(0, -2, 1);
        audioParams.leftMargin = dp(8);
        banks.addView(audioBank, audioParams);
        faders.put("both",
                new ControlSlider(context, sliderInteraction, "Both", "screens", BOTH_FILL, 5,
                        actions::setBoth, actions::previewBoth));
        faders.put("upper",
                new ControlSlider(context, sliderInteraction, "External", "screen", SLIDER_FILL, 0,
                        actions::setUpper));
        faders.put("main",
                new ControlSlider(context, sliderInteraction, "Main", "screen", SLIDER_FILL, 5,
                        actions::setMain, actions::previewMain));
        faders.put("audio_upper",
                new ControlSlider(context, sliderInteraction, "External", "audio", SLIDER_FILL, 0,
                        actions::setUpperAudio));
        faders.put("audio_main",
                new ControlSlider(context, sliderInteraction, "Main", "audio", SLIDER_FILL, 0,
                        actions::setMainAudio));
        faders.put("volume",
                new ControlSlider(context, sliderInteraction, "Master", "volume", MASTER_FILL, 0,
                        actions::setVolume));
        // Super EU: every slider lights up in the next of the four button colours.
        int fader = 0;
        for (ControlSlider slider : faders.values())
            slider.setAccent(ControlStyle.palette().rainbowAt(fader++, 0));
        for (String id : BRIGHTNESS) faders.get(id).setSideButton(true);
        for (String id : BRIGHTNESS) faders.get(id).setGlyph(ControlSlider.GLYPH_SUN);
        for (String id : AUDIO) faders.get(id).setGlyph(ControlSlider.GLYPH_SPEAKER);
        for (String id : AUDIO) {
            faders.get(id).setSideButton(true);
            audioMuteButtons.put(id, new AudioMuteButton(context, id));
        }
        blackButtons.put("main", new BlackButton(context, "black_main", true));
        blackButtons.put("upper", new BlackButton(context, "black_upper", false));

        actionGrid = new ActionGrid(context);
        LinearLayout.LayoutParams gridParams = lp(-1, -2);
        gridParams.topMargin = dp(6);
        content.addView(actionGrid, gridParams);
        addControlButton = text("＋  Add control", 13, TEXT, true);
        addControlButton.setGravity(Gravity.CENTER);
        addControlButton.setBackground(dashedOutline(20));
        addControlButton.setFocusable(true);
        addControlButton.setClickable(true);
        addControlButton.setVisibility(GONE);
        addControlButton.setOnClickListener(v -> actions.editControls());
        actionGrid.addView(addControlButton, new TileParams(1));
        // Readings sit in one row, or two on narrow screens (4:3, small second screens).
        metricBand = new LinearLayout(context);
        metricBand.setOrientation(LinearLayout.VERTICAL);
        metricBand.setBackground(round(SURFACE, 22, 0));
        metricBand.setPadding(dp(4), 0, dp(4), 0);
        for (int i = 0; i < metricRows.length; i++) {
            metricRows[i] = row();
            metricBand.addView(metricRows[i], new LinearLayout.LayoutParams(-1, 0, 1));
        }
        FrameLayout.LayoutParams metricsParams =
                new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(48), Gravity.BOTTOM);
        metricsParams.leftMargin = dp(14);
        metricsParams.rightMargin = dp(14);
        metricsParams.bottomMargin = dp(12);
        addView(metricBand, metricsParams);
        for (ControlCatalog.Entry entry : ControlCatalog.entries())
            if (entry.kind.equals("metric"))
                metrics.put(entry.id, new Metric(context, entry.id));
        emptyState = text("＋  Add control", 15, TEXT, true);
        emptyState.setGravity(Gravity.CENTER);
        emptyState.setBackground(dashedOutline(20));
        emptyState.setFocusable(true);
        emptyState.setClickable(true);
        emptyState.setOnClickListener(v -> actions.editControls());
        content.addView(emptyState, lp(-1, 72));

        brandTray = new LinearLayout(context);
        brandTray.setOrientation(LinearLayout.HORIZONTAL);
        brandTray.setVisibility(GONE);
        FrameLayout.LayoutParams trayParams =
                new FrameLayout.LayoutParams(dp(132), dp(44), Gravity.TOP | Gravity.LEFT);
        trayParams.leftMargin = dp(56);
        trayParams.topMargin = dp(12);
        addView(brandTray, trayParams);
        addBrandTrayAction(ControlIcon.CLOSE, "Close", actions::close);
        addBrandTrayAction(ControlIcon.EDIT, "Edit", this::beginEditing);
        addBrandTrayAction(ControlIcon.SETTINGS, "Settings", actions::setup);

        render(state);
    }

    private void addBrandTrayAction(ControlIcon icon, String title, Runnable action) {
        ControlIconView item = new ControlIconView(getContext(), icon, AQUA, 18);
        item.setFocusable(true);
        item.setClickable(true);
        item.setBackground(ripple(round(Color.TRANSPARENT, 8, 0), AQUA));
        item.setContentDescription(title);
        item.setTooltipText(title);
        item.setOnClickListener(v -> {
            setBrandTrayOpen(false);
            action.run();
        });
        brandTray.addView(item, new LinearLayout.LayoutParams(0, dp(44), 1));
    }
    private void setBrandTrayOpen(boolean open) {
        boolean next = open && !editing;
        if (next == brandTrayOpen)
            return;
        brandTray.animate().cancel();
        headerTitle.animate().cancel();
        brandTrayOpen = next;
        boolean animate = android.animation.ValueAnimator.areAnimatorsEnabled();
        if (brandTrayOpen) {
            brandTray.setAlpha(animate ? 0f : 1f);
            brandTray.setTranslationX(animate ? -dp(8) : 0);
            brandTray.setVisibility(VISIBLE);
            brandTray.bringToFront();
            headerTitle.setVisibility(VISIBLE);
            headerTitle.setAlpha(animate ? 1f : 0f);
            if (animate) {
                brandTray.animate().alpha(1f).translationX(0).setDuration(160).start();
                headerTitle.animate()
                        .alpha(0f)
                        .setDuration(120)
                        .withEndAction(() -> {
                            if (brandTrayOpen)
                                headerTitle.setVisibility(INVISIBLE);
                        })
                        .start();
            } else
                headerTitle.setVisibility(INVISIBLE);
        } else {
            brandTray.setVisibility(GONE);
            brandTray.setAlpha(1f);
            brandTray.setTranslationX(0);
            headerTitle.setVisibility(VISIBLE);
            if (animate) {
                headerTitle.setAlpha(0f);
                headerTitle.animate().alpha(1f).setDuration(120).start();
            } else
                headerTitle.setAlpha(1f);
        }
        debugInteraction("tray", brandTrayOpen ? "open" : "closed");
        if (brandTrayOpen && controllerNavigation && brandTray.getChildCount() > 0)
            brandTray.getChildAt(0).requestFocus();
    }
    private void debugInteraction(String event, String value) {
        if ((getContext().getApplicationInfo().flags
                    & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)
                != 0)
            android.util.Log.i("NovaDeckUI",
                    "event=" + event + (value == null || value.isEmpty() ? "" : " value=" + value));
    }
    private boolean containsScreenPoint(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != VISIBLE || !view.isShown())
            return false;
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return rawX >= location[0] && rawX < location[0] + view.getWidth() && rawY >= location[1]
                && rawY < location[1] + view.getHeight();
    }
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (brandTrayDismissGesture) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                brandTrayDismissGesture = false;
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && brandTrayOpen
                && !containsScreenPoint(brandTray, event.getRawX(), event.getRawY())
                && !containsScreenPoint(brandButton, event.getRawX(), event.getRawY())) {
            setBrandTrayOpen(false);
            brandTrayDismissGesture = true;
            return true;
        }
        prepareTapActivation(event);
        return super.dispatchTouchEvent(event);
    }

    /*
     * One tap activates a control even while controller navigation is on. Controller navigation
     * makes controls focusable in touch mode so the D-pad can move between them, and Android then
     * spends a tap on an unfocused control on moving focus instead of clicking it. Focusing the
     * tapped control just before the finger lifts makes that same tap a click. Drags, scrolls and
     * multi-finger touches are left alone.
     */
    private View tapTarget;
    private float tapDownRawX, tapDownRawY;
    private int tapDownScrollY;

    private void prepareTapActivation(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                tapTarget = tapTargetAt(this, event.getRawX(), event.getRawY());
                tapDownRawX = event.getRawX();
                tapDownRawY = event.getRawY();
                tapDownScrollY = scroll.getScrollY();
                break;
            case MotionEvent.ACTION_UP: {
                View target = tapTarget;
                tapTarget = null;
                if (target == null)
                    break;
                float slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (Math.hypot(event.getRawX() - tapDownRawX, event.getRawY() - tapDownRawY) > slop
                        || scroll.getScrollY() != tapDownScrollY
                        || !containsScreenPoint(target, event.getRawX(), event.getRawY()))
                    break;
                if (target.isClickable() && !(target instanceof ControlSlider))
                    UiSounds.click(getContext());
                if (!controllerNavigation || target.isFocused() || !target.isFocusableInTouchMode()
                        || !isControllerTarget(target))
                    break;
                target.requestFocus();
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                tapTarget = null;
                break;
            default:
                break;
        }
    }

    /** Deepest focusable control under a screen point, or null. */
    private View tapTargetAt(View view, float rawX, float rawY) {
        View found = view != this && (isControllerTarget(view)
                || view.isClickable() && view.isEnabled() && view.isShown()) ? view : null;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != VISIBLE || !containsScreenPoint(child, rawX, rawY))
                    continue;
                View deeper = tapTargetAt(child, rawX, rawY);
                return deeper != null ? deeper : found;
            }
        }
        return found;
    }

    public void render(UiState next) {
        boolean outputChanged =
                !renderedLayoutKey.isEmpty() && !renderedLayoutKey.equals(next.layoutKey);
        if ((outputChanged || renderedExternalConnected != next.externalConnected) && editing)
            finishMove();
        renderedExternalConnected = next.externalConnected;
        if (outputChanged)
            editHistory.clear();
        state = next;
        updateAddControlVisibility();
        if (editing && editingKey.equals(next.layoutKey)) {
            editHistory.observe(DashboardEditSnapshot.capture(next));
            updateUndoButton();
        } else if (!editing)
            editHistory.clear();
        renderedLayoutKey = next.layoutKey;
        actionColumns = ControlLogic.actionColumns(next.actionColumns);
        applyMode(next.fullScreen, next.horizontalSliders, next.compactControls);
        profileName.setText(nonempty(next.profile, "New output"));
        float actualHz = next.refreshHz;
        UiState.ControlStatus refreshMode = next.controls.get("refresh_mode");
        float selectedHz = refreshMode != null && refreshMode.available && refreshMode.value > 0
                ? refreshMode.value
                : actualHz;
        String hz = finite(selectedHz) && selectedHz > 0
                ? String.format(Locale.US, "%.0f Hz", selectedHz)
                : "— Hz";
        refreshRate.setText(hz);
        refreshRate.setContentDescription("Change display refresh rate. " + hz
                + " selected. Panel currently " + Math.round(actualHz) + " Hz.");
        refreshRate.setTooltipText(
                "Main screen: " + hz + " selected. Apps can request a lower rate.");
        boolean plugged = next.batteryCharging || next.batteryFull;
        batteryGauge.update(next.battery, plugged, ThemeStore.greenWhenCharging(getContext()));
        String batteryText, batteryDescription;
        boolean estimating = next.showBatteryTime && !next.batteryCharging && !next.batteryFull
                && !next.batteryPowered && next.batteryRuntimeMinutes > 0;
        if (estimating) {
            batteryText = formatRuntime(next.batteryRuntimeMinutes);
            batteryDescription = "Estimated about " + describeRuntime(next.batteryRuntimeMinutes)
                    + " remaining at current drain";
        } else {
            batteryText = "—";
            batteryDescription = next.batteryCharging || next.batteryFull || next.batteryPowered
                    ? "Runtime estimate is shown while discharging"
                    : "Battery runtime estimate unavailable";
        }
        batteryTime.setText(batteryText);
        batteryTime.setContentDescription(batteryDescription);
        batteryTime.setTooltipText(batteryDescription);
        batteryTime.setVisibility(next.showBatteryTime ? VISIBLE : GONE);
        refreshRate.setVisibility(next.showHeaderHz ? VISIBLE : GONE);
        wifiIndicator.update(next.wifiConnected);
        wifiIndicator.setVisibility(next.showHeaderWifi ? VISIBLE : GONE);
        updateClock(next.showHeaderClock);
        clockTime.setVisibility(next.showHeaderClock ? VISIBLE : GONE);
        statusCluster.setVisibility(editing ? GONE : VISIBLE);
        settingsButton.setVisibility(editing ? GONE : VISIBLE);
        moveScreenButton.setVisibility(editing || !next.externalConnected ? GONE : VISIBLE);
        moveScreenButton.setRotation(next.showDuoDashOnExternal ? 180f : 0f);
        moveScreenButton.setContentDescription(next.showDuoDashOnExternal
                ? "Move dashboard to the handheld screen" : "Move dashboard to the top screen");
        batteryGauge.setContentDescription(next.battery < 0 ? "Battery level unavailable"
                                                            : "Battery " + next.battery + " percent"
                                + (next.batteryCharging            ? ". Charging"
                                                : next.batteryFull ? ". Full"
                                                                   : ""));
        faders.get("main").setValue(next.main);
        faders.get("upper").setValue(next.upper);
        // Both keeps its own position: moving one screen never drags it along, and moving
        // Both sets every screen (the single-screen sliders follow through their own values).
        int bothValue = next.both >= 0 ? next.both : next.main;
        faders.get("both").setValue(bothValue);
        faders.get("both").setMixedValues(bothValue, bothValue);
        faders.get("volume").setValue(next.volume);
        faders.get("audio_main").setValue(next.mainAudio);
        faders.get("audio_upper").setValue(next.upperAudio);
        faders.get("audio_main").setContextLabel(nonempty(next.mainApp, "Main app"));
        faders.get("audio_upper").setContextLabel(nonempty(next.upperApp, "External app"));
        boolean external = next.bridgeReady && next.externalConnected;
        faders.get("main").setAvailable(next.bridgeReady,
                next.bridgeReady ? "" : "Reconnect system controls to adjust the main screen");
        faders.get("volume").setAvailable(true, "");
        String displayReason = next.externalConnected
                ? "Reconnect system controls to dim the external screen"
                : "Connect an external display first";
        faders.get("upper").setAvailable(external, displayReason);
        faders.get("both").setAvailable(external, displayReason);
        UiState.ControlStatus mainBlack = next.controls.get("black_main"),
                              upperBlack = next.controls.get("black_upper");
        blackButtons.get("main").update(next.mainBlack || next.screenOffRequested,
                mainBlack == null || mainBlack.available,
                next.screenOffRequested     ? "Screen off while the external display is connected"
                        : mainBlack == null ? ""
                                            : mainBlack.detail);
        blackButtons.get("upper").update(next.upperBlack,
                external && (upperBlack == null || upperBlack.available),
                !next.externalConnected      ? "Connect an external display first"
                        : !next.bridgeReady  ? "Reconnect system controls"
                        : upperBlack == null ? ""
                                             : upperBlack.detail);
        faders.get("audio_main")
                .setAvailable(next.bridgeReady && next.mainAudioAvailable,
                        next.bridgeReady ? nonempty(next.mainAudioReason,
                                                   "No active audio on the main screen")
                                         : "Reconnect system controls to adjust app audio");
        faders.get("audio_upper")
                .setAvailable(next.bridgeReady && next.upperAudioAvailable,
                        next.bridgeReady ? nonempty(next.upperAudioReason,
                                                   "No active audio on the external screen")
                                         : "Reconnect system controls to adjust app audio");
        audioMuteButtons.get("volume").update(next.volumeMuted || next.volume == 0, true, "");
        audioMuteButtons.get("audio_main")
                .update(next.mainAudioMuted || next.mainAudio == 0,
                        next.bridgeReady && next.mainAudioAvailable,
                        nonempty(next.mainAudioReason, "Main app audio is unavailable"));
        audioMuteButtons.get("audio_upper")
                .update(next.upperAudioMuted || next.upperAudio == 0,
                        next.bridgeReady && next.upperAudioAvailable,
                        nonempty(next.upperAudioReason, "External app audio is unavailable"));
        updateMetricValues(next, actualHz);
        String signature = signature(next);
        if (!signature.equals(layoutSignature)) {
            if (editing)
                pendingRebuild = true;
            else {
                // Keep the dashboard where it is: a rebuild after a toggle must not scroll it
                // back up or drop the controller focus onto the first tile.
                int keepScroll = scroll.getScrollY();
                View focused = findFocus();
                String focusedId = focused instanceof ActionTile ? ((ActionTile) focused).id : null;
                rebuild(next);
                layoutSignature = signature;
                restoreAfterRebuild(keepScroll, focusedId);
            }
        }
        for (Map.Entry<String, ActionTile> tile : tiles.entrySet()) tile.getValue().update(next);
        if (controllerNavigation)
            applyControllerFocusBehavior(this);
    }

    private void restoreAfterRebuild(int keepScroll, String focusedId) {
        if (focusedId != null && controllerNavigation) {
            ActionTile again = tiles.get(focusedId);
            if (again != null && isControllerTarget(again))
                again.requestFocus();
        }
        if (keepScroll <= 0)
            return;
        scroll.scrollTo(0, keepScroll);
        scroll.post(() -> scroll.scrollTo(0, keepScroll));
    }

    /** Enables keyboard focus and controller navigation while this panel owns input focus. */
    public void enableControllerNavigation(boolean enabled) {
        if (controllerNavigation == enabled) {
            if (enabled && !hasControllerFocus())
                focusControllerTarget();
            return;
        }
        controllerNavigation = enabled;
        setDescendantFocusability(enabled ? FOCUS_AFTER_DESCENDANTS : FOCUS_BEFORE_DESCENDANTS);
        if (enabled) {
            applyControllerFocusBehavior(this);
            focusControllerTarget();
            post(() -> {
                if (controllerNavigation && !hasControllerFocus())
                    focusControllerTarget();
            });
        } else {
            cancelScreenshotHold();
            controllerActivationKeys.clear();
            controllerDismissKeys.clear();
            controllerTrayDismissKeys.clear();
            View focused = findFocus();
            if (isControllerTarget(focused))
                lastControllerFocus = focused;
            clearControllerFocusBehavior(this);
            clearFocus();
        }
    }

    private void focusControllerTarget() {
        if (!controllerNavigation)
            return;
        if (isControllerTarget(lastControllerFocus) && lastControllerFocus.requestFocus())
            return;
        List<View> targets = getFocusables(FOCUS_FORWARD);
        for (View target : targets)
            if (isControllerTarget(target) && target.requestFocus()) {
                lastControllerFocus = target;
                return;
            }
    }

    private boolean hasControllerFocus() {
        return isControllerTarget(findFocus());
    }
    private boolean isControllerTarget(View view) {
        if (view == null || view == this || !view.isFocusable() || !view.isEnabled()
                || view.getVisibility() != VISIBLE || !view.isShown())
            return false;
        for (android.view.ViewParent parent = view.getParent(); parent instanceof View;
                parent = parent.getParent())
            if (parent == this)
                return true;
        return false;
    }

    private void applyControllerFocusBehavior(View view) {
        if (view != this && view.isFocusable()) {
            if (!priorFocusableInTouchMode.containsKey(view))
                priorFocusableInTouchMode.put(view, view.isFocusableInTouchMode());
            view.setFocusableInTouchMode(true);
            view.setOnFocusChangeListener((target, focused) -> {
                if (focused && controllerNavigation)
                    lastControllerFocus = target;
                if (!focused && target instanceof ActionTile
                        && "screenshot".equals(((ActionTile) target).id)) {
                    controllerActivationKeys.clear();
                    ((ActionTile) target).cancelScreenshotGesture();
                }
                target.setForeground(
                        focused && controllerNavigation ? controllerFocusOutline() : null);
            });
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                applyControllerFocusBehavior(group.getChildAt(i));
        }
    }

    private void clearControllerFocusBehavior(View view) {
        if (view != this && view.isFocusable()) {
            view.setOnFocusChangeListener(null);
            view.setForeground(null);
            Boolean wasFocusableInTouchMode = priorFocusableInTouchMode.remove(view);
            if (wasFocusableInTouchMode != null)
                view.setFocusableInTouchMode(wasFocusableInTouchMode);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++)
                clearControllerFocusBehavior(group.getChildAt(i));
        }
    }

    private Drawable controllerFocusOutline() {
        // Two tones (text colour outside, background colour inside) so the ring reads on
        // white active tiles as a dark border and on dark tiles as a light one.
        return new FocusHighlight(FocusHighlight.style(getContext()), dp(20 * .78f), dp(2.5f),
                TEXT, BACKGROUND | 0xff000000);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        // Keys can also arrive straight from the window (when the accessibility key filter is not
        // delivering them). The first D-pad or A press turns controller navigation on either way.
        if (!controllerNavigation && event.getAction() == KeyEvent.ACTION_DOWN
                && DashboardInputPolicy.navigationKey(keyCode) && !editing)
            enableControllerNavigation(true);
        // The right stick that closes the dashboard must not also press the focused tile.
        if (DashboardInputPolicy.strayButton(keyCode)
                || controllerNavigation && DashboardInputPolicy.fallback(event))
            return true;
        if (controllerNavigation) {
            int direction = keyCode == KeyEvent.KEYCODE_DPAD_UP ? FOCUS_UP
                    : keyCode == KeyEvent.KEYCODE_DPAD_DOWN     ? FOCUS_DOWN
                    : keyCode == KeyEvent.KEYCODE_DPAD_LEFT     ? FOCUS_LEFT
                    : keyCode == KeyEvent.KEYCODE_DPAD_RIGHT    ? FOCUS_RIGHT
                                                                : 0;
            if (direction != 0) {
                View focused = findFocus();
                // Sliders change only while A is held; otherwise the D-pad moves on.
                if (focused instanceof ControlSlider && !controllerActivationKeys.isEmpty() && !editing) {
                    if (focused.dispatchKeyEvent(event) && event.getAction() == KeyEvent.ACTION_DOWN)
                        sliderAdjustedWhileHeld = true;
                    return true;
                }
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (!hasControllerFocus())
                        focusControllerTarget();
                    focused = findFocus();
                    View next = focused == null ? null : switch (keyCode) {
                        case KeyEvent.KEYCODE_DPAD_UP -> focused.focusSearch(FOCUS_UP);
                        case KeyEvent.KEYCODE_DPAD_DOWN -> focused.focusSearch(FOCUS_DOWN);
                        case KeyEvent.KEYCODE_DPAD_LEFT -> focused.focusSearch(FOCUS_LEFT);
                        default -> focused.focusSearch(FOCUS_RIGHT);
                    };
                    if (isControllerTarget(next) && next != focused && next.requestFocus()) {
                        UiSounds.navigate(getContext());
                        Haptics.navigate(next);
                    }
                }
                return true;
            }
        }
        if (controllerNavigation
                && (keyCode == KeyEvent.KEYCODE_BUTTON_B || keyCode == KeyEvent.KEYCODE_BACK)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    if (brandTrayOpen)
                        controllerTrayDismissKeys.add(keyCode);
                    else
                        controllerDismissKeys.add(keyCode);
                }
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                boolean trayOwned = controllerTrayDismissKeys.remove(keyCode);
                boolean owned = controllerDismissKeys.remove(keyCode);
                if (trayOwned && !event.isCanceled())
                    setBrandTrayOpen(false);
                else if (owned && !event.isCanceled()) {
                    if (editing)
                        finishMove();
                    else
                        actions.close();
                }
                return true;
            }
            return true;
        }
        if (controllerNavigation
                && (keyCode == KeyEvent.KEYCODE_BUTTON_Y || keyCode == KeyEvent.KEYCODE_BUTTON_X)) {
            View focused = findFocus();
            // On the media player: X = previous, Y = next.
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled() && !editing
                    && focused instanceof ActionTile && HomeWidgets.PLAYER.equals(((ActionTile) focused).id)) {
                UiSounds.click(getContext());
                Haptics.click(focused);
                actions.control(keyCode == KeyEvent.KEYCODE_BUTTON_Y ? "player_next" : "player_previous");
            }
            return true;
        }
        if (controllerNavigation
                && (keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                        || keyCode == KeyEvent.KEYCODE_ENTER)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    controllerActivationKeys.add(keyCode);
                    heldTileOpened = false;
                    removeCallbacks(holdTileForSize);
                    View focused = findFocus();
                    if (!editing && focused instanceof ActionTile && !"screenshot".equals(((ActionTile) focused).id))
                        postDelayed(holdTileForSize, 520);
                }
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP) {
                removeCallbacks(holdTileForSize);
                boolean owned = controllerActivationKeys.remove(keyCode);
                View focused = findFocus();
                if (heldTileOpened) {
                    heldTileOpened = false;
                    return true;
                }
                if (sliderAdjustedWhileHeld) {
                    sliderAdjustedWhileHeld = controllerActivationKeys.isEmpty() ? false : sliderAdjustedWhileHeld;
                    return true;
                }
                if (owned && !event.isCanceled() && isControllerTarget(focused)
                        && focused.isClickable() && focused.isEnabled()) {
                    UiSounds.click(getContext());
                    focused.performClick();
                }
                return true;
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void applyMode(boolean full, boolean horizontalSliders, boolean compactControls) {
        if (modeInitialized && fullScreen == full && horizontal == horizontalSliders
                && compact == compactControls)
            return;
        modeInitialized = true;
        fullScreen = full;
        horizontal = horizontalSliders;
        compact = compactControls;
        setBackground(round(BACKGROUND, full ? 0 : 26, 0));
        setClipToOutline(!full);
        setElevation(full ? 0 : dp(12));
        content.setPadding(dp(14), dp(12), dp(14), dp(full ? 0 : 12));
        FrameLayout.LayoutParams scrollParams = new FrameLayout.LayoutParams(-1, full ? -1 : -2);
        scroll.setLayoutParams(scrollParams);
        updateScrollForMetricBand();
        LinearLayout.LayoutParams bankParams = (LinearLayout.LayoutParams) banks.getLayoutParams();
        bankParams.topMargin = dp(full ? 10 : 4);
        banks.setLayoutParams(bankParams);
        LinearLayout.LayoutParams gridParams =
                (LinearLayout.LayoutParams) actionGrid.getLayoutParams();
        gridParams.topMargin = dp(full ? 8 : 6);
        actionGrid.setLayoutParams(gridParams);
        for (ControlSlider fader : faders.values()) fader.setHorizontal(horizontal);
        brightnessBank.setOrientation(horizontal ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        audioBank.setOrientation(horizontal ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        brightnessBank.setPadding(0, horizontal ? dp(4) : 0, 0, horizontal ? dp(4) : 0);
        audioBank.setPadding(0, horizontal ? dp(4) : 0, 0, horizontal ? dp(4) : 0);
        layoutSignature = "";
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        fullscreenScrollViewportHeight = 0;
        if (fullScreen) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) scroll.getLayoutParams();
            int available = MeasureSpec.getSize(heightMeasureSpec) - getPaddingTop()
                    - getPaddingBottom() - params.topMargin - params.bottomMargin;
            fullscreenScrollViewportHeight = Math.max(0, available);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    private int availableActionGridHeight() {
        if (!fullScreen)
            return 0;
        int trailing = 0;
        boolean afterGrid = false;
        for (int index = 0; index < content.getChildCount(); index++) {
            View child = content.getChildAt(index);
            if (child == actionGrid) {
                afterGrid = true;
                continue;
            }
            if (!afterGrid || child.getVisibility() == GONE)
                continue;
            trailing += child.getMeasuredHeight() + verticalMargins(child);
        }
        int headerHeight = header.getVisibility() == GONE ? 0 : header.getMeasuredHeight();
        int banksHeight = banks.getVisibility() == GONE ? 0 : banks.getMeasuredHeight();
        return DashboardGridSizingPolicy.availableGridHeight(fullscreenScrollViewportHeight,
                content.getPaddingTop(), content.getPaddingBottom(), headerHeight,
                verticalMarginsTop(header), verticalMarginsBottom(header), banksHeight,
                banks.getVisibility() == GONE ? 0 : verticalMarginsTop(banks),
                banks.getVisibility() == GONE ? 0 : verticalMarginsBottom(banks),
                verticalMarginsTop(actionGrid), verticalMarginsBottom(actionGrid), trailing);
    }
    private int verticalMargins(View view) {
        return verticalMarginsTop(view) + verticalMarginsBottom(view);
    }
    private int verticalMarginsTop(View view) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        return params instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) params).topMargin
                : 0;
    }
    private int verticalMarginsBottom(View view) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        return params instanceof ViewGroup.MarginLayoutParams
                ? ((ViewGroup.MarginLayoutParams) params).bottomMargin
                : 0;
    }

    private String signature(UiState value) {
        StringBuilder signature = new StringBuilder()
                                          .append(value.externalConnected)
                                          .append('|')
                                          .append(value.controlOrder)
                                          .append('|')
                                          .append(value.hiddenControls)
                                          .append('|')
                                          .append(value.wideControls)
                                          .append('|')
                                          .append(value.smallControls)
                                          .append('|')
                                          .append(value.controlSizes)
                                          .append('|')
                                          .append(value.controlGaps)
                                          .append('|')
                                          .append(horizontal)
                                          .append('|')
                                          .append(compact)
                                          .append('|')
                                          .append(ControlLogic.actionColumns(value.actionColumns));
        for (UiState.AppShortcut app : value.pinnedApps)
            signature.append('|').append(app.id).append(':').append(app.label).append(':').append(
                    app.upper);
        signature.append('|').append(value.refreshToggleChosen);
        for (String id : new String[] {"fan", "performance", RefreshTogglePolicy.CONTROL_ID}) {
            UiState.ControlStatus status = value.controls.get(id);
            signature.append('|').append(status == null ? "unknown"
                            : status.available          ? "available"
                                                        : "unavailable");
        }
        signature.append('|').append(finite(value.fanPercent));
        return signature.toString();
    }

    private void rebuild(UiState value) {
        Set<String> hidden = ids(value.hiddenControls), wide = ids(value.wideControls);
        // Layouts from 0.9.11 hid Main brightness while showing Both: with no top screen that left no
        // brightness slider at all. Main always comes back alongside Both.
        if (!hidden.contains("both") && hidden.contains("main"))
            hidden.remove("main");
        List<String> order = ordered(value);
        int brightnessCount = buildBank(brightnessBank, filter(order, BRIGHTNESS), hidden);
        int audioCount = buildBank(audioBank, filter(order, AUDIO), hidden);
        banks.setVisibility(brightnessCount + audioCount > 0 ? VISIBLE : GONE);
        LinearLayout.LayoutParams audioParams =
                (LinearLayout.LayoutParams) audioBank.getLayoutParams();
        audioParams.leftMargin = brightnessCount > 0 && audioCount > 0 ? dp(8) : 0;
        audioBank.setLayoutParams(audioParams);
        actionGrid.removeAllViews();
        tiles.clear();
        gapViews.clear();
        Set<String> gaps = ids(value.controlGaps);
        for (String id : order) {
            ControlCatalog.Entry entry = ControlCatalog.find(id);
            UiState.AppShortcut app = app(value, id);
            if (hidden.contains(id) && gaps.contains(id) && entry != null && entry.kind.equals("action")) {
                // A removed control keeps its space so everything after it stays put.
                GapView gap = new GapView(getContext(), id);
                gapViews.put(id, gap);
                actionGrid.addView(gap, new TileParams(1));
                continue;
            }
            if (hidden.contains(id)
                    || !(entry != null && entry.kind.equals("action") || app != null))
                continue;
            if ((id.equals("fan") || id.equals("performance")) && explicitlyUnavailable(value, id))
                continue;
            // The 60/120 Hz toggle only appears on panels that can do 120 Hz, unless the user
            // added it themselves; then it stays, greyed out, as a hint that 120 Hz is missing.
            if (id.equals(RefreshTogglePolicy.CONTROL_ID) && explicitlyUnavailable(value, id)
                    && !value.refreshToggleChosen)
                continue;
            ActionTile tile = new ActionTile(getContext(), id,
                    app != null ? app.label : GameMode.ID.equals(id) ? GameMode.name(getContext()) : entry.label, iconFor(id), tintFor(id),
                    HomeWidgets.isWidget(id) ? HomeWidgets.icon(getContext(), id) : appIcon(app));
            tiles.put(id, tile);
            actionGrid.addView(tile, new TileParams(1));
            tile.update(value);
        }
        actionGrid.addView(addControlButton, new TileParams(1));
        updateAddControlVisibility();
        actionGrid.setVisibility(tiles.isEmpty() && !editing ? GONE : VISIBLE);
        actionGrid.requestLayout();
        for (LinearLayout metricRow : metricRows)
            metricRow.removeAllViews();
        List<Metric> shownMetrics = new ArrayList<>();
        for (String id : order) {
            ControlCatalog.Entry entry = ControlCatalog.find(id);
            if (hidden.contains(id) || entry == null || !entry.kind.equals("metric"))
                continue;
            if (id.equals("fan_speed") && !finite(value.fanPercent))
                continue;
            // The combined CPU · GPU reading replaces the separate ones while it is shown.
            if ((id.equals("cpu") || id.equals("gpu")) && !hidden.contains("load"))
                continue;
            Metric metric = metrics.get(id);
            if (metric == null)
                continue;
            metric.setVisibility(VISIBLE);
            shownMetrics.add(metric);
        }
        int metricCount = shownMetrics.size();
        float width = (getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels) - dp(28);
        int perRow = Math.max(3, (int) (width / dp(92)));
        int firstRow = metricCount > perRow ? (metricCount + 1) / 2 : metricCount;
        for (int i = 0; i < metricCount; i++) {
            LinearLayout target = metricRows[i < firstRow ? 0 : 1];
            if (target.getChildCount() > 0) {
                View line = new View(getContext());
                line.setBackgroundColor(DIVIDER);
                target.addView(line, lp(1, 27));
            }
            target.addView(shownMetrics.get(i), new LinearLayout.LayoutParams(0, -1, 1));
        }
        boolean twoRows = metricCount > firstRow;
        metricRows[1].setVisibility(twoRows ? VISIBLE : GONE);
        metricBandHeight = twoRows ? 92 : 48;
        ViewGroup.LayoutParams bandParams = metricBand.getLayoutParams();
        if (bandParams != null && bandParams.height != dp(metricBandHeight)) {
            bandParams.height = dp(metricBandHeight);
            metricBand.setLayoutParams(bandParams);
        }
        metricBand.setVisibility(metricCount > 0 ? VISIBLE : GONE);
        updateScrollForMetricBand();
        boolean empty = brightnessCount + audioCount + tiles.size() + metricCount == 0;
        emptyState.setText(empty ? "＋  Add control" : "Choose dashboard controls in Settings");
        emptyState.setTextColor(empty ? TEXT : MUTED);
        emptyState.setBackground(empty ? dashedOutline(20) : null);
        emptyState.setClickable(empty);
        emptyState.setFocusable(empty);
        emptyState.setContentDescription(
                empty ? "Add control" : "Choose dashboard controls in Settings");
        emptyState.setVisibility(empty ? VISIBLE : GONE);
        Fonts.apply(this);
    }

    private int buildBank(LinearLayout bank, List<String> order, Set<String> hidden) {
        bank.removeAllViews();
        int count = 0;
        for (String id : order) {
            if (hidden.contains(id)
                    || !ControlLogic.visibleOnDisplay(id, state.externalConnected)) {
                faders.get(id).setVisibility(GONE);
                continue;
            }
            if (count > 0) {
                View line = new View(getContext());
                line.setBackgroundColor(DIVIDER);
                bank.addView(line, horizontal ? lp(-1, 1) : lp(1, 120));
            }
            ControlSlider fader = faders.get(id);
            fader.setVisibility(VISIBLE);
            if (fader.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup) fader.getParent()).removeView(fader);
            View control = fader;
            BlackButton blackButton = blackButtons.get(id);
            AudioMuteButton muteButton = audioMuteButtons.get(id);
            if (blackButton != null || muteButton != null) {
                FrameLayout wrapper = new FrameLayout(getContext());
                wrapper.addView(fader, new FrameLayout.LayoutParams(-1, -1));
                if (blackButton != null) {
                    if (blackButton.getParent() instanceof android.view.ViewGroup)
                        ((android.view.ViewGroup) blackButton.getParent()).removeView(blackButton);
                    blackButton.setVisibility(editing ? GONE : VISIBLE);
                    wrapper.addView(blackButton,
                            horizontal ? new FrameLayout.LayoutParams(dp(40), dp(44), Gravity.RIGHT | Gravity.CENTER_VERTICAL)
                                       : new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.RIGHT | Gravity.BOTTOM));
                } else if (muteButton != null) {
                    if (muteButton.getParent() instanceof android.view.ViewGroup)
                        ((android.view.ViewGroup) muteButton.getParent()).removeView(muteButton);
                    muteButton.setVisibility(editing ? GONE : VISIBLE);
                    wrapper.addView(muteButton,
                            horizontal ? new FrameLayout.LayoutParams(dp(40), dp(44), Gravity.RIGHT | Gravity.CENTER_VERTICAL)
                                       : new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.RIGHT | Gravity.BOTTOM));
                }
                control = wrapper;
            }
            bank.addView(control,
                    horizontal ? lp(-1, 54)
                               : new LinearLayout.LayoutParams(0, dp(compact ? 140 : 170), 1));
            count++;
        }
        bank.setVisibility(count > 0 ? VISIBLE : GONE);
        return count;
    }

    private void updateMetricValues(UiState value, float actualHz) {
        metric("temp", nonempty(value.temperatureLabel, "Temperature"),
                finite(value.temperatureC) ? String.format(Locale.US, "%.1f°", value.temperatureC)
                                           : "—",
                VIOLET);
        metric("fan_speed", "Fan %",
                finite(value.fanPercent) ? String.format(Locale.US, "%.0f", value.fanPercent) : "—",
                AQUA);
        boolean cpuUsage =
                MetricModePolicy.USAGE.equals(MetricModePolicy.normalize(value.cpuMetricMode));
        boolean gpuUsage =
                MetricModePolicy.USAGE.equals(MetricModePolicy.normalize(value.gpuMetricMode));
        float cpuLoad = value.bridgeReady && MetricModePolicy.isValidUsage(value.cpuLoadPercent)
                ? value.cpuLoadPercent
                : Float.NaN;
        float gpuLoad = value.bridgeReady && MetricModePolicy.isValidUsage(value.gpuLoadPercent)
                ? value.gpuLoadPercent
                : Float.NaN;
        String disconnected =
                value.bridgeReady ? "" : "Reconnect system controls to view telemetry";
        metric("cpu", cpuUsage ? "CPU · Usage" : "CPU · Clock",
                cpuUsage ? (finite(cpuLoad) ? String.format(Locale.US, "%.0f%%", cpuLoad) : "—")
                         : (value.bridgeReady && finite(value.cpuGhz)
                                           ? String.format(Locale.US, "%.2f GHz", value.cpuGhz)
                                           : "—"),
                TEXT,
                cpuUsage ? (value.bridgeReady ? value.cpuLoadReason : disconnected) : disconnected);
        metric("gpu", gpuUsage ? "GPU · Usage" : "GPU · Clock",
                gpuUsage ? (finite(gpuLoad) ? String.format(Locale.US, "%.0f%%", gpuLoad) : "—")
                         : (value.bridgeReady && finite(value.gpuMhz)
                                           ? String.format(Locale.US, "%.0f MHz", value.gpuMhz)
                                           : "—"),
                AQUA,
                gpuUsage ? (value.bridgeReady ? value.gpuLoadReason : disconnected) : disconnected);
        metric("load", "CPU · GPU",
                finite(cpuLoad) || finite(gpuLoad)
                        ? (finite(cpuLoad) ? String.format(Locale.US, "%.0f", cpuLoad) : "—") + " · "
                                  + (finite(gpuLoad) ? String.format(Locale.US, "%.0f%%", gpuLoad) : "—")
                        : "—",
                TEXT, value.bridgeReady ? value.cpuLoadReason : disconnected);
        metric("memory", "Memory GB",
                finite(value.usedMemoryGb)
                        ? String.format(Locale.US,
                                  finite(value.totalMemoryGb) ? "%.1f / %.0f" : "%.1f",
                                  value.usedMemoryGb, value.totalMemoryGb)
                        : "—",
                BLUE);
        // "+" while power flows into the battery, "−" while the battery powers the device.
        boolean plugged = value.batteryCharging || value.batteryFull;
        boolean greenPower = plugged && ThemeStore.greenWhenCharging(getContext());
        metric("power", "Battery W",
                finite(value.powerW) ? (plugged ? "+" : "−")
                                + String.format(Locale.US, "%.1f", Math.abs(value.powerW))
                                     : "—",
                greenPower ? ControlStyle.chargingGreen() : TEXT);
        Metric powerMetric = metrics.get("power");
        if (powerMetric != null)
            powerMetric.setLabelColor(greenPower ? ControlStyle.chargingGreen() : MUTED);
        metric("refresh", "Refresh Hz",
                finite(actualHz) ? String.format(Locale.US, "%.0f", actualHz) : "—", AQUA);
        String fpsScreen = value.fpsScreen == null ? "main" : value.fpsScreen;
        boolean external = "upper".equals(fpsScreen);
        float fps = external ? value.upperFps : value.mainFps;
        String fpsReason = external ? value.upperFpsReason : value.mainFpsReason;
        boolean fpsAvailable = finite(fps) && (!external || value.externalConnected);
        // FPS is the one reading shown in the accent red, the way Nothing highlights a hero value.
        metric("fps", "FPS, " + (external ? "External" : "Main"),
                fpsAvailable ? String.format(Locale.US, "%.0f", fps) : "—",
                RED_TEXT,
                external && !value.externalConnected ? "Connect an external display" : fpsReason);
    }
    private void metric(String id, String label, String value, int tint) {
        Metric metric = metrics.get(id);
        if (metric != null)
            metric.update(label, value, rainbowInk(metrics, id, tint));
    }
    private void metric(String id, String label, String value, int tint, String reason) {
        Metric metric = metrics.get(id);
        if (metric != null)
            metric.update(label, value, rainbowInk(metrics, id, tint), reason);
    }
    /** Super EU: readings and line icons take the four button colours in turn. */
    private static int rainbowInk(Map<String, ?> order, String id, int fallback) {
        ThemePalette palette = ControlStyle.palette();
        if (!palette.hasRainbow())
            return fallback;
        return palette.rainbowInk(Math.max(0, new ArrayList<>(order.keySet()).indexOf(id)), fallback);
    }
    /** "POCKETTWEAK" with each letter in the next button colour, like the console's logo. */
    private static CharSequence rainbowWord(String word) {
        android.text.SpannableString text = new android.text.SpannableString(word);
        ThemePalette palette = ControlStyle.palette();
        for (int i = 0; i < word.length(); i++)
            text.setSpan(new android.text.style.ForegroundColorSpan(palette.rainbowLogo(i, TEXT)), i, i + 1, 0);
        return text;
    }
    private void updateClock(boolean visible) {
        if (!visible)
            return;
        String formatted =
                android.text.format.DateFormat.getTimeFormat(getContext()).format(new Date());
        if (!formatted.contentEquals(clockTime.getText()))
            clockTime.setText(formatted);
        String description = "Current time, " + formatted;
        clockTime.setContentDescription(description);
        clockTime.setTooltipText(description);
    }
    private void updateScrollForMetricBand() {
        ViewGroup.LayoutParams raw = scroll.getLayoutParams();
        if (!(raw instanceof FrameLayout.LayoutParams))
            return;
        boolean visible = metricBand.getVisibility() == VISIBLE;
        FrameLayout.LayoutParams footerParams =
                (FrameLayout.LayoutParams) metricBand.getLayoutParams();
        int footerMargin = dp(12);
        if (footerParams.bottomMargin != footerMargin) {
            footerParams.bottomMargin = footerMargin;
            metricBand.setLayoutParams(footerParams);
        }
        int reserve = MetricFooterPolicy.scrollReserve(
                dp(metricBandHeight), dp(fullScreen ? 10 : 6), footerMargin, visible);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) raw;
        if (params.bottomMargin != reserve) {
            params.bottomMargin = reserve;
            scroll.setLayoutParams(params);
        }
    }

    private boolean available(UiState value, String id) {
        UiState.ControlStatus status = value.controls.get(id);
        return status != null && status.available;
    }
    private boolean explicitlyUnavailable(UiState value, String id) {
        UiState.ControlStatus status = value.controls.get(id);
        return status != null && !status.available;
    }
    private UiState.AppShortcut app(UiState value, String id) {
        for (UiState.AppShortcut app : value.pinnedApps)
            if (id.equals(app.id))
                return app;
        return null;
    }
    private List<String> ordered(UiState value) {
        LinkedHashSet<String> order = new LinkedHashSet<>();
        for (String id : ids(value.controlOrder))
            if (ControlCatalog.known(id))
                order.add(id);
        for (ControlCatalog.Entry entry : ControlCatalog.entries()) order.add(entry.id);
        for (UiState.AppShortcut app : value.pinnedApps) order.add(app.id);
        return new ArrayList<>(order);
    }
    private List<String> filter(List<String> order, String[] group) {
        Set<String> allowed = new HashSet<>(Arrays.asList(group));
        List<String> result = new ArrayList<>();
        for (String id : order)
            if (allowed.contains(id))
                result.add(id);
        return result;
    }
    private Set<String> ids(String source) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        if (source != null)
            for (String id : source.split(","))
                if (!id.trim().isEmpty())
                    result.add(id.trim());
        return result;
    }
    /** The focused widget's id (controller navigation), or null. */
    String focusedControl() {
        View focused = findFocus();
        while (focused != null && !(focused instanceof ActionTile) && focused.getParent() instanceof View)
            focused = (View) focused.getParent();
        return focused instanceof ActionTile ? ((ActionTile) focused).id : null;
    }

    void focusControl(String id) {
        ActionTile tile = tiles.get(id);
        if (tile != null && tile.isShown())
            tile.requestFocus();
    }

    int scrollPosition() {
        return scroll.getScrollY();
    }

    void restoreScroll(int y) {
        if (y > 0)
            scroll.scrollTo(0, y);
    }

    /** Hold a widget outside editing: open resizing (edit mode) on that widget's section. */
    private boolean holdToResize(String id) {
        if (editing || state == null || section(id).isEmpty())
            return false;
        Haptics.longPress(this);
        debugInteraction("hold-resize", id);
        startMove(id, state.layoutKey);
        return editing;
    }
    void startMove(String id, String stableKey) {
        String section = section(id);
        if (section.isEmpty())
            return;
        enterEditMode(section, stableKey);
    }
    public void beginEditing() {
        enterEditMode("actions", state.layoutKey);
    }
    private void enterEditMode(String section, String stableKey) {
        if (editing)
            return;
        cancelScreenshotHold();
        editing = true;
        editHistory.begin(DashboardEditSnapshot.capture(state));
        headerHeading.setVisibility(GONE);
        profileName.setVisibility(GONE);
        editHint.setVisibility(VISIBLE);
        undoEditingButton.setVisibility(VISIBLE);
        updateUndoButton();
        updateEditHeaderPosition(scroll.getScrollY());
        setBrandTrayOpen(false);
        editingSection = section;
        editingKey = stableKey;
        updateAddControlVisibility();
        actionGrid.setVisibility(VISIBLE);
        actionGrid.requestLayout();
        debugInteraction("edit", "entered");
        doneEditingButton.setVisibility(VISIBLE);
        statusCluster.setVisibility(GONE);
        settingsButton.setVisibility(GONE);
        moveScreenButton.setVisibility(GONE);
        LinearLayout.LayoutParams actionParams =
                (LinearLayout.LayoutParams) headerActionSlot.getLayoutParams();
        actionParams.width = dp(158);
        headerActionSlot.setLayoutParams(actionParams);
        updateMetricValues(state, state.refreshHz);
        applyEditingDecorations();
    }
    private void updateUndoButton() {
        boolean canUndo = editing && editHistory.canUndo();
        undoEditingButton.setEnabled(canUndo);
        undoEditingButton.setAlpha(canUndo ? 1f : .48f);
        undoEditingButton.setTextColor(canUndo ? AQUA : MUTED);
    }
    private void updateEditHeaderPosition(int scrollY) {
        header.setTranslationY(editing ? scrollY : 0);
        header.setElevation(editing ? dp(5) : 0);
        header.setBackground(editing ? round(BACKGROUND, 8, 0) : null);
    }
    private void undoEditing() {
        if (!editing || !editingKey.equals(state.layoutKey))
            return;
        DashboardEditSnapshot previous = editHistory.undo();
        if (previous == null) {
            updateUndoButton();
            return;
        }
        if (!editingKey.equals(previous.profileKey)
                || !actions.restoreEditSnapshot(editingKey, previous)) {
            editHistory.clear();
            updateUndoButton();
            return;
        }
        refreshEditingLayout(state);
        updateUndoButton();
    }
    void refreshEditingLayout(UiState next) {
        render(next);
        if (!editing || dragInProgress)
            return;
        rebuild(next);
        layoutSignature = signature(next);
        pendingRebuild = false;
        applyEditingDecorations();
    }
    private void applyEditingDecorations() {
        List<View> all = new ArrayList<>();
        all.addAll(tiles.values());
        all.addAll(faders.values());
        all.addAll(metrics.values());
        for (View view : all) {
            String item = idOf(view);
            if (item.isEmpty() || view.getParent() == null || view.getVisibility() == GONE)
                continue;
            view.setForeground(new ControlEditDecoration(getContext(),
                    view instanceof ActionTile && ControlLogic.action(item)));
            view.setContentDescription("Edit mode. " + labelFor(item) + ". "
                    + (view instanceof ActionTile
                                    ? "Tap left side to shrink or right side to grow. "
                                    : "")
                    + "Hold to move. Remove with the top-right badge. Done to finish.");
            if (view instanceof ControlSlider)
                ((ControlSlider) view).invalidate();
            else {
                boolean[] captured = {false};
                if (view instanceof ActionTile)
                    view.setOnTouchListener((target, event)
                                                    -> actionTileEditTouch((ActionTile) target,
                                                            item, event, captured));
                else
                    view.setOnTouchListener(
                            (target, event) -> badgeTouch(target, item, event, captured));
            }
        }
        List<View> peers = new ArrayList<>();
        peers.addAll(tiles.values());
        peers.addAll(faders.values());
        peers.addAll(metrics.values());
        for (View view : peers) {
            if (view.getVisibility() == GONE)
                continue;
            String item = idOf(view);
            view.setTag(item);
            view.setOnDragListener((target, event) -> {
                if (event.getAction() == DragEvent.ACTION_DROP) {
                    Object value = event.getLocalState();
                    String targetId = String.valueOf(target.getTag());
                    if (value instanceof String
                            && ControlMovePolicy.canDrop((String) value, targetId))
                        actions.moveControl(editingKey, (String) value, targetId);
                    return true;
                }
                if (event.getAction() == DragEvent.ACTION_DRAG_ENDED && dragInProgress) {
                    post(() -> {
                        dragInProgress = false;
                        if (pendingRebuild)
                            refreshEditingLayout(state);
                    });
                }
                return event.getAction() == DragEvent.ACTION_DRAG_STARTED
                        || event.getAction() == DragEvent.ACTION_DRAG_ENTERED
                        || event.getAction() == DragEvent.ACTION_DRAG_LOCATION
                        || event.getAction() == DragEvent.ACTION_DRAG_EXITED
                        || event.getAction() == DragEvent.ACTION_DRAG_ENDED;
            });
        }
        for (GapView gap : gapViews.values()) {
            gap.setFocusable(true);
            gap.setClickable(true);
            gap.setOnClickListener(v -> {
                Haptics.click(v);
                actions.clearGap(editingKey, gap.source);
                refreshEditingLayout(state);
            });
            // Dropping a control on a gap puts it there.
            gap.setOnDragListener((target, event) -> {
                if (event.getAction() == DragEvent.ACTION_DROP) {
                    Object value = event.getLocalState();
                    if (value instanceof String && ControlLogic.action((String) value)) {
                        actions.clearGap(editingKey, gap.source);
                        actions.moveControl(editingKey, (String) value, gap.source);
                    }
                    return true;
                }
                return true;
            });
            gap.invalidate();
        }
        for (BlackButton button : blackButtons.values()) button.setVisibility(GONE);
        for (AudioMuteButton button : audioMuteButtons.values()) button.setVisibility(GONE);
    }
    private void hideRemoved(View view) {
        View target = view;
        ViewParent parent = view.getParent();
        if (view instanceof ControlSlider && parent instanceof View && parent != brightnessBank
                && parent != audioBank)
            target = (View) parent;
        target.setVisibility(GONE);
        target.requestLayout();
        boolean hasBrightness = false, hasAudio = false;
        for (String id : BRIGHTNESS) {
            ControlSlider fader = faders.get(id);
            View wrapper = fader == null
                    ? null
                    : (fader.getParent() instanceof View ? (View) fader.getParent() : null);
            if (fader != null && fader.getVisibility() != GONE && wrapper != null
                    && wrapper.getVisibility() != GONE
                    && (wrapper == brightnessBank || wrapper.getParent() == brightnessBank))
                hasBrightness = true;
        }
        for (String id : AUDIO) {
            ControlSlider fader = faders.get(id);
            if (fader != null && fader.getVisibility() != GONE
                    && fader.getParent() instanceof View) {
                View wrapper = (View) fader.getParent();
                if (wrapper.getVisibility() != GONE
                        && (wrapper == audioBank || wrapper.getParent() == audioBank))
                    hasAudio = true;
            }
        }
        brightnessBank.setVisibility(hasBrightness ? VISIBLE : GONE);
        audioBank.setVisibility(hasAudio ? VISIBLE : GONE);
        banks.setVisibility(hasBrightness || hasAudio ? VISIBLE : GONE);
        boolean hasMetric = false;
        for (Metric metric : metrics.values())
            if (metric.getParent() != null && metric.getParent().getParent() == metricBand && metric.getVisibility() != GONE)
                hasMetric = true;
        metricBand.setVisibility(hasMetric ? VISIBLE : GONE);
        updateScrollForMetricBand();
    }
    private void updateAddControlVisibility() {
        Set<String> hidden = ids(state.hiddenControls);
        boolean visibleNonAction = false;
        for (ControlCatalog.Entry entry : ControlCatalog.entries())
            if (!entry.kind.equals("action") && !hidden.contains(entry.id)
                    && ControlLogic.visibleOnDisplay(entry.id, state.externalConnected))
                visibleNonAction = true;
        boolean empty = ControlLogic.actionCount(state.controlOrder, state.hiddenControls) == 0
                && !visibleNonAction;
        addControlButton.setVisibility(
                ControlLogic.showAddControl(editing, empty) ? VISIBLE : GONE);
    }
    private String labelFor(String id) {
        ControlCatalog.Entry entry = ControlCatalog.find(id);
        if (entry != null)
            return entry.label;
        UiState.AppShortcut app = app(state, id);
        return app == null ? id : app.label;
    }
    private boolean badgeTouch(View view, String id, MotionEvent event, boolean[] captured) {
        boolean hit = ControlLogic.inRemoveBadge(event.getX(), event.getY(), view.getWidth(),
                view.getHeight(), dp(REMOVE_BADGE_TARGET_DP));
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            captured[0] = editing && hit;
            return captured[0];
        }
        if (!captured[0])
            return false;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            boolean remove = ControlLogic.shouldRemoveBadge(captured[0], hit);
            captured[0] = false;
            if (remove) {
                if (view instanceof ActionTile)
                    actions.leaveGap(editingKey, id);
                actions.removeControl(editingKey, id);
                hideRemoved(view);
                refreshEditingLayout(state);
            }
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            captured[0] = false;
            return true;
        }
        return true;
    }
    private boolean actionTileEditTouch(
            ActionTile tile, String id, MotionEvent event, boolean[] captured) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            tile.resizeDirectionPending = false;
            tile.touchDownX = event.getX();
            tile.touchDownY = event.getY();
            tile.touchMoved = false;
            tile.longPressTriggered = false;
            return badgeTouch(tile, id, event, captured);
        }
        if (captured[0])
            return badgeTouch(tile, id, event, captured);
        if (action == MotionEvent.ACTION_MOVE) {
            float slop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
            if (Math.abs(event.getX() - tile.touchDownX) > slop
                    || Math.abs(event.getY() - tile.touchDownY) > slop) {
                tile.touchMoved = true;
                tile.resizeDirectionPending = false;
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP) {
            boolean tap = editing && !tile.touchMoved && !tile.longPressTriggered
                    && event.getX() >= 0 && event.getX() < tile.getWidth() && event.getY() >= 0
                    && event.getY() < tile.getHeight();
            if (tap && ControlLogic.action(id)) {
                // The bottom edge (where the grip is) makes the tile taller; the top edge of a
                // tall tile makes it shorter.
                float y = event.getY(), h = tile.getHeight(), x = event.getX(), w = tile.getWidth();
                boolean middle = x > w * .25f && x < w * .75f;
                int rows = ControlSizePolicy.explicitHeight(id, state.controlSizes);
                Boolean taller = middle && y > h - Math.max(dp(16), h * .2f) ? Boolean.TRUE
                        : middle && rows > 1 && y < Math.max(dp(16), h * .2f) ? Boolean.FALSE : null;
                if (taller != null) {
                    tile.cancelLongPress();
                    tile.setPressed(false);
                    tile.longPressTriggered = false;
                    resizeHeight(id, taller);
                    return true;
                }
            }
            if (tap) {
                tile.resizeGrow = ControlSizePolicy.tapGrows(id, event.getX(), tile.getWidth(),
                        state.smallControls, state.wideControls, state.controlSizes,
                        state.actionColumns);
                tile.resizeDirectionPending = true;
                tile.cancelLongPress();
                tile.setPressed(false);
                tile.performClick();
                tile.resizeDirectionPending = false;
                tile.longPressTriggered = false;
                return true;
            }
            tile.resizeDirectionPending = false;
            tile.longPressTriggered = false;
            tile.cancelLongPress();
            tile.setPressed(false);
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            tile.resizeDirectionPending = false;
            tile.touchMoved = true;
            tile.longPressTriggered = false;
            return false;
        }
        return false;
    }
    /** Taller or shorter; growing taller first takes back any kept space directly above. */
    private void resizeHeight(String id, boolean taller) {
        if (!editing)
            return;
        if (taller)
            for (String gap : GapPolicy.gapsAbove(actionGrid.lastPlacements, id))
                actions.clearGap(editingKey, gap);
        if (!actions.resizeControlHeight(editingKey, id, taller))
            return;
        Haptics.click(this);
        refreshEditingLayout(state);
    }
    /** Empty space a removed control left behind; in edit mode, tap it to close it up. */
    private final class GapView extends View {
        final String source;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        GapView(Context context, String source) {
            super(context);
            this.source = source;
            setContentDescription("Empty space. Tap to close the gap.");
        }
        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            if (!editing)
                return;
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
            paint.setColor(ControlStyle.OUTLINE);
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[] {dp(5), dp(4)}, 0));
            float inset = dp(2);
            canvas.drawRoundRect(inset, inset, getWidth() - inset, getHeight() - inset, dp(16), dp(16), paint);
            paint.setPathEffect(null);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setColor(MUTED);
            paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            paint.setTextSize(dp(10.5f));
            paint.setTypeface(ControlStyle.REGULAR);
            canvas.drawText(getWidth() > dp(90) ? "Empty · tap to close" : "Empty", getWidth() / 2f,
                    getHeight() / 2f + dp(3.5f), paint);
        }
    }
    private String section(String id) {
        return ControlMovePolicy.section(id);
    }
    private String idOf(View view) {
        for (Map.Entry<String, ActionTile> e : tiles.entrySet())
            if (e.getValue() == view)
                return e.getKey();
        for (Map.Entry<String, ControlSlider> e : faders.entrySet())
            if (e.getValue() == view)
                return e.getKey();
        for (Map.Entry<String, Metric> e : metrics.entrySet())
            if (e.getValue() == view)
                return e.getKey();
        return "";
    }
    private void finishMove() {
        if (!editing)
            return;
        editing = false;
        editHistory.clear();
        debugInteraction("edit", "exited");
        dragInProgress = false;
        cancelScreenshotHold();
        doneEditingButton.setVisibility(GONE);
        undoEditingButton.setVisibility(GONE);
        updateUndoButton();
        editHint.setVisibility(GONE);
        headerHeading.setVisibility(VISIBLE);
        profileName.setVisibility(VISIBLE);
        statusCluster.setVisibility(VISIBLE);
        settingsButton.setVisibility(VISIBLE);
        moveScreenButton.setVisibility(state != null && state.externalConnected ? VISIBLE : GONE);
        updateEditHeaderPosition(0);
        LinearLayout.LayoutParams actionParams =
                (LinearLayout.LayoutParams) headerActionSlot.getLayoutParams();
        actionParams.width = 0;
        headerActionSlot.setLayoutParams(actionParams);
        addControlButton.setVisibility(GONE);
        List<View> views = new ArrayList<>();
        views.addAll(tiles.values());
        views.addAll(faders.values());
        views.addAll(metrics.values());
        for (View view : views) {
            view.setForeground(null);
            view.setOnDragListener(null);
            view.setOnTouchListener(null);
            view.setTag(null);
        }
        for (BlackButton button : blackButtons.values()) button.setVisibility(VISIBLE);
        for (AudioMuteButton button : audioMuteButtons.values()) button.setVisibility(VISIBLE);
        for (ActionTile tile : tiles.values()) {
            tile.resizeDirectionPending = false;
            tile.resizeGrow = true;
            tile.touchMoved = false;
            tile.longPressTriggered = false;
            tile.lastDescription = "";
            tile.update(state);
        }
        updateMetricValues(state, state.refreshHz);
        for (ControlSlider fader : faders.values()) fader.restoreDescription();
        editingSection = "";
        editingKey = "";
        if (pendingRebuild || !signature(state).equals(layoutSignature)) {
            pendingRebuild = false;
            rebuild(state);
            layoutSignature = signature(state);
        }
    }
    private void startMoveDrag(View view, String id) {
        if (!editing || id == null || id.isEmpty())
            return;
        android.content.ClipData clip =
                android.content.ClipData.newPlainText("duodash-control", id);
        dragInProgress = view.startDragAndDrop(clip, new View.DragShadowBuilder(view), id,
                View.DRAG_FLAG_GLOBAL | View.DRAG_FLAG_OPAQUE);
    }
    private int tintFor(String id) {
        if (id.equals("down") || id.equals("audio_upper"))
            return VIOLET;
        if (id.equals("screenshot") || id.equals("apps"))
            return BLUE;
        return AQUA;
    }
    private ControlIcon iconFor(String id) {
        switch (id) {
            case "launch_top":
                return ControlIcon.UP;
            case "lock_input":
                return ControlIcon.GAMEPAD;
            case GameMode.ID:
                return GameMode.name(getContext()).startsWith("Focus") ? ControlIcon.DND : ControlIcon.GAMEPAD;
            case "swap":
                return ControlIcon.SWAP;
            case "up":
                return ControlIcon.UP;
            case "down":
                return ControlIcon.DOWN;
            case "wifi":
                return ControlIcon.WIFI;
            case "bluetooth":
                return ControlIcon.BLUETOOTH;
            case "rotation":
                return ControlIcon.ROTATION;
            case "dnd":
                return ControlIcon.DND;
            case "keyboard":
                return ControlIcon.KEYBOARD;
            case "screenshot":
                return ControlIcon.SCREENSHOT;
            case "apps":
                return ControlIcon.APPS;
            case "clear_recents":
                return ControlIcon.CLOSE;
            case "audio_output":
                return ControlIcon.AUDIO_OUTPUT;
            case "controller_mouse":
                return ControlIcon.MOUSE;
            case "quick_settings":
                return ControlIcon.QUICK_SETTINGS;
            case "quick_panel":
                return ControlIcon.QUICK_SETTINGS;
            case "shortcuts":
                return ControlIcon.SHORTCUTS;
            case "display_settings":
                return ControlIcon.SCREEN;
            case "audio_settings":
                return ControlIcon.VOLUME;
            case "fan":
                return ControlIcon.FAN;
            case "performance":
                return ControlIcon.PERFORMANCE;
            case "charging":
                return ControlIcon.PLUG;
            case "controller_style":
                return ControlIcon.GAMEPAD;
            case "trigger_mode":
                return ControlIcon.TRIGGERS;
            case "charge_limit":
                return ControlIcon.BATTERY_LIMIT;
            case "led":
                return ControlIcon.LIGHT;
            case "keep_awake":
                return ControlIcon.EYE;
            case "force_landscape":
                return ControlIcon.LANDSCAPE;
            case "game_assistant":
                return ControlIcon.ASSIST;
            case "airplane":
                return ControlIcon.AIRPLANE;
            case "battery_saver":
                return ControlIcon.BATTERY_SAVER;
            case "night":
                return ControlIcon.MOON;
            case "dark":
                return ControlIcon.DARK;
            case "inversion":
                return ControlIcon.INVERSION;
            case "cast":
                return ControlIcon.CAST;
            case "hotspot":
                return ControlIcon.HOTSPOT;
            case "location":
                return ControlIcon.LOCATION;
            case "refresh_mode":
            case RefreshTogglePolicy.CONTROL_ID:
                return ControlIcon.REFRESH;
            default:
                return ControlIcon.APP;
        }
    }
    private Drawable appIcon(UiState.AppShortcut shortcut) {
        if (shortcut == null || shortcut.component == null || shortcut.component.isEmpty())
            return null;
        android.content.pm.PackageManager pm = getContext().getPackageManager();
        android.content.ComponentName component =
                android.content.ComponentName.unflattenFromString(shortcut.component);
        if (component != null)
            try {
                return pm.getActivityIcon(component).mutate();
            } catch (android.content.pm.PackageManager.NameNotFoundException
                    | RuntimeException ignored) {
            }
        if (component != null)
            try {
                return pm.getApplicationIcon(component.getPackageName()).mutate();
            } catch (android.content.pm.PackageManager.NameNotFoundException
                    | RuntimeException ignored) {
            }
        return null;
    }
    private boolean privileged(String id) {
        return Arrays
                .asList("wifi", "bluetooth", "rotation", "dnd", "fan", "performance",
                        "refresh_mode", RefreshTogglePolicy.CONTROL_ID, "charging",
                        "controller_style", "trigger_mode",
                        "charge_limit", "led", "keep_awake", "force_landscape", "game_assistant",
                        "airplane", "battery_saver", "night", "dark", "inversion", "location",
                        "clear_recents", "controller_mouse")
                .contains(id);
    }
    private boolean requiresBridge(String id) {
        return Arrays.asList("main", "upper", "both", "audio_main", "audio_upper").contains(id);
    }
    private String nonempty(String value, String fallback) {
        return ControlStyle.label(value, fallback);
    }
    private void cancelScreenshotHold() {
        ActionTile screenshot = tiles.get("screenshot");
        if (screenshot != null)
            screenshot.cancelScreenshotGesture();
    }
    private boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
    private void explain(String reason) {
        Toast.makeText(getContext(), nonempty(reason, "This control is not available yet"),
                     Toast.LENGTH_SHORT)
                .show();
    }

    /** Transport button on the media player tile (touch only; A/X/Y drive it with a controller). */
    private View playerButton(Context context, ControlIcon icon, String name, String control) {
        ControlIconView button = new ControlIconView(context, icon, TEXT, 20);
        button.setContentDescription(name);
        button.setClickable(true);
        button.setFocusable(false);
        button.setBackground(ripple(round(0x00000000, 21, 0), TEXT));
        button.setOnClickListener(v -> {
            if (editing)
                return;
            Haptics.click(v);
            UiSounds.click(getContext());
            actions.control(control);
        });
        return button;
    }

    private final class ActionTile extends LinearLayout {
        final String id;
        final int tint;
        final TextView label, detail;
        final ControlIconView mark;
        final LinearLayout copy;
        boolean canUse;
        String reason = "";
        boolean resizeDirectionPending, resizeGrow = true, touchMoved, longPressTriggered;
        float touchDownX, touchDownY;
        boolean appearanceInitialized, lastActive, lastAvailable;
        String lastDetail = "", lastDescription = "";
        private final ScreenshotHoldPolicy screenshotHold = new ScreenshotHoldPolicy();
        private boolean screenshotPointerGesture, screenshotControllerGesture,
                screenshotCaptureQueued;
        private float screenshotDownX, screenshotDownY;
        private Runnable screenshotHoldFrame, screenshotCaptureFirstFrame,
                screenshotCaptureSecondFrame;
        private String screenshotTarget = ScreenshotTargetPolicy.MAIN;
        private long screenshotPressStarted;
        LinearLayout playerControls;
        int tileInk = TEXT, tileInkMuted = MUTED;
        private float appliedScale = -1f;
        private int appliedArt = -1;
        /** Set by a finger tap: tapping the player itself doesn't pause (its buttons do). */
        private long touchTapAt;
        /** The last finger tap landed on the player's album cover. */
        private boolean tapOnCover;

        private boolean onCover(float rawX, float rawY) {
            if (mark == null || !id.equals(HomeWidgets.PLAYER) || mark.getWidth() == 0)
                return false;
            int[] at = new int[2];
            mark.getLocationOnScreen(at);
            return rawX >= at[0] && rawX < at[0] + mark.getWidth() && rawY >= at[1] && rawY < at[1] + mark.getHeight();
        }
        private boolean seeking;
        private float seekPreview = -1f;
        private int appliedHeight = -1;
        private boolean appliedTall;
        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            if (w != oldW || h != oldH)
                post(this::applyScale);
        }
        /**
         * Taller tiles get bigger type and icons; a tall media player turns into a card with
         * large cover art, the controls under the title and a progress bar with times.
         */
        /**
         * Media player: dragging along the progress bar seeks, like a media notification; a tap
         * on the tile itself is remembered so it doesn't toggle playback.
         */
        @Override
        public boolean dispatchTouchEvent(android.view.MotionEvent event) {
            int action = event.getActionMasked();
            if (playerControls != null && !editing && HomeWidgets.progress() >= 0 && HomeWidgets.durationMs() > 0) {
                float zone = appliedTall ? dp(30) : dp(16);
                float left = appliedTall ? copy.getLeft() + dp(8) : dp(14);
                float right = getWidth() - (appliedTall ? dp(16) : dp(14));
                if (action == android.view.MotionEvent.ACTION_DOWN && event.getY() > getHeight() - zone
                        && event.getX() >= left - dp(10))
                    seeking = true;
                if (seeking) {
                    float fraction = Math.max(0f, Math.min(1f, (event.getX() - left) / Math.max(1f, right - left)));
                    seekPreview = fraction;
                    invalidate();
                    if (getParent() != null)
                        getParent().requestDisallowInterceptTouchEvent(true);
                    if (action == android.view.MotionEvent.ACTION_UP) {
                        seeking = false;
                        HomeWidgets.seek(fraction);
                        Haptics.click(this);
                        postDelayed(() -> {
                            seekPreview = -1f;
                            invalidate();
                        }, 800);
                    } else if (action == android.view.MotionEvent.ACTION_CANCEL) {
                        seeking = false;
                        seekPreview = -1f;
                        invalidate();
                    }
                    return true;
                }
            }
            if (action == android.view.MotionEvent.ACTION_UP) {
                touchTapAt = android.os.SystemClock.uptimeMillis();
                tapOnCover = onCover(event.getRawX(), event.getRawY());
            }
            return super.dispatchTouchEvent(event);
        }
        void applyScale() {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0)
                return;
            float s = Math.max(1f, Math.min(2.6f, h / (float) dp(compact ? 48 : 60)));
            float t = 1f + (s - 1f) * .6f;
            if (w < dp(130))
                t = Math.min(t, 1.3f);
            boolean tall = playerControls != null && h >= dp(100) && w >= dp(200);
            if (Math.abs(t - appliedScale) < .03f && tall == appliedTall && (playerControls == null || h == appliedHeight))
                return;
            appliedScale = t;
            appliedTall = tall;
            appliedHeight = h;
            textSize(label, 12 * t, 17 * t);
            textSize(detail, 10.5f * t, 14 * t);
            if (playerControls != null) {
                float density = getResources().getDisplayMetrics().density;
                // The cover fills the tile's height (a square as tall as the tile allows).
                int art = Math.round((tall ? Math.min(h - dp(18), w * .42f) : Math.min(h - dp(12), w * .3f)) / density);
                art = Math.max(30, art);
                appliedArt = art;
                mark.setIconSize(art);
                ViewGroup.LayoutParams markParams = mark.getLayoutParams();
                markParams.width = dp(art + 4);
                markParams.height = dp(art + 4);
                ViewGroup parent = (ViewGroup) playerControls.getParent();
                ViewGroup target = tall ? copy : this;
                if (parent != target) {
                    parent.removeView(playerControls);
                    if (tall)
                        copy.addView(playerControls, new LinearLayout.LayoutParams(-2, dp(68)));
                    else
                        addView(playerControls, lp(-2, -1));
                }
                for (int i = 0; i < playerControls.getChildCount(); i++) {
                    View button = playerControls.getChildAt(i);
                    int size = tall ? (i == 1 ? 66 : 56) : (i == 1 ? 48 : 42);
                    ViewGroup.LayoutParams params = button.getLayoutParams();
                    params.width = dp(size);
                    params.height = dp(size);
                    if (button instanceof ControlIconView)
                        ((ControlIconView) button).setIconSize(tall ? (i == 1 ? 34 : 28) : 23);
                }
                label.setMaxLines(tall ? 2 : 1);
                label.setSingleLine(!tall);
                ViewGroup.LayoutParams labelParams = label.getLayoutParams();
                labelParams.height = tall ? ViewGroup.LayoutParams.WRAP_CONTENT : labelParams.height;
                copy.setPadding(tall ? dp(8) : 0, 0, 0, tall ? dp(26) : 0);
            } else {
                mark.setIconSize(Math.round(21 * t));
                ViewGroup.LayoutParams markParams = mark.getLayoutParams();
                markParams.width = dp((id.equals("screenshot") ? 32 : 25) * t);
                markParams.height = dp(32 * t);
            }
            requestLayout();
            invalidate();
        }
        private void textSize(TextView view, float sp, float lineDp) {
            float fontScale = Fonts.scale(getContext());
            view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp * fontScale);
            view.setTag(R.id.font_scaled, fontScale);
            ViewGroup.LayoutParams params = view.getLayoutParams();
            if (params != null && params.height > 0)
                params.height = dp(lineDp * Math.max(1f, fontScale));
        }
        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (drawSegments(canvas))
                return;
            if (!id.equals(HomeWidgets.PLAYER))
                return;
            float progress = HomeWidgets.progress();
            if (progress < 0)
                return;
            if (seekPreview >= 0)
                progress = seekPreview;
            if (appliedTall) {
                // A real progress bar with elapsed and total time under the controls.
                android.graphics.Paint bar = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                bar.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                bar.setStrokeWidth(dp(seeking ? 9 : 6));
                if (seekPreview >= 0)
                    progress = seekPreview;
                float left = copy.getLeft() + dp(8), right = getWidth() - dp(16), y = getHeight() - dp(15);
                if (GlyphTile.active()) {
                    // The Glyph look: a row of short light strips that fill as the song plays.
                    glyphStrips(canvas, bar, left, right, y, dp(seeking ? 6 : 4), progress, TEXT);
                } else {
                    bar.setColor(lastActive ? ON_INVERSE_MUTED : ControlStyle.dotOff());
                    canvas.drawLine(left, y, right, y, bar);
                    bar.setColor(lastActive ? ON_INVERSE : TEXT);
                    canvas.drawLine(left, y, left + (right - left) * progress, y, bar);
                }
                bar.setStrokeWidth(0);
                bar.setTypeface(ControlStyle.VALUE);
                bar.setTextSize(dp(9.5f));
                bar.setTypeface(ControlStyle.REGULAR);
                bar.setColor(lastActive ? ON_INVERSE_MUTED : MUTED);
                long duration = HomeWidgets.durationMs();
                canvas.drawText(HomeWidgets.time((long) (duration * progress)), left, y - dp(9), bar);
                bar.setTextAlign(android.graphics.Paint.Align.RIGHT);
                canvas.drawText(HomeWidgets.time(duration), right, y - dp(9), bar);
                if (HomeWidgets.playing())
                    postInvalidateDelayed(1000);
                return;
            }
            // Dotted progress along the tile's foot, in the Nothing style.
            android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            float left = dp(14), right = getWidth() - dp(14), y = getHeight() - dp(7);
            if (GlyphTile.active()) {
                glyphStrips(canvas, paint, left, right, y, dp(seeking ? 4 : 3), progress, lastActive ? ON_INVERSE : TEXT);
                if (HomeWidgets.playing())
                    postInvalidateDelayed(1000);
                return;
            }
            int dots = Math.max(8, (int) ((right - left) / dp(6)));
            float step = (right - left) / (dots - 1);
            boolean on = lastActive;
            for (int i = 0; i < dots; i++) {
                paint.setColor(i <= progress * (dots - 1) ? (on ? ON_INVERSE : TEXT) : (on ? ON_INVERSE_MUTED : ControlStyle.dotOff()));
                canvas.drawCircle(left + step * i, y, dp(seeking ? 2.6f : 1.8f), paint);
            }
            if (HomeWidgets.playing())
                postInvalidateDelayed(1000);
        }

        ActionTile(Context context, String id, String name, ControlIcon icon, int tint,
                Drawable appIcon) {
            super(context);
            this.id = id;
            this.tint = tint;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(10), 0, dp(8), 0);
            setFocusable(true);
            setClickable(true);
            mark = new ControlIconView(context, icon, tint, 21, appIcon);
            addView(mark, lp(id.equals("screenshot") ? 32 : 25, 32));
            copy = column();
            copy.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, -1, 1);
            copyParams.leftMargin = dp(7);
            addView(copy, copyParams);
            label = text(name, 12, TEXT, true);
            detail = text("", 10.5f, MUTED, false);
            copy.addView(label, lp(-1, 17));
            copy.addView(detail, lp(-1, 14));
            if (id.equals(HomeWidgets.CLOCK) || id.equals(HomeWidgets.WEATHER))
                setWillNotDraw(false); // segment digits (the Glyph look)
            if (id.equals(HomeWidgets.PLAYER)) {
                // Large player: previous / play-pause / next on the tile, progress along its foot.
                mark.setIconSize(30);
                playerControls = new LinearLayout(context);
                playerControls.setGravity(Gravity.CENTER_VERTICAL);
                playerControls.addView(playerButton(context, ControlIcon.SKIP_PREVIOUS, "Previous", "player_previous"), lp(38, 38));
                playerControls.addView(playerButton(context, ControlIcon.PLAY_PAUSE, "Play or pause", "player"), lp(42, 42));
                playerControls.addView(playerButton(context, ControlIcon.SKIP_NEXT, "Next", "player_next"), lp(38, 38));
                addView(playerControls, lp(-2, -1));
                setWillNotDraw(false);
            }
            setOnClickListener(v -> {
                if (editing) {
                    boolean grow = resizeDirectionPending ? resizeGrow : true;
                    resizeDirectionPending = false;
                    resizeControl(grow);
                    if (controllerNavigation && tiles.containsKey(id))
                        tiles.get(id).requestFocus();
                    return;
                }
                resizeDirectionPending = false;
                if (id.equals("screenshot")) {
                    // Closes the dashboard and takes a normal Android screenshot.
                    Haptics.click(this);
                    actions.control("screenshot");
                    return;
                }
                boolean fingerTap = android.os.SystemClock.uptimeMillis() - touchTapAt < 400;
                touchTapAt = 0;
                // A finger tap on a working player does nothing (its buttons play and pause); without
                // media access the tap still asks for it.
                boolean coverTap = tapOnCover;
                tapOnCover = false;
                if (id.equals(HomeWidgets.PLAYER) && fingerTap && HomeWidgets.mediaAllowed()) {
                    // Only the album cover opens the app that is playing; the rest of the tile does
                    // nothing (its buttons play and pause).
                    if (coverTap && !HomeWidgets.playingApp().isEmpty()) {
                        Haptics.click(this);
                        actions.control("player_open");
                    }
                    return;
                }
                if (canUse) {
                    Haptics.click(this);
                    actions.control(id);
                } else if (privileged(id) && !state.bridgeReady)
                    actions.connection();
                else
                    explain(reason);
            });
            setOnLongClickListener(v -> {
                if (editing) {
                    resizeDirectionPending = false;
                    longPressTriggered = true;
                    startMoveDrag(this, id);
                    return true;
                }
                // Game / Focus Mode keeps its hold sheet (what it turns off); the screenshot tile keeps
                // hold-to-capture. Holding any other widget opens resizing on the dashboard.
                if (id.equals(GameMode.ID) && state != null) {
                    Haptics.longPress(this);
                    actions.controlOptions(state.layoutKey, id);
                    return true;
                }
                if (!id.equals("screenshot") && state != null && holdToResize(id))
                    return true;
                return false;
            });
        }
        private void beginControllerScreenshotGesture() {
            if (!controllerNavigation || !isControllerTarget(this)
                    || !ScreenshotHoldPolicy.canBegin(id.equals("screenshot"), editing))
                return;
            screenshotControllerGesture = true;
            beginScreenshotGesture();
        }
        private void releaseControllerScreenshotGesture() {
            if (!screenshotControllerGesture)
                return;
            screenshotControllerGesture = false;
            releaseScreenshotGesture();
        }
        private void beginScreenshotGesture() {
            cancelScreenshotHoldOnly();
            screenshotHold.begin(SystemClock.uptimeMillis());
            mark.setScreenshotHoldProgress(0f);
            scheduleScreenshotHoldFrame();
        }
        private void scheduleScreenshotHoldFrame() {
            if (screenshotHoldFrame == null)
                screenshotHoldFrame = () -> {
                    if (!screenshotHold.isActive() || editing || !isAttachedToWindow()) {
                        cancelScreenshotGesture();
                        return;
                    }
                    long now = SystemClock.uptimeMillis();
                    ScreenshotHoldPolicy.Outcome outcome = screenshotHold.update(now);
                    if (outcome == ScreenshotHoldPolicy.Outcome.CAPTURE) {
                        mark.setScreenshotHoldProgress(0f);
                        invalidate();
                        queueScreenshotCaptureAfterClear();
                        return;
                    }
                    mark.setScreenshotHoldProgress(screenshotHold.progress(now));
                    postOnAnimation(screenshotHoldFrame);
                };
            postOnAnimation(screenshotHoldFrame);
        }
        private void releaseScreenshotGesture() {
            ScreenshotHoldPolicy.Outcome outcome =
                    screenshotHold.release(SystemClock.uptimeMillis());
            stopScreenshotHoldFrame();
            mark.setScreenshotHoldProgress(0f);
            invalidate();
            if (outcome == ScreenshotHoldPolicy.Outcome.CYCLE)
                performClick();
            else if (outcome == ScreenshotHoldPolicy.Outcome.CAPTURE)
                queueScreenshotCaptureAfterClear();
        }
        private void cycleScreenshotTarget() {
            if (screenshotCaptureQueued)
                return;
            screenshotTarget = ScreenshotOptions.cycleTarget(getContext());
            mark.setScreenshotTarget(screenshotTarget);
            lastDetail = "";
            update(state);
        }
        private void queueScreenshotCaptureAfterClear() {
            if (screenshotCaptureQueued || editing || !isAttachedToWindow())
                return;
            screenshotCaptureQueued = true;
            mark.setScreenshotHoldProgress(0f);
            invalidate();
            if (screenshotCaptureFirstFrame == null)
                screenshotCaptureFirstFrame = () -> {
                    if (!screenshotCaptureQueued || editing || !isAttachedToWindow()) {
                        screenshotCaptureQueued = false;
                        return;
                    }
                    if (screenshotCaptureSecondFrame == null)
                        screenshotCaptureSecondFrame = () -> {
                            if (!screenshotCaptureQueued)
                                return;
                            screenshotCaptureQueued = false;
                            if (!editing && isAttachedToWindow() && canUse)
                                actions.control("screenshot");
                        };
                    postOnAnimation(screenshotCaptureSecondFrame);
                };
            postOnAnimation(screenshotCaptureFirstFrame);
        }
        private void stopScreenshotHoldFrame() {
            if (screenshotHoldFrame != null)
                removeCallbacks(screenshotHoldFrame);
        }
        private void cancelScreenshotHoldOnly() {
            stopScreenshotHoldFrame();
            screenshotHold.cancel();
            mark.setScreenshotHoldProgress(0f);
            invalidate();
        }
        private void cancelScreenshotGesture() {
            cancelScreenshotHoldOnly();
            screenshotPointerGesture = false;
            screenshotControllerGesture = false;
            if (!editing) {
                touchMoved = false;
                setPressed(false);
            }
            if (screenshotCaptureFirstFrame != null)
                removeCallbacks(screenshotCaptureFirstFrame);
            if (screenshotCaptureSecondFrame != null)
                removeCallbacks(screenshotCaptureSecondFrame);
            screenshotCaptureQueued = false;
        }
        private void requestScreenshotCaptureAfterClear() {
            if (!editing)
                queueScreenshotCaptureAfterClear();
        }
        @Override
        protected void onDetachedFromWindow() {
            cancelScreenshotGesture();
            super.onDetachedFromWindow();
        }
        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (editing) {
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
                info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            } else if (id.equals("screenshot")) {
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        AccessibilityNodeInfo.ACTION_CLICK, "Take screenshot"));
            }
        }
        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            if (editing && action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) {
                resizeControl(false);
                return true;
            }
            if (editing && action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) {
                resizeControl(true);
                return true;
            }
            return super.performAccessibilityAction(action, arguments);
        }
        private void resizeControl(boolean grow) {
            if (!editing)
                return;
            // Growing sideways takes over a kept space right after it on the same row.
            ControlLogic.GridPlacement gap = grow ? GapPolicy.gapAfter(actionGrid.lastPlacements, id) : null;
            if (gap != null) {
                // A wide gap gets one step narrower; a narrow one closes.
                if (gap.span > 4)
                    actions.resizeControlSize(editingKey, GapPolicy.source(gap), false);
                else
                    actions.clearGap(editingKey, GapPolicy.source(gap));
            }
            if (!actions.resizeControlSize(editingKey, id, grow))
                return;
            Haptics.click(this);
            debugInteraction("size",
                    id + "="
                            + ControlSizePolicy.sizeLabel(id, state.smallControls,
                                    state.wideControls, state.controlSizes));
            refreshEditingLayout(state);
        }
        boolean glyphStyled, compact;

        /** The Glyph look: labels clear the light strip; icon-only (small) tiles keep their icon. */
        private void applyGlyphFrame() {
            if (!glyphStyled)
                return;
            mark.setVisibility(compact ? VISIBLE : GONE);
            if (compact)
                setPadding(dp(4), 0, dp(4), 0);
            else
                setPadding(GlyphTile.contentInset(getResources().getDisplayMetrics().density) - dp(7), 0, dp(8), 0);
        }

        void applySize(boolean small) {
            compact = small;
            copy.setVisibility(small ? GONE : VISIBLE);
            setGravity(small ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            setPadding(dp(small ? 4 : 10), 0, dp(small ? 4 : 8), 0);
            applyGlyphFrame();
            mark.setScaleX(small ? .9f : 1f);
            mark.setScaleY(small ? .9f : 1f);
        }
        void update(UiState value) {
            applySize(ControlSizePolicy.iconOnly(id, value.smallControls, value.controlSizes));
            UiState.ControlStatus status = value.controls.get(id);
            UiState.AppShortcut app = app(value, id);
            boolean active = status != null && status.active;
            boolean route = id.equals("swap") || id.equals("up") || id.equals("down");
            if (route) {
                canUse = value.bridgeReady && value.externalConnected && !value.busy
                        && (status == null || status.available);
                reason = value.busy                           ? "Wait for the current screen move"
                        : !value.externalConnected            ? "Connect an external display first"
                        : !value.bridgeReady                  ? "Reconnect system controls"
                        : status != null && !status.available ? status.detail
                                                              : "";
            } else if (id.equals("clear_recents")) {
                canUse = value.bridgeReady && !value.busy;
                reason = !value.bridgeReady ? "Reconnect system controls"
                        : value.busy        ? "Wait for the current action"
                                            : "";
            } else if (status != null) {
                boolean needsBridge = privileged(id);
                canUse = status.available && (!needsBridge || value.bridgeReady);
                reason = needsBridge && !value.bridgeReady ? "Reconnect system controls"
                                                           : status.detail;
            } else if (app != null) {
                canUse = !app.upper || value.externalConnected;
                reason = app.upper ? "Connect the external display first" : "";
            } else {
                canUse = Arrays.asList("apps", "shortcuts", "keyboard", "screenshot",
                                       "display_settings", "audio_settings", "cast", "hotspot",
                                       "audio_output", "quick_settings")
                                 .contains(id);
                reason = value.bridgeReady ? "Waiting for device status"
                                           : "Reconnect system controls";
            }
            String secondary = status != null ? nonempty(status.detail, "") : "";
            if (route)
                secondary = value.busy      ? "Moving…"
                        : !canUse           ? reason
                        : id.equals("up")   ? nonempty(value.mainApp, "Main app")
                        : id.equals("down") ? nonempty(value.upperApp, "External app")
                                            : "Main ↔ External";
            else if (app != null)
                secondary = app.upper ? "External screen" : "Main screen";
            else if (id.equals("screenshot") && !editing)
                secondary = "Android screenshot";
            else if (secondary.isEmpty()) {
                switch (id) {
                    case "clear_recents":
                        secondary = canUse ? "Close recent apps" : reason;
                        break;
                    case "audio_output":
                        secondary = "Choose a device";
                        break;
                    case "quick_settings":
                        secondary = "Android controls";
                        break;
                    case "apps":
                        secondary = "Choose a screen";
                        break;
                    case "shortcuts":
                        secondary = "Button setup";
                        break;
                    case "keyboard":
                        secondary = "Input method";
                        break;
                    case "screenshot":
                        secondary = "Android screenshot";
                        break;
                    case "display_settings":
                        secondary = "Android display";
                        break;
                    case "audio_settings":
                        secondary = "Android sound";
                        break;
                    case "cast":
                        secondary = "Cast settings";
                        break;
                    case "hotspot":
                        secondary = "Hotspot settings";
                        break;
                    default:
                        secondary = canUse ? (active ? "On" : "Off") : reason;
                }
            }
            if (HomeWidgets.isWidget(id)) {
                // Live widgets: the tile's two lines and icon show the clock, media or weather.
                canUse = true;
                boolean analogClock = id.equals(HomeWidgets.CLOCK) && HomeWidgets.analog(getContext());
                String title = analogClock ? HomeWidgets.detail(getContext(), id)
                        : HomeWidgets.title(getContext(), id);
                secondary = analogClock ? HomeWidgets.title(getContext(), id)
                        : HomeWidgets.detail(getContext(), id);
                if (!title.contentEquals(label.getText())) {
                    label.setText(title);
                    invalidate(); // segment digits redraw with the text
                }
                if (id.equals(HomeWidgets.CLOCK))
                    label.setTypeface(analogClock ? MEDIUM : ControlStyle.dot(getContext()));
                // Keep the size the tile's height gave it (the cover especially).
                int baseIcon = analogClock ? 32 : 24;
                mark.setIconSize(id.equals(HomeWidgets.PLAYER) ? (appliedArt > 0 ? appliedArt : 30)
                        : appliedScale > 0 ? Math.round(baseIcon * appliedScale) : baseIcon);
                mark.invalidate();
                if (id.equals(HomeWidgets.PLAYER)) {
                    for (int i = 0; i < getChildCount(); i++) getChildAt(i).invalidate();
                    invalidate();
                }
            }
            if (!secondary.equals(lastDetail)) {
                detail.setText(secondary);
                lastDetail = secondary;
            }
            if (!appearanceInitialized || lastAvailable != canUse || lastActive != active) {
                // Nothing-style toggles: an active control inverts to a white tile with black
                // content; everything else is a dark tile with white line art.
                // Rainbow themes (Super EU) give each active tile the next button colour.
                int on = TILE_ON, ink = ON_INVERSE, inkMuted = ON_INVERSE_MUTED;
                int[] rainbow = ControlStyle.palette().rainbow;
                if (active && rainbow != null && rainbow.length > 0) {
                    int index = Math.max(0, new ArrayList<>(tiles.keySet()).indexOf(id));
                    on = ControlStyle.withAlpha(rainbow[index % rainbow.length], android.graphics.Color.alpha(TILE_ON));
                    ink = ThemePalette.luminance(rainbow[index % rainbow.length]) > .45 ? 0xff000000 : 0xffffffff;
                    inkMuted = ThemePalette.blend(ink, rainbow[index % rainbow.length], .333f);
                }
                if (GlyphTile.active() && !HomeWidgets.isWidget(id)) {
                    // The Glyph look: no inverted tile; a light strip on the left glows when on.
                    int light = active && rainbow != null && rainbow.length > 0 ? on : INVERSE;
                    tileInk = TEXT;
                    tileInkMuted = MUTED;
                    label.setTextColor(active ? TEXT : MUTED);
                    detail.setTextColor(active ? TEXT : MUTED);
                    if (detail.getTypeface() != ControlStyle.VALUE)
                        detail.setTypeface(ControlStyle.VALUE);
                    glyphStyled = true;
                    mark.setColor(rainbowInk(tiles, id, tint), active);
                    applyGlyphFrame();
                    setBackground(ripple(new GlyphTile(getResources().getDisplayMetrics().density, active, canUse,
                            light), TEXT));
                } else {
                    tileInk = active ? ink : TEXT;
                    tileInkMuted = active ? inkMuted : MUTED;
                    label.setTextColor(active ? ink : canUse ? TEXT : MUTED);
                    detail.setTextColor(active ? inkMuted : MUTED);
                    if (glyphStyled) {
                        glyphStyled = false;
                        mark.setVisibility(VISIBLE);
                        setPadding(dp(compact ? 4 : 10), 0, dp(compact ? 4 : 8), 0);
                    }
                    mark.setColor(active ? ink : rainbowInk(tiles, id, tint), active);
                    mark.setAlpha(canUse ? 1f : .45f);
                    setBackground(ripple(round(active ? on : SURFACE, 20, 0),
                            active ? ink : TEXT));
                }
                lastAvailable = canUse;
                lastActive = active;
            }
            String description = id.equals("screenshot") && !editing
                    ? "Screenshot. Closes the dashboard and takes an Android screenshot."
                    : label.getText() + ". " + secondary
                            + (editing ? ". Edit mode. Size "
                                                    + ControlSizePolicy.sizeLabel(id,
                                                            value.smallControls, value.wideControls,
                                                            value.controlSizes)
                                                    + (". Tap left side to shrink or right side to "
                                                       + "grow. Hold to move. Done to finish.")
                                            : canUse ? ""
                                                     : ". Unavailable: " + reason);
            setTooltipText(label.getText());
            if (!description.equals(lastDescription)) {
                setContentDescription(description);
                lastDescription = description;
            }
            appearanceInitialized = true;
        }
        /** Progress as short glowing strips (the Glyph look). */
        private void glyphStrips(android.graphics.Canvas canvas, android.graphics.Paint paint, float left, float right,
                float y, float thickness, float progress, int light) {
            float gap = dp(4), pitch = dp(14);
            int count = Math.max(6, (int) ((right - left + gap) / pitch));
            float segment = (right - left - gap * (count - 1)) / count;
            float lit = Math.max(0f, Math.min(1f, progress)) * count;
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setStrokeWidth(0);
            for (int i = 0; i < count; i++) {
                float a = left + i * (segment + gap);
                boolean on = i < lit;
                paint.setColor(on ? light : ControlStyle.dotOff());
                if (on)
                    paint.setShadowLayer(thickness * 1.5f, 0, 0, ControlStyle.withAlpha(light, 140));
                canvas.drawRoundRect(a, y - thickness / 2, a + segment, y + thickness / 2, thickness / 2, thickness / 2, paint);
                paint.clearShadowLayer();
            }
        }

        private final android.graphics.Paint segmentPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int labelColour = TEXT;

        /**
         * The Glyph look's clock and temperature: glowing calculator segments drawn where the
         * label's text would be (the label keeps its place but turns invisible).
         */
        private boolean drawSegments(android.graphics.Canvas canvas) {
            boolean clock = id.equals(HomeWidgets.CLOCK) && !HomeWidgets.analog(getContext());
            boolean weather = id.equals(HomeWidgets.WEATHER);
            String text = label.getText().toString();
            java.util.regex.Matcher numeric = java.util.regex.Pattern.compile("^(-?[0-9][0-9:.]*°?)(.*)$").matcher(text.trim());
            boolean show = GlyphTile.active() && (clock || weather) && numeric.matches() && !editing;
            int current = label.getCurrentTextColor();
            if (!show) {
                if (current == android.graphics.Color.TRANSPARENT)
                    label.setTextColor(labelColour);
                return false;
            }
            if (current != android.graphics.Color.TRANSPARENT) {
                labelColour = current;
                label.setTextColor(android.graphics.Color.TRANSPARENT);
            }
            float left = copy.getLeft() + label.getLeft() + label.getPaddingLeft();
            float bottom = copy.getTop() + label.getTop() + label.getBaseline();
            float height = Math.min(label.getTextSize() * .98f, label.getHeight() * .95f);
            float used = SegmentDigits.draw(canvas, numeric.group(1), left, bottom, height, labelColour,
                    ControlStyle.dotOff(), segmentPaint, ControlStyle.VALUE);
            String rest = numeric.group(2);
            if (!rest.isEmpty()) {
                segmentPaint.setTypeface(label.getTypeface());
                segmentPaint.setTextSize(label.getTextSize() * .55f);
                segmentPaint.setColor(labelColour);
                segmentPaint.setTextAlign(android.graphics.Paint.Align.LEFT);
                canvas.drawText(rest, left + used + height * .2f, bottom, segmentPaint);
            }
            return true;
        }

        private String screenshotTargetLabel() {
            switch (ScreenshotTargetPolicy.normalize(screenshotTarget)) {
                case ScreenshotTargetPolicy.EXTERNAL:
                    return "External";
                case ScreenshotTargetPolicy.BOTH:
                    return "Both";
                default:
                    return "Main";
            }
        }
    }

    private final class ActionGrid extends android.view.ViewGroup {
        private int columns = ControlSizePolicy.ROW_UNITS, rowHeight, gridWidth;
        List<ControlLogic.GridPlacement> lastPlacements = new ArrayList<>();
        ActionGrid(Context context) {
            super(context);
            setClipToPadding(false);
        }
        private int gutterPx() {
            return dp(fullScreen ? 7f : 4.4f);
        }
        private int minimumTouchableUnits(int width, int gap) {
            for (int units = 1; units <= ControlSizePolicy.ROW_UNITS; units++)
                if (ControlSizePolicy.spanWidth(width, gap, 0, units) >= dp(44))
                    return units;
            return ControlSizePolicy.ROW_UNITS;
        }
        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            // Narrow screens get fewer columns so tiles keep readable labels.
            int configuredColumns = Math.min(ControlLogic.actionColumns(actionColumns),
                    Math.max(2, (int) (width / (getResources().getDisplayMetrics().density * 118f))));
            columns = ControlSizePolicy.ROW_UNITS;
            int gap = gutterPx();
            gridWidth = width;
            List<String> ids = new ArrayList<>();
            Map<String, View> byId = new HashMap<>();
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE)
                    continue;
                String id = child == addControlButton ? "__add_control__"
                        : child instanceof GapView ? ControlSizePolicy.GAP_PREFIX + ((GapView) child).source
                        : idOf(child);
                ids.add(id);
                byId.put(id, child);
            }
            List<ControlLogic.GridPlacement> placements = ControlSizePolicy.pack(ids,
                    state.smallControls, state.wideControls, state.controlSizes, configuredColumns,
                    minimumTouchableUnits(width, gap));
            lastPlacements = placements;
            int rows = 0;
            for (ControlLogic.GridPlacement placement : placements)
                rows = Math.max(rows, placement.row + placement.rows);
            int naturalRowHeight = dp(compact ? 48 : 60);
            rowHeight = DashboardGridSizingPolicy.rowHeight(availableActionGridHeight(), rows, gap,
                    dp(compact ? 48 : 60), naturalRowHeight, fullScreen);
            for (ControlLogic.GridPlacement placement : placements) {
                View child = byId.get(placement.id);
                if (child == null)
                    continue;
                TileParams params = (TileParams) child.getLayoutParams();
                params.row = placement.row;
                params.column = placement.column;
                params.resolvedSpan = placement.span;
                params.rows = placement.rows;
                child.measure(MeasureSpec.makeMeasureSpec(ControlSizePolicy.spanWidth(width, gap,
                                                                  placement.column, placement.span),
                                      MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(rowHeight * placement.rows + gap * (placement.rows - 1),
                                MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, DashboardGridSizingPolicy.gridHeight(rows, rowHeight, gap));
        }
        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int gap = gutterPx();
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE)
                    continue;
                TileParams params = (TileParams) child.getLayoutParams();
                int x = ControlSizePolicy.unitEdge(gridWidth, gap, params.column),
                    y = params.row * (rowHeight + gap);
                child.layout(x, y, x + child.getMeasuredWidth(), y + child.getMeasuredHeight());
            }
        }
        @Override
        protected boolean checkLayoutParams(android.view.ViewGroup.LayoutParams params) {
            return params instanceof TileParams;
        }
        @Override
        protected android.view.ViewGroup.LayoutParams generateDefaultLayoutParams() {
            return new TileParams(1);
        }
    }
    private static final class TileParams extends android.view.ViewGroup.LayoutParams {
        final int span;
        int row, column, resolvedSpan, rows = 1;
        TileParams(int span) {
            super(-1, -2);
            this.span = span;
        }
    }
    private final class Metric extends LinearLayout {
        final TextView label, value;
        final String id;
        final boolean changesRefresh;
        private final android.graphics.Paint segmentPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int valueColour = TEXT;

        /** The Glyph look: readouts in glowing calculator segments (the FPS ring keeps its own). */
        @Override
        protected void dispatchDraw(android.graphics.Canvas canvas) {
            boolean show = GlyphTile.active() && !id.equals("fps") && value.getVisibility() == VISIBLE;
            int current = value.getCurrentTextColor();
            if (!show && current == android.graphics.Color.TRANSPARENT)
                value.setTextColor(valueColour);
            if (show && current != android.graphics.Color.TRANSPARENT) {
                valueColour = current;
                value.setTextColor(android.graphics.Color.TRANSPARENT);
            }
            super.dispatchDraw(canvas);
            if (!show)
                return;
            String text = value.getText().toString().replace("·", " ");
            float height = value.getTextSize() * .72f;
            float width = SegmentDigits.measure(text, height, segmentPaint, ControlStyle.VALUE);
            float room = value.getWidth() - dp(4);
            if (width > room && width > 0) {
                height *= room / width;
                width = room;
            }
            float left = value.getLeft() + (value.getWidth() - width) / 2f;
            float bottom = value.getTop() + value.getBaseline();
            SegmentDigits.draw(canvas, text, left, bottom, height, valueColour, ControlStyle.dotOff(),
                    segmentPaint, ControlStyle.VALUE);
        }

        Metric(Context context, String id) {
            super(context);
            this.id = id;
            changesRefresh = id.equals("refresh");
            setOrientation(VERTICAL);
            if (id.equals("fps"))
                setBackground(new FpsGlyph(context));
            setGravity(Gravity.CENTER);
            setFocusable(true);
            setClickable(true);
            label = text("", 10.5f, MUTED, false);
            label.setGravity(Gravity.CENTER);
            label.setAllCaps(true);
            label.setLetterSpacing(.06f);
            label.setAutoSizeTextTypeUniformWithConfiguration(
                    8, 10, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            value = text("—", 17, TEXT, true);
            value.setTypeface(dot(context));
            value.setGravity(Gravity.CENTER);
            value.setFontFeatureSettings("tnum");
            value.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            label.setClickable(false);
            label.setFocusable(false);
            label.setLongClickable(false);
            value.setClickable(false);
            value.setFocusable(false);
            value.setLongClickable(false);
            addView(label, lp(-1, 15));
            addView(value, lp(-1, 25));
            setOnClickListener(v -> {
                if (editing) {
                    if (id.equals("cpu") || id.equals("gpu")) {
                        String mode = id.equals("cpu") ? state.cpuMetricMode : state.gpuMetricMode;
                        String next = MetricModePolicy.toggle(mode);
                        debugInteraction("metric-mode", id + "=" + next);
                        actions.setMetricMode(id, next);
                    } else
                        finishMove();
                    return;
                }
                if ((changesRefresh || id.equals("fan_speed") || id.equals("cpu")
                            || id.equals("gpu") || id.equals("load"))
                        && !state.bridgeReady) {
                    actions.connection();
                    return;
                }
                if (changesRefresh)
                    actions.control("refresh_toggle");
                else if (id.equals("fps"))
                    actions.control("fps_cycle");
                else if (id.equals("fan_speed")) {
                    Haptics.click(this);
                    actions.control("fan");
                } else if (id.equals("cpu") || id.equals("gpu") || id.equals("load")) {
                    Haptics.click(this);
                    actions.control("performance");
                }
            });
            setOnLongClickListener(v -> {
                if (editing) {
                    startMoveDrag(this, id);
                    return true;
                }
                return holdToResize(id);
            });
        }
        @Override
        public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
            return true;
        }
        @Override
        protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            super.onSizeChanged(width, height, oldWidth, oldHeight);
            if (width != oldWidth || height != oldHeight)
                value.post(this::fitValueTextSize);
        }
        void update(String name, String reading, int tint) {
            update(name, reading, tint, "");
        }
        void setLabelColor(int color) {
            if (label.getCurrentTextColor() != color)
                label.setTextColor(color);
        }
        void update(String name, String reading, int tint, String reason) {
            scheduleValueTextSize();
            if (id.equals("fps")) {
                // "(experimental)" in small lower case so it fits beside the reading's name.
                android.text.SpannableString text = new android.text.SpannableString("FPS (experimental)");
                text.setSpan(new android.text.style.RelativeSizeSpan(.78f), 3, text.length(), 0);
                if (label.isAllCaps())
                    label.setAllCaps(false);
                if (!label.getText().toString().equals(text.toString()))
                    label.setText(text);
                value.setText(reading);invalidate();
                label.setTextColor(MUTED);
                value.setTextColor(tint);
                setContentDescription(name + " screen: "
                        + (reading.equals("—")
                                        ? "unavailable. " + nonempty(reason, "No reading available")
                                        : reading + " frames per second")
                        + ". Tap to switch screen.");
                setTooltipText(getContentDescription().toString());
                if (getBackground() != null)
                    getBackground().invalidateSelf();
                return;
            }
            if (!name.contentEquals(label.getText()))
                label.setText(name);
            if (!reading.contentEquals(value.getText()))
                value.setText(reading);invalidate();
            if (value.getCurrentTextColor() != tint)
                value.setTextColor(tint);
            String action = id.equals("fan_speed") ? ". Tap for fan mode."
                    : id.equals("load") ? ". Tap for performance mode."
                    : (id.equals("cpu") || id.equals("gpu"))
                    ? (editing ? ". Tap to switch between Clock and Usage."
                               : ". Tap for performance mode.")
                    : changesRefresh ? ". Tap to change refresh rate."
                                     : "";
            String description = name + ": "
                    + (reading.equals("—")
                                    ? "unavailable. " + nonempty(reason, "No reading available")
                                    : reading)
                    + action;
            setContentDescription(description);
            setTooltipText(description);
        }
        private void scheduleValueTextSize() {
            value.post(this::fitValueTextSize);
        }
        private void fitValueTextSize() {
            int width = value.getWidth() - value.getCompoundPaddingLeft()
                    - value.getCompoundPaddingRight();
            int height = value.getHeight() - value.getCompoundPaddingTop()
                    - value.getCompoundPaddingBottom();
            if (width <= 0 || height <= 0)
                return;
            float scaledDensity = getResources().getDisplayMetrics().scaledDensity;
            android.text.TextPaint paint = new android.text.TextPaint(value.getPaint());
            String text = value.getText().toString();
            float fittedSp = 12f;
            for (int candidateSp = 18; candidateSp >= 12; candidateSp--) {
                paint.setTextSize(candidateSp * scaledDensity);
                android.graphics.Paint.FontMetrics metrics = paint.getFontMetrics();
                if (paint.measureText(text) <= width
                        && (metrics.descent - metrics.ascent) <= height) {
                    fittedSp = candidateSp;
                    break;
                }
            }
            boolean usage = state != null
                    && ((id.equals("cpu") && MetricModePolicy.USAGE.equals(state.cpuMetricMode))
                            || (id.equals("gpu")
                                    && MetricModePolicy.USAGE.equals(state.gpuMetricMode)));
            float finalSp = Math.max(1f, fittedSp - (usage ? 2f : 1f));
            float targetPx = finalSp * scaledDensity;
            if (Math.abs(value.getTextSize() - targetPx) > .5f)
                value.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, finalSp);
        }
        void restoreDescription() {
            String name = label.getText().toString(), reading = value.getText().toString();
            String action = id.equals("fan_speed")         ? ". Tap for fan mode."
                    : id.equals("cpu") || id.equals("gpu") || id.equals("load") ? ". Tap for performance mode."
                    : changesRefresh                       ? ". Tap to change refresh rate."
                                                           : "";
            setContentDescription(name + ": " + reading + action);
            setTooltipText(getContentDescription().toString());
        }
    }
    private final class FpsGlyph extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        FpsGlyph(Context context) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.5f));
        }
        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float cx = b.exactCenterX(), cy = b.exactCenterY(),
                  radius = Math.min(dp(22), Math.min(b.width(), b.height()) / 2f - dp(1));
            // Dot-matrix ring: evenly spaced round dots instead of a solid circle.
            paint.setColor(OUTLINE);
            paint.setStyle(Paint.Style.FILL);
            int dots = Math.max(12, Math.round((float) (2 * Math.PI * radius) / dp(4.2f)));
            for (int i = 0; i < dots; i++) {
                double angle = 2 * Math.PI * i / dots;
                canvas.drawCircle(cx + (float) Math.cos(angle) * radius,
                        cy + (float) Math.sin(angle) * radius, dp(.9f), paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            boolean external = "upper".equals(state.fpsScreen);
            int externalColor = external ? VIOLET : MUTED, mainColor = external ? MUTED : AQUA;
            float barW = dp(10), barH = dp(2.5f), x = cx + dp(13), y = cy + dp(9);
            paint.setStrokeWidth(dp(1));
            paint.setColor(externalColor);
            paint.setStyle(ControlLogic.fpsMarkerFilled(external, true) ? Paint.Style.FILL
                                                                        : Paint.Style.STROKE);
            canvas.drawRoundRect(x, y - barH / 2, x + barW, y + barH / 2, dp(1), dp(1), paint);
            paint.setColor(mainColor);
            paint.setStyle(ControlLogic.fpsMarkerFilled(external, false) ? Paint.Style.FILL
                                                                         : Paint.Style.STROKE);
            canvas.drawRoundRect(
                    x, y + dp(4) - barH / 2, x + barW, y + dp(4) + barH / 2, dp(1), dp(1), paint);
            paint.setStyle(Paint.Style.FILL);
        }
        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }
        @Override
        public void setColorFilter(android.graphics.ColorFilter filter) {
            paint.setColorFilter(filter);
        }
        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }
    /** Independent44dp button, kept outside the slider's touch target. */
    private final class BlackButton extends View {
        private final String controlId;
        private final boolean mainScreen;
        // A screen that is switched off is flagged in red so it is never missed.
        private final ControlIconDrawable eye = icon(ControlIcon.EYE, MUTED, 16),
                                          closedEye = icon(ControlIcon.EYE_OFF, RED_TEXT, 16);
        private boolean black, canUse = true;
        private String reason = "";
        BlackButton(Context context, String controlId, boolean mainScreen) {
            super(context);
            this.controlId = controlId;
            this.mainScreen = mainScreen;
            setFocusable(true);
            setClickable(true);
            setOnClickListener(v -> {
                if (editing) {
                    finishMove();
                    return;
                }
                if (canUse) {
                    Haptics.click(this);
                    actions.control(controlId);
                } else if (!state.bridgeReady && !mainScreen && state.externalConnected)
                    actions.connection();
                else
                    explain(reason);
            });
            setOnLongClickListener(v -> {
                if (editing) {
                    String id = mainScreen ? "main" : "upper";
                    startMoveDrag(faders.get(id), id);
                    return true;
                }
                return false;
            });
        }
        void update(boolean black, boolean available, String reason) {
            this.black = black;
            this.canUse = available;
            this.reason = reason;
            String target = mainScreen ? "main" : "external";
            String label = (black ? "Turn on " : "Turn off ") + target + " screen";
            if (mainScreen && !black)
                label += ". Use the button shortcut to turn it on";
            setContentDescription(label
                    + (available ? ""
                                 : ". Unavailable: " + nonempty(reason, "Control unavailable")));
            setStateDescription(black ? "Screen on" : "Screen off");
            setTooltipText(label);
            setAlpha(available ? 1f : .45f);
            invalidate();
        }
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            ControlIconDrawable glyph = black ? closedEye : eye;
            int size = dp(16), left = (getWidth() - size) / 2, top = (getHeight() - size) / 2;
            glyph.setBounds(left, top, left + size, top + size);
            glyph.draw(canvas);
        }
        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.ToggleButton");
            info.setCheckable(true);
            info.setChecked(black);
            info.setEnabled(canUse);
        }
    }
    private final class AudioMuteButton extends View {
        private final String id;
        private final ControlIconDrawable sound = icon(ControlIcon.VOLUME, MUTED, 16),
                                          mutedGlyph = icon(ControlIcon.MUTED_VOLUME, RED_TEXT, 16);
        private boolean muted, canUse = true;
        private String reason = "";
        AudioMuteButton(Context context, String id) {
            super(context);
            this.id = id;
            setFocusable(true);
            setClickable(true);
            setOnClickListener(v -> {
                if (editing) {
                    finishMove();
                    return;
                }
                if (canUse) {
                    Haptics.click(this);
                    actions.toggleAudioMute(this.id);
                } else if (!state.bridgeReady && !"volume".equals(this.id))
                    actions.connection();
                else
                    explain(reason);
            });
            setOnLongClickListener(v -> {
                ControlSlider fader = faders.get(this.id);
                if (fader == null)
                    return false;
                if (editing) {
                    startMoveDrag(fader, this.id);
                    return true;
                }
                return false;
            });
        }
        void update(boolean muted, boolean available, String reason) {
            this.muted = muted;
            this.canUse = available;
            this.reason = reason == null ? "" : reason;
            String target = id.equals("volume") ? "master volume"
                    : id.equals("audio_main")   ? "main app audio"
                                                : "external app audio";
            String label = (muted ? "Unmute " : "Mute ") + target;
            setContentDescription(label
                    + (available ? ""
                                 : ". Unavailable: "
                                            + nonempty(this.reason, "Audio control unavailable")));
            setTooltipText(label);
            setAlpha(available ? 1f : .42f);
            invalidate();
        }
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            ControlIconDrawable glyph = muted ? mutedGlyph : sound;
            int size = dp(16), left = (getWidth() - size) / 2, top = (getHeight() - size) / 2;
            glyph.setBounds(left, top, left + size, top + size);
            glyph.draw(canvas);
        }
        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.ToggleButton");
            info.setCheckable(true);
            info.setChecked(muted);
            info.setEnabled(canUse);
        }
    }
    private LinearLayout row() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }
    private LinearLayout column() {
        LinearLayout view = new LinearLayout(getContext());
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }
    private TextView text(String value, float size, int color, boolean medium) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(medium ? MEDIUM : REGULAR);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }
    /** Dot-matrix reading that shrinks to fit its fixed slot instead of ellipsizing early. */
    private TextView dotText(String value, float maxSize, int color) {
        TextView view = text(value, maxSize, color, false);
        view.setTypeface(dot(getContext()));
        view.setAutoSizeTextTypeUniformWithConfiguration(
                7, Math.round(maxSize), 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        return view;
    }
    /** Dotted outline used for "add" affordances, so they read as empty slots. */
    private Drawable dashedOutline(float radius) {
        return ripple(new DottedOutline(dp(radius * .78f), dp(1.6f), dp(5), OUTLINE), TEXT);
    }
    /** Dark rounded button with a small red dot, the dashboard's single brand accent. */
    private Drawable brandBackground() {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(RED);
        LayerDrawable layers =
                new LayerDrawable(new Drawable[] {ripple(round(SURFACE, 14, 0), TEXT), dot});
        layers.setLayerSize(1, dp(5), dp(5));
        layers.setLayerGravity(1, Gravity.TOP | Gravity.RIGHT);
        layers.setLayerInset(1, 0, dp(4), dp(4), 0);
        return layers;
    }
    private GradientDrawable round(int color, float radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        if (ControlStyle.ascii()) {
            // Terminal boxes: square corners and a dashed rule.
            drawable.setCornerRadius(radius > 0 ? dp(3) : 0);
            if (radius > 0 && Color.alpha(color) > 0)
                drawable.setStroke(dp(1), stroke != 0 ? stroke : DIM, dp(4), dp(3));
            return drawable;
        }
        drawable.setCornerRadius(dp(radius * .78f));
        if (stroke != 0)
            drawable.setStroke(dp(1), stroke);
        else if (ControlStyle.glass() && radius > 0 && Color.alpha(color) > 0)
            drawable.setStroke(dp(1), ControlStyle.frost() ? 0x4dffffff : 0x33ffffff); // glass edge
        if (ControlStyle.frost() && radius > 0 && Color.alpha(color) > 0 && Color.alpha(color) < 0xf0) {
            // Frost haze: a milky sheen that fades from the top edge down.
            int top = ThemePalette.blend(color | 0xff000000, 0xffffffff, .35f) & 0x00ffffff
                    | Math.min(255, Color.alpha(color) + 0x30) << 24;
            drawable.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            drawable.setColors(new int[] {top, color, color});
        }
        return drawable;
    }
    private Drawable ripple(Drawable background, int tint) {
        return new RippleDrawable(ColorStateList.valueOf((tint & 0x00ffffff) | 0x28000000),
                background, round(Color.WHITE, 16, 0));
    }
    private ControlIconDrawable icon(ControlIcon glyph, int color, int size) {
        return new ControlIconDrawable(glyph, color, dp(size));
    }
    private LinearLayout.LayoutParams lp(int width, int height) {
        return new LinearLayout.LayoutParams(
                width < 0 ? width : dp(width), height < 0 ? height : dp(height));
    }
    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
    private String formatRuntime(int minutes) {
        if (minutes < 5)
            return "~<5m";
        if (minutes < 60)
            return "~" + minutes + "m";
        int hours = minutes / 60, remaining = minutes % 60;
        if (hours >= 24)
            return "~" + (hours / 24) + "d" + (hours % 24 == 0 ? "" : hours % 24 + "h");
        return "~" + hours + "h" + (remaining == 0 ? "" : remaining + "m");
    }
    private String describeRuntime(int minutes) {
        if (minutes < 5)
            return "less than 5 minutes";
        if (minutes < 60)
            return minutes + " minutes";
        int hours = minutes / 60, remaining = minutes % 60;
        return hours + " hour" + (hours == 1 ? "" : "s")
                + (remaining == 0 ? "" : " " + remaining + " minutes");
    }
}
