package dev.nova.deck;

import android.view.KeyEvent;

/**
 * Routes controller keys to the dashboard while it is open, on either screen: with the dashboard
 * on the top screen the controller still drives it (including its move-back button).
 */
final class DashboardInputPolicy {
    private DashboardInputPolicy(){}
    static boolean route(boolean showing,boolean external,boolean settings,boolean dialog,boolean ime,boolean recording){
        return showing&&!settings&&!dialog&&!ime&&!recording;
    }
    static boolean navigationKey(int key){
        return key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN
            ||key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT
            ||key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_BUTTON_A
            ||key==KeyEvent.KEYCODE_BUTTON_B||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_BACK
            ||key==KeyEvent.KEYCODE_BUTTON_X||key==KeyEvent.KEYCODE_BUTTON_Y;
    }
    /**
     * Stick clicks, Start, Select and Mode do nothing inside the dashboard. Left unhandled, Android
     * turns them into a confirm (or menu) press on whatever has focus, so closing the dashboard
     * with the right stick would also press the focused tile: play/pause on the player. The
     * dashboard, Settings and sheets swallow them instead (except while a shortcut is recorded).
     */
    static boolean strayButton(int key){
        return key==KeyEvent.KEYCODE_BUTTON_THUMBL||key==KeyEvent.KEYCODE_BUTTON_THUMBR
            ||key==KeyEvent.KEYCODE_BUTTON_START||key==KeyEvent.KEYCODE_BUTTON_SELECT
            ||key==KeyEvent.KEYCODE_BUTTON_MODE;
    }
    /** A key Android made up from another unhandled key (see {@link #strayButton}). */
    static boolean fallback(KeyEvent event){return (event.getFlags()&KeyEvent.FLAG_FALLBACK)!=0;}
    /** Up, down, left or right, including the ones Android makes from a stick or a D-pad that reports as an axis. */
    static boolean direction(KeyEvent event){int key=event.getKeyCode();return key>=KeyEvent.KEYCODE_DPAD_UP&&key<=KeyEvent.KEYCODE_DPAD_RIGHT;}
    /** The same press can arrive as a real key and as one made from an axis: only the first one counts. */
    static final class Directions{
        static final long SAME=90;
        private int key;private boolean made;private long at=-SAME;
        boolean repeats(KeyEvent event){return direction(event)&&event.getAction()==KeyEvent.ACTION_DOWN&&repeats(event.getKeyCode(),fallback(event),event.getEventTime());}
        boolean repeats(int code,boolean fromAxis,long time){
            if(code==key&&fromAxis!=made&&time-at<SAME)return true;
            key=code;made=fromAxis;at=time;return false;
        }
    }
    static boolean recordingShortcut(){
        OverlayService overlay=OverlayService.current;
        return overlay!=null&&overlay.inlineShortcutEditor!=null&&overlay.inlineShortcutEditor.isRecording();
    }
}
