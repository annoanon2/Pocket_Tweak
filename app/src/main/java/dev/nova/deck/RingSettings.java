package dev.nova.deck;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The parts of the Pocket_LED page that belong to the single LEDs: calibration and how tilting feels. */
final class RingSettings {
    private RingSettings() {}

    static void put(OverlayService host, String key, int value) {
        RingLights.prefs(host).edit().putInt(key, value).apply();
        RingLights.changed();
    }

    /** Shared by the Tilt effect and every mix that follows the sticks. */
    static void feel(OverlayService host, LinearLayout content) {
        SettingsKit.slider(content, "Edge softness", 0, 100, RingLights.softness(host), "%", (value, done) -> put(host, RingLights.SOFT, value));
        SettingsKit.slider(content, "Smooth movement", 0, 90, RingLights.calm(host), "%", (value, done) -> put(host, RingLights.CALM, value));
    }

    static void calibration(OverlayService host, LinearLayout content) {
        boolean calibrated = RingLights.calibrated(host);
        host.sectionLabel(content, "Calibrate");
        TextView head = SettingsKit.label(content.getContext(), calibrated ? "Calibrated for your sticks" : "Calibrate your LEDs first", 17, ControlStyle.TEXT);
        head.setPadding(0, host.dp(4), 0, 0);
        content.addView(head, new LinearLayout.LayoutParams(-1, -2));
        SettingsKit.note(content, calibrated ? "The lights know where they sit. Do it again if a colour shows up in the wrong place."
                : "Each stick has four lights, and they may sit a little differently on yours. The standard places are used until you calibrate. One light after another turns red; tilt the stick towards it and hold. It takes about 20 seconds.");
        Button go = new Button(content.getContext());
        go.setText(calibrated ? "Calibrate again" : "Calibrate");
        host.styleSettingsButton(go);
        if (!calibrated) {
            GradientDrawable red = new GradientDrawable();
            red.setCornerRadius(host.dp(24));
            red.setColor(ControlStyle.RED);
            go.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), red, null));
            go.setTextColor(0xFFFFFFFF);
        }
        go.setOnClickListener(v -> {
            // Their switch must be on for the chips to have power.
            if (!StickLights.on(host)) StickLights.setOn(host, true, host.lightsFallback());
            RingCalibration.show(host, host::refreshSettingsPage);
        });
        content.addView(go, new LinearLayout.LayoutParams(-1, host.dp(52)));
        if (calibrated) {
            Button standard = new Button(content.getContext());
            standard.setText("Use the standard places");
            host.styleSettingsButton(standard);
            standard.setOnClickListener(v -> { RingLights.standardPlaces(host); host.refreshSettingsPage(); });
            content.addView(standard, new LinearLayout.LayoutParams(-1, host.dp(48)));
        }
    }
}
