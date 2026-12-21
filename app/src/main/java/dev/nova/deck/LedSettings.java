package dev.nova.deck;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Settings → LEDs: on/off and brightness, the same effect on both sticks or one each, and each
 * effect's own options (colour picker, cycle colours and fades, rainbow offset, battery colours,
 * ambient smoothing).
 */
final class LedSettings {
    private final OverlayService host;
    private final LinearLayout content;
    private final Context context;
    /** 0 = left stick, 1 = right stick (only when the sticks are not linked). */
    static int editingSide;

    private LedSettings(OverlayService host, LinearLayout content) {
        this.host = host;
        this.content = content;
        this.context = content.getContext();
    }

    /** The same swatches + "Custom…" colour row, for other settings (floating button outline). */
    static void colourPicker(OverlayService host, LinearLayout content, String title, int current, ColourChosen chosen) {
        new LedSettings(host, content).colourRow(title, current, chosen);
    }

    static void build(OverlayService host, LinearLayout content) {
        new LedSettings(host, content).build();
    }

    private void refresh() {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            host.refreshSettingsPage();
            host.refreshDashboard();
        }, 200);
    }

    /** A live line showing what the lights hear, so it's clear whether the music reaches them. */
    private void hearing() {
        TextView line = SettingsKit.label(context, "", 12.5f, ControlStyle.TEXT);
        line.setPadding(0, ControlStyle.dp(context, 4), 0, ControlStyle.dp(context, 4));
        content.addView(line, new LinearLayout.LayoutParams(-1, -2));
        Runnable update = new Runnable() {
            @Override public void run() {
                if (!line.isAttachedToWindow() && line.getParent() == null)
                    return;
                line.setText(hearingText(AudioLevel.source(), AudioLevel.lastLevel()));
                line.postDelayed(this, 33);
            }
        };
        line.post(update);
    }

    static String hearingText(String source, float level) {
        int bars = Math.round(Math.max(0f, Math.min(1f, level)) * 10);
        String meter = "▮".repeat(bars) + "▯".repeat(10 - bars);
        switch (source) {
            case AudioLevel.SOURCE_APP: return "Hearing  " + meter + "  (Pocket_Tweak)";
            case AudioLevel.SOURCE_SESSION: return "Hearing  " + meter + "  (the player's own audio)";
            case AudioLevel.SOURCE_HELPER: return "Hearing  " + meter + "  (through the helper)";
            case AudioLevel.SOURCE_BEAT: return "This player keeps its sound from Android (some streaming apps do), so the lights breathe slowly while it plays. Music from most other players and games works.";
            case AudioLevel.SOURCE_PERMISSION: return "No permission to measure the sound level yet (connect system controls).";
            default: return "Hearing  " + meter + "  (play some music to see it move)";
        }
    }

    private void save(LedConfig config) {
        StickLights.setConfig(host, editingSide, config);
        refresh();
    }

    private void build() {
        if (!StickLights.supported(host)) {
            host.sectionLabel(content, "LEDs");
            SettingsKit.note(content, "This device does not report Retroid stick LEDs.");
            return;
        }
        boolean root = RootShell.available();
        host.sectionLabel(content, "LEDs");
        host.settingSwitch(content, "LEDs on", StickLights.on(host), on -> {
            StickLights.setOn(host, on, host.lightsFallback());
            refresh();
        });
        SettingsKit.slider(content, "Brightness", 0, 100, StickLights.brightness(host), "%",
                (value, done) -> { if (done) StickLights.setBrightness(host, value, host.lightsFallback()); });
        boolean linked = StickLights.linked(host);
        host.settingSwitch(content, "Same effect on both sticks", linked, on -> {
            StickLights.setLinked(host, on);
            editingSide = 0;
            refresh();
        });
        if (!linked)
            SettingsKit.choice(content, "Editing", new String[] {"Left stick", "Right stick"}, editingSide, index -> {
                editingSide = index;
                host.refreshSettingsPage();
            });
        else
            editingSide = 0;
        LedConfig config = StickLights.config(host, editingSide);

        host.sectionLabel(content, linked ? "Effect" : (editingSide == 0 ? "Left stick effect" : "Right stick effect"));
        int effect = Arrays.asList(LedConfig.EFFECTS).indexOf(config.effect);
        String[][] rows = {{"Static", "Breathe", "Pulse"}, {"Colour cycle", "Rainbow", "Battery"}, {"Ambient"}};
        int base = 0;
        for (String[] row : rows) {
            final int offset = base;
            int selected = effect >= offset && effect < offset + row.length ? effect - offset : -1;
            SettingsKit.choice(content, null, row, selected, index -> {
                LedConfig next = StickLights.config(host, editingSide);
                next.effect = LedConfig.EFFECTS[offset + index];
                save(next);
            });
            base += row.length;
        }
        if (!root && !LedConfig.STATIC.equals(config.effect))
            SettingsKit.note(content, "Retroid's root service was not found, so effects cannot run; Static colours still work.");

        switch (config.effect) {
            case LedConfig.STATIC:
            case LedConfig.BREATHE:
            case LedConfig.PULSE:
                colourRow("Colour", config.colour, colour -> { LedConfig next = StickLights.config(host, editingSide); next.colour = colour; save(next); });
                if (!LedConfig.STATIC.equals(config.effect))
                    speed(config);
                break;
            case LedConfig.CYCLE:
                cycleEditor(config);
                speed(config);
                SettingsKit.slider(content, "Fade between colours", 0, 100, config.gradient, "%", (value, done) -> {
                    if (!done) return;
                    LedConfig next = StickLights.config(host, editingSide);
                    next.gradient = value;
                    StickLights.setConfig(host, editingSide, next);
                });
                SettingsKit.note(content, "Each colour holds for about a second at 100% speed. Fade sets how much of that time blends into the next colour: 0% switches instantly, 100% is one continuous gradient.");
                break;
            case LedConfig.RAINBOW:
                speed(config);
                boolean desync = StickLights.rainbowDesync(host);
                host.settingSwitch(content, "Desync colours", desync, on -> {
                    StickLights.setRainbow(host, on, StickLights.rainbowOffset(host));
                    host.refreshSettingsPage();
                });
                if (desync)
                    SettingsKit.slider(content, "Offset", 0, 100, StickLights.rainbowOffset(host), "%",
                            (value, done) -> StickLights.setRainbow(host, true, value));
                SettingsKit.note(content, desync ? "The right stick runs ahead of the left by the offset (50% = opposite colours)."
                        : "Both sticks show the same colour at the same time.");
                break;
            case LedConfig.BATTERY:
                colourRow("Normal", config.batteryNormal, colour -> { LedConfig next = StickLights.config(host, editingSide); next.batteryNormal = colour; save(next); });
                colourRow("Low", config.batteryLow, colour -> { LedConfig next = StickLights.config(host, editingSide); next.batteryLow = colour; save(next); });
                colourRow("Charging", config.batteryCharging, colour -> { LedConfig next = StickLights.config(host, editingSide); next.batteryCharging = colour; save(next); });
                SettingsKit.slider(content, "Low below", 5, 60, config.lowBelow, "%", (value, done) -> {
                    if (!done) return;
                    LedConfig next = StickLights.config(host, editingSide); next.lowBelow = value; StickLights.setConfig(host, editingSide, next);
                });
                SettingsKit.slider(content, "Blink below", 0, 50, config.blinkBelow, "%", (value, done) -> {
                    if (!done) return;
                    LedConfig next = StickLights.config(host, editingSide); next.blinkBelow = value; StickLights.setConfig(host, editingSide, next);
                });
                SettingsKit.note(content, "Normal above the low level, the low colour at or below it, blinking below the blink level, and the charging colour while charging.");
                break;
            case LedConfig.MUSIC:
                SettingsKit.choice(content, "Style", LedConfig.AUDIO_STYLES, StickLights.audioStyle(host),
                        index -> StickLights.prefs(host).edit().putInt("audioStyle", index).apply());
                SettingsKit.slider(content, "Reactivity", 0, 100, StickLights.audioReactivity(host), "%",
                        (value, done) -> StickLights.prefs(host).edit().putInt("audioReactivity", value).apply());
                hearing();
                cycleEditor(config);
                speed(config);
                SettingsKit.slider(content, "Blend between colours", 0, 100, config.gradient, "%", (value, done) -> {
                    if (!done) return;
                    LedConfig next = StickLights.config(host, editingSide);
                    next.gradient = value;
                    StickLights.setConfig(host, editingSide, next);
                });
                SettingsKit.note(content, AudioLevel.permitted(host)
                        ? "Pulse: both sticks flash together on every beat, like smart lights synced to music, drifting through your colours. Bass | Treble: the left stick follows the bass and the right the treble. Spectrum: both sticks run from blue when quiet to red on the hits. Higher reactivity: darker between beats and brighter flashes, with the loudest hits flashing toward white. Works with most apps' sound; if a player keeps its audio from Android, the sticks breathe slowly while it plays."
                        : "Needs permission to measure the sound level (nothing is recorded or saved). Connect system controls and Pocket_Tweak grants it automatically, or allow Microphone for Pocket_Tweak in Android's App info.");
                if (!AudioLevel.permitted(host) && host.deckController() != null && host.deckController().state.bridgeReady)
                    host.deckController().helperRequest("grant_access", null, null);
                break;
            case LedConfig.AMBIENT:
                SettingsKit.choice(content, "Follow", new String[] {"Handheld screen", "Top screen"},
                        StickLights.prefs(host).getInt("ambientScreen", 0), index -> StickLights.prefs(host).edit().putInt("ambientScreen", index).apply());
                SettingsKit.slider(content, "Smoothing", 0, 100, StickLights.ambientSmoothing(host), "%",
                        (value, done) -> StickLights.prefs(host).edit().putInt(StickLights.AMBIENT_SMOOTH, value).apply());
                SettingsKit.note(content, "The sticks follow what is on the screen about 30 times a second: the left stick takes the left half's strongest colour and the right stick the right half's, so clashing colours split across the sticks. Each stick stays on the colour it picked while that colour is still on screen, so dark or busy scenes never make it flicker. If the screen it follows goes dark, the sticks follow the other screen. Lower smoothing reacts faster; higher is calmer. Needs system controls (wireless debugging) and Retroid's root service.");
                boolean pulsing = StickLights.ambientAudio(host);
                host.settingSwitch(content, "Pulse with music", pulsing, on -> {
                    StickLights.prefs(host).edit().putBoolean("ambientAudio", on).apply();
                    if (on && !AudioLevel.permitted(host) && host.deckController() != null && host.deckController().state.bridgeReady)
                        host.deckController().helperRequest("grant_access", null, null);
                    refresh();
                });
                if (pulsing) {
                    SettingsKit.slider(content, "Reactivity", 0, 100, StickLights.ambientAudioReactivity(host), "%",
                            (value, done) -> StickLights.prefs(host).edit().putInt("ambientAudioReactivity", value).apply());
                    hearing();
                    SettingsKit.note(content, AudioLevel.permitted(host)
                            ? "The sticks keep the screen's colours and their brightness pulses with whatever is playing. Higher reactivity: darker between beats and brighter flashes, with the loudest hits flashing toward white."
                            : "Needs permission to measure the sound level (nothing is recorded or saved). Connect system controls and Pocket_Tweak grants it automatically, or allow Microphone for Pocket_Tweak in Android's App info.");
                }
                break;
            default:
                break;
        }
        SettingsKit.note(content, root
                ? "Effects are drawn by Pocket_Tweak and keep running while it is active. Static colours are kept by the firmware, like Retroid's own LED window."
                : "Retroid's root service was not found: only on/off, Static colour and brightness are available.");
    }

    interface ColourChosen {
        void chosen(int colour);
    }

    private void speed(LedConfig config) {
        SettingsKit.slider(content, "Speed", 25, 300, config.speed, "%", (value, done) -> {
            if (!done) return;
            LedConfig next = StickLights.config(host, editingSide);
            next.speed = value;
            StickLights.setConfig(host, editingSide, next);
        });
    }

    /** A label, the current colour, quick swatches and "Custom…" (the picker). */
    private void colourRow(String title, int current, ColourChosen chosen) {
        TextView heading = new TextView(context);
        heading.setText(title + " · #" + LedConfig.hex(current));
        heading.setTextSize(14);
        heading.setTextColor(ControlStyle.TEXT);
        heading.setPadding(0, host.dp(8), 0, host.dp(4));
        content.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.HorizontalScrollView scroller = new android.widget.HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(row);
        for (int i = 0; i < StickLights.PALETTE.length; i++) {
            int colour = StickLights.PALETTE[i];
            View swatch = swatch(colour, (colour | 0xFF000000) == (current | 0xFF000000), StickLights.PALETTE_NAMES[i]);
            swatch.setOnClickListener(v -> chosen.chosen(colour));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(host.dp(36), host.dp(36));
            params.rightMargin = host.dp(10);
            row.addView(swatch, params);
        }
        Button custom = new Button(context);
        custom.setText("Custom…");
        host.styleSettingsButton(custom);
        custom.setOnClickListener(v -> showPicker(title, current, chosen));
        row.addView(custom, new LinearLayout.LayoutParams(-2, host.dp(44)));
        content.addView(scroller, new LinearLayout.LayoutParams(-1, host.dp(52)));
    }

    private View swatch(int colour, boolean selected, String name) {
        View swatch = new View(context);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(colour);
        dot.setStroke(host.dp(selected ? 3 : 1), selected ? ControlStyle.TEXT : ControlStyle.DIM);
        swatch.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), dot, null));
        swatch.setContentDescription(name);
        swatch.setFocusable(true);
        swatch.setClickable(true);
        return swatch;
    }

    /** Colour cycle list: tap a colour to change it, × removes it, + adds one. */
    private void cycleEditor(LedConfig config) {
        TextView heading = new TextView(context);
        heading.setText("Colours (in order)");
        heading.setTextSize(14);
        heading.setTextColor(ControlStyle.TEXT);
        heading.setPadding(0, host.dp(8), 0, host.dp(4));
        content.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.HorizontalScrollView scroller = new android.widget.HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(row);
        for (int i = 0; i < config.cycle.size(); i++) {
            final int index = i;
            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            View swatch = swatch(config.cycle.get(i), false, "Colour " + (i + 1));
            swatch.setOnClickListener(v -> showPicker("Colour " + (index + 1), config.cycle.get(index), colour -> {
                LedConfig next = StickLights.config(host, editingSide);
                if (index < next.cycle.size()) {
                    List<Integer> list = new ArrayList<>(next.cycle);
                    list.set(index, colour);
                    next.cycle = list;
                }
                save(next);
            }));
            cell.addView(swatch, new LinearLayout.LayoutParams(host.dp(36), host.dp(36)));
            TextView remove = new TextView(context);
            remove.setText("×");
            remove.setTextSize(16);
            remove.setGravity(Gravity.CENTER);
            remove.setTextColor(ControlStyle.MUTED);
            remove.setClickable(true);
            remove.setFocusable(true);
            remove.setContentDescription("Remove colour " + (i + 1));
            remove.setOnClickListener(v -> {
                LedConfig next = StickLights.config(host, editingSide);
                if (next.cycle.size() <= 2) {
                    host.message("Keep at least two colours");
                    return;
                }
                List<Integer> list = new ArrayList<>(next.cycle);
                list.remove(index);
                next.cycle = list;
                save(next);
            });
            cell.addView(remove, new LinearLayout.LayoutParams(host.dp(36), host.dp(26)));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.rightMargin = host.dp(10);
            row.addView(cell, params);
        }
        Button add = new Button(context);
        add.setText("+ Add colour");
        host.styleSettingsButton(add);
        add.setOnClickListener(v -> showPicker("New colour", 0xFFFFFFFF, colour -> {
            LedConfig next = StickLights.config(host, editingSide);
            if (next.cycle.size() >= 8) {
                host.message("Up to eight colours");
                return;
            }
            List<Integer> list = new ArrayList<>(next.cycle);
            list.add(colour);
            next.cycle = list;
            save(next);
        }));
        row.addView(add, new LinearLayout.LayoutParams(-2, host.dp(44)));
        content.addView(scroller, new LinearLayout.LayoutParams(-1, host.dp(72)));
    }

    /**
     * Paint-style colour picker: a big preview, a hex code field and red / green / blue
     * sliders that stay in step with each other.
     */
    void showPicker(String title, int start, ColourChosen chosen) {
        DashSheet sheet = new DashSheet(host.dialogContext(), title);
        int[] rgb = {LedConfig.red(start), LedConfig.green(start), LedConfig.blue(start)};
        View preview = new View(sheet.context);
        GradientDrawable fill = new GradientDrawable();
        fill.setCornerRadius(sheet.dp(18));
        fill.setColor(start);
        preview.setBackground(fill);
        sheet.body.addView(preview, new LinearLayout.LayoutParams(-1, sheet.dp(56)));
        EditText hex = new EditText(sheet.context);
        hex.setSingleLine(true);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setText("#" + LedConfig.hex(start));
        hex.setTextColor(ControlStyle.TEXT);
        hex.setTypeface(ControlStyle.dot(sheet.context));
        hex.setTextSize(18);
        sheet.body.addView(hex, new LinearLayout.LayoutParams(-1, -2));
        SettingsKit.DotSlider[] sliders = new SettingsKit.DotSlider[3];
        boolean[] updating = {false};
        Runnable show = () -> {
            int colour = LedConfig.rgb(rgb[0], rgb[1], rgb[2]);
            fill.setColor(colour);
        };
        String[] names = {"Red", "Green", "Blue"};
        for (int i = 0; i < 3; i++) {
            final int channel = i;
            sliders[i] = SettingsKit.slider(sheet.body, names[i], 0, 255, rgb[i], "", (value, done) -> {
                rgb[channel] = value;
                show.run();
                if (!updating[0]) {
                    updating[0] = true;
                    hex.setText("#" + LedConfig.hex(LedConfig.rgb(rgb[0], rgb[1], rgb[2])));
                    updating[0] = false;
                }
            });
        }
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                if (updating[0])
                    return;
                int parsed = LedConfig.parse(s.toString(), Integer.MIN_VALUE);
                if (parsed == Integer.MIN_VALUE)
                    return;
                rgb[0] = LedConfig.red(parsed);
                rgb[1] = LedConfig.green(parsed);
                rgb[2] = LedConfig.blue(parsed);
                updating[0] = true;
                for (int i = 0; i < 3; i++) sliders[i].setValue(rgb[i]);
                updating[0] = false;
                show.run();
            }
        });
        LinearLayout buttons = new LinearLayout(sheet.context);
        Button cancel = new Button(sheet.context);
        cancel.setText("Cancel");
        host.styleSettingsButton(cancel);
        Button use = new Button(sheet.context);
        use.setText("Use colour");
        host.styleSettingsButton(use);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, sheet.dp(48), 1));
        buttons.addView(use, new LinearLayout.LayoutParams(0, sheet.dp(48), 1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = sheet.dp(10);
        sheet.body.addView(buttons, params);
        cancel.setOnClickListener(v -> sheet.dialog.dismiss());
        use.setOnClickListener(v -> {
            sheet.dialog.dismiss();
            chosen.chosen(LedConfig.rgb(rgb[0], rgb[1], rgb[2]));
        });
        host.showSheet(sheet, 420);
    }
}
