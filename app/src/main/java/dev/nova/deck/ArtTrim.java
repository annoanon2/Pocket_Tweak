package dev.nova.deck;

import android.graphics.Bitmap;

/**
 * Cuts uniform bars (letterboxing) off cover art, e.g. a 16:9 video thumbnail padded to a square
 * with black. The cover is then centre-cropped by whoever draws it.
 */
final class ArtTrim {
    private ArtTrim() {}

    static Bitmap trim(Bitmap art) {
        try {
            int w = art.getWidth(), h = art.getHeight();
            if (w < 16 || h < 16)
                return art;
            int top = 0, bottom = h - 1, left = 0, right = w - 1;
            int edge = art.getPixel(w / 2, 0);
            while (top < h / 3 && rowUniform(art, top, edge)) top++;
            edge = art.getPixel(w / 2, h - 1);
            while (bottom > h * 2 / 3 && rowUniform(art, bottom, edge)) bottom--;
            edge = art.getPixel(0, h / 2);
            while (left < w / 3 && columnUniform(art, left, edge)) left++;
            edge = art.getPixel(w - 1, h / 2);
            while (right > w * 2 / 3 && columnUniform(art, right, edge)) right--;
            int cw = right - left + 1, ch = bottom - top + 1;
            // Only trim real bars (at least 4 % of a side), never the picture itself.
            if (cw >= w * .96f && ch >= h * .96f)
                return art;
            return Bitmap.createBitmap(art, left, top, cw, ch);
        } catch (RuntimeException unreadable) {
            return art;
        }
    }

    static boolean rowUniform(Bitmap art, int y, int reference) {
        int w = art.getWidth();
        for (int i = 0; i < 24; i++)
            if (!close(art.getPixel(i * (w - 1) / 23, y), reference))
                return false;
        return true;
    }

    static boolean columnUniform(Bitmap art, int x, int reference) {
        int h = art.getHeight();
        for (int i = 0; i < 24; i++)
            if (!close(art.getPixel(x, i * (h - 1) / 23), reference))
                return false;
        return true;
    }

    /** Same colour within a little compression noise. */
    static boolean close(int a, int b) {
        return Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)) < 18 && Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)) < 18
                && Math.abs((a & 255) - (b & 255)) < 18;
    }
}
