package dev.nova.deck;

/**
 * The "Album Art" theme: its colours come from the cover in the media player. A dark, tinted
 * background and cards from the cover's main colour, and its most vivid colour for switched-on
 * tiles and sliders, so the dashboard changes with every song.
 */
final class AlbumTheme {
    static final String ID = "album";
    /** Set by the dashboard service: re-applies the theme when the cover's colours change. */
    static volatile Runnable onColoursChanged;

    private static volatile ThemePalette current;
    private static Object lastArt;
    private static int[] lastColours;

    private AlbumTheme() {}

    /** The palette to use right now (the plain Album Art colours until a cover is playing). */
    static ThemePalette current() {
        ThemePalette palette = current;
        if (palette != null)
            return palette;
        ThemePalette fallback = ThemePalette.builtIn(ID);
        return fallback != null ? fallback : ThemePalette.NOTHING;
    }

    /** Called whenever the player's cover may have changed (same bitmap → nothing to do). */
    static void artChanged(android.graphics.Bitmap art) {
        if (art == lastArt)
            return;
        lastArt = art;
        int[] colours = null;
        if (art != null && !art.isRecycled())
            try {
                android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(art, 32, 32, true);
                int[] pixels = new int[32 * 32];
                small.getPixels(pixels, 0, 32, 0, 0, 32, 32);
                if (small != art)
                    small.recycle();
                colours = colours(pixels);
            } catch (RuntimeException unreadable) {
                colours = null;
            }
        if (java.util.Arrays.equals(colours, lastColours))
            return;
        lastColours = colours;
        ThemePalette fallback = ThemePalette.builtIn(ID);
        current = colours == null || fallback == null ? null
                : ThemePalette.derive(ID, fallback.name, true, colours[0], colours[1], colours[2], colours[3], colours[4]);
        Runnable listener = onColoursChanged;
        if (listener != null)
            listener.run();
    }

    /**
     * {background, cards, text, active, accent} from a cover's pixels. Pixels are sorted into
     * hue buckets (greys in their own); the fullest bucket gives the tint, the most vivid one the
     * active colour, and a second vivid hue (or the opposite hue) the accent.
     */
    static int[] colours(int[] pixels) {
        final int buckets = 36;
        int[] count = new int[buckets + 1];
        double[] sumR = new double[buckets + 1], sumG = new double[buckets + 1], sumB = new double[buckets + 1];
        double[] sumS = new double[buckets + 1], sumV = new double[buckets + 1];
        int used = 0;
        for (int pixel : pixels) {
            if ((pixel >>> 24) < 128)
                continue;
            float[] hsv = hsv(pixel);
            int bucket = hsv[1] < .16f || hsv[2] < .12f ? buckets : Math.min(buckets - 1, (int) (hsv[0] / 10f));
            count[bucket]++;
            sumR[bucket] += (pixel >> 16) & 0xff;
            sumG[bucket] += (pixel >> 8) & 0xff;
            sumB[bucket] += pixel & 0xff;
            sumS[bucket] += hsv[1];
            sumV[bucket] += hsv[2];
            used++;
        }
        if (used == 0)
            return null;
        // Neighbouring hue buckets count together so a gradient isn't split three ways.
        int dominant = -1, vivid = -1;
        double dominantScore = 0, vividScore = 0;
        for (int b = 0; b < buckets; b++) {
            int near = count[b] + (count[(b + 1) % buckets] + count[(b + buckets - 1) % buckets]) / 2;
            if (near > dominantScore) {
                dominantScore = near;
                dominant = b;
            }
            if (count[b] == 0)
                continue;
            double s = sumS[b] / count[b], v = sumV[b] / count[b];
            double score = Math.sqrt(near) * s * s * v;
            if (s > .28 && v > .3 && score > vividScore) {
                vividScore = score;
                vivid = b;
            }
        }
        boolean grey = dominant < 0 || count[buckets] > used * .6;
        float tintHue = grey ? (vivid >= 0 ? hue(vivid, sumR, sumG, sumB, count) : 240f) : hue(dominant, sumR, sumG, sumB, count);
        float tintSat = grey ? .14f : Math.min(.42f, (float) (sumS[dominant] / Math.max(1, count[dominant])));
        float activeHue = vivid >= 0 ? hue(vivid, sumR, sumG, sumB, count) : tintHue;
        float activeSat = vivid >= 0 ? Math.max(.5f, (float) (sumS[vivid] / count[vivid])) : .12f;
        float activeVal = vivid >= 0 ? Math.max(.82f, (float) (sumV[vivid] / count[vivid])) : .92f;
        // Accent: another vivid hue at least 45° away, else the opposite of the active colour.
        float accentHue = (activeHue + 180f) % 360f, accentSat = Math.max(.55f, activeSat);
        double accentScore = 0;
        for (int b = 0; b < buckets; b++) {
            if (count[b] == 0 || b == vivid)
                continue;
            float h = hue(b, sumR, sumG, sumB, count);
            float distance = Math.abs(h - activeHue);
            distance = Math.min(distance, 360f - distance);
            double s = sumS[b] / count[b], v = sumV[b] / count[b];
            double score = Math.sqrt(count[b]) * s * v;
            if (distance >= 45f && s > .3 && v > .3 && score > accentScore) {
                accentScore = score;
                accentHue = h;
                accentSat = Math.max(.55f, (float) s);
            }
        }
        int background = rgb(tintHue, tintSat, .075f);
        int cards = rgb(tintHue, Math.min(.38f, tintSat + .04f), .17f);
        int text = rgb(tintHue, .06f, .97f);
        int active = rgb(activeHue, Math.min(1f, activeSat), Math.min(1f, activeVal));
        int accent = rgb(accentHue, Math.min(1f, accentSat), .95f);
        return new int[] {background, cards, text, active, accent};
    }

    private static float hue(int bucket, double[] r, double[] g, double[] b, int[] count) {
        int n = Math.max(1, count[bucket]);
        int colour = 0xff000000 | ((int) (r[bucket] / n) << 16) | ((int) (g[bucket] / n) << 8) | (int) (b[bucket] / n);
        return hsv(colour)[0];
    }

    static float[] hsv(int colour) {
        float r = ((colour >> 16) & 0xff) / 255f, g = ((colour >> 8) & 0xff) / 255f, b = (colour & 0xff) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), delta = max - min;
        float h;
        if (delta == 0)
            h = 0;
        else if (max == r)
            h = 60f * (((g - b) / delta) % 6f);
        else if (max == g)
            h = 60f * ((b - r) / delta + 2f);
        else
            h = 60f * ((r - g) / delta + 4f);
        if (h < 0)
            h += 360f;
        return new float[] {h, max == 0 ? 0 : delta / max, max};
    }

    static int rgb(float h, float s, float v) {
        float c = v * s, x = c * (1 - Math.abs((h / 60f) % 2 - 1)), m = v - c;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return 0xff000000 | (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
    }
}
