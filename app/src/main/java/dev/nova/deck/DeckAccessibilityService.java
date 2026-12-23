package dev.nova.deck;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.KeyEvent;
import android.os.Handler;
import android.os.SystemClock;
import android.os.Looper;

/** Trusted local overlay and explicitly configured key shortcuts; no screen content retrieval. */
public final class DeckAccessibilityService extends AccessibilityService {
    static DeckAccessibilityService connected;
    interface Recorder{void event(KeyEvent event);}
    Recorder recorder;
    private volatile Recorder wizardRecorder;
    private volatile MainActivity wizardRecordingActivity;
    private PairingCodePanel pairingPanel;
    private WindowManager pairingWindows;
    private WindowManager.LayoutParams pairingParams;
    private final Handler pairingHandler=new Handler(Looper.getMainLooper());
    private final Runnable expirePairingPanel=()->dismissPairingPanel();
    private Runnable successDismissPairingPanel;
    private long pairingPanelSession;
    boolean nativeGamepad;
    int navigationEvents;
    private final java.util.Set<Integer> dashboardKeys=new java.util.HashSet<>();
    private ShortcutMatcher shortcuts=new ShortcutMatcher("");
    void reloadShortcuts(){android.content.SharedPreferences prefs=getSharedPreferences("ui",MODE_PRIVATE);shortcuts=new ShortcutMatcher(prefs.getString("shortcuts",""),Hotkeys.merged(prefs));}
    static boolean beginWizardRecording(MainActivity activity,Recorder callback){
        DeckAccessibilityService service=connected;
        if(service==null||activity==null||callback==null||!activity.isSetupRecordingForeground())return false;
        service.wizardRecordingActivity=activity;service.wizardRecorder=callback;return true;
    }
    static void endWizardRecording(MainActivity activity,Recorder callback){
        DeckAccessibilityService service=connected;
        if(service!=null&&service.wizardRecordingActivity==activity&&service.wizardRecorder==callback){service.wizardRecorder=null;service.wizardRecordingActivity=null;}
    }
    private boolean dispatchWizardRecorder(KeyEvent event){
        Recorder target=wizardRecorder;MainActivity owner=wizardRecordingActivity;
        if(target==null)return false;
        if(owner==null||!owner.isSetupRecordingForeground()){wizardRecorder=null;wizardRecordingActivity=null;return false;}
        int code=event.getKeyCode();
        if(code==KeyEvent.KEYCODE_HOME||code==KeyEvent.KEYCODE_POWER||code==KeyEvent.KEYCODE_UNKNOWN)return false;
        target.event(event);return true;
    }
    void onWizardGamepadEvent(int keyCode,int action){
        if(action!=KeyEvent.ACTION_DOWN&&action!=KeyEvent.ACTION_UP)return;
        dispatchWizardRecorder(new KeyEvent(action,keyCode));
    }
    boolean showPairingPanel(){
        if(android.os.Looper.myLooper()!=android.os.Looper.getMainLooper())return false;
        return showPairingPanelMain();
    }
    private boolean showPairingPanelMain(){
        if(!SetupReadiness.isAccessibilityServiceEnabled(this)||connected!=this)return false;
        try{
            if(pairingPanel!=null&&pairingPanel.isAttachedToWindow())return true;
            android.view.Display main=((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplay(0);
            if(main==null)return false;
            Context windowContext=createWindowContext(main,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,null);
            pairingWindows=(WindowManager)windowContext.getSystemService(WINDOW_SERVICE);
            if(pairingWindows==null)return false;
            float density=windowContext.getResources().getDisplayMetrics().density;
            int width=Math.min(Math.round(310*density),Math.round(pairingWindows.getMaximumWindowMetrics().getBounds().width()-16*density));
            final long session=++pairingPanelSession;
            pairingPanel=new PairingCodePanel(windowContext,new PairingCodePanel.Host(){
                @Override public void submit(String reply){BridgeActivationService.submitPanelPairing(DeckAccessibilityService.this,reply,session);}
                @Override public void cancel(){dismissPairingPanel();}
                @Override public void dragBy(float dx,float dy){movePairingPanel(dx,dy);}
            });
            pairingParams=new WindowManager.LayoutParams(width,WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            // Right of centre and vertically centred (or where the user last dragged it), so the
            // Wireless debugging list stays readable on the left and its switches on the right.
            Rect screen=pairingWindows.getMaximumWindowMetrics().getBounds();
            pairingPanel.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(screen.height(),android.view.View.MeasureSpec.AT_MOST));
            android.content.SharedPreferences placement=getSharedPreferences("ui",MODE_PRIVATE);
            int[] at=PairingPanelPlacement.position(screen.width(),screen.height(),width,pairingPanel.getMeasuredHeight(),
                placement.getFloat("pairingPanelX",-1),placement.getFloat("pairingPanelY",-1));
            pairingParams.gravity=Gravity.TOP|Gravity.LEFT;pairingParams.x=at[0];pairingParams.y=at[1];pairingPanelMoved=false;
            pairingParams.setTitle("DuoDash pairing keypad");
            pairingWindows.addView(pairingPanel,pairingParams);MirrorExclusion.apply(pairingPanel);
            pairingHandler.removeCallbacks(expirePairingPanel);pairingHandler.postDelayed(expirePairingPanel,5*60_000L);
            return true;
        }catch(Exception error){dismissPairingPanel();return false;}
    }
    private void movePairingPanel(float dx,float dy){
        if(pairingPanel==null||pairingWindows==null||pairingParams==null)return;
        try{
            Rect bounds=pairingWindows.getMaximumWindowMetrics().getBounds();
            int maxX=Math.max(0,bounds.width()-pairingPanel.getWidth()),maxY=Math.max(0,bounds.height()-pairingPanel.getHeight());
            pairingParams.x=Math.max(0,Math.min(maxX,pairingParams.x+Math.round(dx)));
            pairingParams.y=Math.max(0,Math.min(maxY,pairingParams.y+Math.round(dy)));
            pairingWindows.updateViewLayout(pairingPanel,pairingParams);
            pairingPanelMoved=true;
        }catch(Exception ignored){}
    }
    private boolean pairingPanelMoved;
    /** Remembers a dragged keypad's place (as fractions of the screen) for next time. */
    private void savePairingPanelPosition(){
        if(!pairingPanelMoved||pairingPanel==null||pairingWindows==null||pairingParams==null)return;
        try{
            Rect bounds=pairingWindows.getMaximumWindowMetrics().getBounds();
            float[] saved=PairingPanelPlacement.fractions(pairingParams.x,pairingParams.y,bounds.width(),bounds.height(),pairingPanel.getWidth(),pairingPanel.getHeight());
            getSharedPreferences("ui",MODE_PRIVATE).edit().putFloat("pairingPanelX",saved[0]).putFloat("pairingPanelY",saved[1]).apply();
        }catch(Exception ignored){}
        pairingPanelMoved=false;
    }
    void pairingPanelResult(long session,boolean success,String detail){
        if(pairingPanel==null||session!=pairingPanelSession)return;
        pairingPanel.showResult(success,detail);
        if(success){
            if(successDismissPairingPanel!=null)pairingHandler.removeCallbacks(successDismissPairingPanel);
            successDismissPairingPanel=()->{if(session==pairingPanelSession)dismissPairingPanel();};
            pairingHandler.postDelayed(successDismissPairingPanel,1200);
        }
    }
    void pairingPanelConnected(){
        if(pairingPanel!=null)pairingPanelResult(pairingPanelSession,true,"System controls connected.");
    }
    void dismissPairingPanel(){
        pairingHandler.removeCallbacks(expirePairingPanel);
        if(successDismissPairingPanel!=null){pairingHandler.removeCallbacks(successDismissPairingPanel);successDismissPairingPanel=null;}
        pairingPanelSession++;
        savePairingPanelPosition();
        if(pairingPanel!=null){pairingPanel.clearSensitive();try{if(pairingWindows!=null)pairingWindows.removeView(pairingPanel);}catch(Exception ignored){}pairingPanel=null;}
        pairingParams=null;pairingWindows=null;
    }
    @Override protected void onServiceConnected(){
        EqKeepAlive.start(this);
        super.onServiceConnected();connected=this;ThemeStore.applySaved(this);
        reloadShortcuts();
        if(OverlayService.current!=null)OverlayService.current.reconnectWindows();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        boolean debuggable=(getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0;
        boolean systemUiWindow=SystemUiShadePolicy.shouldProbe(event.getPackageName(),event.getEventType());
        if(debuggable&&systemUiWindow){
            // Window metadata only; do not log text, descriptions, or node contents.
            android.util.Log.i("NovaDeckA11yProbe","window_state pkg=com.android.systemui class="
                +event.getClassName()+" id="+event.getWindowId()+" changes="+event.getContentChangeTypes()
                +" fullscreen="+event.isFullScreen());
        }
        // Event content is never read; only focused SystemUI events request a shade check.
        if(OverlayService.current!=null){
            OverlayService.current.windowChanged();
            OverlayService.current.accessibilityWindowPackage(event.getPackageName());
            if(systemUiWindow)OverlayService.current.systemUiWindowStateChanged(event.getClassName());
            else OverlayService.current.otherWindowStateChanged();
        }
    }
    @Override public void onInterrupt(){ }
    // Hotkeys: while a dashboard shortcut chord is held, the shield owns the controller.
    private final java.util.Set<Integer> heldKeys=new java.util.HashSet<>();
    private HotkeyShield shield;private java.util.Set<Integer> shieldChord;private long shieldShownAt;
    private void trackHotkeys(KeyEvent event){
        int code=event.getKeyCode();
        if(event.getAction()==KeyEvent.ACTION_DOWN)heldKeys.add(code);else if(event.getAction()==KeyEvent.ACTION_UP)heldKeys.remove(code);
        if(shield==null)shield=new HotkeyShield(this);
        if(shield.showing()){
            boolean stale=SystemClock.uptimeMillis()-shieldShownAt>15000;
            if(stale||event.getAction()==KeyEvent.ACTION_UP&&shieldChord!=null&&shieldChord.contains(code)){
                shieldChord=null;
                // A hotkey was used: the shortcut's own release must not open the dashboard.
                if(shield.hide())OverlayService.suppressToggle(2500);
            }
            return;
        }
        if(event.getAction()!=KeyEvent.ACTION_DOWN||event.getRepeatCount()>0)return;
        android.content.SharedPreferences prefs=getSharedPreferences("ui",MODE_PRIVATE);
        if(!Hotkeys.enabled(prefs)||OverlayService.current==null)return;
        for(String chord:ShortcutMatcher.normalize(prefs.getString("shortcuts","")).split(";")){
            if(chord.isEmpty())continue;
            java.util.Set<Integer> keys=new java.util.HashSet<>();
            for(String key:chord.split(","))try{keys.add(Integer.parseInt(key));}catch(NumberFormatException ignored){}
            if(!keys.isEmpty()&&keys.contains(code)&&heldKeys.containsAll(keys)){shieldChord=keys;shieldShownAt=SystemClock.uptimeMillis();shield.show();return;}
        }
    }
    @Override protected boolean onKeyEvent(KeyEvent event){
        // Burn-in screensaver: the press that wakes it stays with it.
        if(BurnInGuard.consumeKey(event))return true;
        int code=event.getKeyCode();
        // Settings → Controller test: every button goes to the test while it runs.
        if(ControllerTestView.key(event))return true;
        if(recorder==null&&SetupReadiness.hasCompletedSetup(this)){
            trackHotkeys(event);
            if(shield!=null&&shield.key(event))return true;
        }
        if(DashboardInputPolicy.navigationKey(code))navigationEvents++;
        if(dispatchWizardRecorder(event))return true;
        if(!SetupReadiness.hasCompletedSetup(this))return false;
        android.view.InputDevice source=event.getDevice();
        boolean nativeSource=nativeGamepad&&source!=null&&"Retroid Pocket Controller".equals(source.getName());
        if(!nativeSource&&recorder!=null&&code!=KeyEvent.KEYCODE_HOME&&code!=KeyEvent.KEYCODE_POWER&&code!=KeyEvent.KEYCODE_UNKNOWN){recorder.event(event);return true;}
        // The native monitor owns internal-controller shortcuts. Other controllers
        // must match their configured shortcut before A/B or D-pad navigation.
        if(!nativeSource){
            OverlayService overlayForCapture=OverlayService.current;
            boolean editingWithoutRecorder=recorder==null&&overlayForCapture!=null&&overlayForCapture.inlineShortcutEditor!=null&&overlayForCapture.inlineShortcutEditor.isRecording();
            if(!editingWithoutRecorder){
                ShortcutMatcher.Result result=shortcuts.event(code,event.getAction()==KeyEvent.ACTION_DOWN,event.getRepeatCount()>0);
                if(result.action!=null)OverlayService.dispatchShortcut(this,result.action,"accessibility");
                if(result.consume){if(event.getAction()==KeyEvent.ACTION_UP)dashboardKeys.remove(code);return true;}
            }
        }
        OverlayService overlay=OverlayService.current;
        if(recorder==null&&overlay!=null&&overlay.handleSystemBack(event))return true;
        if(event.getAction()==KeyEvent.ACTION_UP&&dashboardKeys.remove(code)){
            if(overlay!=null&&recorder==null)overlay.routeDashboardKey(event);
            return true;
        }
        if(recorder==null&&overlay!=null&&overlay.routeDashboardKey(event)){
            if(event.getAction()==KeyEvent.ACTION_DOWN)dashboardKeys.add(code);
            return true;
        }
        return false;
    }

    @Override public void onDestroy(){
        dismissPairingPanel();
        connected=null;
        if(OverlayService.current!=null)OverlayService.current.reconnectWindows();
        super.onDestroy();
    }
}
