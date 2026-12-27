package dev.nova.deck;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Settings → Appearance: pick a theme, or create and edit custom themes. Editing works on a
 * draft kept by the service, so rebuilding the page (for example after applying a theme) never
 * loses unsaved changes. The preview, swatches and pickers update live; the rest of the app
 * changes when the theme is saved and used.
 */
final class AppearanceSettingsView extends LinearLayout {
    private static final int[] PRESETS = {0xffffffff, 0xffd9d9d9, 0xff9a9a9a, 0xff3d3d3d,
            0xff1a1a1a, 0xff000000, 0xffd71921, 0xffff5a1f, 0xffffb547, 0xffffd23d, 0xff3dff7a,
            0xff29e6ff, 0xff7fb2ff, 0xff8a5cff, 0xffff3fa4, 0xffffb0cc, 0xff9bbc0f, 0xff0f380f};

    private final OverlayService host;
    private ThemePreview preview;
    private final List<RoleRow> roleRows = new ArrayList<>();
    private ColorPicker picker;

    /** @param style the Style tab (sliders, font, transparency, highlight); otherwise the themes and their editor */
    AppearanceSettingsView(Context context, OverlayService host, boolean style) {
        super(context);
        this.host = host;
        setOrientation(VERTICAL);
        ThemePalette active = ThemeStore.active(context);
        if (style) {
            sectionLabel("Sliders");
            String[] sliderIds = {ControlStyle.SLIDER_AUTO, ControlStyle.SLIDER_GLYPH, ControlStyle.SLIDER_DOTS,
                    ControlStyle.SLIDER_LINE, ControlStyle.SLIDER_PILL, ControlStyle.SLIDER_ASCII};
            int sliderIndex = Math.max(0,
                    java.util.Arrays.asList(sliderIds).indexOf(ThemeStore.sliderStyle(context)));
            SettingsKit.choice(this, "Slider style",
                    new String[] {"Theme", "Glyph", "Dots", "Line", "Pill", "ASCII"}, sliderIndex, picked -> {
                        ThemeStore.setSliderStyle(getContext(), sliderIds[picked]);
                        host.themeChanged();
                    });
            SettingsKit.note(this, "Theme uses each theme's own style: dots for most, pills for "
                    + "Liquid Glass and Frosted Glass, characters for ASCII.");

            sectionLabel("Font");
            int fontIndex = Math.max(0, java.util.Arrays.asList(Fonts.IDS).indexOf(Fonts.chosen(context)));
            for (int row = 0; row < Fonts.IDS.length; row += 3) {
                final int start = row;
                String[] labels = java.util.Arrays.copyOfRange(Fonts.LABELS, row, Math.min(Fonts.LABELS.length, row + 3));
                SettingsKit.choice(this, null, labels, fontIndex >= row && fontIndex < row + 3 ? fontIndex - row : -1, picked -> {
                    Fonts.choose(getContext(), Fonts.IDS[start + picked]);
                    ThemeStore.applySaved(getContext());
                    host.themeChanged();
                });
            }
            SettingsKit.note(this, "The font for the whole app. Theme uses the theme's own: a terminal face for ASCII, "
                    + "the system font otherwise. Headings keep the dot-matrix face.");

            sectionLabel("Transparency");
            boolean glass = ThemePalette.glassFamily(active.style);
            android.widget.Switch see = new android.widget.Switch(context);
            see.setText("Transparent (" + active.name + ")");
            see.setTextSize(14);
            see.setTextColor(ControlStyle.TEXT);
            see.setChecked(ThemeStore.transparent(context, active));
            see.setEnabled(!glass);
            see.setMinHeight(dp(48));
            see.setOnCheckedChangeListener((b, on) -> {
                ThemeStore.setTransparent(getContext(), ThemeStore.active(getContext()).id, on);
                host.themeChanged();
            });
            addView(see, new LayoutParams(-1, dp(52)));
            SettingsKit.slider(this, "Transparency", 0, 90, ThemeStore.transparency(context), "%",
                    (value, done) -> {
                        if (!done)
                            return;
                        ThemeStore.setTransparency(getContext(), value);
                        if (ThemeStore.transparent(getContext(), ThemeStore.active(getContext())))
                            host.themeChanged();
                    });
            android.widget.Switch widgets = new android.widget.Switch(context);
            widgets.setText("Transparent widgets");
            widgets.setTextSize(14);
            widgets.setTextColor(ControlStyle.TEXT);
            widgets.setChecked(ThemeStore.widgetsTransparent(context));
            widgets.setMinHeight(dp(48));
            widgets.setOnCheckedChangeListener((b, on) -> {
                ThemeStore.setWidgetsTransparent(getContext(), on);
                host.themeChanged();
            });
            addView(widgets, new LayoutParams(-1, dp(52)));
            SettingsKit.note(this, (glass ? active.name + " is always see-through; the slider sets how much. "
                    : "Turns the panel background into frosted glass over your game; remembered for each theme. ")
                    + "With Transparent widgets on, tiles (including tiles that are switched on) are as "
                    + "see-through as the background; turn it off to keep widgets solid.");

            sectionLabel("Controller highlight");
            String current = FocusHighlight.style(context);
            int index = java.util.Arrays.asList(FocusHighlight.STYLES).indexOf(current);
            SettingsKit.choice(this, null, FocusHighlight.LABELS, Math.max(0, index), picked -> {
                FocusHighlight.setStyle(getContext(), FocusHighlight.STYLES[picked]);
                host.themeChanged();
            });
            SettingsKit.note(this, "How the selected control is outlined when you move with the D-pad. "
                    + "The outline is two-tone, so it shows on light and dark tiles.");
            sectionLabel("Battery");
            android.widget.Switch green = new android.widget.Switch(context);
            green.setText("Change battery text if charging");
            green.setTextSize(14);
            green.setTextColor(ControlStyle.TEXT);
            green.setChecked(ThemeStore.greenWhenCharging(context));
            green.setMinHeight(dp(48));
            green.setOnCheckedChangeListener((b, on) -> {
                ThemeStore.setGreenWhenCharging(getContext(), on);
                host.themeChanged();
            });
            addView(green, new LayoutParams(-1, dp(52)));
            SettingsKit.note(this, "While charging, the battery icon, its wattage and the wattage label turn green.");
            return;
        }
        // While a theme is being edited the editor comes first, so it opens in view.
        if (host.themeDraft != null)
            buildEditor(host.themeDraft);

        sectionLabel("Themes");
        TextView holdHint = text("Tap a theme to use it. Hold a theme (or hold A) to preview it.", 11, ControlStyle.MUTED);
        holdHint.setSingleLine(false);
        holdHint.setPadding(0, 0, 0, dp(8));
        holdHint.setTag(SettingsCards.NOTE);
        addView(holdHint, new LayoutParams(-1, -2));
        android.widget.GridLayout grid = new android.widget.GridLayout(context);
        grid.setColumnCount(3);
        grid.setUseDefaultMargins(false);
        addView(grid, new LayoutParams(-1, -2));
        for (ThemePalette theme : ThemeStore.all(context)) {
            // Variants (Super US / EU) share their base theme's tile.
            if (theme.variantOf != null && !theme.variantOf.equals(theme.id))
                continue;
            android.widget.GridLayout.LayoutParams cell = new android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
            cell.width = 0;
            cell.height = -2;
            cell.setMargins(dp(3), dp(3), dp(3), dp(3));
            boolean selected = theme.id.equals(active.id) || theme.id.equals(active.variantOf);
            grid.addView(themeTile(selected && !theme.id.equals(active.id) ? active : theme, selected), cell);
        }
        if (AlbumTheme.ID.equals(active.id)) {
            TextView adaptive = text("Adaptive takes its colours from the album cover of whatever is playing in the "
                    + "media player, and changes with every song. Until something plays, it uses its own purple-grey.",
                    11.5f, ControlStyle.TEXT);
            adaptive.setSingleLine(false);
            adaptive.setPadding(dp(4), dp(8), dp(4), 0);
            addView(adaptive, new LayoutParams(-1, -2));
        }

        if (host.themeDraft == null) {
            Button create = button("New theme from " + active.name, false);
            create.setOnClickListener(v -> {
                host.themeDraft =
                        ThemeStore.newCustomFrom(getContext(), ThemeStore.active(getContext()));
                host.themeDraftNew = true;
                host.themeDraftRole = -1;
                host.refreshSettingsPage();
            });
            LayoutParams createParams = new LayoutParams(-1, dp(48));
            createParams.topMargin = dp(10);
            addView(create, createParams);
            TextView hint = text("Pick a theme to use it. Create your own from the one in use, "
                            + "then change any of its five colours.",
                    11, ControlStyle.MUTED);
            hint.setSingleLine(false);
            hint.setPadding(0, dp(10), 0, 0);
            hint.setTag(SettingsCards.NOTE);
            addView(hint, new LayoutParams(-1, -2));
        }
    }

    // ---- Theme list -------------------------------------------------------------------------

    /** A grid tile: swatch, name and state; hold for a full dashboard preview. */
    private View themeTile(ThemePalette theme, boolean selected) {
        LinearLayout tile = new LinearLayout(getContext());
        tile.setOrientation(VERTICAL);
        tile.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(selected ? ControlStyle.ELEVATED : ControlStyle.SURFACE);
        shape.setCornerRadius(dp(18));
        if (selected)
            shape.setStroke(Math.max(1, dp(1.5f)), ControlStyle.TEXT);
        tile.setBackground(new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()), shape, null));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setLongClickable(true);
        tile.addView(new Swatch(getContext(), theme), new LayoutParams(-1, dp(40)));
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout copy = new LinearLayout(getContext());
        copy.setOrientation(VERTICAL);
        TextView name = text(theme.name, 13, ControlStyle.TEXT);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        copy.addView(name);
        copy.addView(text(AlbumTheme.ID.equals(theme.id) ? (selected ? "In use · follows the cover" : "Follows the album cover") : selected ? "In use" : theme.builtIn ? "Built-in" : "Custom", 10.5f,
                selected ? ControlStyle.TEXT : ControlStyle.MUTED));
        line.addView(copy, new LayoutParams(0, -2, 1));
        if (theme.variantOf != null) {
            // Two small buttons pick the variant (US or EU colours, dark or light).
            boolean dayNight = ThemePalette.DEFAULT_ID.equals(theme.variantOf);
            for (ThemePalette option : ThemeStore.all(getContext())) {
                if (!theme.variantOf.equals(option.variantOf))
                    continue;
                boolean on = selected && option.id.equals(theme.id);
                Button pick = smallButton(dayNight ? "" : option.variantLabel);
                if (dayNight) {
                    GradientDrawable pill = new GradientDrawable();
                    pill.setCornerRadius(dp(15));
                    pill.setColor(on ? ControlStyle.INVERSE : ControlStyle.RAISED);
                    pick.setBackground(new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()), pill, null));
                    pick.setForeground(new DayNightIcon(option.light(), on ? ControlStyle.ON_INVERSE : ControlStyle.TEXT, dp(17)));
                } else
                    pick.setAlpha(on ? 1f : .6f);
                pick.setSelected(on);
                pick.setContentDescription(theme.name + ", " + option.variantLabel + (dayNight ? " mode" : " colours"));
                pick.setOnClickListener(v -> {
                    ThemeStore.select(getContext(), option.id);
                    host.themeChanged();
                });
                LayoutParams pickParams = new LayoutParams(dp(dayNight ? 32 : 38), dp(30));
                pickParams.leftMargin = dp(3);
                line.addView(pick, pickParams);
            }
        }
        if (!theme.builtIn) {
            Button edit = smallButton("Edit");
            edit.setContentDescription("Edit " + theme.name);
            edit.setOnClickListener(v -> {
                host.themeDraft = theme;
                host.themeDraftNew = false;
                host.themeDraftRole = -1;
                host.refreshSettingsPage();
            });
            line.addView(edit, new LayoutParams(dp(52), dp(34)));
        }
        LayoutParams lineParams = new LayoutParams(-1, -2);
        lineParams.topMargin = dp(6);
        tile.addView(line, lineParams);
        tile.setContentDescription(theme.name + (selected ? ", in use" : ". Tap to use, hold to preview"));
        tile.setOnClickListener(v -> {
            if (selected)
                return;
            ThemeStore.select(getContext(), theme.id);
            host.themeChanged();
        });
        tile.setOnLongClickListener(v -> {
            Haptics.longPress(v);
            previewTheme(theme, selected);
            return true;
        });
        return tile;
    }

    /** Shows the dashboard in a theme without switching to it. */
    private void previewTheme(ThemePalette theme, boolean selected) {
        Context context = getContext();
        ThemeStore.applyTheme(context, theme);
        boolean[] used = {false};
        try {
            DashSheet sheet = new DashSheet(host.dialogContext(), theme.name);
            DashboardPreview preview = new DashboardPreview(sheet.context, .54f);
            preview.refresh();
            LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-2, -2);
            previewParams.gravity = Gravity.CENTER_HORIZONTAL;
            sheet.body.addView(preview, previewParams);
            sheet.note(theme.builtIn ? "Built-in theme" : "Your theme");
            sheet.option(selected ? "In use" : "Use this theme", selected, !selected, v -> {
                used[0] = true;
                ThemeStore.select(context, theme.id);
                sheet.dialog.dismiss();
            });
            sheet.option("Back", false, true, v -> sheet.dialog.dismiss());
            sheet.dialog.setOnDismissListener(d -> {
                if (!used[0])
                    ThemeStore.applySaved(context);
                host.themeChanged();
            });
            host.showSheet(sheet, 460);
        } catch (RuntimeException failed) {
            ThemeStore.applySaved(context);
            host.themeChanged();
        }
    }

    // ---- Editor -----------------------------------------------------------------------------

    private void buildEditor(ThemePalette draft) {
        sectionLabel(host.themeDraftNew ? "New theme" : "Edit theme");
        EditText name = new EditText(getContext());
        name.setSingleLine(true);
        name.setText(draft.name);
        name.setHint("Theme name");
        name.setContentDescription("Theme name");
        name.setTextSize(15);
        name.setTextColor(ControlStyle.TEXT);
        name.setHintTextColor(ControlStyle.MUTED);
        name.setBackgroundTintList(ColorStateList.valueOf(ControlStyle.DIM));
        name.setFilters(new InputFilter[] {new InputFilter.LengthFilter(28)});
        name.setImeOptions(EditorInfo.IME_ACTION_DONE);
        name.addTextChangedListener(new SimpleWatcher(text -> {
            if (host.themeDraft != null)
                host.themeDraft = host.themeDraft.withName(text);
        }));
        addView(name, new LayoutParams(-1, dp(52)));

        preview = new ThemePreview(getContext());
        preview.palette = draft;
        LayoutParams previewParams = new LayoutParams(-1, dp(132));
        previewParams.topMargin = dp(8);
        previewParams.bottomMargin = dp(6);
        addView(preview, previewParams);

        for (int role = 0; role < ThemePalette.ROLE_LABELS.length; role++) {
            RoleRow row = new RoleRow(getContext(), role);
            roleRows.add(row);
            addView(row, new LayoutParams(-1, -2));
            if (role == host.themeDraftRole) {
                picker = new ColorPicker(getContext(), role);
                addView(picker, new LayoutParams(-1, -2));
            }
        }

        LinearLayout actions = new LinearLayout(getContext());
        actions.setOrientation(HORIZONTAL);
        LayoutParams actionParams = new LayoutParams(-1, dp(48));
        actionParams.topMargin = dp(14);
        addView(actions, actionParams);
        Button use = button("Save and use", true);
        use.setOnClickListener(v -> {
            ThemePalette saved = host.themeDraft;
            if (saved == null)
                return;
            ThemeStore.save(getContext(), saved);
            ThemeStore.select(getContext(), saved.id);
            clearDraft();
            host.themeChanged();
        });
        actions.addView(use, new LayoutParams(0, -1, 1));
        Button save = button("Save", false);
        save.setOnClickListener(v -> {
            ThemePalette saved = host.themeDraft;
            if (saved == null)
                return;
            boolean inUse = saved.id.equals(ThemeStore.active(getContext()).id);
            ThemeStore.save(getContext(), saved);
            clearDraft();
            if (inUse)
                host.themeChanged();
            else
                host.refreshSettingsPage();
        });
        LayoutParams saveParams = new LayoutParams(0, -1, 1);
        saveParams.leftMargin = dp(8);
        actions.addView(save, saveParams);
        Button cancel = button("Cancel", false);
        cancel.setOnClickListener(v -> {
            clearDraft();
            host.refreshSettingsPage();
        });
        LayoutParams cancelParams = new LayoutParams(0, -1, 1);
        cancelParams.leftMargin = dp(8);
        actions.addView(cancel, cancelParams);

        if (!host.themeDraftNew) {
            Button delete = button("Delete this theme", false);
            delete.setTextColor(ControlStyle.RED_TEXT);
            delete.setOnClickListener(v -> {
                ThemePalette doomed = host.themeDraft;
                if (doomed == null)
                    return;
                boolean inUse = doomed.id.equals(ThemeStore.active(getContext()).id);
                ThemeStore.delete(getContext(), doomed.id);
                clearDraft();
                if (inUse)
                    host.themeChanged();
                else
                    host.refreshSettingsPage();
            });
            LayoutParams deleteParams = new LayoutParams(-1, dp(48));
            deleteParams.topMargin = dp(8);
            addView(delete, deleteParams);
        }
        TextView note = text("Colours preview here as you change them. Save and use applies the "
                        + "theme everywhere.",
                11, ControlStyle.MUTED);
        note.setSingleLine(false);
        note.setPadding(0, dp(10), 0, 0);
        addView(note, new LayoutParams(-1, -2));
    }

    private void clearDraft() {
        host.themeDraft = null;
        host.themeDraftNew = false;
        host.themeDraftRole = -1;
    }

    /** Applies one colour to the draft and refreshes everything that shows it. */
    private void setDraftColor(int role, int color) {
        if (host.themeDraft == null)
            return;
        host.themeDraft = host.themeDraft.withRole(role, color);
        if (preview != null) {
            preview.palette = host.themeDraft;
            preview.invalidate();
        }
        for (RoleRow row : roleRows)
            row.refresh();
    }

    private void toggleRole(int role) {
        int next = host.themeDraftRole == role ? -1 : role;
        host.themeDraftRole = next;
        if (picker != null) {
            removeView(picker);
            picker = null;
        }
        if (next < 0)
            return;
        picker = new ColorPicker(getContext(), next);
        addView(picker, indexOfChild(roleRows.get(next)) + 1, new LayoutParams(-1, -2));
        for (RoleRow row : roleRows)
            row.refresh();
    }

    private final class RoleRow extends LinearLayout {
        final int role;
        final Dot swatch;
        final TextView hex;

        RoleRow(Context context, int role) {
            super(context);
            this.role = role;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(56));
            setPadding(dp(4), dp(4), dp(4), dp(4));
            setFocusable(true);
            setClickable(true);
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(0xffffffff);
            mask.setCornerRadius(dp(14));
            setBackground(new RippleDrawable(ColorStateList.valueOf(ControlStyle.rippleTint()),
                    null, mask));
            swatch = new Dot(context);
            addView(swatch, new LayoutParams(dp(36), dp(36)));
            LinearLayout copy = new LinearLayout(context);
            copy.setOrientation(VERTICAL);
            LayoutParams copyParams = new LayoutParams(0, -2, 1);
            copyParams.leftMargin = dp(12);
            copy.addView(text(ThemePalette.ROLE_LABELS[role], 14, ControlStyle.TEXT));
            TextView hint = text(ThemePalette.ROLE_HINTS[role], 11, ControlStyle.MUTED);
            hint.setSingleLine(false);
            copy.addView(hint);
            addView(copy, copyParams);
            hex = text("", 13, ControlStyle.TEXT);
            hex.setTypeface(ControlStyle.dot(context));
            hex.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            addView(hex, new LayoutParams(dp(92), -2));
            setOnClickListener(v -> toggleRole(role));
            refresh();
        }

        void refresh() {
            if (host.themeDraft == null)
                return;
            int color = host.themeDraft.role(role);
            swatch.color = color;
            swatch.selected = host.themeDraftRole == role;
            swatch.invalidate();
            hex.setText(ThemePalette.hex(color));
            setContentDescription(ThemePalette.ROLE_LABELS[role] + ", " + ThemePalette.hex(color)
                    + (host.themeDraftRole == role ? ". Picker open" : ". Tap to change"));
        }
    }

    /** Inline colour picker: presets, then hue, saturation and brightness as dotted bars. */
    private final class ColorPicker extends LinearLayout {
        final int role;
        final ColorBar hue, saturation, brightness;
        final EditText hexInput;
        boolean updatingHex;

        ColorPicker(Context context, int role) {
            super(context);
            this.role = role;
            setOrientation(VERTICAL);
            setPadding(dp(12), dp(10), dp(12), dp(12));
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(ControlStyle.SURFACE);
            shape.setCornerRadius(dp(18));
            setBackground(shape);

            LinearLayout presets = null;
            for (int i = 0; i < PRESETS.length; i++) {
                if (i % 9 == 0) {
                    presets = new LinearLayout(context);
                    presets.setOrientation(HORIZONTAL);
                    addView(presets, new LayoutParams(-1, dp(40)));
                }
                int color = PRESETS[i];
                Dot dot = new Dot(context);
                dot.color = color;
                dot.setFocusable(true);
                dot.setClickable(true);
                dot.setContentDescription("Use " + ThemePalette.hex(color));
                dot.setOnClickListener(v -> pick(color));
                presets.addView(dot, new LayoutParams(0, -1, 1));
            }
            float[] hsv = ThemePalette.toHsv(current());
            hue = new ColorBar(context, ColorBar.HUE, "Hue");
            saturation = new ColorBar(context, ColorBar.SATURATION, "Saturation");
            brightness = new ColorBar(context, ColorBar.BRIGHTNESS, "Brightness");
            for (ColorBar bar : new ColorBar[] {hue, saturation, brightness}) {
                bar.set(hsv);
                bar.listener = this::fromBars;
                LayoutParams params = new LayoutParams(-1, dp(36));
                params.topMargin = dp(6);
                addView(bar, params);
            }
            LinearLayout hexRow = new LinearLayout(context);
            hexRow.setOrientation(HORIZONTAL);
            hexRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = text("Hex", 12, ControlStyle.MUTED);
            hexRow.addView(label, new LayoutParams(dp(44), -2));
            hexInput = new EditText(context);
            hexInput.setSingleLine(true);
            hexInput.setTextSize(15);
            hexInput.setTypeface(ControlStyle.dot(context));
            hexInput.setTextColor(ControlStyle.TEXT);
            hexInput.setHintTextColor(ControlStyle.MUTED);
            hexInput.setHint("#RRGGBB");
            hexInput.setContentDescription(ThemePalette.ROLE_LABELS[role] + " hex colour");
            hexInput.setBackgroundTintList(ColorStateList.valueOf(ControlStyle.DIM));
            hexInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            hexInput.setFilters(new InputFilter[] {new InputFilter.LengthFilter(7)});
            hexInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
            hexInput.setText(ThemePalette.hex(current()));
            hexInput.addTextChangedListener(new SimpleWatcher(text -> {
                if (updatingHex)
                    return;
                Integer parsed = ThemePalette.parseHex(text);
                if (parsed != null && text.replace("#", "").length() == 6) {
                    setDraftColor(role, parsed);
                    float[] next = ThemePalette.toHsv(parsed);
                    for (ColorBar bar : new ColorBar[] {hue, saturation, brightness})
                        bar.set(next);
                }
            }));
            LayoutParams hexParams = new LayoutParams(0, dp(48), 1);
            hexRow.addView(hexInput, hexParams);
            LayoutParams rowParams = new LayoutParams(-1, dp(52));
            rowParams.topMargin = dp(4);
            addView(hexRow, rowParams);
        }

        int current() {
            return host.themeDraft == null ? 0xff000000 : host.themeDraft.role(role);
        }

        void pick(int color) {
            float[] hsv = ThemePalette.toHsv(color);
            for (ColorBar bar : new ColorBar[] {hue, saturation, brightness})
                bar.set(hsv);
            apply(color);
        }

        void fromBars() {
            int color = ThemePalette.fromHsv(hue.value * 360f, saturation.value, brightness.value);
            float[] hsv = {hue.value * 360f, saturation.value, brightness.value};
            for (ColorBar bar : new ColorBar[] {hue, saturation, brightness})
                bar.setContext(hsv);
            apply(color);
        }

        void apply(int color) {
            setDraftColor(role, color);
            updatingHex = true;
            hexInput.setText(ThemePalette.hex(color));
            updatingHex = false;
        }
    }

    // ---- Small views ------------------------------------------------------------------------

    /** Round colour sample with a ring, used for swatches and presets. */
    private final class Dot extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int color;
        boolean selected;

        Dot(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float radius = Math.min(getWidth(), getHeight()) / 2f - dp(5);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(selected || isFocused() ? 2 : 1));
            paint.setColor(selected || isFocused() ? ControlStyle.TEXT : ControlStyle.OUTLINE);
            canvas.drawCircle(cx, cy, radius + dp(selected || isFocused() ? 2.5f : .5f), paint);
        }

        @Override
        protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(focused, direction, previous);
            invalidate();
        }
    }

    /** Miniature of a theme: background, card, text, active and accent. */
    private final class Swatch extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final ThemePalette theme;

        Swatch(Context context, ThemePalette theme) {
            super(context);
            this.theme = theme;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), r = dp(12);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.background);
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(theme.outline);
            canvas.drawRoundRect(dp(.5f), dp(.5f), w - dp(.5f), h - dp(.5f), r, r, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(theme.surface);
            canvas.drawRoundRect(dp(6), dp(6), w - dp(6), h - dp(6), dp(8), dp(8), paint);
            int[] dots = {theme.text, theme.active, theme.accent};
            float pitch = (w - dp(18)) / 3f;
            for (int i = 0; i < dots.length; i++) {
                paint.setColor(dots[i]);
                canvas.drawCircle(dp(9) + pitch * (i + .5f), h / 2f, dp(6), paint);
            }
        }
    }

    /** Live preview of the draft: header, a dotted slider and two tiles. */
    private final class ThemePreview extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ThemePalette palette = ThemePalette.NOTHING;

        ThemePreview(Context context) {
            super(context);
            setContentDescription("Theme preview");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            ThemePalette p = palette;
            float w = getWidth(), h = getHeight(), d = dp(1);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.background);
            canvas.drawRoundRect(0, 0, w, h, 18 * d, 18 * d, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d);
            paint.setColor(p.outline);
            canvas.drawRoundRect(d / 2, d / 2, w - d / 2, h - d / 2, 18 * d, 18 * d, paint);
            paint.setStyle(Paint.Style.FILL);
            // Header: name in the dot face, accent dot.
            paint.setTypeface(ControlStyle.dot(getContext()));
            paint.setTextSize(13 * d);
            paint.setColor(p.text);
            canvas.drawText(ControlStyle.APP_NAME.toUpperCase(Locale.ROOT), 14 * d, 26 * d, paint);
            paint.setColor(p.accent);
            canvas.drawCircle(w - 18 * d, 21 * d, 3.5f * d, paint);
            // Slider card with dot track.
            RectF card = new RectF(12 * d, 38 * d, w * .55f, h - 12 * d);
            paint.setColor(p.surface);
            canvas.drawRoundRect(card, 14 * d, 14 * d, paint);
            paint.setTypeface(ControlStyle.MEDIUM);
            paint.setTextSize(11 * d);
            paint.setColor(p.text);
            canvas.drawText("Main", card.left + 10 * d, card.top + 18 * d, paint);
            paint.setTypeface(ControlStyle.REGULAR);
            paint.setTextSize(10 * d);
            paint.setColor(p.muted);
            canvas.drawText("screen", card.left + 10 * d, card.top + 31 * d, paint);
            float pitch = 7 * d, left = card.left + 10 * d, top = card.top + 44 * d;
            int columns = Math.max(4, (int) ((card.width() - 64 * d) / pitch));
            for (int c = 0; c < columns; c++)
                for (int r = 0; r < 3; r++) {
                    paint.setColor(c < columns * .62f ? p.active : p.outline);
                    canvas.drawCircle(left + pitch * (c + .5f), top + pitch * (r + .5f), 2.1f * d,
                            paint);
                }
            paint.setTypeface(ControlStyle.dot(getContext()));
            paint.setTextSize(13 * d);
            paint.setColor(p.text);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText("62%", card.right - 10 * d, top + 15 * d, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            // Tiles: one on (active colour), one off (card colour).
            float tileLeft = w * .55f + 8 * d, tileRight = w - 12 * d;
            float tileHeight = (card.height() - 8 * d) / 2f;
            RectF on = new RectF(tileLeft, card.top, tileRight, card.top + tileHeight);
            RectF off = new RectF(tileLeft, on.bottom + 8 * d, tileRight, card.bottom);
            paint.setColor(p.active);
            canvas.drawRoundRect(on, 14 * d, 14 * d, paint);
            paint.setColor(p.surface);
            canvas.drawRoundRect(off, 14 * d, 14 * d, paint);
            paint.setTypeface(ControlStyle.MEDIUM);
            paint.setTextSize(11 * d);
            paint.setColor(p.onActive);
            canvas.drawText("Wi-Fi", on.left + 12 * d, on.centerY() - 1 * d, paint);
            paint.setTextSize(9.5f * d);
            paint.setColor(p.onActiveMuted);
            canvas.drawText("On", on.left + 12 * d, on.centerY() + 11 * d, paint);
            paint.setTextSize(11 * d);
            paint.setColor(p.text);
            canvas.drawText("Bluetooth", off.left + 12 * d, off.centerY() - 1 * d, paint);
            paint.setTextSize(9.5f * d);
            paint.setColor(p.muted);
            canvas.drawText("Off", off.left + 12 * d, off.centerY() + 11 * d, paint);
        }
    }

    // ---- Helpers ----------------------------------------------------------------------------

    private void sectionLabel(String title) {
        TextView label = text(title, 12, ControlStyle.MUTED);
        label.setTypeface(ControlStyle.MEDIUM);
        label.setAllCaps(true);
        label.setLetterSpacing(.1f);
        label.setPadding(0, dp(14), 0, dp(5));
        label.setTag(SettingsCards.SECTION);
        addView(label, new LayoutParams(-1, dp(42)));
    }

    private LayoutParams rowParams() {
        LayoutParams params = new LayoutParams(-1, dp(58));
        params.bottomMargin = dp(6);
        return params;
    }

    private TextView text(String value, float size, int color) {
        TextView view = new TextView(getContext());
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setSingleLine(true);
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

    private Button smallButton(String label) {
        Button button = button(label, false);
        button.setTextSize(12);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setPadding(dp(6), 0, dp(6), 0);
        return button;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private interface TextChanged {
        void changed(String text);
    }

    private static final class SimpleWatcher implements TextWatcher {
        private final TextChanged listener;

        SimpleWatcher(TextChanged listener) {
            this.listener = listener;
        }

        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        public void onTextChanged(CharSequence s, int start, int before, int count) {}

        public void afterTextChanged(Editable s) {
            listener.changed(s.toString());
        }
    }

    /** One HSV channel drawn as a row of dots in its gradient, with a ring marking the value. */
    static final class ColorBar extends View {
        static final int HUE = 0, SATURATION = 1, BRIGHTNESS = 2;
        interface Listener {
            void changed();
        }
        final int channel;
        final String name;
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float value, hue, saturation = 1, brightness = 1;
        Listener listener;

        ColorBar(Context context, int channel, String name) {
            super(context);
            this.channel = channel;
            this.name = name;
            setFocusable(true);
            setClickable(true);
            setContentDescription(name);
        }

        /** Sets the value from a colour and updates the gradient context. */
        void set(float[] hsv) {
            setContext(hsv);
            value = channel == HUE ? hsv[0] / 360f : channel == SATURATION ? hsv[1] : hsv[2];
            invalidate();
        }

        void setContext(float[] hsv) {
            hue = hsv[0];
            saturation = hsv[1];
            brightness = hsv[2];
            invalidate();
        }

        private int colorAt(float t) {
            switch (channel) {
                case HUE:
                    return ThemePalette.fromHsv(t * 360f, 1f, 1f);
                case SATURATION:
                    return ThemePalette.fromHsv(hue, t, Math.max(.25f, brightness));
                default:
                    return ThemePalette.fromHsv(hue, saturation, t);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density;
            float left = 10 * d, right = getWidth() - 10 * d, cy = getHeight() / 2f;
            float pitch = 6.5f * d;
            int dots = Math.max(8, (int) ((right - left) / pitch));
            float step = (right - left) / (dots - 1);
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < dots; i++) {
                paint.setColor(colorAt(i / (float) (dots - 1)));
                canvas.drawCircle(left + step * i, cy, 2.4f * d, paint);
            }
            float x = left + (right - left) * value;
            paint.setColor(colorAt(value));
            canvas.drawCircle(x, cy, 8 * d, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * d);
            paint.setColor(ControlStyle.TEXT);
            canvas.drawCircle(x, cy, 9 * d, paint);
            if (isFocused()) {
                paint.setColor(ControlStyle.RED);
                canvas.drawCircle(x, cy, 12 * d, paint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float d = getResources().getDisplayMetrics().density;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    // fall through
                case MotionEvent.ACTION_MOVE:
                    float left = 10 * d, right = getWidth() - 10 * d;
                    value = Math.max(0f, Math.min(1f, (event.getX() - left) / (right - left)));
                    invalidate();
                    if (listener != null)
                        listener.changed();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                value = Math.max(0f, Math.min(1f,
                        value + (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? .02f : -.02f)));
                invalidate();
                if (listener != null)
                    listener.changed();
                return true;
            }
            return super.onKeyDown(keyCode, event);
        }

        @Override
        protected void onFocusChanged(boolean focused, int direction, android.graphics.Rect previous) {
            super.onFocusChanged(focused, direction, previous);
            invalidate();
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.SeekBar");
            info.setRangeInfo(android.view.accessibility.AccessibilityNodeInfo.RangeInfo.obtain(
                    android.view.accessibility.AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_PERCENT,
                    0, 100, value * 100));
        }
    }
}
