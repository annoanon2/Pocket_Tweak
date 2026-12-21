package dev.nova.deck;

/**
 * Hold a widget to size it: every widget has a Small and a Large type, each with a little room
 * to make it narrower, wider, shorter or taller. Widths are sixths of a row (1–6), heights rows.
 */
final class WidgetSizes {
    static final class Spec {
        final int width, height, minWidth, maxWidth, minHeight, maxHeight;

        Spec(int width, int height, int minWidth, int maxWidth, int minHeight, int maxHeight) {
            this.width = width;
            this.height = height;
            this.minWidth = minWidth;
            this.maxWidth = maxWidth;
            this.minHeight = minHeight;
            this.maxHeight = maxHeight;
        }

        boolean fits(int w, int h) {
            return w >= minWidth && w <= maxWidth && h >= minHeight && h <= maxHeight;
        }

        int clampWidth(int w) {
            return Math.max(minWidth, Math.min(maxWidth, w));
        }

        int clampHeight(int h) {
            return Math.max(minHeight, Math.min(maxHeight, h));
        }
    }

    private WidgetSizes() {}

    static Spec of(String id, boolean large) {
        if (HomeWidgets.PLAYER.equals(id) || HomeWidgets.MEDIA.equals(id))
            return large ? new Spec(4, 2, 4, 6, 2, 3) : new Spec(3, 1, 3, 6, 1, 1);
        if ("performance".equals(id))
            return large ? new Spec(6, 1, 4, 6, 1, 2) : new Spec(3, 1, 2, 4, 1, 1);
        if (ControlCatalog.isApp(id))
            return large ? new Spec(2, 2, 2, 4, 1, 2) : new Spec(1, 1, 1, 2, 1, 1);
        // Clock, weather, LEDs, mixer, toggles and shortcuts.
        return large ? new Spec(3, 2, 3, 6, 2, 3) : new Spec(2, 1, 1, 3, 1, 1);
    }

    /** Which type a size belongs to; sizes outside both go to the nearer one. */
    static boolean isLarge(String id, int width, int height) {
        Spec small = of(id, false), large = of(id, true);
        if (small.fits(width, height))
            return false;
        if (large.fits(width, height))
            return true;
        return height > small.maxHeight || width > small.maxWidth;
    }

    /** One step of fine-tuning inside the type's range; null when it's already at the edge. */
    static int[] nudge(String id, boolean large, int width, int height, int dWidth, int dHeight) {
        Spec spec = of(id, large);
        int w = spec.clampWidth(width), h = spec.clampHeight(height);
        int nextW = spec.clampWidth(w + dWidth), nextH = spec.clampHeight(h + dHeight);
        if (nextW == width && nextH == height)
            return null;
        return new int[] {nextW, nextH};
    }

    /** "Half a row · 2 rows" */
    static String describe(int width, int height) {
        String[] widths = {"", "A sixth of a row", "A third of a row", "Half a row", "Two thirds of a row",
                "Five sixths of a row", "A full row"};
        return widths[Math.max(1, Math.min(6, width))] + " · " + height + (height == 1 ? " row" : " rows");
    }
}
