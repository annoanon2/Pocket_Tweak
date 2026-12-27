package dev.nova.deck;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Dashboard layouts the user saved under their own names (Settings → Dashboard → Layouts). */
final class SavedLayouts {
    private static final String KEY = "savedLayouts";

    static final class Layout {
        final String name, order, hidden, sizes, cells;

        Layout(String name, String order, String hidden, String sizes) { this(name, order, hidden, sizes, ""); }

        Layout(String name, String order, String hidden, String sizes, String cells) {
            this.name = name;
            this.order = order == null ? "" : order;
            this.hidden = hidden == null ? "" : hidden;
            this.sizes = sizes == null ? "" : sizes;
            this.cells = cells == null ? "" : cells;
        }

        String[] layout() {
            return new String[] {order, hidden, sizes, cells};
        }
    }

    private SavedLayouts() {}

    static List<Layout> all(Context context) {
        return parse(context.getSharedPreferences("ui", Context.MODE_PRIVATE).getString(KEY, "[]"));
    }

    static List<Layout> parse(String raw) {
        List<Layout> result = new ArrayList<>();
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                String name = item.optString("name").trim();
                if (!name.isEmpty())
                    result.add(new Layout(name, item.optString("order"), item.optString("hidden"), item.optString("sizes"), item.optString("cells")));
            }
        } catch (Exception broken) {
            // nothing saved yet, or unreadable
        }
        return result;
    }

    static String serialize(List<Layout> layouts) {
        JSONArray array = new JSONArray();
        try {
            for (Layout layout : layouts)
                array.put(new JSONObject().put("name", layout.name).put("order", layout.order)
                        .put("hidden", layout.hidden).put("sizes", layout.sizes).put("cells", layout.cells));
        } catch (Exception ignored) {
            // JSON keys are fixed
        }
        return array.toString();
    }

    /** Saves under a name, replacing a layout already saved under it. */
    static void save(Context context, Layout layout) {
        List<Layout> layouts = all(context);
        layouts.removeIf(existing -> existing.name.equalsIgnoreCase(layout.name));
        layouts.add(layout);
        context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString(KEY, serialize(layouts)).apply();
    }

    static void remove(Context context, String name) {
        List<Layout> layouts = all(context);
        layouts.removeIf(existing -> existing.name.equals(name));
        context.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString(KEY, serialize(layouts)).apply();
    }
}
