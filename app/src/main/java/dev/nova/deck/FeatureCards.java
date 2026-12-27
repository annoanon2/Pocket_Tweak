package dev.nova.deck;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import java.util.Set;

/**
 * The feature cards: the Home page shown when Pocket_Tweak runs without the
 * dashboard, and the "turn on" banner above settings whose feature is switched off.
 */
final class FeatureCards {
    private FeatureCards() {}

    /** The tab a feature's settings live on. */
    static String tab(String feature) {
        switch (feature) {
            case Features.LEDS: return "lights";
            case Features.CHARGING: return "power";
            case Features.COLOUR: return "screen";
            case Features.EQUALIZER: return "equalizer";
            case Features.SYSTEM: return "performance";
            default: return "widgets";
        }
    }

    // ---- Settings whose feature is off --------------------------------------------------------------

    static void offBanner(OverlayService host, LinearLayout page, String feature) {
        LinearLayout card = card(page);
        LinearLayout row = row(card);
        icon(row, feature);
        words(row, Features.title(feature) + " · off", Features.description(feature) + cost(feature));
        button(host, row, "Turn on", v -> host.turnOnFeature(feature));
    }

    static String cost(String feature) {
        String needs = Features.needs(feature);
        return "No setup".equals(needs) ? " No setup needed." : " Needs: " + needs.toLowerCase(java.util.Locale.ROOT) + ".";
    }

    /** A group that shows its settings greyed out: nothing in it can be touched or focused. */
    static LinearLayout locked(LinearLayout page) {
        LinearLayout group = new LinearLayout(page.getContext()) {
            @Override public boolean onInterceptTouchEvent(MotionEvent event) { return true; }
            @Override public boolean onTouchEvent(MotionEvent event) { return true; }
        };
        group.setOrientation(LinearLayout.VERTICAL);
        group.setTag(SettingsCards.PLAIN);
        group.setAlpha(.38f);
        group.setPadding(0, SettingsKit.dp(page.getContext(), 8), 0, 0);
        group.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        group.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        page.addView(group, new LinearLayout.LayoutParams(-1, -2));
        return group;
    }

    // ---- Home (no dashboard) ----------------------------------------------------------------------------

    static void home(OverlayService host, LinearLayout content) {
        Set<String> chosen = Features.chosen(host);
        if (!chosen.contains(Features.DASHBOARD)) dashboardCard(host, content);
        for (String id : Features.ALL) if (chosen.contains(id) && !Features.DASHBOARD.equals(id)) featureCard(host, content, id);
        boolean label = false;
        for (String id : Features.ALL) {
            if (chosen.contains(id) || Features.DASHBOARD.equals(id)) continue;
            if (!label) { host.sectionLabel(content, "Not in use"); label = true; }
            LinearLayout row = row(card(content));
            icon(row, id);
            LinearLayout copy = words(row, Features.title(id), Features.description(id) + cost(id));
            copy.setAlpha(.55f);
            button(host, row, "Turn on", v -> host.turnOnFeature(id));
        }
        host.addRedoSetup(content);
    }

    /** Pocket_Dash for someone who doesn't use it yet: what it looks like, and one button to add it. */
    private static void dashboardCard(OverlayService host, LinearLayout content) {
        LinearLayout row = row(card(content));
        Context context = row.getContext();
        View preview = DashboardPicture.view(context, SettingsKit.dp(context, 212));
        preview.setClipToOutline(true);
        preview.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), SettingsKit.dp(context, 12));
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.topMargin = params.bottomMargin = SettingsKit.dp(context, 4);
        params.rightMargin = SettingsKit.dp(context, 16);
        row.addView(preview, params);
        words(row, "Add " + Features.label(Features.DASHBOARD), Features.description(Features.DASHBOARD) + " Put what you use on it as widgets. " + cost(Features.DASHBOARD).trim());
        button(host, row, "Add", v -> host.turnOnFeature(Features.DASHBOARD));
    }

    private static void featureCard(OverlayService host, LinearLayout content, String id) {
        LinearLayout card = card(content), row = row(card);
        DeckController controller = host.controllerOrNull();
        UiState state = controller == null ? null : controller.state;
        boolean ready = state != null && state.bridgeReady;
        String status;
        switch (id) {
            case Features.LEDS: status = StickLights.on(host) ? StickLights.summary(host) : "Off"; break;
            case Features.CHARGING: status = ChargeSeparation.enabled(host) ? ChargeSeparation.status() : "Off"; break;
            case Features.COLOUR: status = host.getSharedPreferences("screen", Context.MODE_PRIVATE).getBoolean("active", false) ? "Your colours are on" : "Normal colours"; break;
            case Features.SYSTEM: status = ready ? "Connected" : "Not connected. Open System controls to reconnect."; break;
            default: status = JamesDspInstaller.installed(host) == null ? "PocketJDSP isn't installed yet"
                    : JamesDspInstaller.update(host) != null ? "PocketJDSP " + JamesDspInstaller.update(host) + " is ready to install" : "PocketJDSP is installed"; break;
        }
        icon(row, id);
        words(row, Features.title(id), status);
        button(host, row, Features.SYSTEM.equals(id) && !ready ? "Reconnect" : "Settings",
                v -> host.openSettingsTab(Features.SYSTEM.equals(id) && !ready ? "connection" : tab(id)));
        if (Features.LEDS.equals(id))
            toggle(host, row, "Stick LEDs", StickLights.on(host), on -> { StickLights.setOn(host, on, host.lightsFallback()); host.refreshSettingsPage(); });
        if (Features.CHARGING.equals(id))
            toggle(host, row, "Charging separation", ChargeSeparation.enabled(host), on -> { host.setChargeSeparation(on); host.refreshSettingsPage(); });
        if (Features.SYSTEM.equals(id) && ready) host.brightnessSliders(card);
    }

    // ---- Pieces ----------------------------------------------------------------------------------------------

    interface Changed { void to(boolean on); }

    private static LinearLayout card(LinearLayout parent) {
        Context context = parent.getContext();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int side = SettingsKit.dp(context, 16), top = SettingsKit.dp(context, 10);
        card.setPadding(side, top, SettingsKit.dp(context, 10), top);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ControlStyle.SURFACE);
        shape.setCornerRadius(SettingsKit.dp(context, 20));
        card.setBackground(shape);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = SettingsKit.dp(context, 8);
        card.setTag(SettingsCards.PLAIN);
        parent.addView(card, params);
        return card;
    }

    private static LinearLayout row(LinearLayout card) {
        LinearLayout row = new LinearLayout(card.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(SettingsKit.dp(card.getContext(), 48));
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    /** The feature's own icon in front of its name. */
    private static void icon(LinearLayout row, String feature) {
        android.widget.ImageView picture = new android.widget.ImageView(row.getContext());
        picture.setImageDrawable(new FeatureIcon(feature));
        int size = SettingsKit.dp(row.getContext(), 44);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
        params.rightMargin = SettingsKit.dp(row.getContext(), 14);
        row.addView(picture, params);
    }

    private static LinearLayout words(LinearLayout row, String title, String detail) {
        Context context = row.getContext();
        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        TextView name = SettingsKit.label(context, title, 15, ControlStyle.TEXT);
        name.setTypeface(ControlStyle.MEDIUM);
        copy.addView(name);
        copy.addView(SettingsKit.label(context, detail, 12.5f, ControlStyle.MUTED));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.rightMargin = SettingsKit.dp(context, 10);
        row.addView(copy, params);
        return copy;
    }

    private static void button(OverlayService host, LinearLayout row, String label, View.OnClickListener action) {
        Button button = new Button(row.getContext());
        button.setText(label);
        button.setTextSize(13);
        host.styleSettingsButton(button);
        button.setOnClickListener(action);
        row.addView(button, new LinearLayout.LayoutParams(SettingsKit.dp(row.getContext(), 104), SettingsKit.dp(row.getContext(), 46)));
    }

    static Switch toggle(OverlayService host, LinearLayout row, String name, boolean on, Changed changed) {
        Switch toggle = new Switch(row.getContext());
        toggle.setChecked(on);
        toggle.setContentDescription(name);
        toggle.setMinHeight(SettingsKit.dp(row.getContext(), 48));
        host.tintSwitch(toggle);
        toggle.setOnCheckedChangeListener((button, value) -> changed.to(value));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.leftMargin = SettingsKit.dp(row.getContext(), 8);
        row.addView(toggle, params);
        return toggle;
    }
}
