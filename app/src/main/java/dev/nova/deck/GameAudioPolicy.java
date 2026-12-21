package dev.nova.deck;

/**
 * Which screens' apps go quiet while the dashboard is open.
 *
 * Covered screens are the one showing the dashboard, plus the top screen while the dual-screen
 * animation plays there. With "keep audio when the game is still visible" on, an app keeps its
 * sound if any screen it appears on stays uncovered (a 3DS game with the dashboard only on the
 * bottom screen keeps playing). With it off, every foreground app is muted.
 */
final class GameAudioPolicy {
    private GameAudioPolicy(){}

    /** Returns {mainLevel, upperLevel}, each 0 (muted) or 1 (normal). */
    static float[] levels(boolean muteEnabled,boolean keepWhenVisible,boolean dashboardOnTop,
            boolean animationCoversTop,String mainPackage,String upperPackage){
        if(!muteEnabled)return new float[]{1f,1f};
        if(!keepWhenVisible)return new float[]{0f,0f};
        boolean mainCovered=!dashboardOnTop;
        boolean upperCovered=dashboardOnTop||animationCoversTop;
        String main=mainPackage==null?"":mainPackage,upper=upperPackage==null?"":upperPackage;
        boolean shared=!main.isEmpty()&&main.equals(upper);
        boolean mainAppVisible=!mainCovered||shared&&!upperCovered;
        boolean upperAppVisible=!upperCovered||shared&&!mainCovered;
        return new float[]{mainAppVisible?1f:0f,upperAppVisible?1f:0f};
    }
}
