package dev.nova.deck;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The plus button on the dashboard: every widget by group, one tap adds it and another takes it off. */
final class WidgetAdder {
    private WidgetAdder() {}

    static void show(OverlayService host, DeckController controller) {
        DashSheet sheet = new DashSheet(host.dialogContext(), "Add widgets");
        fill(host, controller, sheet, null);
        host.showSheet(sheet, 560);
    }

    /** The widgets by group, in the catalogue's order. */
    static Map<String, List<ControlCatalog.Entry>> groups() {
        Map<String, List<ControlCatalog.Entry>> groups = new LinkedHashMap<>();
        for (ControlCatalog.Entry entry : ControlCatalog.entries()) {
            if (!groups.containsKey(entry.group)) groups.put(entry.group, new ArrayList<>());
            groups.get(entry.group).add(entry);
        }
        return groups;
    }

    private static void fill(OverlayService host, DeckController controller, DashSheet sheet, String focus) {
        // The first child is the title; everything below is drawn again after each tap.
        while (sheet.body.getChildCount() > 1) sheet.body.removeViewAt(1);
        sheet.note("Tap a widget to put it on the dashboard. White ones are already there; tap again to take one off.");
        Set<String> hidden = new LinkedHashSet<>(Arrays.asList(controller.state.hiddenControls.split(",")));
        for (Map.Entry<String, List<ControlCatalog.Entry>> group : groups().entrySet()) {
            sheet.note(group.getKey());
            List<ControlCatalog.Entry> entries = group.getValue();
            for (int start = 0; start < entries.size(); start += 3) {
                List<ControlCatalog.Entry> row = entries.subList(start, Math.min(entries.size(), start + 3));
                String[] labels = new String[row.size()];
                boolean[] shown = new boolean[row.size()];
                for (int i = 0; i < labels.length; i++) {
                    labels[i] = row.get(i).label;
                    shown[i] = !hidden.contains(row.get(i).id);
                }
                sheet.toggles(labels, shown, 3, index -> {
                    String id = row.get(index).id;
                    if (!hidden.remove(id)) hidden.add(id);
                    controller.updateLayout(controller.layoutKey(), controller.state.controlOrder, String.join(",", hidden));
                    fill(host, controller, sheet, row.get(index).label);
                });
            }
        }
        Fonts.apply(sheet.body);
        android.view.View target = focus == null ? null : sheet.body.findViewWithTag(focus);
        if (target != null) target.requestFocus();
    }
}
