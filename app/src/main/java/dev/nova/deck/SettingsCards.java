package dev.nova.deck;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Lays a finished settings page out like the setup list: everything between two section titles goes
 * into one rounded card, with a thin line between its rows and a free column in front for the lights.
 */
final class SettingsCards {
    /** Tags: a section title, an explanation that belongs to the row above, a row with its own light, and views that stay as they are. */
    static final String SECTION = "section", NOTE = "note", SWITCH = "switch", PLAIN = "plain";
    /** A row of options, and a further row of the same options. */
    static final String CHOICE = "choice", MORE = "more";

    private SettingsCards() {}

    static void group(LinearLayout page, int from) {
        List<View> all = new ArrayList<>();
        for (int i = from; i < page.getChildCount(); i++) all.add(page.getChildAt(i));
        List<View> rows = new ArrayList<>();
        boolean afterGrid = false;
        for (int i = 0; i < all.size(); i++) {
            View view = all.get(i);
            int grid = gridRows(all, i);
            if (!loose(view) && grid == 0) {
                rows.add(view);
                continue;
            }
            boolean before = close(page, rows, afterGrid);
            if (view instanceof WidgetSettingsView || view instanceof AppearanceSettingsView || view instanceof AboutDeviceView)
                group((LinearLayout) view, 0);
            if (grid > 0 && before) space(view);
            afterGrid = grid > 0;
            i += Math.max(0, grid - 1);
        }
        close(page, rows, afterGrid);
    }

    /** Puts the collected rows into one card. Bare explanations, and buttons under a grid, stay on the background. */
    private static boolean close(LinearLayout page, List<View> rows, boolean afterGrid) {
        if (rows.isEmpty()) return false;
        boolean bare = true;
        for (View view : rows) bare &= NOTE.equals(view.getTag()) || afterGrid && button(view);
        if (bare) {
            rows.clear();
            return false;
        }
        LinearLayout card = card(page.getContext());
        page.addView(card, page.indexOfChild(rows.get(0)), new LinearLayout.LayoutParams(-1, -2));
        if (afterGrid) space(card);
        for (View view : rows) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
            page.removeView(view);
            if (card.getChildCount() > 0 && !attached(card.getChildAt(card.getChildCount() - 1), view, card.getChildCount() == 1)) line(card);
            if (!SWITCH.equals(view.getTag())) params.leftMargin += SettingsKit.dp(page.getContext(), LampStrip.COLUMN_DP);
            card.addView(view, params);
        }
        rows.clear();
        return true;
    }

    private static void space(View view) {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
        params.topMargin += SettingsKit.dp(view.getContext(), 10);
        view.setLayoutParams(params);
    }

    /**
     * How many of the views from here on form one grid, or 0: the themes, a choice that needs more
     * than one row of options, or several rows of buttons. A grid's boxes stand on the black
     * background by themselves, without a card around all of them.
     */
    private static int gridRows(List<View> all, int from) {
        View first = all.get(from);
        if (first instanceof GridLayout) return 1;
        int end = from + 1;
        if (CHOICE.equals(first.getTag()) || MORE.equals(first.getTag()))
            while (end < all.size() && MORE.equals(all.get(end).getTag())) end++;
        else if (buttonRow(first))
            while (end < all.size() && buttonRow(all.get(end))) end++;
        return end - from > 1 ? end - from : 0;
    }

    private static boolean buttonRow(View view) {
        return view instanceof LinearLayout && button(view) && !MORE.equals(view.getTag()) && !CHOICE.equals(view.getTag());
    }

    /** Explanations and buttons belong to what is above them, and an opening explanation to what follows. */
    private static boolean attached(View above, View view, boolean aboveIsFirst) {
        return NOTE.equals(view.getTag()) || MORE.equals(view.getTag()) || button(view) || aboveIsFirst && NOTE.equals(above.getTag());
    }

    /** A button, or a row of nothing but buttons. */
    private static boolean button(View view) {
        if (view instanceof Button && !(view instanceof CompoundButton)) return true;
        if (!(view instanceof LinearLayout) || ((LinearLayout) view).getChildCount() == 0) return false;
        for (int i = 0; i < ((LinearLayout) view).getChildCount(); i++) if (!button(((LinearLayout) view).getChildAt(i))) return false;
        return true;
    }

    private static boolean loose(View view) {
        return SECTION.equals(view.getTag()) || PLAIN.equals(view.getTag()) || view instanceof WidgetSettingsView || view instanceof AppearanceSettingsView
                || view instanceof AboutDeviceView || view instanceof ShortcutSettingsView || view instanceof ControllerTestView;
    }

    static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(0, SettingsKit.dp(context, 8), SettingsKit.dp(context, 16), SettingsKit.dp(context, 8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ThemePalette.blend(ControlStyle.BACKGROUND, ControlStyle.SURFACE, .75f));
        shape.setCornerRadius(SettingsKit.dp(context, 20));
        card.setBackground(shape);
        letGlowOut(card);
        return card;
    }

    static void line(LinearLayout card) {
        View line = new View(card.getContext());
        line.setBackgroundColor(ControlStyle.DIVIDER);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Math.max(1, SettingsKit.dp(card.getContext(), 1)));
        params.rightMargin = -SettingsKit.dp(card.getContext(), 16);
        card.addView(line, params);
    }

    static void letGlowOut(ViewGroup row) {
        row.setClipChildren(false);
        row.setClipToPadding(false);
    }
}
