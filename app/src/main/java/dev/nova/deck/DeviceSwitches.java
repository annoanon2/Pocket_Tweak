package dev.nova.deck;

import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;

/**
 * Settings rows for the controls that also exist as dashboard widgets (Wi-Fi, night light, trigger
 * mode…), so everything can be managed without putting a widget on the dashboard. A control this
 * firmware doesn't have is left out; the state is the same one the widget shows.
 */
final class DeviceSwitches {
    private DeviceSwitches() {}

    /** Every on/off control that has a row in Settings, and the tab it is on. Used by the test too. */
    static final String[][] PLACES = {
        {"displayoptions", "night", "dark", "inversion", "rotation", "force_landscape", "keep_awake"},
        {"gamepad", "controller_mouse"},
        {"wireless", "wifi", "bluetooth", "airplane", "location"},
        {"performance", "battery_saver"},
        {"audio", "dnd"},
    };

    static String[] on(String tab) {
        for (String[] place : PLACES)
            if (place[0].equals(tab)) return java.util.Arrays.copyOfRange(place, 1, place.length);
        return new String[0];
    }

    static String detail(String id) {
        switch (id) {
            case "night": return "Warmer colours in the evening.";
            case "dark": return "Android's dark look for system screens and apps.";
            case "inversion": return "Turns light into dark across the whole screen.";
            case "rotation": return "Turns the picture when you turn the device.";
            case "force_landscape": return "Keeps apps that want portrait in landscape.";
            case "keep_awake": return "The screen doesn't switch off by itself.";
            case "controller_mouse": return "Move a mouse pointer with the stick.";
            case "airplane": return "Switches all wireless connections off.";
            case "location": return "Lets apps ask where you are.";
            case "battery_saver": return "Android slows background work to save power.";
            case "dnd": return "Notifications stay silent.";
            case "screenrecord": return "Records the chosen screen, or both, without sound.";
            default: return "";
        }
    }

    /** Adds a section with these switches. Says how to get them when system controls are off. */
    static void section(OverlayService host, LinearLayout content, String title, String... ids) {
        host.sectionLabel(content, title);
        DeckController controller = host.controllerOrNull();
        if (controller == null || !controller.state.bridgeReady) {
            SettingsKit.note(content, "Connect system controls (Settings → System controls) to change these here.");
            return;
        }
        int shown = 0;
        for (String id : ids) {
            UiState.ControlStatus status = controller.state.controls.get(id);
            ControlCatalog.Entry entry = ControlCatalog.find(id);
            if (status == null || !status.available || entry == null) continue;
            shown++;
            host.settingSwitch(content, entry.label, status.active, on -> {
                UiState.ControlStatus now = controller.state.controls.get(id);
                if (now != null && now.active != on) controller.control(id);
            });
            String detail = detail(id);
            if (!detail.isEmpty()) SettingsKit.note(content, detail);
        }
        if (shown == 0) SettingsKit.note(content, "This firmware doesn't offer these.");
    }

    /** A control with several modes, as a row of choices. */
    static void modes(OverlayService host, LinearLayout content, String title, String id) {
        DeckController controller = host.controllerOrNull();
        UiState.ControlStatus mode = controller == null ? null : controller.state.controls.get(id);
        if (mode == null || !mode.available || mode.optionValues.isEmpty()) return;
        host.sectionLabel(content, title);
        int selected = mode.optionValues.indexOf(mode.value);
        for (int start = 0; start < mode.optionValues.size(); start += 4) {
            final int from = start, to = Math.min(mode.optionValues.size(), start + 4);
            SettingsKit.choice(content, null, mode.optionLabels.subList(from, to).toArray(new String[0]),
                    selected >= from && selected < to ? selected - from : -1, index -> {
                        controller.nativeMode(id, mode.optionValues.get(from + index));
                        new Handler(Looper.getMainLooper()).postDelayed(host::refreshSettingsPage, 700);
                    });
        }
    }

    /** Buttons that open Android's own page for something that has no simple on/off. */
    static void links(OverlayService host, LinearLayout content, String... ids) {
        LinearLayout row = null;
        for (int i = 0; i < ids.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(content.getContext());
                content.addView(row, new LinearLayout.LayoutParams(-1, host.dp(54)));
            }
            android.widget.Button button = new android.widget.Button(content.getContext());
            String id = ids[i];
            button.setText(ControlCatalog.find(id).label);
            host.styleSettingsButton(button);
            button.setOnClickListener(v -> { DeckController c = host.controllerOrNull(); if (c != null) c.control(id); });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, host.dp(48), 1);
            if (i % 2 == 1) params.leftMargin = host.dp(8);
            row.addView(button, params);
        }
    }
}
