package dev.nova.deck;

/**
 * Where the pairing keypad opens over Android's Wireless debugging page: right of centre and
 * vertically centred, so the list's labels on the left and its switches on the right stay
 * visible while the user scrolls. A position the user dragged it to is remembered as fractions
 * of the screen.
 */
final class PairingPanelPlacement {
    /** Horizontal centre of the keypad as a fraction of the screen width. */
    static final float CENTRE_X = .61f;

    private PairingPanelPlacement() {}

    static int[] position(int screenWidth, int screenHeight, int panelWidth, int panelHeight,
            float savedX, float savedY) {
        int maxX = Math.max(0, screenWidth - panelWidth), maxY = Math.max(0, screenHeight - panelHeight);
        int x, y;
        if (savedX >= 0 && savedX <= 1 && savedY >= 0 && savedY <= 1) {
            x = Math.round(savedX * maxX);
            y = Math.round(savedY * maxY);
        } else {
            x = Math.round(screenWidth * CENTRE_X - panelWidth / 2f);
            y = Math.round((screenHeight - panelHeight) / 2f);
        }
        return new int[] {clamp(x, maxX), clamp(y, maxY)};
    }

    /** {x, y} as fractions of the free space, for saving; -1 when there is no room to move. */
    static float[] fractions(int x, int y, int screenWidth, int screenHeight, int panelWidth, int panelHeight) {
        int maxX = screenWidth - panelWidth, maxY = screenHeight - panelHeight;
        return new float[] {maxX > 0 ? clamp(x, maxX) / (float) maxX : -1, maxY > 0 ? clamp(y, maxY) / (float) maxY : -1};
    }

    private static int clamp(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }
}
