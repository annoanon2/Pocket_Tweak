package dev.nova.deck;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Settings → Widgets: switch dashboard controls on or off without entering Edit mode. Uses the
 * same layout rules as the Add controls editor, so newly shown controls join the end of their
 * group and app shortcuts are removed the same way.
 */
final class WidgetSettingsView extends LinearLayout {
    private final OverlayService host;
    private final DeckController controller;
    private final String key;

    WidgetSettingsView(Context context, OverlayService host, DeckController controller) {
        super(context);
        this.host = host;
        this.controller = controller;
        this.key = controller.layoutKey();
        setOrientation(VERTICAL);

        TextView note = text("Turn widgets on or off. The dashboard updates right away. To move or "
                        + "resize them, use Arrange.",
                12, ControlStyle.MUTED);
        note.setSingleLine(false);
        note.setTag(SettingsCards.NOTE);
        addView(note, new LayoutParams(-1, -2));

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(HORIZONTAL);
        LayoutParams actionsParams = new LayoutParams(-1, dp(48));
        actionsParams.topMargin = dp(10);
        addView(actions, actionsParams);
        Button arrange = button("Arrange on dashboard", true);
        arrange.setOnClickListener(v -> host.arrangeDashboard());
        actions.addView(arrange, new LayoutParams(0, -1, 1));
        Button addApp = button("Add an app", false);
        addApp.setOnClickListener(v -> host.chooseApp(true));
        LayoutParams addParams = new LayoutParams(0, -1, 1);
        addParams.leftMargin = dp(8);
        actions.addView(addApp, addParams);
        Button reset = button("Reset to default widgets", false);
        reset.setOnClickListener(v -> {
            if (!key.equals(controller.layoutKey())) {
                host.message("Output changed. Reopen Widgets.");
                return;
            }
            controller.clearCells(key);
            controller.updateLayout(key, PortableDefaults.ORDER, PortableDefaults.HIDDEN);
            host.message("Widgets reset to the defaults");
            host.refreshSettingsPage();
        });
        LayoutParams resetParams = new LayoutParams(-1, dp(44));
        resetParams.topMargin = dp(8);
        addView(reset, resetParams);

        Set<String> hidden = split(controller.state.hiddenControls);
        String previous = "";
        for (ControlCatalog.Entry entry : ControlCatalog.entries()) {
            if (!ControlLogic.visibleOnDisplay(entry.id, controller.state.externalConnected))
                continue;
            if (!entry.group.equals(previous)) {
                section(entry.group);
                previous = entry.group;
            }
            boolean detected = !(entry.id.equals("fan") || entry.id.equals("performance"))
                    || controller.state.controls.containsKey(entry.id)
                            && controller.state.controls.get(entry.id).available;
            String description = detected ? entry.description : "Not detected on the current connection";
            if (entry.id.equals(RefreshTogglePolicy.CONTROL_ID)) {
                UiState.ControlStatus refresh = controller.state.controls.get(entry.id);
                if (refresh != null && !refresh.available)
                    description = "This screen reports no 120 Hz mode. Shown greyed out if you turn it on.";
            }
            String feature = ControlCatalog.feature(entry.id);
            if (!Features.on(context, feature)) {
                description = "Off with " + Features.label(feature) + ". Turn it on in Settings.";
                detected = false;
            }
            row(entry.id, entry.label, description, !hidden.contains(entry.id), detected);
        }
        if (!controller.state.pinnedApps.isEmpty()) {
            section("Apps");
            for (UiState.AppShortcut app : controller.state.pinnedApps)
                row(app.id, app.label,
                        (app.upper ? "Opens on the external screen" : "Opens on the main screen")
                                + ". Turning it off removes the shortcut.",
                        !hidden.contains(app.id), true);
        }
        if (!controller.state.externalConnected) {
            TextView external = text("Dual-screen widgets appear here when an external display is "
                            + "connected.",
                    11, ControlStyle.MUTED);
            external.setSingleLine(false);
            external.setPadding(0, dp(12), 0, 0);
            addView(external, new LayoutParams(-1, -2));
        }
    }

    private void section(String title) {
        TextView label = text(title, 12, ControlStyle.MUTED);
        label.setTypeface(ControlStyle.MEDIUM);
        label.setAllCaps(true);
        label.setLetterSpacing(.1f);
        label.setPadding(0, dp(14), 0, dp(5));
        label.setTag(SettingsCards.SECTION);
        addView(label, new LayoutParams(-1, dp(42)));
    }

    private void row(String id, String title, String description, boolean shown, boolean enabled) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setTag(SettingsCards.SWITCH);
        SettingsCards.letGlowOut(row);
        LampStrip light = new LampStrip(getContext(), title, shown && enabled);
        row.addView(light, new LayoutParams(dp(LampStrip.COLUMN_DP), dp(48)));
        LinearLayout labels = new LinearLayout(getContext());
        labels.setOrientation(VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        TextView main = text(title, 14, enabled ? ControlStyle.TEXT : ControlStyle.MUTED);
        labels.addView(main);
        TextView sub = text(description, 11, ControlStyle.MUTED);
        sub.setSingleLine(false);
        sub.setMaxLines(2);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(sub);
        row.addView(labels, new LayoutParams(0, -2, 1));
        Switch toggle = new Switch(getContext());
        toggle.setChecked(shown);
        toggle.setEnabled(enabled);
        toggle.setContentDescription(title);
        toggle.setThumbTintList(checkedTint(ControlStyle.INVERSE, ControlStyle.MUTED));
        toggle.setTrackTintList(checkedTint(ControlStyle.INVERSE, ControlStyle.OUTLINE));
        GlowSwitch.on(toggle, ControlStyle.INVERSE);
        toggle.setMinHeight(dp(48));
        row.addView(toggle, new LayoutParams(-2, dp(48)));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            light.set(checked);
            if (!setShown(id, checked)) {
                button.setOnCheckedChangeListener(null);
                button.setChecked(!checked);
                light.set(!checked);
                return;
            }
            if (!checked && ControlCatalog.isApp(id))
                removeView(row);
        });
        row.setOnClickListener(v -> {
            if (toggle.isEnabled())
                toggle.toggle();
        });
        addView(row, new LayoutParams(-1, -2));
    }

    /** Shows or hides one control on the current output. Returns false if nothing changed. */
    private boolean setShown(String id, boolean shown) {
        if (!key.equals(controller.layoutKey())) {
            host.message("Output changed. Reopen Widgets.");
            return false;
        }
        if (!shown && ControlCatalog.isApp(id)) {
            controller.removeControl(key, id);
            return true;
        }
        List<String> order = new ArrayList<>(
                Arrays.asList(ControlLogic.cleanOrder(controller.state.controlOrder).split(",")));
        Set<String> hidden = split(controller.state.hiddenControls);
        boolean newlyShown = shown && hidden.contains(id);
        if (shown)
            hidden.remove(id);
        else
            hidden.add(id);
        String nextOrder = String.join(",", order);
        if (newlyShown)
            nextOrder = ControlLogic.appendControlToGroupEnd(nextOrder, String.join(",", hidden), id);
        controller.updateLayout(key, nextOrder, String.join(",", hidden));
        return true;
    }

    private static Set<String> split(String value) {
        Set<String> result = new LinkedHashSet<>();
        if (value != null && !value.isEmpty())
            result.addAll(Arrays.asList(value.split(",")));
        return result;
    }

    private TextView text(String value, float size, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(getContext());
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setTextColor(primary ? ControlStyle.ON_INVERSE : ControlStyle.TEXT);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(primary ? ControlStyle.INVERSE : ControlStyle.ELEVATED);
        shape.setCornerRadius(dp(22));
        button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(ControlStyle.rippleTint()), shape, null));
        button.setStateListAnimator(null);
        return button;
    }

    private static ColorStateList checkedTint(int checked, int normal) {
        return new ColorStateList(new int[][] {new int[] {android.R.attr.state_checked}, new int[] {}},
                new int[] {checked, normal});
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
