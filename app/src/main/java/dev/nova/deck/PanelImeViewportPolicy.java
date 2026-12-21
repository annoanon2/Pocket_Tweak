package dev.nova.deck;

/** Keeps an IME-covered overlay transparent and non-touchable without resizing its window. */
final class PanelImeViewportPolicy {
    private PanelImeViewportPolicy() { }

    static float panelAlpha(boolean imeVisible) {
        return imeVisible ? 0f : 1f;
    }

    /**
     * Another app's keyboard hides the panel; a keyboard opened for PocketTweak's own Settings
     * fields (weather town, profile name) must leave the panel visible and touchable.
     */
    static boolean hidePanel(boolean imeVisible, boolean settingsOpen) {
        return imeVisible && !settingsOpen;
    }

    static boolean showHandle(boolean enabled, boolean panelOpen, boolean shadeOpen, boolean imeVisible) {
        return enabled && !panelOpen && !shadeOpen && !imeVisible;
    }
}
