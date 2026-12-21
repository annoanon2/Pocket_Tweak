package dev.nova.deck;

/**
 * Picks the stick colours for the Ambient LED effect from a small screen sample: vivid colours
 * win over greys (weighted by saturation and brightness), each half of the screen feeds its own
 * stick, and the result is brightened so the LEDs glow rather than smoulder.
 */
public final class AmbientColour {
    private AmbientColour() {}

    /** {left, right} for an ARGB pixel array of width w and height h. */
    public static int[] pick(int[] pixels, int w, int h) {
        return new int[] {region(pixels, w, h, 0, w / 2), region(pixels, w, h, w - w / 2, w)};
    }

    static int region(int[] pixels, int w, int h, int from, int to) {
        double r = 0, g = 0, b = 0, weight = 0, ar = 0, ag = 0, ab = 0;
        int count = 0;
        for (int y = 0; y < h; y++)
            for (int x = from; x < to; x++) {
                int c = pixels[y * w + x];
                int cr = (c >> 16) & 0xFF, cg = (c >> 8) & 0xFF, cb = c & 0xFF;
                int max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
                ar += cr; ag += cg; ab += cb; count++;
                if (max < 30)
                    continue; // near black says nothing about the scene's colour
                float saturation = max == 0 ? 0 : (max - min) / (float) max;
                float value = max / 255f;
                double wgt = saturation * saturation * value + .002;
                r += cr * wgt; g += cg * wgt; b += cb * wgt; weight += wgt;
            }
        if (count == 0)
            return 0xFF000000;
        int pr, pg, pb;
        if (weight < .05 * count * .01) {
            // A grey scene: show its average brightness as white light.
            pr = (int) (ar / count); pg = (int) (ag / count); pb = (int) (ab / count);
            return boost(pr, pg, pb, false);
        }
        pr = (int) (r / weight); pg = (int) (g / weight); pb = (int) (b / weight);
        return boost(pr, pg, pb, true);
    }

    /**
     * Steady colours for one screen. Instead of re-deciding every frame (which made the sticks
     * blink between a colour and black when the picture was dark or mixed), each stick locks onto
     * one colour area of the picture and keeps it while that area is still on screen. A new colour
     * takes over only when the old one has clearly gone or been outnumbered, and when the screen
     * goes dark the last colour is held for a moment before the stick fades out.
     */
    public static final class Tracker {
        static final int BINS = 24;
        /** Frames (about 50 ms each) a colour is held after the picture goes dark. */
        static final int DARK_HOLD = 24;
        /** The held colour survives while it still has this share of the strongest colour's weight. */
        static final float KEEP_SHARE = .3f;
        /** A new colour also needs to win for this many frames in a row before it takes over. */
        static final int SWITCH_FRAMES = 4;

        private final int[] held = {0xFF000000, 0xFF000000};
        private final int[] heldBin = {-1, -1};
        private final int[] darkFrames = {DARK_HOLD, DARK_HOLD};
        private final int[] challenger = {-1, -1};
        private final int[] challengerFrames = {0, 0};
        private final boolean[] vivid = {false, false};
        private final boolean[] dark = {true, true};

        /** {left, right} for an ARGB pixel array of width w and height h. */
        public int[] pick(int[] pixels, int w, int h) {
            return new int[] {side(0, pixels, w, h, 0, w / 2), side(1, pixels, w, h, w - w / 2, w)};
        }

        /** True when both halves of the last picture had nothing to show (black or nearly). */
        public boolean dark() {
            return dark[0] && dark[1];
        }

        private int side(int s, int[] pixels, int w, int h, int from, int to) {
            float[] binWeight = new float[BINS];
            double[][] binColour = new double[BINS][3];
            double ar = 0, ag = 0, ab = 0, vividWeight = 0;
            int count = 0, lit = 0;
            for (int y = 0; y < h; y++)
                for (int x = from; x < to; x++) {
                    int c = pixels[y * w + x];
                    int cr = (c >> 16) & 0xFF, cg = (c >> 8) & 0xFF, cb = c & 0xFF;
                    int max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
                    ar += cr; ag += cg; ab += cb; count++;
                    if (max < 30)
                        continue;
                    lit++;
                    float saturation = (max - min) / (float) max;
                    if (saturation < .18f)
                        continue;
                    float weight = saturation * saturation * (max / 255f);
                    int bin = hueBin(cr, cg, cb, max, min);
                    binWeight[bin] += weight;
                    binColour[bin][0] += cr * weight; binColour[bin][1] += cg * weight; binColour[bin][2] += cb * weight;
                    vividWeight += weight;
                }
            if (count == 0)
                return held[s];
            // Enough colour to follow? (Hysteresis: easier to stay colourful than to become it.)
            double need = (vivid[s] ? .004 : .012) * count;
            vivid[s] = vividWeight > need;
            boolean nothing = lit < Math.max(1, count / 50);
            dark[s] = nothing;
            if (nothing) {
                // Dark picture: keep the last colour briefly, then go out; never blink.
                if (++darkFrames[s] > DARK_HOLD) {
                    heldBin[s] = -1;
                    held[s] = 0xFF000000;
                }
                return held[s];
            }
            darkFrames[s] = 0;
            if (!vivid[s]) {
                heldBin[s] = -1;
                challenger[s] = -1;
                held[s] = boost((int) (ar / count), (int) (ag / count), (int) (ab / count), false);
                return held[s];
            }
            int best = 0;
            for (int i = 1; i < BINS; i++)
                if (around(binWeight, i) > around(binWeight, best))
                    best = i;
            int keep = heldBin[s];
            if (keep >= 0 && around(binWeight, keep) >= KEEP_SHARE * around(binWeight, best) && around(binWeight, keep) > 0) {
                // The colour we follow is still clearly there: stay on it.
                challenger[s] = -1;
                challengerFrames[s] = 0;
            } else if (keep >= 0 && around(binWeight, keep) > 0) {
                // Outnumbered: switch only if the newcomer keeps winning for a few frames.
                if (challenger[s] == best)
                    challengerFrames[s]++;
                else {
                    challenger[s] = best;
                    challengerFrames[s] = 1;
                }
                if (challengerFrames[s] >= SWITCH_FRAMES) {
                    keep = best;
                    challenger[s] = -1;
                    challengerFrames[s] = 0;
                }
            } else {
                keep = best;
            }
            heldBin[s] = keep;
            double r = 0, g = 0, b = 0, weight = 0;
            for (int d = -1; d <= 1; d++) {
                int i = (keep + d + BINS) % BINS;
                r += binColour[i][0]; g += binColour[i][1]; b += binColour[i][2]; weight += binWeight[i];
            }
            if (weight <= 0)
                return held[s];
            held[s] = boost((int) (r / weight), (int) (g / weight), (int) (b / weight), true);
            return held[s];
        }

        private static float around(float[] weights, int bin) {
            return weights[(bin + BINS - 1) % BINS] * .5f + weights[bin] + weights[(bin + 1) % BINS] * .5f;
        }

        private static int hueBin(int r, int g, int b, int max, int min) {
            float delta = max - min, hue;
            if (max == r)
                hue = ((g - b) / delta + 6) % 6;
            else if (max == g)
                hue = (b - r) / delta + 2;
            else
                hue = (r - g) / delta + 4;
            return Math.min(BINS - 1, (int) (hue / 6f * BINS));
        }
    }

    /** Stretches the colour to full brightness (keeping very dark scenes dim) and adds saturation. */
    static int boost(int r, int g, int b, boolean vivid) {
        int max = Math.max(r, Math.max(g, b));
        if (max < 8)
            return 0xFF000000;
        float level = Math.min(1f, .25f + max / 255f);
        float k = 255f * level / max;
        float rr = r * k, gg = g * k, bb = b * k;
        if (vivid) {
            float mean = (rr + gg + bb) / 3f;
            rr = mean + (rr - mean) * 1.35f; gg = mean + (gg - mean) * 1.35f; bb = mean + (bb - mean) * 1.35f;
        }
        return 0xFF000000 | (clamp(rr) << 16) | (clamp(gg) << 8) | clamp(bb);
    }

    private static int clamp(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}
