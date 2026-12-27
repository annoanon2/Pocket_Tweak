package dev.nova.deck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.InputFilter;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.List;

/**
 * Settings, Pocket_LED, LED Lab. Starts with one white layer; tapping an effect lays it on top. Layers are
 * dragged by their handle, removed with their bin, and the whole stack is saved under a name. Opening the
 * page puts it on the sticks, so every change is seen right away.
 */
final class LedLabPage {
    private final OverlayService host;
    private final LinearLayout content;
    private final LedMix mix;
    /** The layer whose settings are open. */
    private static int open;
    /** The handle that gets the focus back after a move with the D-pad, and whether it still carries its layer. */
    private static int handle = -1;
    private static boolean carrying;
    private static final int ROW = 58, GAP = 6;

    private LedLabPage(OverlayService host, LinearLayout content) {
        this.host = host;
        this.content = content;
        mix = RingLights.mix(host);
    }

    static void build(OverlayService host, LinearLayout content) {
        new LedLabPage(host, content).build();
    }

    /** The Lab was opened: from now on the sticks show it. */
    static void enter(OverlayService host) {
        if (!StickLights.supported(host)) return;
        if (!StickLights.on(host)) StickLights.setOn(host, true, host.lightsFallback());
        if (showing(host)) return;
        LedSettings.editingSide = 0;
        StickLights.setLinked(host, true);
        StickLights.setEffect(host, 0, LedConfig.MIX);
    }

    private static boolean showing(Context context) {
        return LedConfig.MIX.equals(StickLights.config(context, 0).effect) && LedConfig.MIX.equals(StickLights.config(context, 1).effect);
    }

    private void refresh() {
        host.refreshSettingsPage();
        host.refreshDashboard();
    }

    private void save(boolean redraw) {
        RingLights.saveMix(host, mix);
        if (redraw) refresh();
    }

    private void load(LedMix next) {
        RingLights.saveMix(host, next);
        open = 0;
        handle = -1;
        carrying = false;
        refresh();
    }

    private void build() {
        if (!StickLights.supported(host)) {
            host.sectionLabel(content, "LED Lab");
            SettingsKit.note(content, "This device does not report Retroid stick LEDs.");
            return;
        }
        content.addView(new Preview(content.getContext(), RingLights.places(host)), new LinearLayout.LayoutParams(-1, host.dp(112)));

        host.sectionLabel(content, "Tap an effect to add it");
        effects();

        host.sectionLabel(content, "Your layers");
        open = Math.max(0, Math.min(open, mix.layers.size() - 1));
        LinearLayout stack = new LinearLayout(content.getContext());
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setTag(SettingsCards.PLAIN);
        stack.setClipChildren(false);
        for (int i = mix.layers.size() - 1; i >= 0; i--) stack.addView(row(stack, i), rowParams());
        content.addView(stack, new LinearLayout.LayoutParams(-1, -2));
        SettingsKit.note(content, mix.layers.isEmpty() ? "Nothing here, so the sticks are dark. Tap an effect above."
                : mix.layers.size() == 1 ? "Tap the layer to change it. The next effect you add lies on top of it."
                : "The top layer lies over the ones below. Hold \u2261 and drag to move a layer, tap a layer to change it.");
        if (!mix.layers.isEmpty()) settings(mix.layers.get(open));
        saved();
        // Room for the Save button, which floats over the page.
        View room = new View(content.getContext());
        room.setTag(SettingsCards.PLAIN);
        content.addView(room, new LinearLayout.LayoutParams(-1, host.dp(64)));
        if (handle >= 0) stack.post(() -> { View grip = stack.findViewWithTag("grip" + handle); if (grip != null) grip.requestFocus(); });
    }

    /** Every effect as a living picture. */
    private void effects() {
        LinearLayout grid = new LinearLayout(content.getContext());
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setTag(SettingsCards.PLAIN);
        int across = 4;
        for (int from = 0; from < LedLayer.NAMES.length; from += across) {
            LinearLayout line = new LinearLayout(content.getContext());
            for (int i = from; i < from + across; i++) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, host.dp(84), 1);
                if (i > from) params.leftMargin = host.dp(GAP);
                line.addView(i < LedLayer.NAMES.length ? effect(i) : new View(content.getContext()), params);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = host.dp(GAP);
            grid.addView(line, params);
        }
        content.addView(grid, new LinearLayout.LayoutParams(-1, -2));
    }

    private View effect(int effect) {
        Context context = content.getContext();
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(android.view.Gravity.CENTER);
        tile.setBackground(back(ControlStyle.SURFACE));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setContentDescription("Add " + LedLayer.NAMES[effect]);
        tile.addView(new Chip(context, LedLayer.of(effect), RingLights.places(host)), new LinearLayout.LayoutParams(host.dp(42), host.dp(42)));
        android.widget.TextView name = SettingsKit.label(context, LedLayer.NAMES[effect], 12, ControlStyle.TEXT);
        name.setPadding(0, host.dp(4), 0, 0);
        name.setSingleLine(true);
        tile.addView(name, new LinearLayout.LayoutParams(-2, -2));
        tile.setOnClickListener(v -> {
            if (mix.layers.size() >= LedMix.LAYERS) { host.message("Up to " + LedMix.LAYERS + " layers"); return; }
            mix.layers.add(LedLayer.of(effect));
            open = mix.layers.size() - 1;
            handle = -1;
            if (effect == LedLayer.MUSIC) askForSound();
            save(true);
        });
        return tile;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, host.dp(ROW));
        params.bottomMargin = host.dp(GAP);
        return params;
    }

    private static final String[] SIDES = {"Both sticks", "Left stick", "Right stick"};

    /** One layer: what it does alone, its name, a bin and the handle to move it. Tapping opens its settings. */
    private View row(LinearLayout stack, int index) {
        LedLayer layer = mix.layers.get(index);
        Context context = content.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(host.dp(14), 0, host.dp(4), 0);
        row.setBackground(back(index == open ? ControlStyle.RAISED : ControlStyle.SURFACE));
        row.setFocusable(true);
        row.setClickable(true);
        row.setContentDescription(layer.name() + " layer" + (index == open ? ", settings open" : ""));
        row.setOnClickListener(v -> { open = index; handle = -1; host.refreshSettingsPage(); });
        row.addView(new Chip(context, layer, RingLights.places(host)), new LinearLayout.LayoutParams(host.dp(36), host.dp(36)));
        LinearLayout text = new LinearLayout(context);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(SettingsKit.label(context, layer.name(), 15, layer.on ? ControlStyle.TEXT : ControlStyle.MUTED));
        String detail = (layer.on ? "" : "Hidden  \u00b7  ") + SIDES[layer.sides] + (layer.opacity < 100 ? "  \u00b7  " + layer.opacity + "%" : "") + (layer.add ? "  \u00b7  adds light" : "");
        text.addView(SettingsKit.label(context, detail, 11.5f, ControlStyle.MUTED));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, -2, 1);
        wide.leftMargin = host.dp(14);
        row.addView(text, wide);
        Sign bin = new Sign(context, false), grip = new Sign(context, true);
        bin.setContentDescription("Delete the " + layer.name() + " layer");
        bin.setOnClickListener(v -> {
            mix.layers.remove(index);
            if (open > index || open >= mix.layers.size()) open = Math.max(0, open - 1);
            handle = -1;
            save(true);
        });
        row.addView(bin, new LinearLayout.LayoutParams(host.dp(48), -1));
        grip.setTag("grip" + index);
        grip.setContentDescription("Move the " + layer.name() + " layer");
        grip.lit = carrying && handle == index;
        grip.setOnTouchListener(new Drag(stack, row, index));
        // With buttons: A picks the layer up, up and down carry it, A puts it down.
        grip.setOnClickListener(v -> { handle = index; carrying = !grip.lit; grip.lit = carrying; grip.invalidate(); if (carrying) host.message("Up or down moves it, A puts it down"); });
        grip.setOnKeyListener((v, key, event) -> {
            boolean up = key == android.view.KeyEvent.KEYCODE_DPAD_UP, down = key == android.view.KeyEvent.KEYCODE_DPAD_DOWN;
            if (!carrying || handle != index || !up && !down) return false;
            if (event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                int to = index + (up ? 1 : -1);
                if (to >= 0 && to < mix.layers.size()) { handle = to; move(index, to); }
            }
            return true;
        });
        row.addView(grip, new LinearLayout.LayoutParams(host.dp(52), -1));
        return row;
    }

    private void move(int from, int to) {
        LedLayer opened = mix.layers.get(open);
        mix.layers.add(to, mix.layers.remove(from));
        open = mix.layers.indexOf(opened);
        save(true);
    }

    /** Holding a handle carries its row; the others make room. Rows are shown top layer first. */
    private final class Drag implements View.OnTouchListener {
        private final LinearLayout stack;
        private final View row;
        private final int index;
        private float start;
        private int shift;

        Drag(LinearLayout stack, View row, int index) {
            this.stack = stack;
            this.row = row;
            this.index = index;
        }

        @Override public boolean onTouch(View view, android.view.MotionEvent event) {
            int pitch = host.dp(ROW) + host.dp(GAP), place = mix.layers.size() - 1 - index;
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    start = event.getRawY();
                    shift = 0;
                    stack.getParent().requestDisallowInterceptTouchEvent(true);
                    row.setElevation(host.dp(8));
                    row.animate().scaleX(1.02f).scaleY(1.02f).setDuration(100).start();
                    Haptics.longPress(view);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    float moved = Math.max(-place * pitch, Math.min((mix.layers.size() - 1 - place) * pitch, event.getRawY() - start));
                    row.setTranslationY(moved);
                    int next = Math.round(moved / pitch);
                    if (next != shift) {
                        shift = next;
                        Haptics.slide(view);
                        for (int i = 0; i < stack.getChildCount(); i++) {
                            if (i == place) continue;
                            int room = i > place && i <= place + shift ? -pitch : i < place && i >= place + shift ? pitch : 0;
                            stack.getChildAt(i).animate().translationY(room).setDuration(140).start();
                        }
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL: {
                    row.setElevation(0);
                    row.setScaleX(1);
                    row.setScaleY(1);
                    handle = -1;
                    carrying = false;
                    if (shift != 0 && event.getActionMasked() == android.view.MotionEvent.ACTION_UP) move(index, index - shift);
                    else for (int i = 0; i < stack.getChildCount(); i++) stack.getChildAt(i).animate().translationY(0).setDuration(140).start();
                    return true;
                }
                default: return true;
            }
        }
    }

    /** The bin and the handle, drawn as lines like the other small signs. */
    static final class Sign extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private final boolean grip;
        boolean lit;

        Sign(Context context, boolean grip) {
            super(context);
            this.grip = grip;
            setFocusable(true);
            setClickable(true);
        }

        @Override protected void onFocusChanged(boolean gained, int direction, android.graphics.Rect from) {
            super.onFocusChanged(gained, direction, from);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density, x = getWidth() / 2f, y = getHeight() / 2f;
            if (isFocused() || lit) {
                paint.setStyle(lit ? Paint.Style.FILL : Paint.Style.STROKE);
                paint.setStrokeWidth(2 * d);
                paint.setColor(ControlStyle.RED);
                canvas.drawCircle(x, y, 19 * d, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(2 * d);
            paint.setColor(lit ? 0xFFFFFFFF : isPressed() ? ControlStyle.TEXT : ControlStyle.MUTED);
            if (grip) {
                for (int i = -1; i <= 1; i++) canvas.drawLine(x - 9 * d, y + i * 6 * d, x + 9 * d, y + i * 6 * d, paint);
                return;
            }
            canvas.drawLine(x - 8 * d, y - 6 * d, x + 8 * d, y - 6 * d, paint);
            canvas.drawLine(x - 3 * d, y - 9 * d, x + 3 * d, y - 9 * d, paint);
            box.set(x - 6 * d, y - 6 * d, x + 6 * d, y + 9 * d);
            canvas.drawLine(box.left, box.top, box.left + d, box.bottom, paint);
            canvas.drawLine(box.right, box.top, box.right - d, box.bottom, paint);
            canvas.drawLine(box.left + d, box.bottom, box.right - d, box.bottom, paint);
            canvas.drawLine(x - 2 * d, y - 2 * d, x - 2 * d, y + 5 * d, paint);
            canvas.drawLine(x + 2 * d, y - 2 * d, x + 2 * d, y + 5 * d, paint);
        }
    }

    private android.graphics.drawable.Drawable back(int colour) {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setCornerRadius(host.dp(18));
        shape.setColor(colour);
        android.graphics.drawable.GradientDrawable focus = new android.graphics.drawable.GradientDrawable();
        focus.setCornerRadius(host.dp(18));
        focus.setColor(colour);
        focus.setStroke(host.dp(2), ControlStyle.RED);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focus);
        states.addState(new int[] {}, shape);
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(ControlStyle.rippleTint()), states, null);
    }

    /** Saved mixes: tap one to put it on the sticks, its bin deletes it. */
    private void saved() {
        host.sectionLabel(content, "Saved");
        Context context = content.getContext();
        List<LedMix> mixes = RingLights.mixes(host);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setTag(SettingsCards.PLAIN);
        for (int i = 0; i < mixes.size(); i += 2) {
            LinearLayout line = new LinearLayout(context);
            for (int k = i; k < i + 2; k++) {
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, host.dp(52), 1);
                if (k > i) params.leftMargin = host.dp(GAP);
                line.addView(k < mixes.size() ? savedMix(mixes, k) : new View(context), params);
            }
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = host.dp(GAP);
            list.addView(line, params);
        }
        Button blank = button("Start with a blank Lab", () -> load(LedMix.blank()));
        list.addView(blank, new LinearLayout.LayoutParams(-1, host.dp(48)));
        content.addView(list, new LinearLayout.LayoutParams(-1, -2));
        SettingsKit.note(content, "Saved mixes are part of your configuration export (Backup & restore).");
    }

    private View savedMix(List<LedMix> mixes, int index) {
        Context context = content.getContext();
        LedMix one = mixes.get(index);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(host.dp(16), 0, 0, 0);
        boolean shown = one.name.equals(mix.name);
        row.setBackground(back(shown ? ControlStyle.RAISED : ControlStyle.SURFACE));
        row.setFocusable(true);
        row.setClickable(true);
        row.setContentDescription("Load " + one.name);
        row.setOnClickListener(v -> load(LedMix.decode(one.encode())));
        android.widget.TextView name = SettingsKit.label(context, one.name, 14, ControlStyle.TEXT);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        Sign bin = new Sign(context, false);
        bin.setContentDescription("Delete " + one.name);
        bin.setOnClickListener(v -> {
            DashSheet sheet = new DashSheet(host.dialogContext(), "Delete " + one.name + "?");
            sheet.option("Delete", false, true, x -> {
                sheet.dialog.dismiss();
                mixes.remove(index);
                RingLights.saveMixes(host, mixes, 0);
                refresh();
            });
            sheet.option("Cancel", false, true, x -> sheet.dialog.dismiss());
            host.showSheet(sheet, 400);
        });
        row.addView(bin, new LinearLayout.LayoutParams(host.dp(48), -1));
        return row;
    }

    /** The button in the bottom right corner. */
    static Button saveButton(OverlayService host, Context context) {
        Button button = new Button(context);
        button.setText("Save");
        button.setAllCaps(false);
        button.setTextSize(16);
        button.setTypeface(ControlStyle.MEDIUM);
        button.setTextColor(ControlStyle.ON_INVERSE);
        button.setStateListAnimator(null);
        button.setElevation(host.dp(6));
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable(), focus = new android.graphics.drawable.GradientDrawable();
        for (android.graphics.drawable.GradientDrawable each : new android.graphics.drawable.GradientDrawable[] {shape, focus}) { each.setColor(ControlStyle.INVERSE); each.setCornerRadius(host.dp(26)); }
        focus.setStroke(host.dp(3), ControlStyle.RED);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focus);
        states.addState(new int[] {}, shape);
        button.setBackground(states);
        button.setContentDescription("Save this mix");
        button.setOnClickListener(v -> askName(host));
        return button;
    }

    private static void askName(OverlayService host) {
        LedMix mix = RingLights.mix(host);
        List<LedMix> mixes = RingLights.mixes(host);
        DashSheet sheet = new DashSheet(host.dialogContext(), "Name this mix");
        EditText field = new EditText(sheet.context);
        field.setSingleLine(true);
        field.setText(LedMix.UNNAMED.equals(mix.name) ? freeName(mixes) : mix.name);
        field.setSelectAllOnFocus(true);
        field.setTextColor(ControlStyle.TEXT);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(20)});
        sheet.body.addView(field, new LinearLayout.LayoutParams(-1, -2));
        sheet.note("A name you already use is replaced.");
        sheet.option("Save", false, true, v -> {
            mix.name = LedMix.clean(field.getText().toString());
            if (LedMix.UNNAMED.equals(mix.name)) mix.name = freeName(mixes);
            int at = -1;
            for (int i = 0; i < mixes.size(); i++) if (mixes.get(i).name.equals(mix.name)) at = i;
            if (at < 0 && mixes.size() >= LedMix.MOST) { host.message("Up to " + LedMix.MOST + " mixes. Delete one first."); return; }
            sheet.dialog.dismiss();
            LedMix copy = LedMix.decode(mix.encode());
            if (at >= 0) mixes.set(at, copy); else mixes.add(copy);
            RingLights.saveMixes(host, mixes, 0);
            RingLights.saveMix(host, mix);
            host.message("Saved as " + mix.name);
            host.refreshSettingsPage();
            host.refreshDashboard();
        });
        sheet.option("Cancel", false, true, v -> sheet.dialog.dismiss());
        host.showSheet(sheet, 400);
    }

    private static String freeName(List<LedMix> mixes) {
        for (int number = 1; ; number++) {
            String name = "Mix " + number;
            boolean taken = false;
            for (LedMix other : mixes) taken |= other.name.equals(name);
            if (!taken) return name;
        }
    }

    private void askForSound() {
        if (!AudioLevel.permitted(host) && host.deckController() != null && host.deckController().state.bridgeReady)
            host.deckController().helperRequest("grant_access", null, null);
    }

    private void settings(LedLayer layer) {
        host.sectionLabel(content, "Change " + layer.name());
        if (layer.painted()) {
            String[] names = {"Own colour", "Rainbow", "Screen", "Opposite"};
            SettingsKit.choice(content, "Colour from", names, layer.paint, index -> { layer.paint = index; save(true); });
            if (layer.paint == LedLayer.AMBIENT) SettingsKit.note(content, layer.effect == LedLayer.TILT ? "The side you tilt towards takes the colour of the other half of the screen." : "The left stick takes the left half of the screen, the right stick the right half.");
            if (layer.paint == LedLayer.OPPOSITE) SettingsKit.note(content, "Always the opposite of what the layers below show.");
        }
        if (layer.effect == LedLayer.STATIC || layer.painted() && layer.paint == LedLayer.OWN)
            LedSettings.colourPicker(host, content, "Colour", layer.colour, colour -> { layer.colour = colour | 0xFF000000; save(true); });
        switch (layer.effect) {
            case LedLayer.CYCLE:
                LedSettings.colourList(host, content, layer.cycle, colours -> { layer.cycle = colours; save(true); });
                slider("Fade between colours", 0, 100, layer.gradient, value -> layer.gradient = value);
                slider("Spread around the ring", 0, 100, layer.spread, value -> layer.spread = value);
                break;
            case LedLayer.RAINBOW: slider("Spread around the ring", 0, 100, layer.spread, value -> layer.spread = value); break;
            case LedLayer.SCREEN: SettingsKit.note(content, "The left stick takes the left half of the screen, the right stick the right half. Needs system controls. Which screen, and the smoothing, are set at Ambient under LEDs."); break;
            case LedLayer.BATTERY: SettingsKit.note(content, "Green, red when low, orange while charging."); break;
            case LedLayer.TILT: case LedLayer.SPOTLIGHT:
                slider("Tilt width", 0, 100, layer.width, value -> layer.width = value);
                RingSettings.feel(host, content);
                if (layer.effect == LedLayer.SPOTLIGHT) SettingsKit.note(content, "Dims the layers below, except where you tilt.");
                break;
            case LedLayer.MUSIC:
                slider("Reactivity", 0, 100, layer.reactivity, value -> layer.reactivity = value);
                SettingsKit.note(content, AudioLevel.permitted(host) ? "The layers below keep their colours; the music sets their brightness."
                        : "Needs permission to measure the sound level (nothing is recorded or saved). Connect system controls, or allow Microphone for Pocket_Tweak in Android's App info.");
                break;
            default: break;
        }
        if (layer.effect >= LedLayer.CYCLE && layer.effect <= LedLayer.COMET) slider("Speed", 25, 300, layer.speed, value -> layer.speed = value);
        slider(layer.effect == LedLayer.SPOTLIGHT || layer.effect == LedLayer.MUSIC ? "Strength" : "Opacity", 0, 100, layer.opacity, value -> layer.opacity = value);
        SettingsKit.choice(content, "Shows on", SIDES, layer.sides, index -> { layer.sides = index; save(true); });
        if (layer.effect != LedLayer.SPOTLIGHT && layer.effect != LedLayer.MUSIC)
            SettingsKit.choice(content, "Over the layers below", new String[] {"Covers them", "Adds its light"}, layer.add ? 1 : 0, index -> { layer.add = index == 1; save(true); });
        host.settingSwitch(content, "Show this layer", layer.on, on -> { layer.on = on; save(true); });
    }

    private interface Take { void value(int value); }

    private void slider(String title, int min, int max, int current, Take take) {
        SettingsKit.slider(content, title, min, max, current, "%", (value, done) -> { take.value(value); save(false); });
    }

    private Button button(String text, Runnable action) {
        Button button = new Button(content.getContext());
        button.setText(text);
        host.styleSettingsButton(button);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    /** What the sticks show right now, bright enough to see on screen. */
    static final class Preview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ring = new RectF();
        private final int[] places;

        Preview(Context context, int[] places) {
            super(context);
            this.places = places;
            setContentDescription("What the sticks show");
        }

        @Override protected void onDraw(Canvas canvas) {
            int[] colours = RingLights.shown;
            float radius = getHeight() * .36f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(radius * .3f);
            for (int side = 0; side < 2; side++) {
                float cx = getWidth() * (side == 0 ? .3f : .7f), cy = getHeight() / 2f;
                ring.set(cx - radius, cy - radius, cx + radius, cy + radius);
                for (int part = 0; part < 48; part++) {
                    paint.setColor(at(colours, side, part * 7.5f + 3.75f));
                    canvas.drawArc(ring, part * 7.5f, 8f, false, paint);
                }
            }
            postInvalidateDelayed(33);
        }

        /** Between two LEDs their light mixes. */
        private int at(int[] colours, int side, float angle) {
            float r = 0, g = 0, b = 0, sum = 0;
            for (int i = side * 4; i < side * 4 + 4; i++) {
                float away = Math.abs(((angle - places[i]) % 360 + 540) % 360 - 180), near = Math.max(0, 1 - away / 110f);
                near *= near;
                sum += near;
                r += near * LedConfig.red(colours[i]) * LedConfig.red(colours[i]);
                g += near * LedConfig.green(colours[i]) * LedConfig.green(colours[i]);
                b += near * LedConfig.blue(colours[i]) * LedConfig.blue(colours[i]);
            }
            return sum == 0 ? 0xFF000000 : LedConfig.rgb((int) Math.sqrt(r / sum), (int) Math.sqrt(g / sum), (int) Math.sqrt(b / sum));
        }
    }

    /** A layer by itself as a small ring that lives, so the stack can be read at a glance. */
    static final class Chip extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ring = new RectF();
        private final LedMix.Now now = new LedMix.Now();
        private final LedLayer layer;
        private final int[] places;
        private final int side;

        Chip(Context context, LedLayer layer, int[] places) {
            super(context);
            this.places = places;
            this.layer = LedLayer.decode(layer.encode());
            this.layer.on = true;
            this.layer.opacity = 100;
            side = layer.sides == LedLayer.RIGHT ? 1 : 0;
            setAlpha(layer.on ? 1 : .35f);
            now.screen = new int[] {0xFF2080FF, 0xFFFF7020};
            now.battery = 80;
        }

        @Override protected void onDraw(Canvas canvas) {
            now.time = android.os.SystemClock.uptimeMillis() % 1_000_000 / 1000f;
            now.levels = new float[] {LedLayer.pulse(now.time * 2), 0, 0};
            // Layers that only change others are shown on white; tilting slowly goes around.
            int below = layer.effect == LedLayer.SPOTLIGHT || layer.effect == LedLayer.MUSIC ? 0xFFFFFFFF : layer.effect == LedLayer.TILT ? 0xFF303030 : 0xFF000000;
            float x = (float) Math.cos(now.time), y = (float) Math.sin(now.time), radius = getWidth() * .37f, middle = getWidth() / 2f;
            ring.set(middle - radius, middle - radius, middle + radius, middle + radius);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(getWidth() * .2f);
            for (int part = 0; part < 16; part++) {
                int colour = layer.over(below, side, part * 22.5f + 11, x, y, now);
                paint.setColor(LedConfig.rgb(Math.max(34, LedConfig.red(colour)), Math.max(34, LedConfig.green(colour)), Math.max(34, LedConfig.blue(colour))));
                canvas.drawArc(ring, part * 22.5f, 23.5f, false, paint);
            }
            if (layer.animated() || layer.usesTilt()) postInvalidateDelayed(66);
        }
    }
}
