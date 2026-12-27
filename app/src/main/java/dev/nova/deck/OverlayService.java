package dev.nova.deck;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import android.view.inputmethod.InputMethodManager;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Consumer;

public final class OverlayService extends Service implements DeckController.Host {
    static OverlayService current;
    // Temporary recording build setting. Restore to true after the capture session if
    // keeping DuoDash surfaces out of Android screenshots and mirrored outputs again.
    private static final boolean EXCLUDE_CONTROLS_FROM_CAPTURE=true;
    private static final String ACTION_LAUNCH_MEDIA_OUTPUT_DIALOG="com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG";
    private static final String ACTION_SETTINGS_MEDIA_OUTPUT="com.android.settings.panel.action.MEDIA_OUTPUT";
    private static final String EXTRA_MEDIA_OUTPUT_PACKAGE="package_name";
    private static final String EXTRA_SETTINGS_MEDIA_OUTPUT_PACKAGE="com.android.settings.panel.extra.PACKAGE_NAME";
    private static final String PACKAGE_SYSTEM_UI="com.android.systemui";
    public static final String SHOW="dev.nova.deck.SHOW", RESET="dev.nova.deck.RESET", STOP="dev.nova.deck.STOP";
    public static final String RUN_SHORTCUT="dev.nova.deck.RUN_SHORTCUT";
    public static final String TOGGLE="dev.nova.deck.TOGGLE";
    private static final String STOP_RECORDING="dev.nova.deck.STOP_RECORDING";
    private WindowManager windows;
    private Context uiContext;
    private WindowManager mainWindows;
    private Context mainUiContext;
    private int mainWindowType=WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    private WindowManager panelWindows;
    private Context panelUiContext;
    private int panelWindowType=WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    private DeckController controller;
    DeckController deckController(){return controller;}
    private DashboardView panel;
    private FrameLayout panelRoot;
    private final DashboardAmbient dashboardAmbient=new DashboardAmbient();
    private SettingsPageView settingsPage;
    InlineShortcutEditor inlineShortcutEditor;
    private ShortcutSettingsView shortcutSettings;
    private final ArrayDeque<String> pendingControlShortcuts=new ArrayDeque<>();
    private long shortcutReadyDeadline;
    private final Runnable dispatchPendingShortcuts=this::drainControlShortcuts;
    private String settingsCategory="output";
    private View mainBlank;
    private HandleView handle;
    private WindowManager.LayoutParams handleParams;
    private boolean panelShowing;
    private boolean dashboardControllerInput;
    private boolean controllerEntryRequested;
    private AlertDialog activeDialog;
    private ScreenshotCapture screenshotCapture;
    boolean settingsOpen;
    private boolean settingsReadinessKnown,settingsLastBridge,settingsLastAccessibilityEnabled,settingsLastAccessibilityBound,settingsLastUsbDebugging,settingsRefreshPending;
    private TextView connectionStatusView,connectionHelpView;
    private Button restoreControlsButton;
    private Button usbDebuggingButton;
    private boolean restoreRequested,activationLaunched,wifiPanelOpen,wifiPanelSeenSettings,autoRecoveryAttempted;
    private String restoreFailure="";
    private final Handler resolutionUiHandler=new Handler(Looper.getMainLooper());
    private String resolutionUiTransaction="";
    private long resolutionUiDeadline;
    private int windowType=WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
    private long lastShortcutToggle;
    private boolean hasShortcutToggle;
    private final HiddenSurfaceTouchPolicy.Gesture hiddenSurfaceTouchGesture=new HiddenSurfaceTouchPolicy.Gesture();
    private boolean recordingNotification;
    private boolean readinessCheckPending;
    private boolean systemUiShadeQueryInFlight,systemUiShadeQueryPending,systemUiShadePendingYield,systemUiShadePendingRestore,systemShadeOwnsHandle;
    private int systemShadeDisplay=-1;
    private boolean panelImeVisible;
    private boolean handleImeVisible;
    private int lastImeGeometryHash;
    private boolean dashboardReady;
    private boolean backgroundRebindPending;
    private String pendingEntryAction;
    private final Runnable stopBackgroundRebind=new Runnable(){@Override public void run(){
        if(backgroundRebindPending){backgroundRebindPending=false;stopForeground(true);stopSelf();}
    }};

    @Override public void dump(FileDescriptor fd,PrintWriter writer,String[] args){
        if(args==null||!Arrays.asList(args).contains("ui")||(getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0){super.dump(fd,writer,args);return;}
        try{
            View dialog=activeDialog==null||activeDialog.getWindow()==null?null:activeDialog.getWindow().getDecorView();
            int[] count={0};
            writer.println(new org.json.JSONObject().put("service","OverlayService").put("panelShowing",panelShowing)
                .put("settingsOpen",settingsOpen).put("imeVisible",panelImeVisible).put("externalTarget",controller!=null&&controller.panelTargetsExternal()).put("controllerInput",dashboardControllerInput).put("navigationEvents",DeckAccessibilityService.connected==null?-1:DeckAccessibilityService.connected.navigationEvents).put("panel",debugUiTree(panelRoot,count,0)).put("dialog",debugUiTree(dialog,count,0)));
        }catch(Exception ignored){writer.println("{\"error\":\"Pocket_Tweak view inspection unavailable\"}");}
    }
    private static Object debugUiTree(View view,int[] count,int depth)throws org.json.JSONException{
        if(view==null||!view.isAttachedToWindow())return org.json.JSONObject.NULL;
        if(count[0]++>=1500||depth>32)return new org.json.JSONObject().put("truncated",true);
        int[] position=new int[2];view.getLocationOnScreen(position);
        org.json.JSONObject node=new org.json.JSONObject().put("class",view.getClass().getName())
            .put("bounds",new org.json.JSONArray().put(position[0]).put(position[1]).put(view.getWidth()).put(view.getHeight()))
            .put("visibility",view.getVisibility()==View.VISIBLE?"visible":view.getVisibility()==View.GONE?"gone":"invisible")
            .put("enabled",view.isEnabled()).put("clickable",view.isClickable()).put("focused",view.isFocused())
            .put("contentDescription",view instanceof EditText?"[redacted]":safeDebugText(view.getContentDescription()));
        if(view instanceof TextView)node.put("text",view instanceof EditText?"[redacted]":safeDebugText(((TextView)view).getText())).put("textSizeSp",((TextView)view).getTextSize()/view.getResources().getDisplayMetrics().scaledDensity);
        if(view instanceof EditText)node.put("hint",safeDebugText(((EditText)view).getHint()));
        if(view instanceof Checkable)node.put("checked",((Checkable)view).isChecked());
        org.json.JSONArray children=new org.json.JSONArray();
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                children.put(debugUiTree(group.getChildAt(i),count,depth+1));
                if(count[0]>=1500){if(i+1<group.getChildCount())children.put(new org.json.JSONObject().put("truncated",true));break;}
            }
        }
        return node.put("children",children);
    }
    private static String safeDebugText(CharSequence value){
        if(value==null)return "";String text=value.toString();
        if(text.matches("(?i)[a-f0-9]{32,}")||text.matches("[A-Za-z0-9_=-]{48,}"))return "[redacted]";
        return text.length()>160?text.substring(0,157)+"...":text;
    }

    @Override public void onCreate() {
        super.onCreate();
        RootShell.prepare(this);
        current=this;
        ThemeStore.applySaved(this);
        // Album Art theme: new cover colours re-theme the dashboard (a beat later, once per song).
        SleepTimer.onChange(()->{if(controller!=null)controller.refreshView();});
        LauncherIcons.apply(this);
        // Left over from an earlier installation or an abandoned pairing.
        if(OnDeviceBridge.isPaired(this)||!BridgeActivationService.isConnecting())BridgeActivationService.clearPairingNotification(this);
        EqKeepAlive.start(this);
        AlbumTheme.onColoursChanged=()->{resolutionUiHandler.removeCallbacks(albumRetheme);resolutionUiHandler.postDelayed(albumRetheme,450);};
        // Screen colour survives restarts: reapply through Retroid's root service right away.
        ScreenColour.invalidate();applyScreenColour();
        // A chosen stick LED effect keeps running while PocketTweak does.
        StickLights.ambientSource=()->{
            DeckController c=controller;if(c==null)return null;
            int wanted=StickLights.prefs(this).getInt("ambientScreen",0);int[] seen=null;
            try{
                org.json.JSONObject reply=c.helperRequestNow("ambient",new org.json.JSONObject().put("screen",wanted));
                if(reply!=null&&reply.has("left"))seen=new int[]{reply.getInt("left"),reply.getInt("right")};
            }catch(org.json.JSONException bad){seen=null;}
            // The open dashboard counts too, when it is on the screen the sticks follow.
            boolean here=panelShowing&&home==null&&(c.panelWindowDisplayId()==0)==(wanted==0);
            return dashboardAmbient.over(seen,here?panelRoot:null);
        };
        StickLights.resume(this);
        // Never stay over the lock screen: close when the screen goes off; reopening needs an unlock.
        android.content.IntentFilter screen=new android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_OFF);
        // The power menu (hold power) announces itself with reason "globalactions".
        screen.addAction(android.content.Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        registerReceiver(screenOffReceiver,screen);
        // Players with equalizer support announce their audio session: the LEDs can listen to it.
        IntentFilter sessions=new IntentFilter(android.media.audiofx.AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        sessions.addAction(android.media.audiofx.AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        try{registerReceiver(audioSessions,sessions,Context.RECEIVER_EXPORTED);}catch(RuntimeException ignored){}
        // Waking: LED effects repaint at once so the firmware's saved colour never shows.
        registerReceiver(new android.content.BroadcastReceiver(){@Override public void onReceive(Context c,android.content.Intent i){StickLights.wake();}},
            new android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON));
        registerReceiver(batteryReceiver,new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
        NotificationManager notifications=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel=new NotificationChannel("controls","Pocket_Tweak controls",NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("Background controls. You can hide this notification without stopping Pocket_Tweak."); channel.setShowBadge(false); channel.setSound(null,null); channel.enableVibration(false);
        notifications.createNotificationChannel(channel);
        startForeground(41,controlsNotification(false));
        watchNightLight();
        burnIn.start();
        ChargeSeparation.onChange=()->new Handler(Looper.getMainLooper()).post(()->{if(current==this){showChargeStatus();refreshDashboard();if(home!=null&&settingsPage!=null&&SettingsCatalog.HOME.equals(settingsPage.category())&&!ChargeSeparation.status().equals(lastChargeStatus)){lastChargeStatus=ChargeSeparation.status();refreshSettingsPage();}}});
    }
    private final BurnInGuard burnIn=new BurnInGuard(this);
    DeckController controllerOrNull(){return controller;}
    /** Night light rewrites the shared colour matrix when it changes: send the saved colours again afterwards. */
    private final android.database.ContentObserver nightLightObserver=new android.database.ContentObserver(new Handler(Looper.getMainLooper())){
        @Override public void onChange(boolean selfChange){
            ScreenColour.nightLightOn=readNightLight();ScreenColour.invalidate();
            // Night light fades in and out over about three seconds, rewriting the matrix on every
            // step: send the colours once the fade is over (and once more to be safe).
            Handler main=new Handler(Looper.getMainLooper());
            main.removeCallbacks(reapplyColours);
            main.postDelayed(reapplyColours,3300);main.postDelayed(reapplyColours,5200);
        }
    };
    private final Runnable reapplyColours=()->{ScreenColour.invalidate();applyScreenColour();};
    private boolean readNightLight(){
        try{return android.provider.Settings.Secure.getInt(getContentResolver(),"night_display_activated",0)==1;}
        catch(RuntimeException unreadable){
            UiState.ControlStatus night=controller==null?null:controller.state.controls.get("night");
            return night!=null&&night.active;
        }
    }
    private void watchNightLight(){
        ScreenColour.nightLightOn=readNightLight();
        try{getContentResolver().registerContentObserver(android.provider.Settings.Secure.getUriFor("night_display_activated"),false,nightLightObserver);}catch(RuntimeException ignored){}
        try{getContentResolver().registerContentObserver(android.provider.Settings.Secure.getUriFor("night_display_color_temperature"),false,nightLightObserver);}catch(RuntimeException ignored){}
    }
    private void chooseWindowContext(){
        Display display=((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplay(0);
        if(display==null)throw new IllegalStateException("The built-in display is unavailable.");
        if(DeckAccessibilityService.connected!=null){
            // AccessibilityService contexts follow the display currently focused by
            // Android. Bind every control surface to the built-in display explicitly,
            // so a resumed upper-screen MirrorActivity cannot move its touch target.
            // A display context alone is not a UI context and does not carry the
            // accessibility overlay token. Create the typed window context through
            // AccessibilityService so Android attaches its per-display token.
            windowType=WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
            uiContext=DeckAccessibilityService.connected.createWindowContext(display,windowType,null);
            windows=(WindowManager)uiContext.getSystemService(WINDOW_SERVICE);
        }else{
            uiContext=getApplicationContext().createDisplayContext(display);
            if(Build.VERSION.SDK_INT>=30)uiContext=uiContext.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null);
            windows=(WindowManager)uiContext.getSystemService(WINDOW_SERVICE);
            windowType=WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        mainUiContext=uiContext;mainWindows=windows;mainWindowType=windowType;
    }
    private void choosePanelWindowContext(){
        int displayId=controller==null?0:controller.panelWindowDisplayId();
        Display display=((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplay(displayId);
        if(display==null)throw new IllegalStateException("The selected display is unavailable.");
        int type=DeckAccessibilityService.connected!=null?WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY:WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        Context windowContext;
        if(DeckAccessibilityService.connected!=null)windowContext=DeckAccessibilityService.connected.createWindowContext(display,type,null);
        else{
            windowContext=getApplicationContext().createDisplayContext(display);
            if(Build.VERSION.SDK_INT>=30)windowContext=windowContext.createWindowContext(type,null);
        }
        WindowManager manager=(WindowManager)windowContext.getSystemService(WINDOW_SERVICE);
        Context viewContext=windowContext;
        if(controller!=null&&controller.panelTargetsExternal()&&Build.VERSION.SDK_INT>=24){
            Display densityDisplay=((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplay(controller.panelDensityDisplayId());
            DisplayMetrics metrics=new DisplayMetrics();(densityDisplay==null?display:densityDisplay).getRealMetrics(metrics);
            int shortPixels=Math.min(metrics.widthPixels,metrics.heightPixels);
            android.content.res.Configuration configuration=new android.content.res.Configuration(windowContext.getResources().getConfiguration());
            configuration.densityDpi=Math.max(160,Math.round(shortPixels*160f/480f));
            viewContext=new WindowBoundContext(windowContext,manager).createConfigurationContext(configuration);
        }
        panelWindows=manager;panelWindowType=type;panelUiContext=viewContext;windows=manager;windowType=type;uiContext=viewContext;
    }
    private static final class WindowBoundContext extends ContextWrapper {
        private final WindowManager manager;
        WindowBoundContext(Context base,WindowManager manager){super(base);this.manager=manager;}
        @Override public Object getSystemService(String name){return Context.WINDOW_SERVICE.equals(name)?manager:super.getSystemService(name);}
        @Override public Context createConfigurationContext(android.content.res.Configuration config){return new WindowBoundContext(super.createConfigurationContext(config),manager);}
    }
    void reconnectWindows(){
        boolean reopen=panelShowing||activeDialog!=null;
        boolean reopenSettings=settingsOpen;String reopenCategory=settingsCategory;
        clearSystemShadeOwnership();
        restoreMainScreen();
        clearRecording();
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        closePanel();
        if(handle!=null){try{mainWindows.removeView(handle);}catch(IllegalArgumentException ignored){}handle=null;}
        if(controller==null){chooseWindowContext();if(backgroundRebindPending&&DeckAccessibilityService.connected!=null)requestReadyEntry("background_rebind");return;}
        requestReadyEntry(reopenSettings?"settings":reopen?SHOW:"rebind");
        settingsCategory=reopenCategory;
    }
    int dp(float value){return Math.round(value*uiContext.getResources().getDisplayMetrics().density);}
    Context dialogContext(){if(home!=null)return new ContextThemeWrapper(home,ControlStyle.light()?R.style.DeckDialogThemeLight:R.style.DeckDialogTheme);return new ContextThemeWrapper(panelUiContext==null?mainUiContext:panelUiContext,ControlStyle.light()?R.style.DeckDialogThemeLight:R.style.DeckDialogTheme);}
    private Context settingsContext(){return new ContextThemeWrapper(panelUiContext,ControlStyle.light()?R.style.SettingsThemeLight:R.style.SettingsTheme);}
    private boolean floatingEnabled(){return Features.on(this,Features.DASHBOARD)&&getSharedPreferences("ui",MODE_PRIVATE).getBoolean("floatingButton",false);}
    private Rect mainDisplayBounds(){
        if(Build.VERSION.SDK_INT>=30){
            Rect bounds=windows.getMaximumWindowMetrics().getBounds();
            if(bounds.width()>0&&bounds.height()>0)return bounds;
        }
        int target=controller==null?0:controller.panelWindowDisplayId();
        Display display=((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplay(target);
        DisplayMetrics metrics=new DisplayMetrics();
        if(display!=null)display.getRealMetrics(metrics);
        return new Rect(0,0,metrics.widthPixels,metrics.heightPixels);
    }
    private boolean isExternalTouchscreen(MotionEvent event){
        InputDevice device=InputDevice.getDevice(event.getDeviceId());
        return HiddenSurfaceTouchPolicy.isExternalTouchscreen(
            event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN),device!=null&&device.isExternal());
    }
    private HiddenSurfaceTouchPolicy.Phase touchPhase(int action){
        if(action==MotionEvent.ACTION_DOWN)return HiddenSurfaceTouchPolicy.Phase.DOWN;
        if(action==MotionEvent.ACTION_UP)return HiddenSurfaceTouchPolicy.Phase.UP;
        if(action==MotionEvent.ACTION_CANCEL)return HiddenSurfaceTouchPolicy.Phase.CANCEL;
        return HiddenSurfaceTouchPolicy.Phase.CONTINUE;
    }
    private boolean consumeHiddenExternalTouch(MotionEvent event,boolean visibleOnExternal,String surface){
        boolean externalConnected=controller!=null&&controller.state.externalConnected;
        int action=event.getActionMasked();
        boolean consume=hiddenSurfaceTouchGesture.shouldConsume(event.getDeviceId(),touchPhase(action),isExternalTouchscreen(event),
            externalConnected,visibleOnExternal);
        if(consume&&action==MotionEvent.ACTION_DOWN){
            android.util.Log.i("NovaDeck","Consumed external touchscreen on hidden surface device="+event.getDeviceId()+
                " surface="+surface+" target="+(controller==null?0:controller.panelWindowDisplayId()));
        }
        return consume;
    }
    private final class GuardedFrameLayout extends FrameLayout {
        private final boolean visibleOnExternal;
        private final String surface;
        GuardedFrameLayout(Context context,boolean visibleOnExternal,String surface){super(context);this.visibleOnExternal=visibleOnExternal;this.surface=surface;}
        /** Hidden View callback (not in the SDK stubs, so no @Override): every window hears the power menu open. */
        public void onCloseSystemDialogs(String reason){
            if(PowerMenuPolicy.closesDashboard(reason))post(OverlayService.this::closeForSystem);
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            if(consumeHiddenExternalTouch(event,visibleOnExternal,surface))return true;
            if("panel".equals(surface)&&ShadeSwipePolicy.track(this,event))post(OverlayService.this::shadeSwipe);
            return super.dispatchTouchEvent(event);
        }
    }
    private final class GuardedView extends View {
        private final boolean visibleOnExternal;
        private final String surface;
        GuardedView(Context context,boolean visibleOnExternal,String surface){super(context);this.visibleOnExternal=visibleOnExternal;this.surface=surface;}
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            if(consumeHiddenExternalTouch(event,visibleOnExternal,surface))return true;
            return super.dispatchTouchEvent(event);
        }
    }
    private Window.Callback guardDialogCallback(Window.Callback original,boolean visibleOnExternal){
        if(original==null)return null;
        return (Window.Callback)Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),new Class<?>[]{Window.Callback.class},(proxy,method,args)->{
            if("dispatchTouchEvent".equals(method.getName())&&args!=null&&args.length==1&&args[0] instanceof MotionEvent){
                MotionEvent event=(MotionEvent)args[0];
                if(consumeHiddenExternalTouch(event,visibleOnExternal,"dialog"))return true;
            }
            try{return method.invoke(original,args);}catch(InvocationTargetException error){throw error.getCause();}
        });
    }
    private void addHandle() {
        if(mainWindows==null||mainUiContext==null)chooseWindowContext();
        handle=new HandleView(mainUiContext);
        float mainDensity=mainUiContext.getResources().getDisplayMetrics().density;
        int side=Math.round(handleSizeDp()*mainDensity);
        handleParams=new WindowManager.LayoutParams(side,side,mainWindowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.TRANSLUCENT);
        setReceiveInsetsIgnoringZOrder(handleParams);
        // Saved spot (Settings → Dashboard → Floating button), else bottom centre.
        Rect screen=mainDisplayBounds();
        handleParams.gravity=Gravity.TOP|Gravity.LEFT;
        handleParams.x=handlePrefs().getInt("handleX",(screen.width()-side)/2);
        handleParams.y=handlePrefs().getInt("handleY",screen.height()-side-Math.round(30*mainDensity));
        clampHandle(screen,side);
        handleParams.setTitle("DuoDash handle");
        mainWindows.addView(handle,handleParams);
        handle.setOnApplyWindowInsetsListener((view,insets)->{
            boolean visible=Build.VERSION.SDK_INT>=30&&insets.isVisible(WindowInsets.Type.ime());
            if(handleImeVisible!=visible){handleImeVisible=visible;syncHandleVisibility();}
            return insets;
        });
        handle.requestApplyInsets();
        localScreenOnly(handle);
        handle.setOnClickListener(v->{if(handle.moving){handle.moving=false;handle.invalidate();message("Floating button placed");return;}requestReadyEntry(TOGGLE);});
        syncHandleVisibility();
    }
    static final int HANDLE_DP=52;
    private android.content.SharedPreferences handlePrefs(){return getSharedPreferences("ui",MODE_PRIVATE);}
    private void clampHandle(Rect screen,int side){
        handleParams.x=Math.max(0,Math.min(screen.width()-side,handleParams.x));
        handleParams.y=Math.max(0,Math.min(screen.height()-side,handleParams.y));
    }
    /** Floating button: 0-90% see-through (Settings → Dashboard). */
    /** Floating button size in dp (Settings → Dashboard → Floating button). */
    int handleSizeDp(){return Math.max(36,Math.min(96,handlePrefs().getInt("handleSize",HANDLE_DP)));}
    /** Outline colour; 0 = the theme's outline. */
    int handleOutline(){return handlePrefs().getInt("handleOutline",0);}
    void floatingImageChanged(){new Handler(Looper.getMainLooper()).post(()->{if(handle!=null)handle.invalidate();refreshSettingsPage();});}
    private void rebuildHandle(){if(handle!=null&&mainWindows!=null){try{mainWindows.removeView(handle);}catch(RuntimeException ignored){}handle=null;}if(floatingEnabled())addHandle();}
    int handleTransparency(){return Math.max(0,Math.min(90,handlePrefs().getInt("handleTransparency",0)));}
    /** Puts the floating button in move mode: drag it anywhere, tap it to finish. */
    void moveFloatingButton(){
        if(!floatingEnabled()){message("Turn on the floating button first");return;}
        exitSettingsPage(()->{closePanel();if(handle==null)addHandle();handle.moving=true;handle.invalidate();message("Drag the button where you want it, then tap it");});
    }
    void resetFloatingButton(){
        handlePrefs().edit().remove("handleX").remove("handleY").apply();
        if(handle!=null){try{mainWindows.removeView(handle);}catch(RuntimeException ignored){}handle=null;addHandle();}
    }
    private void moveHandleTo(int x,int y){
        if(handle==null||handleParams==null)return;
        handleParams.x=x;handleParams.y=y;clampHandle(mainDisplayBounds(),handleParams.width);
        try{mainWindows.updateViewLayout(handle,handleParams);}catch(RuntimeException ignored){}
    }
    private void saveHandlePosition(){if(handleParams!=null)handlePrefs().edit().putInt("handleX",handleParams.x).putInt("handleY",handleParams.y).apply();}
    private void syncHandleVisibility(){
        if(handle==null)return;
        boolean show=PanelImeViewportPolicy.showHandle(floatingEnabled(),panelShowing,systemShadeOwnsHandle,handleImeVisible);
        handle.setVisibility(show?View.VISIBLE:View.GONE);
    }
    private void clearSystemShadeOwnership(){
        systemShadeOwnsHandle=false;systemShadeDisplay=-1;syncHandleVisibility();
    }
    private void setReceiveInsetsIgnoringZOrder(WindowManager.LayoutParams params){
        try{
            java.lang.reflect.Field target=null;
            for(java.lang.reflect.Field field:org.lsposed.hiddenapibypass.HiddenApiBypass.getInstanceFields(params.getClass()))
                if("receiveInsetsIgnoringZOrder".equals(field.getName())){target=field;break;}
            if(target==null)throw new NoSuchFieldException("receiveInsetsIgnoringZOrder");
            target.setAccessible(true);target.setBoolean(params,true);
        }catch(Throwable error){
            if((getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)
                android.util.Log.e("NovaDeckIme","operation=receive-insets-ignoring-z-order failed="+error.getClass().getSimpleName());
        }
    }
    private final android.content.BroadcastReceiver audioSessions=new android.content.BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            int session=intent.getIntExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION,-1);
            if(android.media.audiofx.AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(intent.getAction()))AudioLevel.sessionOpened(session);
            else AudioLevel.sessionClosed(session);
        }
    };
    private final android.content.BroadcastReceiver screenOffReceiver=new android.content.BroadcastReceiver(){
        @Override public void onReceive(Context context,android.content.Intent intent){
            if(android.content.Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(intent.getAction())
                    &&!PowerMenuPolicy.closesDashboard(intent.getStringExtra("reason")))return;
            closeForSystem();
        }
    };
    /** Screen off or the power menu: close the dashboard, Settings and any dialog. */
    private boolean shadePushed;
    private final Runnable shadeBack=()->pushForShade(false);
    /** From the top edge: the first swipe pushes the dashboard down, the second opens Android's notifications. */
    private void shadeSwipe(){
        DeckAccessibilityService accessibility=DeckAccessibilityService.connected;
        if(accessibility==null||panelRoot==null||controller.panelTargetsExternal()){closeForSystem();return;}
        if(!shadePushed){pushForShade(true);return;}
        // The dashboard lies above Android's notifications: it has to be gone before they come down.
        shadePushed=false;panelRoot.removeCallbacks(shadeBack);if(shadeHint!=null){panelRoot.removeView(shadeHint);shadeHint=null;}
        FrameLayout leaving=panelRoot;
        leaving.animate().alpha(0).translationY(dp(48)).setDuration(130).withEndAction(()->{
            int display=controller==null?0:controller.panelWindowDisplayId();
            leaving.setVisibility(View.GONE);closeAtOnce=true;closeForSystem();closeAtOnce=false;
            returnAfterShade(display);
            new Handler(Looper.getMainLooper()).postDelayed(()->accessibility.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),50);
        }).start();
    }
    private TextView shadeHint;
    private boolean closeAtOnce;
    private void pushForShade(boolean down){
        Handler later=new Handler(Looper.getMainLooper());
        shadePushed=down;if(panelRoot==null)return;
        panelRoot.removeCallbacks(shadeBack);
        if(shadeHint!=null){panelRoot.removeView(shadeHint);shadeHint=null;}
        for(int i=0;i<panelRoot.getChildCount();i++)panelRoot.getChildAt(i).animate().translationY(down?dp(72):0).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        if(!down)return;
        shadeHint=new TextView(panelRoot.getContext());shadeHint.setText("Swipe down again for notifications");shadeHint.setTextSize(14);shadeHint.setTextColor(ControlStyle.TEXT);shadeHint.setTypeface(ControlStyle.MEDIUM);shadeHint.setGravity(Gravity.CENTER);
        panelRoot.addView(shadeHint,new FrameLayout.LayoutParams(-1,dp(72),Gravity.TOP));shadeHint.setAlpha(0);shadeHint.animate().alpha(1).setDuration(180).start();
        panelRoot.postDelayed(shadeBack,2600);
    }
    private int shadeWatch;private String windowPackage="";
    /** The dashboard made room for the notifications: it comes back once they are swiped away again. */
    private void returnAfterShade(int display){
        int watch=++shadeWatch;long began=SystemClock.uptimeMillis();String before=windowPackage;
        Handler main=new Handler(Looper.getMainLooper());boolean[] seen=new boolean[1];
        Runnable[] look=new Runnable[1];
        look[0]=()->{
            if(current!=this||controller==null||watch!=shadeWatch||panelShowing)return;
            controller.systemUiShadeFocused(display,open->{
                if(current!=this||controller==null||watch!=shadeWatch||panelShowing)return;
                long gone=SystemClock.uptimeMillis()-began;
                if(Boolean.TRUE.equals(open))seen[0]=true;
                else if(Boolean.FALSE.equals(open)&&seen[0]){
                    // A tapped notification opened something else: stay out of its way.
                    if(!before.equals(windowPackage)||!getSystemService(android.os.PowerManager.class).isInteractive())return;
                    resumeOnShow=true;userShowRequestedAt=SystemClock.uptimeMillis();controllerEntryRequested=!touchOnlyEnabled();showPanel();return;
                }
                if(seen[0]?gone<300_000:gone<4000)main.postDelayed(look[0],300);
            });
        };
        main.postDelayed(look[0],450);
    }
    void closeForSystem(){
        if(activeDialog!=null){try{activeDialog.dismiss();}catch(RuntimeException ignored){}}
        if(panelShowing)closePanel();
    }
    /** True while the device is locked; the dashboard never opens on top of the lock screen. */
    private boolean deviceLocked(){
        android.app.KeyguardManager keyguard=(android.app.KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        return keyguard!=null&&keyguard.isKeyguardLocked();
    }
    // Plugging in a top screen shows the dashboard once (so the user sees it reacted and where its
    // brightness is); after that, an attach never opens it on its own.
    private long attachQuietUntil,userShowRequestedAt;
    @Override public void externalAttached(){
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        if(!ui.getBoolean("attachIntroShown",false)){
            ui.edit().putBoolean("attachIntroShown",true).apply();attachQuietUntil=0;
            new Handler(Looper.getMainLooper()).postDelayed(()->{if(!panelShowing){userShowRequestedAt=SystemClock.uptimeMillis();showPanel();}message("Top screen connected: set its brightness here");},900);
            return;
        }
        attachQuietUntil=SystemClock.uptimeMillis()+6000;
    }
    private void showPanel() {
        boolean userAsked=SystemClock.uptimeMillis()-userShowRequestedAt<1500;
        if(!userAsked&&SystemClock.uptimeMillis()<attachQuietUntil)return;
        if(!Features.on(this,Features.DASHBOARD))return;
        if(controller==null||panelShowing||activeDialog!=null||!android.provider.Settings.canDrawOverlays(this))return;
        if(deviceLocked())return;
        if(SetupReadiness.shouldRouteToSetup(SetupReadiness.inspect(this,dashboardReady))){requestReadyEntry(SHOW);return;}
        panelImeVisible=handleImeVisible;
        try{choosePanelWindowContext();}catch(Exception error){
            if(controller.panelTargetsExternal()){fallBackToHandheld();return;}
            message("The selected display is unavailable");return;}
        if(handle==null&&floatingEnabled())addHandle();
        Rect bounds=mainDisplayBounds();
        boolean full=controller.state.fullScreen;
        int width=full?WindowManager.LayoutParams.MATCH_PARENT:Math.min(dp(620),bounds.width()-dp(24));
        int height=full?WindowManager.LayoutParams.MATCH_PARENT:Math.min(dp(406),bounds.height()-dp(68));
        panel=new DashboardView(uiContext,controller);
        panel.render(controller.state);
        boolean controllerTarget=settingsOpen||(!touchOnlyEnabled()&&(controller.panelTargetsExternal()||controllerEntryRequested));
        int panelFlags=PanelImePolicy.flags(controllerTarget)|(full?0:WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                |(full?WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS:0);
        if(panelImeVisible)panelFlags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(width,height,windowType,panelFlags,
            PixelFormat.TRANSLUCENT);
        if(full)params.setFitInsetsTypes(0);
        // The dashboard is laid out for landscape: while it is open on the handheld it asks Android
        // for landscape, so a portrait-only app underneath (Tidal and the like) can't turn it sideways.
        // Android returns to the app's own orientation as soon as the dashboard closes.
        if(!controller.panelTargetsExternal())params.screenOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        applyPanelBlur(params);
        setReceiveInsetsIgnoringZOrder(params);
        params.gravity=full?Gravity.TOP|Gravity.LEFT:Gravity.CENTER;params.y=full?0:-dp(8);params.setTitle("DuoDash control center");
        if(full){params.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            panel.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);}
        panelRoot=new GuardedFrameLayout(uiContext,controller.includePanelInMirror(),"panel");
        panelRoot.setBackgroundColor(Color.TRANSPARENT);
        panelRoot.addView(panel,new FrameLayout.LayoutParams(width,height,Gravity.CENTER));
        panelRoot.setAlpha(PanelImeViewportPolicy.panelAlpha(panelImeVisible));
        panelRoot.setOnTouchListener((v,event)->{
            // Retroid's display-focus signal is outside the physical screen, not a dismissal tap.
            if(event.getAction()==MotionEvent.ACTION_OUTSIDE&&event.getRawX()<0&&event.getRawY()<0)return true;
            if(event.getAction()==MotionEvent.ACTION_OUTSIDE&&activeDialog==null&&!settingsOpen){closePanel();return true;}
            return false;
        });
        try{windows.addView(panelRoot,params);}
        catch(RuntimeException refused){
            // Android refused the window (typically a mirrored top screen without desktop mode).
            panelRoot=null;panel=null;
            if(controller.panelTargetsExternal()){fallBackToHandheld();return;}
            message("Android could not show the dashboard");return;
        }
        if(controller.panelTargetsExternal())verifyExternalPanel(panelRoot);
        // Opened over a portrait app: Android is about to turn the screen to landscape for the dashboard.
        panelRotatingToLandscape=!controller.panelTargetsExternal()&&bounds.width()<bounds.height();
        installPanelImeInsets(panelRoot);panelRoot.requestApplyInsets();panelShowing=true;syncHandleVisibility();updateDualAnimation();applyGameAudio(true);startWidgets();sendWatch();
        dashboardControllerInput=controllerTarget&&!touchOnlyEnabled();
        panel.enableControllerNavigation(dashboardControllerInput);
        if(dashboardControllerInput)controller.controllerFocus(true);
        localScreenOnly(panelRoot,!controller.includePanelInMirror());
        applyDevShape();
        // The whole panel (dashboard, and Settings when returning to it) enters the same way.
        enterAnimation(panelRoot);
        controller.panelOpen(true);
        if(resumeOnShow){resumeOnShow=false;returnToPlace();}
    }
    /**
     * Android's Back (button or gesture) leaves PocketTweak like any app: a dialog closes first,
     * then Settings, then the dashboard. Back never opens anything. The keyboard keeps Back
     * while it is open.
     */
    boolean handleSystemBack(android.view.KeyEvent event){
        if(event.getKeyCode()!=android.view.KeyEvent.KEYCODE_BACK||!panelShowing)return false;
        if(settingsOpen&&handleImeVisible)return false;
        if(event.getAction()==android.view.KeyEvent.ACTION_UP&&!event.isCanceled()){
            new Handler(Looper.getMainLooper()).post(()->{
                if(activeDialog!=null){try{activeDialog.dismiss();}catch(RuntimeException ignored){}}
                else if(settingsOpen)exitSettingsPage();
                else if(panelShowing)closePanel();
            });
        }
        return true;
    }
    boolean routeDashboardKey(android.view.KeyEvent event){
        if(touchOnlyEnabled())return false;
        if(controller==null||panel==null||!DashboardInputPolicy.navigationKey(event.getKeyCode()))return false;
        boolean recording=inlineShortcutEditor!=null&&inlineShortcutEditor.isRecording();
        if(!DashboardInputPolicy.route(panelShowing,controller.panelTargetsExternal(),settingsOpen,
                activeDialog!=null,panelImeVisible,recording))return false;
        if(!dashboardControllerInput){dashboardControllerInput=true;updatePanelPresentation();controller.controllerFocus(true);}
        panel.enableControllerNavigation(true);
        panel.dispatchKeyEvent(event);
        return true;
    }
    void applyTouchOnlyMode(boolean enabled){
        if(enabled&&controller!=null&&dashboardControllerInput)controller.controllerFocus(false);
        dashboardControllerInput=!enabled&&panelShowing;
        controllerEntryRequested=false;
        if(panel!=null)panel.enableControllerNavigation(dashboardControllerInput);
        updatePanelPresentation();
        if(dashboardControllerInput&&controller!=null)controller.controllerFocus(true);
    }
    /** Closes settings and the dashboard before an action that shows its own UI (file picker, notification). */
    void closeDashboardForAction(){new Handler(Looper.getMainLooper()).post(()->{if(activeDialog!=null){try{activeDialog.dismiss();}catch(RuntimeException ignored){}}closePanel();});}
    // Where the user was when the dashboard closed: reopening returns there (settings page and scroll).
    private String resumeCategory,resumeFocus;private int resumeSettingsScroll,resumeDashScroll;private boolean resumeOnShow;
    private void rememberPlace(){
        if(!panelShowing)return;
        resumeDashScroll=panel==null?0:panel.scrollPosition();resumeFocus=panel==null?null:panel.focusedControl();
        resumeCategory=settingsPage==null?null:settingsPage.category();resumeSettingsScroll=settingsPage==null?0:settingsPage.scrollPosition();
    }
    private void returnToPlace(){
        DashboardView opened=panel;if(opened==null)return;
        int dashY=resumeDashScroll;String focus=resumeFocus;
        opened.post(()->{opened.restoreScroll(dashY);if(focus!=null&&dashboardControllerInput&&!settingsOpen)opened.focusControl(focus);});
        if(resumeCategory!=null){
            settingsCategory=resumeCategory;int y=resumeSettingsScroll;resumeCategory=null;
            quietSettingsOpen=true;
            try{showSetup();}finally{quietSettingsOpen=false;}
            if(settingsPage!=null)settingsPage.restoreScroll(y);
        }
    }
    @Override public void closePanel() {panelRotatingToLandscape=false;
        rememberPlace();
        if(panelShowing){applyGameAudio(false);HotkeyTips.dashboardClosed(this);}
        HomeWidgets.stopMedia();HomeWidgets.onChange=null;
        dualAnimation.hide();
        if(controller!=null&&dashboardControllerInput)controller.controllerFocus(false);
        dashboardControllerInput=false;
        if(settingsPage!=null&&home==null){disposeShortcutEditors();settingsPage=null;settingsOpen=false;}
        if(panel!=null)panel.enableControllerNavigation(false);
        if(panelRoot!=null)panelRoot.setOnApplyWindowInsetsListener(null);
        if(panelRoot!=null){
            // Fade out (Settings → Dashboard), then remove that window. The service state is
            // already closed, so reopening during the fade builds a fresh window.
            FrameLayout leaving=panelRoot;WindowManager leavingWindows=panelWindows==null?windows:panelWindows;
            int fade=closeAtOnce?0:fadeOutMs();
            Runnable remove=()->{try{leavingWindows.removeView(leaving);}catch(RuntimeException ignored){}};
            if(fade>0&&leaving.isAttachedToWindow()){
                leaving.setOnTouchListener((v,e)->true);
                WindowManager.LayoutParams lp=(WindowManager.LayoutParams)leaving.getLayoutParams();
                if(lp!=null){lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;try{leavingWindows.updateViewLayout(leaving,lp);}catch(RuntimeException ignored){}}
                leaving.animate().alpha(0).setDuration(fade).withEndAction(remove).start();
                leaving.postDelayed(remove,fade+400);
            }else remove.run();
            panelRoot=null;
        }
        panelImeVisible=false;
        panel=null;
        panelWindows=null;panelUiContext=null;windows=mainWindows;uiContext=mainUiContext;windowType=mainWindowType;
        panelShowing=false;
        syncHandleVisibility();
        if(controller!=null)controller.panelOpen(false);
        sendWatch();
    }
    /** The dashboard could not appear on the top screen: bring it back here instead of losing it. */
    private void fallBackToHandheld(){
        if(controller==null)return;
        controller.showDuoDashOn(controller.layoutKey(),"handheld");
        message(DesktopMode.enabled(this)?"The top screen did not accept the dashboard, so it stays on this screen"
            :"The top screen is mirroring. Turn on Settings → Second screen → Use as a second display to put the dashboard there");
        new Handler(Looper.getMainLooper()).postDelayed(()->{if(!panelShowing)showPanel();},300);
    }
    /**
     * Opening Pocket_Tweak is the way back if the dashboard went missing on a mirrored top screen:
     * without desktop mode it returns to this screen. A dashboard visibly on the top screen stays.
     */
    void recoverHiddenDashboard(){
        if(controller==null||!controller.panelTargetsExternal()||DesktopMode.enabled(this))return;
        boolean visible=panelShowing&&panelRoot!=null&&panelRoot.isAttachedToWindow()&&panelRoot.getWindowVisibility()==View.VISIBLE;
        if(visible)return;
        controller.showDuoDashOn(controller.layoutKey(),"handheld");
    }
    /** Some mirrored screens accept the window but never draw it: check it really appeared. */
    private void verifyExternalPanel(View root){
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            if(root!=panelRoot||!panelShowing||controller==null||!controller.panelTargetsExternal())return;
            boolean drawn=root.isAttachedToWindow()&&root.getDisplay()!=null&&root.getDisplay().getState()==Display.STATE_ON
                &&root.getWindowVisibility()==View.VISIBLE&&root.getWidth()>0&&root.getHeight()>0;
            if(!drawn){closePanel();fallBackToHandheld();}
        },1500);
    }
    /** Puts the dashboard on the other screen, checks that it really got there, and tries once more if not. */
    private void moveDashboard(boolean toTop,int attempt){
        if(controller==null)return;
        if(toTop&&controller.dockedMode()){message("This screen mirrors the handheld. Choose Settings → Second screen → Use both screens first");return;}
        boolean before=controller.panelTargetsExternal();
        // The user asked: the quiet moment after a screen is plugged in must not swallow it.
        userShowRequestedAt=SystemClock.uptimeMillis();
        controller.showDuoDashOn(controller.layoutKey(),toTop?"external":"handheld");
        if(controller.panelTargetsExternal()!=toTop){android.util.Log.w("NovaDeck","Move dashboard: target not accepted");message("Could not move the dashboard");return;}
        // The saved choice already matched (the panel was out of step): rebuild the window anyway.
        if(before==toTop)displayTargetChanged();
        // The window is rebuilt on the other screen; reopen it once the old one has closed.
        new Handler(Looper.getMainLooper()).postDelayed(()->{userShowRequestedAt=SystemClock.uptimeMillis();if(!panelShowing)showPanel();},300);
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            Display shown=panelRoot==null?null:panelRoot.getDisplay();
            boolean there=panelShowing&&shown!=null&&(shown.getDisplayId()!=Display.DEFAULT_DISPLAY)==toTop;
            android.util.Log.i("NovaDeck","Move dashboard: toTop="+toTop+" attempt="+attempt+" showing="+panelShowing+" display="+(shown==null?-1:shown.getDisplayId()));
            if(there)message(toTop?"Dashboard moved to the top screen":"Dashboard moved to the handheld screen");
            else if(attempt==0){if(panelShowing)closePanel();moveDashboard(toTop,1);}
            else message("Could not move the dashboard");
        },900);
    }
    @Override public void displayTargetChanged(){
        boolean reopen=panelShowing||activeDialog!=null;boolean reopenSettings=settingsOpen;String reopenCategory=settingsCategory;
        clearSystemShadeOwnership();
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        if(panelShowing)closePanel();
        settingsCategory=reopenCategory;
        if(reopen){showPanel();if(reopenSettings&&panelShowing)showSetup();}
    }
    private String lastAutoOutput="";
    /** Once per output that is plugged in. */
    private void switchOutput(UiState state){
        String now=state.bridgeReady&&state.externalConnected?state.deviceName:"";
        if(now.equals(lastAutoOutput))return;lastAutoOutput=now;if(now.isEmpty())return;
        String changed=OutputSwitch.apply(this,now);if(changed!=null)message(changed);
    }
    @Override public void render(UiState state) {
        switchOutput(state);
        // App-side widgets: their on/off state lives here, not in the helper's status.
        boolean dual=state.bridgeReady&&state.externalConnected;
        boolean launchOn=watchPrefs().getBoolean("launchTop",false);int lock=watchPrefs().getInt("lockInput",-1);
        state.controls.put("launch_top",new UiState.ControlStatus(dual,launchOn,dual?(launchOn?"New apps → top screen":"Off"):"Connect the top screen"));
        state.controls.put("lock_input",new UiState.ControlStatus(dual,lock>=0,dual?LaunchTopPolicy.lockLabel(lock):"Connect the top screen"));
        boolean separating=ChargeSeparation.enabled(this);
        state.controls.put("charging",new UiState.ControlStatus(Features.on(this,Features.CHARGING),separating,separating?ChargeSeparation.status():"Off"));
        boolean focus=GameMode.active(this);
        boolean limited=ChargeSeparation.enabled(this);
        state.controls.put("charge_limit",new UiState.ControlStatus(true,limited,(limited?"Stops at ":"Off · ")+ChargeSeparation.stopAt(this)+"%"));
        state.controls.put(GameMode.ID,new UiState.ControlStatus(state.bridgeReady,focus,state.bridgeReady?(focus?"On":"Off"):"Connect system controls"));
        if(state.bridgeReady&&!watchSent){
            watchSent=true;sendWatch();AudioFocusApps.restoreAll(this,controller);
            // System controls are live: the pairing keypad notification has no job left.
            BridgeActivationService.helperReady=true;
            if(OnDeviceBridge.isPaired(this))BridgeActivationService.clearPairingNotification(this);
            // PocketJDSP may restart its equalizer from the background (after recents "Clear all").
            if(EqKeepAlive.installed(this)){EqKeepAlive.start(this);controller.helperRequest("allow_background",new org.json.JSONObject(),null);}
            sendRefreshPolicy();
        }else if(!state.bridgeReady)watchSent=false;
        if(panel!=null)panel.render(state);
        if(state.bridgeReady&&!screenColourApplied){screenColourApplied=true;applyScreenColour();}else if(!state.bridgeReady)screenColourApplied=false;
        if(panelShowing&&(dualAnimation.showing()!=(DualScreenAnimation.enabled(this)&&state.externalConnected&&!controller.panelTargetsExternal()))){dualAnimation.hide();updateDualAnimation();}
        refreshSettingsReadiness(state);
        restoreFailure=ConnectionStatusPolicy.afterBridgeStatus(restoreFailure,state.bridgeReady);
        updateConnectionStatus();
        if(restoreRequested&&state.wifiConnected)beginRestoreControls();
        if(handle!=null){handle.connected=state.bridgeReady;handle.invalidate();}
        UiState.ControlStatus recording=state.controls.get("screenrecord");
        boolean active=state.bridgeReady&&recording!=null&&recording.active;
        if(active!=recordingNotification){recordingNotification=active;updateNotification(active);}
    }
    private boolean accessibilityBound(){return DeckAccessibilityService.connected!=null;}
    private void rememberSettingsReadiness(){
        settingsReadinessKnown=true;settingsLastBridge=controller.state.bridgeReady;settingsLastAccessibilityEnabled=SetupReadiness.isAccessibilityServiceEnabled(this);settingsLastAccessibilityBound=accessibilityBound();settingsLastUsbDebugging=UsbDebugging.isEnabled(this);settingsRefreshPending=false;
    }
    private void refreshSettingsReadiness(UiState state){
        if(settingsPage==null)return;
        boolean enabled=SetupReadiness.isAccessibilityServiceEnabled(this),bound=accessibilityBound(),usb=UsbDebugging.isEnabled(this);
        if(!settingsReadinessKnown||settingsLastBridge!=state.bridgeReady||settingsLastAccessibilityEnabled!=enabled||settingsLastAccessibilityBound!=bound||settingsLastUsbDebugging!=usb){
            settingsReadinessKnown=true;settingsLastBridge=state.bridgeReady;settingsLastAccessibilityEnabled=enabled;settingsLastAccessibilityBound=bound;settingsLastUsbDebugging=usb;settingsRefreshPending=true;
        }
        if(settingsRefreshPending&&("connection".equals(settingsPage.category())||"shortcuts".equals(settingsPage.category()))&&(inlineShortcutEditor==null||!inlineShortcutEditor.isRecording())){
            settingsRefreshPending=false;
            if("shortcuts".equals(settingsPage.category()))disposeShortcutEditors();
            settingsPage.refreshCurrent();
        }
    }
    private void updateNotification(boolean recording){
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(41,controlsNotification(recording));
    }
    private Notification controlsNotification(boolean recording){
        PendingIntent open=PendingIntent.getService(this,1,new Intent(this,OverlayService.class).setAction(SHOW),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder notification=new Notification.Builder(this,"controls").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(recording?"Pocket_Tweak · Screen recording":"Pocket_Tweak")
            .setContentText(recording?"Video only · stops after 3 minutes · Movies/PocketTweak":"Tap to open controls")
            .setCategory(Notification.CATEGORY_SERVICE).setLocalOnly(true)
            .setShowWhen(false).setOngoing(true).setContentIntent(open).setOnlyAlertOnce(true);
        if(recording){
            PendingIntent stopRecording=PendingIntent.getService(this,4,new Intent(this,OverlayService.class).setAction(STOP_RECORDING),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            notification.addAction(new Notification.Action.Builder(null,"Stop recording",stopRecording).build());
        }
        return notification.build();
    }

    void windowChanged(){if(controller!=null)controller.windowChanged();}
    void systemUiWindowStateChanged(CharSequence eventClass){
        if(PowerMenuPolicy.isPowerMenuWindow(eventClass)){closeForSystem();return;}
        if(controller!=null&&SystemUiShadePolicy.mayYieldOffline(controller.state.bridgeReady,controller.panelWindowDisplayId(),eventClass)){
            if(panelShowing)yieldToSystemShade(0);
            return;
        }
        querySystemShade(true,systemShadeOwnsHandle);
    }
    void otherWindowStateChanged(){
        if(!systemShadeOwnsHandle)return;
        if(controller!=null&&!controller.state.bridgeReady){restoreHandleAfterShade();return;}
        querySystemShade(false,true);
    }
    private void querySystemShade(boolean mayYield,boolean mayRestore){
        if(controller==null||(!panelShowing&&!systemShadeOwnsHandle))return;
        if(systemUiShadeQueryInFlight){systemUiShadeQueryPending=true;systemUiShadePendingYield|=mayYield;systemUiShadePendingRestore|=mayRestore;return;}
        final int display=systemShadeOwnsHandle?systemShadeDisplay:controller.panelWindowDisplayId();
        if(display<0)return;
        final String outputIdentity=controller.identity();
        final FrameLayout requestedPanel=panelRoot;
        final boolean panelWasShowing=panelShowing;
        systemUiShadeQueryInFlight=true;
        controller.systemUiShadeFocused(display,focused->{
            systemUiShadeQueryInFlight=false;
            boolean sameOutput=current==this&&controller!=null&&controller.panelWindowDisplayId()==display&&outputIdentity.equals(controller.identity());
            boolean currentPanelMatches=current==this&&panelShowing&&panelRoot==requestedPanel;
            logShadeQuery(display,focused,sameOutput,panelWasShowing,currentPanelMatches);
            if(current==this&&controller!=null&&(Boolean.TRUE.equals(focused)||Boolean.FALSE.equals(focused))){
                if(Boolean.TRUE.equals(focused)){
                    if(mayYield&&panelWasShowing&&currentPanelMatches&&sameOutput)yieldToSystemShade(display);
                }else if(mayRestore&&systemShadeOwnsHandle&&systemShadeDisplay==display&&sameOutput){
                    restoreHandleAfterShade();
                }
            }
            if(systemUiShadeQueryPending){
                boolean nextYield=systemUiShadePendingYield,nextRestore=systemUiShadePendingRestore;
                systemUiShadeQueryPending=false;systemUiShadePendingYield=false;systemUiShadePendingRestore=false;
                querySystemShade(nextYield,nextRestore);
            }
        });
    }
    private void logShadeQuery(int display,Boolean focused,boolean sameOutput,boolean panelWasShowing,boolean currentPanelMatches){
        if((getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0)return;
        android.util.Log.i("NovaDeckShade","display="+display+" result="+(focused==null?"null":focused.toString())+
            " sameOutput="+sameOutput+" panelWasShowing="+panelWasShowing+" currentPanelMatches="+currentPanelMatches);
    }
    private void yieldToSystemShade(int display){
        systemShadeOwnsHandle=true;systemShadeDisplay=display;
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        if(panelShowing)closePanel();
        syncHandleVisibility();
    }
    private void restoreHandleAfterShade(){
        if(!systemShadeOwnsHandle)return;
        systemShadeOwnsHandle=false;systemShadeDisplay=-1;
        syncHandleVisibility();
    }
    private void fitPanelAfterRotation(){
        if(!panelShowing||panelRoot==null||controller==null)return;
        ViewGroup.LayoutParams current=panelRoot.getLayoutParams();
        if(!(current instanceof WindowManager.LayoutParams))return;
        WindowManager.LayoutParams params=(WindowManager.LayoutParams)current;
        if(!controller.state.fullScreen){
            Rect bounds=mainDisplayBounds();
            params.width=Math.min(dp(620),bounds.width()-dp(24));
            params.height=Math.min(dp(406),bounds.height()-dp(68));
        }
        try{((WindowManager)panelRoot.getContext().getSystemService(WINDOW_SERVICE)).updateViewLayout(panelRoot,params);}catch(RuntimeException ignored){}
        if(panel!=null)panel.render(controller.state);
    }
    /** True from opening the dashboard over a portrait app until the screen has turned to landscape. */
    private boolean panelRotatingToLandscape;
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(panelShowing&&panelRotatingToLandscape&&panelRoot!=null&&config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            // Our own landscape request: resize the open dashboard in place. Rebuilding it would drop the
            // request, let the app turn the screen back to portrait, and start over.
            panelRotatingToLandscape=false;
            new Handler(Looper.getMainLooper()).post(this::fitPanelAfterRotation);
            return;
        }
        new Handler(Looper.getMainLooper()).post(this::reconnectWindows);
    }
    @Override public void showSetup() {
        if(controller==null)return;
        if(home!=null){if(settingsPage!=null){settingsPage.selectCategory(settingsCategory);refreshSettingsPage();}return;}
        if(!Features.on(this,Features.DASHBOARD)){openHome();return;}
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        if(!panelShowing)showPanel();
        if(!panelShowing||panelRoot==null)return;
        settingsOpen=true;
        if(settingsPage==null){
            panel.enableControllerNavigation(false);
            settingsPage=new SettingsPageView(settingsContext(),this,settingsCategory);
            panelRoot.addView(settingsPage,new FrameLayout.LayoutParams(-1,-1));
            localScreenOnly(settingsPage,!controller.includePanelInMirror());
            updatePanelPresentation();
            if(quietSettingsOpen){panel.animate().cancel();panel.setAlpha(0);panel.setVisibility(View.INVISIBLE);}
            else{settingsPage.animateIn();hideDashboardBehindSettings(true);}
            settingsPage.requestFocus();rememberSettingsReadiness();
        }else{
            if("shortcuts".equals(settingsPage.category())&&inlineShortcutEditor!=null&&inlineShortcutEditor.isRecording())return;
            if("shortcuts".equals(settingsPage.category()))disposeShortcutEditors();
            settingsPage.refreshCurrent();
        }
    }
    /** Settings covers the dashboard completely: with see-through themes the dashboard would show through it. */
    private void hideDashboardBehindSettings(boolean hide){
        if(panel==null)return;
        DashboardView target=panel;target.animate().cancel();
        if(hide)target.animate().alpha(0).setDuration(140).withEndAction(()->{if(settingsOpen&&panel==target)target.setVisibility(View.INVISIBLE);}).start();
        else{target.setVisibility(View.VISIBLE);target.animate().alpha(1).setDuration(160).start();}
    }
    void exitSettingsPage(){exitSettingsPage(null);}
    void exitSettingsPage(Runnable afterClose){
        if(home!=null){home.finish();return;}
        if(settingsPage==null){if(afterClose!=null)afterClose.run();return;}
        SettingsPageView leaving=settingsPage;settingsCategory=leaving.category();
        disposeShortcutEditors();
        hideDashboardBehindSettings(false);
        leaving.animateOut(()->{
            if(settingsPage!=leaving)return;
            if(panelRoot!=null)panelRoot.removeView(leaving);settingsPage=null;settingsOpen=false;
            updatePanelPresentation();
            if(panel!=null){panel.enableControllerNavigation(!touchOnlyEnabled()&&(dashboardControllerInput||controller.panelTargetsExternal()));}
            if(afterClose!=null)afterClose.run();
        });
    }
    // ---- Without the dashboard: Settings inside HomeActivity ---------------------------------------
    static final String RESUME="dev.nova.deck.RESUME";
    private HomeActivity home;
    boolean homeMode(){return home!=null;}
    View attachHome(HomeActivity activity){
        disposeShortcutEditors();
        boolean again=home==activity;home=activity;
        settingsPage=new SettingsPageView(activity.themed(),this,again&&settingsPage!=null?settingsPage.category():SettingsCatalog.HOME);
        settingsOpen=true;rememberSettingsReadiness();
        UpdateCheck.daily(this,version->message("Pocket_Tweak "+version+" is available. See Settings → Updates"));
        return settingsPage;
    }
    void detachHome(HomeActivity activity){
        if(home!=activity)return;
        disposeShortcutEditors();
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        home=null;settingsPage=null;settingsOpen=false;settingsCategory=SettingsCatalog.DEFAULT;
    }
    private void openHome(){startActivity(new Intent(this,HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
    void openSettingsTab(String tab){settingsCategory=tab;if(settingsPage!=null)settingsPage.selectCategory(tab);else showSetup();}
    // ---- Features -------------------------------------------------------------------------------------
    /** What a feature's switch shows: LEDs and charging also have to be running. */
    boolean featureActive(String feature){
        if(!Features.on(this,feature))return false;
        return Features.LEDS.equals(feature)?StickLights.on(this):!Features.CHARGING.equals(feature)||ChargeSeparation.enabled(this);
    }
    /** A feature's switch. LEDs and charging simply start and stop; the others ask first, because more goes with them. */
    void setFeatureActive(String feature,boolean on){
        if(!Features.LEDS.equals(feature)&&!Features.CHARGING.equals(feature)){if(on)turnOnFeature(feature);else askTurnOffFeature(feature);return;}
        if(on&&!Features.on(this,feature))Features.set(this,feature,true);
        if(on&&Features.LEDS.equals(feature))StickLights.firstUse(this);
        if(Features.LEDS.equals(feature))StickLights.setOn(this,on,lightsFallback());else setChargeSeparation(on);
        refreshDashboard();new Handler(Looper.getMainLooper()).postDelayed(this::refreshSettingsPage,450);
    }
    /** Turns a feature on, through the setup steps it still needs. */
    void turnOnFeature(String feature){
        if(!SetupReadiness.featureReady(this,feature)){
            closePanel();
            startActivity(new Intent(this,MainActivity.class).putExtra("setup",true).putExtra("feature",feature).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
            if(home!=null)home.finish();
            return;
        }
        Features.set(this,feature,true);featuresChanged(feature,true);
    }
    /** Setup from "What do you want to use?" on, with what is in use now already ticked. */
    void redoSetup(){
        closePanel();
        startActivity(new Intent(this,MainActivity.class).putExtra("setup",true).putExtra("redo",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
        if(home!=null)home.finish();
    }
    void addRedoSetup(LinearLayout content){
        sectionLabel(content,"Setup");
        Button redo=new Button(content.getContext());redo.setText("Redo setup");redo.setAllCaps(false);styleSettingsButton(redo);redo.setOnClickListener(v->redoSetup());content.addView(redo,new LinearLayout.LayoutParams(-1,dp(52)));
        SettingsKit.note(content,"Goes through setup again, for features you skipped. Your settings, layout and themes stay as they are.");
    }
    void askTurnOffFeature(String feature){
        DashSheet sheet=new DashSheet(dialogContext(),"Turn off "+Features.label(feature)+"?");
        sheet.note(Features.DASHBOARD.equals(feature)?"The dashboard, floating button and hotkeys stop. Opening Pocket_Tweak shows a simple home screen instead. Your layout is kept."
            :Features.SYSTEM.equals(feature)?"Brightness per screen, refresh rate, fan and the other system controls stop. The pairing is kept, so turning it back on is quick."
            :"It stops right away. Your settings for it are kept.");
        sheet.option("Turn off",false,true,v->{sheet.dialog.dismiss();Features.set(this,feature,false);featuresChanged(feature,false);});
        sheet.option("Cancel",false,true,v->sheet.dialog.dismiss());
        sheet.dialog.setOnCancelListener(d->refreshSettingsPage());
        showSheet(sheet,440);refreshSettingsPage();
    }
    /** Starts or stops what belongs to a feature. */
    void featuresChanged(String feature,boolean on){
        if(Features.DASHBOARD.equals(feature))LauncherIcons.apply(this);
        switch(feature){
            case Features.LEDS:StickLights.resume(this);break;
            case Features.CHARGING:if(on)updateChargeSeparation();else ChargeSeparation.restore();break;
            case Features.COLOUR:ScreenColour.invalidate();if(on)applyScreenColour();else applyScreenColour(new int[]{100,100,100,100,100,100});break;
            case Features.EQUALIZER:if(!on&&installedJamesDsp()!=null)jamesDspPower(installedJamesDsp(),false);break;
            case Features.SYSTEM:burnIn.reset();if(controller!=null)controller.systemFeatureChanged(on);if(on&&controller!=null&&OnDeviceBridge.isPaired(this)&&!controller.state.bridgeReady&&!BridgeActivationService.isConnecting())BridgeActivationService.connect(this);break;
            case Features.DASHBOARD:
                if(on){if(home!=null)home.finish();startForegroundService(new Intent(this,OverlayService.class).setAction(SHOW));}
                else{closePanel();if(handle!=null){try{mainWindows.removeView(handle);}catch(RuntimeException ignored){}handle=null;}openHome();}
                return;
        }
        if(controller!=null)controller.refreshView();
        refreshSettingsPage();
    }
    /** Unsaved theme being edited on the Appearance page; survives page rebuilds. */
    ThemePalette themeDraft;boolean themeDraftNew;int themeDraftRole=-1;
    private boolean settingsRebuildPending;
    /** Rebuilds the current Settings page on the next frame (never inside the tapped control's own event). */
    void refreshSettingsPage(){
        if(settingsRebuildPending)return;settingsRebuildPending=true;
        new Handler(Looper.getMainLooper()).post(()->{settingsRebuildPending=false;if(settingsPage!=null)settingsPage.refreshCurrent();});
    }
    /** Widgets page: close Settings and start the dashboard's move-and-resize mode. */
    void arrangeDashboard(){exitSettingsPage(()->{if(panel!=null)panel.beginEditing();});}
    // ---- Batch 3: game audio, background music, screen colour, charging separation ----------
    private final BackgroundMusic music=new BackgroundMusic();
    private boolean gameAudioFaded,screenColourApplied;
    private int lastBatteryLevel=-1;private boolean lastPlugged;
    private final android.content.BroadcastReceiver batteryReceiver=new android.content.BroadcastReceiver(){
        @Override public void onReceive(Context context,android.content.Intent intent){
            int level=intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL,-1),scale=intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE,100);
            lastBatteryLevel=level<0||scale<=0?-1:Math.round(level*100f/scale);
            lastPlugged=intent.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED,0)!=0;
            updateChargeSeparation();
        }
    };
    private android.content.SharedPreferences audioPrefs(){return BackgroundMusic.prefs(this);}
    /** Dashboard opened or closed: fade game audio as configured and start or stop the music. */
    private void applyGameAudio(boolean open){
        if(controller==null)return;
        if(open){
            float[] levels=GameAudioPolicy.levels(audioPrefs().getBoolean("muteGame",false),audioPrefs().getBoolean("keepVisible",false),controller.panelTargetsExternal(),dualAnimation.showing(),controller.state.mainPackage,controller.state.upperPackage);
            if(levels[0]<1f||levels[1]<1f){gameAudioFaded=true;fadeGame(levels[0],levels[1]);}
            music.start(this);
        }else{
            if(gameAudioFaded){gameAudioFaded=false;fadeGame(1f,1f);}
            music.stop();
        }
    }
    private void fadeGame(float main,float upper){
        try{controller.helperRequest("audio_fade",new org.json.JSONObject().put("main",main).put("upper",upper).put("ms",audioPrefs().getInt("fadeMs",500)),null);}catch(org.json.JSONException ignored){}
    }
    private android.content.SharedPreferences screenPrefs(){return getSharedPreferences("screen",MODE_PRIVATE);}
    private void applyScreenColour(){
        if(!Features.on(this,Features.COLOUR)||!screenPrefs().getBoolean("active",false))return;
        applyScreenColour(ScreenColour.saved(this));
    }
    /** Applies colour values immediately (root through PServer, helper as fallback). */
    private void applyScreenColour(int[] values){
        ScreenColour.apply(this,values,(v,matrix,tint)->new Handler(Looper.getMainLooper()).post(()->{
            if(controller==null||!controller.state.bridgeReady){screenColourApplied=false;return;}
            try{
                org.json.JSONObject args=new org.json.JSONObject().put("matrix",matrix);
                if(tint!=null)args.put("tint",new org.json.JSONArray().put(tint[0]).put(tint[1]).put(tint[2]));
                for(int i=0;i<ScreenColour.KEYS.length;i++)args.put(ScreenColour.KEYS[i],v[i]);
                controller.helperRequest("display_color",args,result->{if(result==null)screenColourApplied=false;});
            }catch(org.json.JSONException ignored){}
        }));
    }
    /** Live widgets follow media and refresh weather only while the dashboard is open. */
    private void startWidgets(){
        if(controller==null)return;
        UpdateCheck.daily(this,version->message("Pocket_Tweak "+version+" is available. See Settings → Updates"));
        offerJdspUpdate();LauncherIcons.apply(this);
        HomeWidgets.onChange=()->{if(controller!=null&&panelShowing)controller.refreshView();};
        java.util.List<String> hidden=java.util.Arrays.asList(controller.state.hiddenControls.split(","));
        if(!hidden.contains(HomeWidgets.MEDIA))HomeWidgets.startMedia(this);
        if(!hidden.contains(HomeWidgets.WEATHER))HomeWidgets.refreshWeather(this,false);
    }
    /** Says once per version that the bundled PocketJDSP is newer than the installed one. */
    private void offerJdspUpdate(){
        String newer=Features.on(this,Features.EQUALIZER)?JamesDspInstaller.update(this):null;android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        if(newer==null||newer.equals(ui.getString("jdspUpdateSeen","")))return;
        ui.edit().putString("jdspUpdateSeen",newer).apply();message("PocketJDSP "+newer+" is ready. Update it in Settings → Pocket_EQ");
    }
    private void buildWidgetOptions(LinearLayout content){
        sectionLabel(content,"Clock widget");
        SettingsKit.choice(content,null,new String[]{"Digital","Analog"},HomeWidgets.analog(this)?1:0,index->HomeWidgets.setAnalog(this,index==1));
        sectionLabel(content,"Weather widget");
        String place=HomeWidgets.placeName(this);
        TextView current=SettingsKit.note(content,HomeWidgets.useLocation(this)?"Using your approximate location.":place.isEmpty()?"No place chosen yet. Search for your town or city:":"Place: "+place);
        LinearLayout search=new LinearLayout(content.getContext());search.setOrientation(LinearLayout.HORIZONTAL);search.setGravity(Gravity.CENTER_VERTICAL);
        EditText query=new EditText(content.getContext());query.setSingleLine(true);query.setHint("Town or city");query.setTextSize(14);styleSettingsEditText(query);query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        Button go=new Button(content.getContext());go.setText("Search");styleSettingsButton(go);
        search.addView(query,new LinearLayout.LayoutParams(0,dp(48),1));search.addView(go,new LinearLayout.LayoutParams(dp(110),dp(48)));content.addView(search,new LinearLayout.LayoutParams(-1,dp(52)));
        LinearLayout results=new LinearLayout(content.getContext());results.setOrientation(LinearLayout.VERTICAL);content.addView(results,new LinearLayout.LayoutParams(-1,-2));
        Runnable run=()->{String text=query.getText().toString().trim();if(text.length()<2){message("Type at least two letters");return;}results.removeAllViews();SettingsKit.note(results,"Searching…");
            HomeWidgets.search(text,(places,error)->{results.removeAllViews();if(error!=null){SettingsKit.note(results,error);return;}if(places.isEmpty()){SettingsKit.note(results,"No places found.");return;}
                for(HomeWidgets.Place found:places){Button pick=new Button(results.getContext());pick.setText(found.name);pick.setAllCaps(false);styleSettingsButton(pick);results.addView(pick,new LinearLayout.LayoutParams(-1,dp(48)));
                    pick.setOnClickListener(v->{HomeWidgets.choosePlace(this,found);current.setText("Place: "+found.name);results.removeAllViews();message("Weather set to "+HomeWidgets.shortPlace(found.name));});}});};
        go.setOnClickListener(v->run.run());
        query.setOnEditorActionListener((v,action,event)->{run.run();return true;});
        SettingsKit.choice(content,"Units",new String[]{"°C","°F"},HomeWidgets.fahrenheit(this)?1:0,index->HomeWidgets.setFahrenheit(this,index==1));
        settingSwitch(content,"Use my location",HomeWidgets.useLocation(this),v->{
            if(!v){HomeWidgets.setUseLocation(this,false);return;}
            if(checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED){HomeWidgets.setUseLocation(this,true);return;}
            closePanel();try{startActivity(new android.content.Intent(this,LocationAccessActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException blocked){message("Could not ask for location access");}
        });
        SettingsKit.note(content,"Off by default: Pocket_Tweak only asks for approximate location if you turn this on. Weather comes from Open-Meteo (no account).");
        sectionLabel(content,"Media player widget");
        SettingsKit.note(content,HomeWidgets.mediaAllowed()?"Media access is allowed.":"Android shares what is playing only with apps that have notification access. Tap the widget once to allow it.");
    }
    private void buildScreenSettings(LinearLayout content){
        sectionLabel(content,"Screen colour");
        android.content.SharedPreferences p=screenPrefs();
        String[][] rows={{"saturation","Saturation","0","200"},{"contrast","Contrast","50","150"},{"brightness","Brightness","50","150"},{"red","White balance · red","50","100"},{"green","White balance · green","50","100"},{"blue","White balance · blue","50","100"}};
        // The picture stays beside the sliders, so every change shows without scrolling back.
        LinearLayout beside=new LinearLayout(content.getContext()),sliders=new LinearLayout(content.getContext());sliders.setOrientation(LinearLayout.VERTICAL);sliders.setClipChildren(false);beside.setClipChildren(false);
        LedPainting picture=new LedPainting(content.getContext());
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1.2f);left.rightMargin=dp(14);beside.addView(picture,left);beside.addView(sliders,new LinearLayout.LayoutParams(0,-2,1));
        content.addView(beside,new LinearLayout.LayoutParams(-1,-2));
        for(int r=0;r<rows.length;r++){
            String[] row=rows[r];
            SettingsKit.slider(sliders,row[1],Integer.parseInt(row[2]),Integer.parseInt(row[3]),p.getInt(row[0],100),"%",(value,done)->{
                int[] values=ScreenColour.saved(this);values[java.util.Arrays.asList(ScreenColour.KEYS).indexOf(row[0])]=value;
                picture.wake();
                applyScreenColour(values);
                if(done)screenPrefs().edit().putInt(row[0],value).putBoolean("active",true).apply();
            });
        }
        Button reset=new Button(content.getContext());reset.setText("Reset to normal");styleSettingsButton(reset);content.addView(reset,new LinearLayout.LayoutParams(-1,dp(48)));
        reset.setOnClickListener(v->{android.content.SharedPreferences.Editor edit=screenPrefs().edit();for(String[] row:rows)edit.putInt(row[0],100);edit.putBoolean("active",false).apply();applyScreenColour(ScreenColour.saved(this));refreshSettingsPage();});
        SettingsKit.note(content,"Changes the whole screen the moment a slider moves, the way OdinTools sets saturation (Retroid's root service, or the Pocket_Tweak helper as a fallback). Settings come back after a restart. Brightness, contrast and white balance take over from Night light while they are not at 100%.");
    }
    /** Settings writes for the stick LEDs go through the helper when Retroid's root service is missing. */
    StickLights.Fallback lightsFallback(){
        return (key,value)->new Handler(Looper.getMainLooper()).post(()->{
            if(controller==null||!controller.state.bridgeReady){message("Stick LEDs need Retroid's root service or system controls");return;}
            try{controller.helperRequest("light_setting",new org.json.JSONObject().put("key",key).put("value",value),null);}catch(org.json.JSONException ignored){}
        });
    }
    private void buildLightsSettings(LinearLayout content){LedSettings.build(this,content);}
    void refreshDashboard(){if(controller!=null)controller.refreshView();}
    void applyDashboardPreset(String[] layout){new Handler(Looper.getMainLooper()).post(()->{if(controller!=null)controller.applyPresetLayout(layout[0],layout[1],layout[2],layout.length>3?layout[3]:"");});}
    /** Setup changed the theme or slider layout while the service runs. */
    void lookChanged(){new Handler(Looper.getMainLooper()).post(()->{ThemeStore.applySaved(this);if(controller!=null)controller.reloadDashboardLayout();themeChanged();});}
    /** Shows a DashSheet over the dashboard at up to widthDp wide. */
    void showSheet(DashSheet sheet,int widthDp){
        Fonts.apply(sheet.body);
        showDialog(sheet.dialog);
        DashSheet.transparentWindow(sheet.dialog);
        sheet.dialog.getWindow().setLayout(Math.min(dp(widthDp),mainDisplayBounds().width()-dp(32)),WindowManager.LayoutParams.WRAP_CONTENT);
    }
    /** Sound & haptics → Volume. */
    private void buildAudioSettings(LinearLayout content){
        sectionLabel(content,"Volume");
        SettingsKit.slider(content,"Master volume",0,100,controller.state.volume,"%",(value,done)->controller.setVolume(value));
        if(controller.state.bridgeReady&&controller.state.externalConnected){
            SettingsKit.slider(content,"App on the handheld screen",0,100,controller.state.mainAudio,"%",(value,done)->{if(done)controller.setMainAudio(value);});
            SettingsKit.slider(content,"App on the top screen",0,100,controller.state.upperAudio,"%",(value,done)->{if(done)controller.setUpperAudio(value);});
        }
        DeviceSwitches.links(this,content,"audio_output","audio_settings");
        if(controller.state.bridgeReady)DeviceSwitches.section(this,content,"Quiet",DeviceSwitches.on("audio"));
        sectionLabel(content,"Volume sliders");
        TextView[] stepNote=new TextView[1];
        SettingsKit.slider(content,"Volume step",1,25,getSharedPreferences("ui",MODE_PRIVATE).getInt(ControlSlider.VOLUME_STEP,5),"%",(value,done)->{if(done)getSharedPreferences("ui",MODE_PRIVATE).edit().putInt(ControlSlider.VOLUME_STEP,value).apply();if(stepNote[0]!=null)stepNote[0].setText(volumeStepNote(value));});
        stepNote[0]=SettingsKit.note(content,volumeStepNote(getSharedPreferences("ui",MODE_PRIVATE).getInt(ControlSlider.VOLUME_STEP,5)));
        settingSwitch(content,"Fine volume steps (uses PocketJDSP)",FineVolume.enabled(this),v->{getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean(FineVolume.PREF,v).apply();if(controller!=null)controller.setVolume(controller.state.volume);refreshSettingsPage();});
        SettingsKit.note(content,"Android only has "+((android.media.AudioManager)getSystemService(AUDIO_SERVICE)).getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)+" volume levels. With this on and PocketJDSP running, Pocket_Tweak sets the level just above what you asked for and PocketJDSP lowers it by the small rest, so a 2% step really is 2%. The physical volume buttons still move in Android's whole levels."+(FineVolume.enabled(this)&&!FineVolume.active(this)?" PocketJDSP isn't running right now, so whole levels are used.":""));
        sectionLabel(content,"Volume mixer (experimental)");
        SettingsKit.note(content,"Set each app's own volume while it plays. Uses the same per-app control as the screen audio sliders; levels reset when system controls reconnect.");
        LinearLayout mixerRows=new LinearLayout(content.getContext());mixerRows.setOrientation(LinearLayout.VERTICAL);
        Button load=new Button(content.getContext());load.setText("Show apps playing audio");styleSettingsButton(load);content.addView(load,new LinearLayout.LayoutParams(-1,dp(48)));
        content.addView(mixerRows,new LinearLayout.LayoutParams(-1,-2));
        load.setOnClickListener(v->controller.helperRequest("mixer",new org.json.JSONObject(),result->fillMixer(mixerRows,result)));
    }
    private void buildEqualizerSettings(LinearLayout content){
        sectionLabel(content,"Equalizer (PocketJDSP)");
        String dsp=installedJamesDsp();
        if(dsp==null){
            SettingsKit.note(content,"PocketJDSP is Pocket_Tweak's system-wide equalizer (a fork of RetroidJamesDSP) with a Retroid Pocket 5 speaker profile. It comes with Pocket_Tweak; once installed you can turn it on and off and open it from here.");
            Button install=new Button(content.getContext());install.setText(JamesDspInstaller.busy()?"Installing…":"Install PocketJDSP");styleSettingsButton(install);content.addView(install,new LinearLayout.LayoutParams(-1,dp(48)));
            install.setOnClickListener(v->JamesDspInstaller.install(this,(text,finished)->{message(text);if(finished&&text.startsWith("Confirm"))closePanel();}));
        }else{
            SettingsKit.note(content,(JamesDspInstaller.POCKET_JDSP.equals(dsp)?"PocketJDSP":"RetroidJamesDSP")+" is installed. Its equalizer, presets and speaker profiles live in its own app; Pocket_Tweak can switch it on or off and open it."+(JamesDspInstaller.POCKET_JDSP.equals(dsp)?"":" Install PocketJDSP to get the Nothing-style version with the Pocket Tweak Profile (uninstall RetroidJamesDSP first)."));
            String newer=JamesDspInstaller.update(this);
            if(newer!=null){
                Button update=new Button(content.getContext());update.setText(JamesDspInstaller.busy()?"Installing…":"Update PocketJDSP to "+newer);styleSettingsButton(update);content.addView(update,new LinearLayout.LayoutParams(-1,dp(48)));
                update.setOnClickListener(v->JamesDspInstaller.install(this,(text,finished)->{message(text);if(finished&&text.startsWith("Confirm"))closePanel();}));
                SettingsKit.note(content,"A newer PocketJDSP came with this Pocket_Tweak. Your presets and settings are kept.");
            }
            LinearLayout power=new LinearLayout(content.getContext());power.setOrientation(LinearLayout.HORIZONTAL);
            Button on=new Button(content.getContext());on.setText("Turn on");styleSettingsButton(on);Button off=new Button(content.getContext());off.setText("Turn off");styleSettingsButton(off);
            power.addView(on,new LinearLayout.LayoutParams(0,dp(48),1));power.addView(off,new LinearLayout.LayoutParams(0,dp(48),1));content.addView(power,new LinearLayout.LayoutParams(-1,dp(52)));
            on.setOnClickListener(v->jamesDspPower(dsp,true));off.setOnClickListener(v->jamesDspPower(dsp,false));
            Button open=new Button(content.getContext());open.setText(JamesDspInstaller.POCKET_JDSP.equals(dsp)?"Open PocketJDSP":"Open JamesDSP");styleSettingsButton(open);content.addView(open,new LinearLayout.LayoutParams(-1,dp(48)));
            open.setOnClickListener(v->{android.content.Intent launch=getPackageManager().getLaunchIntentForPackage(dsp);if(launch==null){message("JamesDSP cannot be opened");return;}closePanel();startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));});
            Button setup=new Button(content.getContext());setup.setText("Retroid audio setup");styleSettingsButton(setup);content.addView(setup,new LinearLayout.LayoutParams(-1,dp(48)));
            setup.setOnClickListener(v->{closePanel();try{startActivity(new android.content.Intent().setClassName(dsp,"me.timschneeberger.rootlessjamesdsp.retroid.RetroidSetupActivity").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException missing){message("This JamesDSP build has no Retroid setup screen");}});
        }
        }
    private void buildGameAudioSettings(LinearLayout content){
        sectionLabel(content,"Game audio");
        settingSwitch(content,"Mute game while the dashboard is open",audioPrefs().getBoolean("muteGame",false),v->audioPrefs().edit().putBoolean("muteGame",v).apply());
        settingSwitch(content,"Keep sound if the game is still visible on the other screen",audioPrefs().getBoolean("keepVisible",false),v->audioPrefs().edit().putBoolean("keepVisible",v).apply());
        SettingsKit.slider(content,"Mute fade",0,2000,audioPrefs().getInt("fadeMs",500)," ms",(value,done)->{if(done)audioPrefs().edit().putInt("fadeMs",value).apply();}).step=50;
        SettingsKit.note(content,"Game sound fades out when the dashboard opens and back in when it closes, over the Mute fade time. Apps on both screens are muted unless you keep sound for a game still visible on the other screen.");
        sectionLabel(content,"Background music");
        settingSwitch(content,"Play music while the dashboard is open",BackgroundMusic.enabled(this),v->BackgroundMusic.prefs(this).edit().putBoolean(BackgroundMusic.ENABLED,v).apply());
        String track=BackgroundMusic.trackName(this);
        SettingsKit.note(content,track.isEmpty()?"No track chosen yet.":"Track: "+track);
        Button choose=new Button(content.getContext());choose.setText(track.isEmpty()?"Choose an MP3":"Choose a different track");styleSettingsButton(choose);content.addView(choose,new LinearLayout.LayoutParams(-1,dp(48)));
        choose.setOnClickListener(v->{closePanel();try{startActivity(new android.content.Intent(this,PickMusicActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException blocked){message("Could not open the file picker");}});
        SettingsKit.slider(content,"Music volume",0,100,BackgroundMusic.volume(this),"%",(value,done)->{BackgroundMusic.prefs(this).edit().putInt(BackgroundMusic.VOLUME,value).apply();music.setVolume(value);});
    }
    private void buildFeedbackSettings(LinearLayout content){
        sectionLabel(content,"Click sounds");
        settingSwitch(content,"Button sounds",UiSounds.enabled(this),v->UiSounds.setEnabled(this,v));
        settingSwitch(content,"Dashboard Click sounds",UiSounds.navigationEnabled(this),v->UiSounds.setNavigationEnabled(this,v));
        SettingsKit.note(content,"Button sounds play when a control is pressed. Dashboard Click sounds add a lighter click each time the D-pad moves around the dashboard.");
        int sound=UiSounds.soundIndex(this);
        for(int row=0;row<UiSounds.SOUND_LABELS.length;row+=3){
            final int start=row;
            String[] labels=java.util.Arrays.copyOfRange(UiSounds.SOUND_LABELS,row,Math.min(UiSounds.SOUND_LABELS.length,row+3));
            SettingsKit.choice(content,row==0?"Sound":null,labels,sound>=row&&sound<row+3?sound-row:-1,index->{UiSounds.setSound(this,start+index);UiSounds.preview(this,UiSounds.volume(this));refreshSettingsPage();});
        }
        SettingsKit.note(content,"Frost, Dust and Felt are softer, muted tactile clicks.");
        SettingsKit.slider(content,"Click volume",0,100,UiSounds.volume(this),"%",(value,done)->{UiSounds.setVolume(this,value);if(done)UiSounds.preview(this,value);});
        buildHapticSettings(content);
    }
    private String installedJamesDsp(){return JamesDspInstaller.installed(this);}
    private void jamesDspPower(String pkg,boolean on){
        sendBroadcast(new android.content.Intent("me.timschneeberger.rootlessjamesdsp.SET_POWER_STATE").setPackage(pkg).putExtra("rootlessjamesdsp.enabled",on));
        message(on?"Asked the equalizer to turn on":"Asked the equalizer to turn off");
    }
    private void fillMixer(LinearLayout rows,org.json.JSONObject result){
        rows.removeAllViews();
        if(result==null){SettingsKit.note(rows,"Reconnect system controls to use the mixer.");return;}
        org.json.JSONArray apps=result.optJSONArray("apps");
        if(apps==null||apps.length()==0){SettingsKit.note(rows,"No app is playing audio right now. Start something, then tap again.");return;}
        for(int i=0;i<apps.length();i++){
            org.json.JSONObject app=apps.optJSONObject(i);if(app==null)continue;
            int uid=app.optInt("uid",-1);if(uid<0)continue;
            org.json.JSONArray names=app.optJSONArray("packages");String pkg=names!=null&&names.length()>0?names.optString(0):"";
            String label=pkg;try{label=getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception unknown){if(label.isEmpty())label="App "+uid;}
            // Follows the slider while it moves (at most ~12 updates a second), then the final value.
            final long[] lastSent={0};final int[] lastValue={-1};
            SettingsKit.slider(rows,label+(app.optBoolean("playing")?"":" (paused)"),0,100,app.optInt("gain",100),"%",(value,done)->{
                long now=SystemClock.uptimeMillis();
                if(!done&&(now-lastSent[0]<80||value==lastValue[0]))return;
                lastSent[0]=now;lastValue[0]=value;
                try{controller.helperRequest("mixer_set",new org.json.JSONObject().put("uid",uid).put("gain",value),null);}catch(org.json.JSONException ignored){}
            });

        }
    }
    void setChargeSeparation(boolean on){
        ChargeSeparation.configure(this,on,ChargeSeparation.stopAt(this),ChargeSeparation.resumeAt(this));
        // Retroid's own fixed 80% limit would stop earlier than the one set here.
        UiState.ControlStatus fixed=on&&controller!=null&&controller.state.bridgeReady?controller.state.controls.get("charge_limit"):null;
        if(fixed!=null)try{controller.helperRequest("control",new org.json.JSONObject().put("id","charge_limit").put("enabled",false),result->{});}catch(org.json.JSONException impossible){}
        if(on)updateChargeSeparation();else ChargeSeparation.restore();
        refreshDashboard();
    }
    private void updateChargeSeparation(){if(ChargeSeparation.enabled(this)&&lastBatteryLevel>=0)ChargeSeparation.onBattery(this,lastBatteryLevel,lastPlugged);}
    private TextView chargeStatusView;private String lastChargeStatus="";
    private void buildPowerSettings(LinearLayout content){
        sectionLabel(content,"Charging separation");
        chargeStatusView=SettingsKit.label(content.getContext(),"",14,ControlStyle.TEXT);chargeStatusView.setPadding(0,dp(4),0,dp(4));content.addView(chargeStatusView,new LinearLayout.LayoutParams(-1,-2));
        showChargeStatus();
        SettingsKit.slider(content,"Limit",ChargeSeparationPolicy.MIN_STOP,100,ChargeSeparation.stopAt(this),"%",(value,done)->{
            if(!done)return;ChargeSeparation.configure(this,ChargeSeparation.prefs(this).getBoolean(ChargeSeparation.ENABLED,false),value,ChargeSeparation.resumeAt(this));updateChargeSeparation();
        }).scale(0,100);
        boolean topUp=ChargeSeparation.topUp(this);
        settingSwitch(content,"Top up",topUp,on->{ChargeSeparation.prefs(this).edit().putBoolean(ChargeSeparation.TOP_UP,on).apply();updateChargeSeparation();refreshSettingsPage();});
        SettingsKit.note(content,topUp?"Plugged in below the limit, the battery always charges up to it, then the charger runs the device directly."
            :"Off: after reaching the limit, the battery waits until it is down to the level below before it charges again.");
        if(!topUp)SettingsKit.slider(content,"Charge again at",ChargeSeparationPolicy.MIN_RESUME,95,ChargeSeparation.resumeAt(this),"%",(value,done)->{
            if(!done)return;ChargeSeparation.configure(this,ChargeSeparation.prefs(this).getBoolean(ChargeSeparation.ENABLED,false),ChargeSeparation.stopAt(this),value);updateChargeSeparation();
        }).scale(0,100);
        SettingsKit.note(content,"Below the limit, the battery charges up to it. Above it, the charger is cut off until the battery is down to the limit. At the limit, the charger runs the device and the battery rests. The Direct power widget is the same switch.");
        if(!ChargeSeparation.supported())SettingsKit.note(content,"This firmware does not expose Retroid's charge limit control, so charging separation is unavailable.");
    }
    private void showChargeStatus(){
        if(chargeStatusView==null)return;
        chargeStatusView.setText((ChargeSeparation.enabled(this)?ChargeSeparation.status():"Off")+(lastBatteryLevel>=0?" · battery "+lastBatteryLevel+"%":""));
    }
    final DualScreenAnimation dualAnimation=new DualScreenAnimation();
    /** Shows the top-screen animation while the dashboard is open on the handheld, if turned on. */
    void updateDualAnimation(){
        boolean want=panelShowing&&controller!=null&&DualScreenAnimation.enabled(this)&&controller.state.externalConnected&&!controller.panelTargetsExternal();
        if(!want){dualAnimation.hide();return;}
        dualAnimation.show(this,controller.externalDisplayId());
    }
    /** Frosted glass behind see-through themes, where Android 12+ cross-window blur is available. */
    private void applyPanelBlur(WindowManager.LayoutParams params){
        if(Build.VERSION.SDK_INT<31)return;
        if(ControlStyle.transparent()){params.flags|=WindowManager.LayoutParams.FLAG_BLUR_BEHIND;params.setBlurBehindRadius(dp(ControlStyle.frost()?56:ControlStyle.glass()?34:26));}
        else{params.flags&=~WindowManager.LayoutParams.FLAG_BLUR_BEHIND;params.setBlurBehindRadius(0);}
    }
    private boolean themeChangePending;
    /**
     * Swaps a theme in without closing anything. Deferred to the next frame and coalesced: the
     * control that asked for it (a slider, a switch) is part of the page being rebuilt, and
     * rebuilding inside its own touch handling crashed the app.
     */
    private final Runnable albumRetheme=()->{
        if(!AlbumTheme.ID.equals(ThemeStore.active(this).id))return;
        if(settingsOpen){resolutionUiHandler.postDelayed(this.albumRetheme,3000);return;}
        ThemeStore.applySaved(this);themeChanged();
    };
    void themeChanged(){
        if(themeChangePending)return;
        themeChangePending=true;
        new Handler(Looper.getMainLooper()).post(()->{
            themeChangePending=false;
            try{applyThemeChange();}
            catch(RuntimeException failure){
                android.util.Log.e("PocketTweak","Theme change failed",failure);
                try{closePanel();}catch(RuntimeException ignored){}
                message("Theme applied — reopen the dashboard");
            }
        });
    }
    private void applyThemeChange(){
        if(home!=null){home.rebuild();return;}
        if(dualAnimation.showing()){dualAnimation.hide();updateDualAnimation();}
        if(panelRoot!=null&&panelRoot.isAttachedToWindow()&&panelRoot.getLayoutParams() instanceof WindowManager.LayoutParams){
            WindowManager.LayoutParams params=(WindowManager.LayoutParams)panelRoot.getLayoutParams();applyPanelBlur(params);
            try{((WindowManager)panelRoot.getContext().getSystemService(WINDOW_SERVICE)).updateViewLayout(panelRoot,params);}catch(RuntimeException ignored){}
        }
        if(handle!=null)handle.invalidate();
        if(panelRoot!=null&&panel!=null){
            int index=panelRoot.indexOfChild(panel);ViewGroup.LayoutParams params=panel.getLayoutParams();
            String focusedControl=panel.focusedControl();int scrolled=panel.scrollPosition();
            panel.enableControllerNavigation(false);panelRoot.removeView(panel);
            panel=new DashboardView(uiContext,controller);panel.render(controller.state);
            if(controller.state.fullScreen)panel.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            panelRoot.addView(panel,Math.max(0,index),params);
            if(!settingsOpen)panel.enableControllerNavigation(dashboardControllerInput&&!touchOnlyEnabled());
            else panel.setVisibility(View.INVISIBLE);
            // Keep the place (a new cover re-themes the open dashboard).
            DashboardView rebuilt=panel;rebuilt.post(()->{rebuilt.restoreScroll(scrolled);if(focusedControl!=null&&!settingsOpen)rebuilt.focusControl(focusedControl);});
        }
        if(settingsPage!=null&&panelRoot!=null){
            SettingsPageView previous=settingsPage;String category=previous.category();int scroll=previous.scrollPosition();
            disposeShortcutEditors();
            ViewGroup.LayoutParams params=previous.getLayoutParams();int index=panelRoot.indexOfChild(previous);
            panelRoot.removeView(previous);
            settingsPage=new SettingsPageView(settingsContext(),this,category);
            panelRoot.addView(settingsPage,index<0?panelRoot.getChildCount():index,params);
            localScreenOnly(settingsPage,!controller.includePanelInMirror());
            settingsPage.restoreScroll(scroll);settingsPage.requestFocus();
        }
    }
    void settingsCategoryChanged(String previous,String next){
        settingsCategory=next;
        settingsRefreshPending=false;
        if("ledlab".equals(next))LedLabPage.enter(this);
        if("shortcuts".equals(previous)&&!"shortcuts".equals(next))disposeShortcutEditors();
    }
    @Override public void openConnectionSettings(){
        settingsCategory="connection";
        if(settingsPage!=null){settingsPage.selectCategory("connection");return;}
        if(!panelShowing)showPanel();
        if(panelShowing)showSetup();
    }
    @Override public void openControlSettings(String id){
        if("wifi".equals(id))openSettings(android.provider.Settings.ACTION_WIFI_SETTINGS);
        else if("bluetooth".equals(id))openSettings(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS);
    }
    @Override public void networkAvailable(){
        if(restoreRequested){beginRestoreControls();return;}
        if(!dashboardReady||controller==null||controller.state.bridgeReady||!OnDeviceBridge.isPaired(this)
                ||autoRecoveryAttempted||BridgeActivationService.isConnecting())return;
        autoRecoveryAttempted=true;activationLaunched=true;restoreFailure="";
        BridgeActivationService.connectAfterBoot(this);
    }
    @Override public void networkUnavailable(){autoRecoveryAttempted=false;}
    void accessibilityWindowPackage(CharSequence packageName){
        String opened=packageName==null?"":packageName.toString();
        if(!opened.isEmpty()&&!"com.android.systemui".equals(opened)&&!getPackageName().equals(opened)&&!"android".equals(opened))windowPackage=opened;
        if(!wifiPanelOpen)return;
        String pkg=packageName==null?"":packageName.toString();
        if("com.android.settings".equals(pkg)||"com.android.systemui".equals(pkg)){
            wifiPanelSeenSettings=true;return;
        }
        if(!wifiPanelSeenSettings)return;
        wifiPanelOpen=false;wifiPanelSeenSettings=false;
        settingsCategory="connection";
        syncHandleVisibility();
        if(controller!=null){if(!panelShowing)showPanel();if(panelShowing)showSetup();}
    }
    private void startRestoreControls(){
        if(controller==null)return;
        restoreFailure="";
        if(!OnDeviceBridge.isPaired(this)){startInlinePairing();return;}
        restoreRequested=true;
        if(BridgeActivationService.isConnecting()){activationLaunched=true;updateConnectionStatus();return;}
        if(!controller.state.wifiConnected){updateConnectionStatus();openWifiSettingsPanel();return;}
        beginRestoreControls();
    }
    private void beginRestoreControls(){
        if(!restoreRequested||controller==null||!controller.state.wifiConnected||activationLaunched||BridgeActivationService.isConnecting())return;
        activationLaunched=true;restoreFailure="";updateConnectionStatus();BridgeActivationService.connect(this);
    }
    private void startInlinePairing(){
        boolean notificationReady=BridgeActivationService.preparePairing(this);
        DeckAccessibilityService service=DeckAccessibilityService.connected;
        if(service!=null&&service.showPairingPanel()){
            openDeveloperOptions();return;
        }
        if(notificationReady){openDeveloperOptions();return;}
        restoreFailure="Could not open the pairing keypad. Re-enable Pocket_Tweak under Accessibility and try again.";updateConnectionStatus();
    }
    private void openWifiSettingsPanel(){
        if(wifiPanelOpen)return;
        wifiPanelOpen=true;wifiPanelSeenSettings=false;
        if(controller!=null)controller.wakeHandheldForActivity("com.android.settings");
        if(panelShowing)closePanel();
        if(handle!=null)handle.setVisibility(View.GONE);
        Intent intent=new Intent(android.provider.Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try{startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
        catch(Exception error){wifiPanelOpen=false;wifiPanelSeenSettings=false;syncHandleVisibility();restoreFailure="Open Android Wi-Fi settings, then return and choose Restore controls";updateConnectionStatus();}
    }
    private void updateConnectionStatus(){
        if(connectionStatusView==null||controller==null)return;
        boolean paired=OnDeviceBridge.isPaired(this);
        boolean usb=UsbDebugging.isEnabled(this);
        boolean connecting=BridgeActivationService.isConnecting()||activationLaunched;
        String status=controller.state.bridgeReady?(usb?"Connected":"Connected · USB debugging is off"):connecting?nonempty(BridgeActivationService.currentMessage(),"Restoring controls…")
                :restoreRequested&&!controller.state.wifiConnected?"Waiting for Wi-Fi":!restoreFailure.isEmpty()?restoreFailure:"System controls unavailable";
        connectionStatusView.setText(status);
        if(connectionHelpView!=null){
            if(!paired)connectionHelpView.setText("Pair this device from Android Wireless debugging. Local controls and profiles remain available.");
            else if(controller.state.bridgeReady)connectionHelpView.setText(usb?"USB debugging keeps controls working with Wi-Fi off. No cable is needed.":"Enable USB debugging below before turning Wi-Fi off.");
            else connectionHelpView.setText("Connect to Wi-Fi briefly to restore controls. Keep USB debugging on afterward. Wireless debugging returns to its previous setting.");
        }
        if(usbDebuggingButton!=null){usbDebuggingButton.setText(usb?"On":"Enable");usbDebuggingButton.setEnabled(!usb&&!connecting);}
        if(restoreControlsButton!=null){
            restoreControlsButton.setText(paired?"Restore controls":"Pair this device");
            restoreControlsButton.setEnabled(!connecting&&!controller.state.bridgeReady);
        }
    }
    private static String nonempty(String value,String fallback){return value==null||value.trim().isEmpty()?fallback:value;}
    /** Fills one tab. A tab whose feature is switched off shows how to turn it on, with its settings greyed out. */
    /** @param ownSwitch the page heading already has the feature's switch, so no "turn on" card is needed */
    void populateSettingsCategory(SettingsCatalog.Tab tab,LinearLayout page,boolean ownSwitch){
        if(controller==null)return;
        LinearLayout content=page;int first=page.getChildCount();
        if(!Features.on(this,tab.feature)){if(!ownSwitch)FeatureCards.offBanner(this,page,tab.feature);content=FeatureCards.locked(page);}
        LinearLayout.LayoutParams fill=new LinearLayout.LayoutParams(-1,-2);
        switch(tab.id){
            case "home":FeatureCards.home(this,content);break;
            case "widgets":content.addView(new WidgetSettingsView(content.getContext(),this,controller),fill);break;
            case "dashboard":buildDashboardSettings(content);break;
            case "behaviour":buildBehaviourSettings(content);break;
            case "widgetoptions":buildWidgetOptions(content);break;
            case "appearance":content.addView(new AppearanceSettingsView(content.getContext(),this,false),fill);break;
            case "style":content.addView(new AppearanceSettingsView(content.getContext(),this,true),fill);break;
            case "animation":buildAnimationSettings(content);break;
            case "output":buildOutputSettings(content);break;
            case "screen":buildScreenSettings(content);break;
            case "burnin":buildBurnInSettings(content);break;
            case "displayoptions":DeviceSwitches.section(this,content,"Picture","night","dark","inversion");DeviceSwitches.section(this,content,"Rotation & sleep","rotation","force_landscape","keep_awake");break;
            case "gamemode":buildGameModeSettings(content);break;
            case "gamepad":buildGamepadSettings(content);break;
            case "wireless":
                DeviceSwitches.section(this,content,"Wireless",DeviceSwitches.on("wireless"));DeviceSwitches.links(this,content,"hotspot","cast");
                sectionLabel(content,"Tools");DeviceSwitches.links(this,content,"clear_recents","keyboard","quick_panel","quick_settings");break;
            case "second":buildSecondScreenSettings(content);break;
            case "lights":buildLightsSettings(content);break;
            case "ledlab":LedLabPage.build(this,content);break;
            case "audio":buildAudioSettings(content);break;
            case "equalizer":buildEqualizerSettings(content);break;
            case "gameaudio":buildGameAudioSettings(content);break;
            case "feedback":buildFeedbackSettings(content);break;
            case "power":buildPowerSettings(content);break;
            case "screenshots":buildScreenshotSettings(content);break;
            case "performance":buildPerformanceSettings(content);break;
            case "connection":buildConnectionSettings(content);addDiagnostics(content);break;
            case "about":AboutPages.report(this,content);content.addView(new AboutDeviceView(content.getContext(),this,controller),fill);break;
            case "privacy":AboutPages.privacy(this,content);break;
            case "credits":AboutPages.credits(this,content);break;
            case "licensing":AboutPages.licensing(this,content);break;
            case "hotkeys":buildHotkeySettings(content);break;
            case "configuration":ConfigBackup.settings(this,content);break;
            case "reset":FreshStart.settings(this,content);break;
            case "obtainium":AboutPages.obtainium(this,content);break;
            case "developer":DevTools.buildSettings(this,content);break;
            case "padtest":content.addView(new ControllerTestView(content.getContext()),fill);break;
            case "shortcuts":disposeShortcutEditors();shortcutSettings=new ShortcutSettingsView(content.getContext(),this,controller);content.addView(shortcutSettings,fill);break;
        }
        SettingsCards.group(content,content==page?first:0);
    }
    TextView sectionLabel(LinearLayout parent,String text){
        TextView label=new TextView(parent.getContext());label.setText(text);label.setTextSize(12);label.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));label.setTextColor(ControlStyle.palette().hasRainbow()?ControlStyle.palette().rainbowInk(sectionCount(parent),ControlStyle.MUTED):ControlStyle.MUTED);label.setTag("section");label.setAllCaps(true);label.setLetterSpacing(.1f);label.setPadding(0,dp(14),0,dp(5));parent.addView(label,new LinearLayout.LayoutParams(-1,dp(42)));return label;
    }
    /** How many section labels the page already has (Super EU colours them in turn). */
    private static int sectionCount(LinearLayout parent){int count=0;for(int i=0;i<parent.getChildCount();i++)if("section".equals(parent.getChildAt(i).getTag()))count++;return count;}
    private LinearLayout settingsRow(LinearLayout parent){
        LinearLayout row=new LinearLayout(parent.getContext());row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(2),0,dp(2));parent.addView(row,new LinearLayout.LayoutParams(-1,dp(52)));return row;
    }
    private TextView rowText(LinearLayout row,String title,String subtitle){
        LinearLayout labels=new LinearLayout(row.getContext());labels.setOrientation(LinearLayout.VERTICAL);labels.setGravity(Gravity.CENTER_VERTICAL);row.addView(labels,new LinearLayout.LayoutParams(0,-1,1));TextView main=new TextView(row.getContext());main.setText(title);main.setTextSize(14);main.setTextColor(ControlStyle.TEXT);labels.addView(main);if(subtitle!=null&&!subtitle.isEmpty()){TextView sub=new TextView(row.getContext());sub.setText(subtitle);sub.setTextSize(11);sub.setTextColor(ControlStyle.MUTED);labels.addView(sub);}return main;
    }
    Switch settingSwitch(LinearLayout parent,String title,boolean checked,Consumer<Boolean> action){
        LinearLayout row=settingsRow(parent);row.setTag(SettingsCards.SWITCH);SettingsCards.letGlowOut(row);
        LampStrip light=new LampStrip(row.getContext(),title,checked);row.addView(light,new LinearLayout.LayoutParams(dp(LampStrip.COLUMN_DP),-1));
        Switch toggle=new Switch(row.getContext());toggle.setText(title);toggle.setTextSize(14);toggle.setTextColor(ControlStyle.TEXT);toggle.setThumbTintList(stateTint(ControlStyle.TEXT,ControlStyle.MUTED));toggle.setTrackTintList(stateTint(ControlStyle.TEXT,ControlStyle.OUTLINE));GlowSwitch.on(toggle,ControlStyle.TEXT);toggle.setChecked(checked);toggle.setMinHeight(dp(48));row.addView(toggle,new LinearLayout.LayoutParams(0,-1,1));toggle.setOnCheckedChangeListener((button,value)->{light.set(value);if(value)SettingsKit.switchedOn(row,title);action.accept(value);});return toggle;
    }
    private static android.content.res.ColorStateList stateTint(int checked,int normal){return new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{checked,normal});}
    void styleSettingsButton(Button button){button.setAllCaps(false);button.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{ControlStyle.MUTED,ControlStyle.TEXT}));button.setStateListAnimator(null);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},buttonShape(ControlStyle.OUTLINE,false));states.addState(new int[]{android.R.attr.state_focused},buttonShape(ControlStyle.RAISED,true));states.addState(new int[]{},buttonShape(ControlStyle.ELEVATED,false));
        button.setBackground(states);
    }
    /** The rounded buttons of the settings cards, with a little air above and below. */
    private android.graphics.drawable.Drawable buttonShape(int color,boolean focused){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();shape.setColor(color);shape.setCornerRadius(dp(22));if(focused)shape.setStroke(dp(2),ControlStyle.RED);
        return new android.graphics.drawable.InsetDrawable(shape,dp(2),dp(3),dp(2),dp(3));
    }
    private void styleSettingsRadio(RadioButton radio){radio.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ControlStyle.MUTED,ControlStyle.TEXT,ControlStyle.TEXT}));radio.setButtonTintList(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ControlStyle.DIM,ControlStyle.TEXT,ControlStyle.MUTED}));}
    void styleSettingsEditText(EditText input){input.setTextColor(ControlStyle.TEXT);input.setHintTextColor(ControlStyle.MUTED);input.setBackgroundTintList(stateTint(ControlStyle.TEXT,ControlStyle.DIM));}
    private CharSequence modeChoiceText(String title,String description){
        android.text.SpannableStringBuilder text=new android.text.SpannableStringBuilder(title);text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),0,title.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);text.append('\n');int start=text.length();text.append(description);text.setSpan(new android.text.style.RelativeSizeSpan(.84f),start,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);text.setSpan(new android.text.style.ForegroundColorSpan(ControlStyle.MUTED),start,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);return text;
    }
    /** Android volume moves in whole levels: say what the chosen step really does. */
    private String volumeStepNote(int step){
        android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
        int max=audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC),min=audio.getStreamMinVolume(android.media.AudioManager.STREAM_MUSIC);
        if(FineVolume.active(this))return "How far one press moves master volume, on the dashboard and with hotkeys. Fine volume is on: PocketJDSP fills in between Android's "+(max-min)+" levels, so every press moves exactly "+step+"%.";
        int levels=VolumeStepPolicy.levelsForStep(step,min,max);
        return "How far one press moves master volume, on the dashboard and with hotkeys. Android has "+(max-min)+" volume levels, so this moves "+levels+(levels==1?" level":" levels")+" (about "+Math.round(VolumeStepPolicy.percentPerStep(step,min,max))+"%) each time. Screen audio sliders move by the exact step.";
    }
    /** Tells the helper whether to hold 120 Hz against Android switching back to 60. */
    void sendRefreshPolicy(){
        if(controller==null||!controller.state.bridgeReady)return;
        try{controller.helperRequest("refresh_policy",new org.json.JSONObject().put("maintain",getSharedPreferences("ui",MODE_PRIVATE).getBoolean(RefreshTogglePolicy.MAINTAIN_PREF,false)),null);}
        catch(org.json.JSONException ignored){}
    }
    /** The live brightness sliders, so Settings works without the dashboard too. */
    void brightnessSliders(LinearLayout content){
        if(controller==null)return;UiState now=controller.state;
        if(!now.bridgeReady){SettingsKit.note(content,"Connect system controls to change brightness here.");return;}
        SettingsKit.slider(content,now.externalConnected?"Handheld screen":"Screen brightness",1,100,Math.max(1,now.main),"%",(value,done)->{if(done)controller.setMain(value);else controller.previewMain(value);});
        if(now.bridgeReady&&now.externalConnected)SettingsKit.slider(content,"Second screen",15,100,Math.max(15,now.upper),"%",(value,done)->{if(done)controller.setUpper(value);});
    }
    void tintSwitch(Switch toggle){toggle.setThumbTintList(stateTint(ControlStyle.TEXT,ControlStyle.MUTED));toggle.setTrackTintList(stateTint(ControlStyle.TEXT,ControlStyle.OUTLINE));GlowSwitch.on(toggle,ControlStyle.TEXT);}
    /** Display → Screen: brightness, refresh rate and resolution. */
    private void buildOutputSettings(LinearLayout content){
        sectionLabel(content,"Brightness");
        brightnessSliders(content);
        SettingsKit.slider(content,"Brightness step",1,25,getSharedPreferences("ui",MODE_PRIVATE).getInt(ControlSlider.BRIGHTNESS_STEP,5),"%",(value,done)->{if(done)getSharedPreferences("ui",MODE_PRIVATE).edit().putInt(ControlSlider.BRIGHTNESS_STEP,value).apply();});
        SettingsKit.note(content,"How far one D-pad press moves the brightness sliders on the dashboard.");
        sectionLabel(content,"Refresh rate");
        settingSwitch(content,"Maintain high refresh rate",getSharedPreferences("ui",MODE_PRIVATE).getBoolean(RefreshTogglePolicy.MAINTAIN_PREF,false),v->{getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean(RefreshTogglePolicy.MAINTAIN_PREF,v).apply();sendRefreshPolicy();});
        SettingsKit.note(content,"While the 60/120 Hz control is set to 120 Hz, keeps the screen at 120 Hz. Normally Pocket_Tweak steps back when Android switches to 60 Hz, for example when the Dual Screen add-on connects or the screen wakes. With this on, it puts 120 Hz straight back instead. Uses slightly more battery. Settings → About → Refresh rate (helper) shows how often it had to step in.");
        DeviceSwitches.modes(this,content,"Screen refresh rate","refresh_mode");
        sectionLabel(content,"Screen test");
        Button backlight=new Button(content.getContext());backlight.setText("Backlight test");styleSettingsButton(backlight);backlight.setOnClickListener(v->burnIn.backlightTest());content.addView(backlight,new LinearLayout.LayoutParams(-1,dp(48)));
        SettingsKit.note(content,"Turns the whole screen black at full brightness, so you can look for light shining through at the edges. Best in a dark room. Tap the screen or press any button to go back.");
        UiState.ResolutionPreview pending=controller.pendingResolution();sectionLabel(content,"Resolution & aspect ratio");TextView note=new TextView(content.getContext());note.setText("Choose a resolution and screen shape. Some apps may restart.");note.setTextSize(12);note.setTextColor(ControlStyle.MUTED);content.addView(note,new LinearLayout.LayoutParams(-1,-2));
        List<UiState.DisplayCanvas> canvases=new ArrayList<>(controller.state.displayCanvases);canvases.sort(Comparator.comparingInt(c->c.id==0?0:1));
        if(canvases.isEmpty()){TextView unavailable=new TextView(content.getContext());unavailable.setText("Connect system controls to see available screens.");unavailable.setTextSize(13);unavailable.setTextColor(ControlStyle.MUTED);content.addView(unavailable,new LinearLayout.LayoutParams(-1,dp(44)));}else for(UiState.DisplayCanvas canvas:canvases)addCanvasPicker(content,canvas,controller.layoutKey());
        if(pending!=null&&pending.ok)addResolutionConfirmation(content,pending);
    }
    private void buildBurnInSettings(LinearLayout content){
        sectionLabel(content,"Burn-in protection");
        settingSwitch(content,"Screensaver when idle",BurnInGuard.enabled(this),v->{BurnInGuard.prefs(this).edit().putBoolean(BurnInGuard.ENABLED,v).apply();burnIn.reset();});
        String[] waits=new String[BurnInPolicy.MINUTES.length];for(int i=0;i<waits.length;i++)waits[i]=BurnInPolicy.MINUTES[i]+" min";
        SettingsKit.choice(content,"Wait",waits,BurnInGuard.prefs(this).getInt(BurnInGuard.MINUTES,BurnInPolicy.DEFAULT_MINUTES_INDEX),index->{BurnInGuard.prefs(this).edit().putInt(BurnInGuard.MINUTES,index).apply();burnIn.reset();});
        SettingsKit.choice(content,"Starts when",new String[]{"Nothing moves","No button pressed"},BurnInGuard.anyPicture(this)?1:0,index->{BurnInGuard.prefs(this).edit().putBoolean(BurnInGuard.ANY_PICTURE,index==1).apply();burnIn.reset();});
        SettingsKit.note(content,"No button pressed: also starts over a game that is running but not being played, and over videos.");
        SettingsKit.choice(content,"Style",BurnInGuard.STYLES,BurnInGuard.prefs(this).getInt(BurnInGuard.STYLE,0),index->BurnInGuard.prefs(this).edit().putInt(BurnInGuard.STYLE,index).apply());
        settingSwitch(content,"Mute during the screensaver",BurnInGuard.prefs(this).getBoolean(BurnInGuard.MUTE,false),v->BurnInGuard.prefs(this).edit().putBoolean(BurnInGuard.MUTE,v).apply());
        SettingsKit.note(content,"The sound fades back in shortly after the screensaver goes.");
        settingSwitch(content,"60 Hz during the screensaver",BurnInGuard.prefs(this).getBoolean(BurnInGuard.SLOW,false),v->BurnInGuard.prefs(this).edit().putBoolean(BurnInGuard.SLOW,v).apply());
        settingSwitch(content,"Pause the app behind it",BurnInGuard.prefs(this).getBoolean(BurnInGuard.PAUSE,false),v->BurnInGuard.prefs(this).edit().putBoolean(BurnInGuard.PAUSE,v).apply());
        SettingsKit.note(content,"Freezes the game or app in front, so it needs no power, and wakes it with the screen. Online games may lose their connection. Android's own apps and the home screen are never paused.");
        SettingsKit.note(content,"OLED screens can keep a faint image of things that stay still for a long time. When nothing on screen changes and you haven't touched anything for the chosen time, a screensaver covers the screen, including the top screen or a TV when it shows its own content. "
            +"Any touch or button brings you straight back, and that press doesn't reach your game. Videos and moving scenes never trigger it. Needs system controls.");
    }
    /** Everything about the Dual Screen Add-on, a TV or a monitor in one place. */
    private void buildSecondScreenSettings(LinearLayout content){
        sectionLabel(content,"Switch automatically");
        boolean automatic=OutputSwitch.auto(this);
        settingSwitch(content,"Choose by what is plugged in",automatic,v->{OutputSwitch.prefs(this).edit().putBoolean(OutputSwitch.AUTO,v).apply();lastAutoOutput="";if(controller!=null)render(controller.state);refreshSettingsPage();});
        if(automatic){
            SettingsKit.choice(content,"Dual Screen Add-on",new String[]{"Its own screen","Copy of this one"},OutputSwitch.prefs(this).getBoolean(OutputSwitch.ADDON,true)?0:1,index->{OutputSwitch.prefs(this).edit().putBoolean(OutputSwitch.ADDON,index==0).apply();lastAutoOutput="";});
            SettingsKit.choice(content,"TV or monitor",new String[]{"Its own screen","Copy of this one"},OutputSwitch.prefs(this).getBoolean(OutputSwitch.TV,false)?0:1,index->{OutputSwitch.prefs(this).edit().putBoolean(OutputSwitch.TV,index==0).apply();lastAutoOutput="";});
        }
        SettingsKit.note(content,automatic?"Pocket_Tweak recognises the add-on by its name and sets the switch below for you each time you plug something in.":"Recognises the Dual Screen Add-on and TVs, and sets the switch below for you.");
        sectionLabel(content,"Second display");
        settingSwitch(content,"Use as a second display",DesktopMode.enabled(this),v->{
            if(!DesktopMode.set(this,v)){message("Connect system controls first, or turn on Force desktop mode in Developer options");refreshSettingsPage();return;}
            message(v?"Top screen is now its own display":"Top screen mirrors this screen again");
        });
        SettingsKit.note(content,"Off: the Dual Screen Add-on (or a TV or monitor) shows a copy of this screen. On: it becomes its own screen, so apps, the dashboard and the top-screen animation can go there. "
            +"This is Android's Force desktop mode in Developer options. If the top screen doesn't change right away, unplug it and plug it back in.");
        if(controller.state.externalConnected){
            sectionLabel(content,"External display");String profile=controller.layoutKey();RadioGroup modes=new RadioGroup(content.getContext());modes.setOrientation(RadioGroup.VERTICAL);RadioButton docked=new RadioButton(content.getContext());docked.setId(View.generateViewId());docked.setMinHeight(dp(62));docked.setGravity(Gravity.CENTER_VERTICAL);docked.setText(modeChoiceText("Use external screen","Show the same Android screen on your TV or glasses."));styleSettingsRadio(docked);RadioButton dual=new RadioButton(content.getContext());dual.setId(View.generateViewId());dual.setMinHeight(dp(62));dual.setGravity(Gravity.CENTER_VERTICAL);dual.setText(modeChoiceText("Use both screens","Run a different app on each screen."));styleSettingsRadio(dual);modes.addView(docked,new RadioGroup.LayoutParams(-1,dp(66)));modes.addView(dual,new RadioGroup.LayoutParams(-1,dp(66)));modes.check(controller.dockedMode()?docked.getId():dual.getId());content.addView(modes);modes.setOnCheckedChangeListener((g,id)->controller.displayMode(profile,id==docked.getId()?DisplayModePolicy.DOCKED:DisplayModePolicy.DUAL));
            sectionLabel(content,"Show Pocket_Tweak on");RadioGroup target=new RadioGroup(content.getContext());target.setOrientation(RadioGroup.HORIZONTAL);RadioButton handheld=new RadioButton(content.getContext());handheld.setText("Handheld");styleSettingsRadio(handheld);handheld.setId(View.generateViewId());RadioButton external=new RadioButton(content.getContext());external.setText("External");styleSettingsRadio(external);external.setId(View.generateViewId());target.addView(handheld,new RadioGroup.LayoutParams(0,dp(48),1));target.addView(external,new RadioGroup.LayoutParams(0,dp(48),1));target.check(controller.state.showDuoDashOnExternal?external.getId():handheld.getId());content.addView(target);target.setOnCheckedChangeListener((g,id)->controller.showDuoDashOn(profile,id==external.getId()?"external":"handheld"));
        }
        else SettingsKit.note(content,"No second screen is connected right now. Connect one to choose how it is used and where the dashboard shows.");
        sectionLabel(content,"Apps & controls");
        settingSwitch(content,"Launch apps on the top screen",watchPrefs().getBoolean("launchTop",false),v->{watchPrefs().edit().putBoolean("launchTop",v).apply();sendWatch();refreshDashboard();});
        SettingsKit.note(content,"While a second screen is connected, apps you open are moved to it.");
        int lock=watchPrefs().getInt("lockInput",-1);
        SettingsKit.choice(content,"Lock the controller to",new String[]{"Off","Handheld screen","Top screen"},lock+1,index->{watchPrefs().edit().putInt("lockInput",index-1).apply();sendWatch();refreshDashboard();});
        SettingsKit.note(content,"Keeps the controller on one screen while you touch the other.");
        sectionLabel(content,"Per screen");
        settingSwitch(content,"Remember brightness per display",getSharedPreferences("ui",MODE_PRIVATE).getBoolean("perDisplayBrightness",false),v->getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("perDisplayBrightness",v).apply());
        SettingsKit.note(content,"Off: brightness and volume stay as you set them when you plug in or unplug a screen or TV. On: each display (the handheld, the Dual Screen, each TV or monitor) keeps its own brightness and volume, restored when you connect it again.");
        if(!controller.identity().isEmpty()){
            sectionLabel(content,"Profile name");EditText name=new EditText(content.getContext());name.setSingleLine(true);name.setText(controller.state.profile);name.setHint("Profile name");name.setContentDescription("Profile name");name.setTextSize(14);styleSettingsEditText(name);name.setSelectAllOnFocus(true);name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});content.addView(name,new LinearLayout.LayoutParams(-1,dp(48)));String stableIdentity=controller.identity();name.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){if(!s.toString().trim().isEmpty())controller.renameOutput(stableIdentity,s.toString());}public void afterTextChanged(android.text.Editable e){}});
        }
    }
    // ---- Layouts: the three starting dashboards plus the user's own named ones ---------------
    private void buildLayoutSettings(LinearLayout content){
        sectionLabel(content,"Dashboard layouts");
        // The three starting layouts and your saved ones share one grid of pills.
        List<String> names=new ArrayList<>(java.util.Arrays.asList(DashboardPresets.NAMES));
        List<SavedLayouts.Layout> saved=SavedLayouts.all(this);
        for(SavedLayouts.Layout layout:saved)names.add(layout.name);
        for(int row=0;row<names.size();row+=3){
            final int first=row;
            String[] labels=names.subList(row,Math.min(names.size(),row+3)).toArray(new String[0]);
            LinearLayout group=SettingsKit.choice(content,row==0?"Layouts":null,labels,-1,index->{
                int at=first+index;
                if(at<3)confirmLayout(names.get(at),DashboardPresets.layout(DashboardPresets.IDS[at]),null,DashboardPresets.IDS[at]);
                else confirmLayout(names.get(at),saved.get(at-3).layout(),names.get(at),"custom");
            });
            // Every pill the same width: a short last row keeps empty places.
            LinearLayout pills=(LinearLayout)group.getChildAt(group.getChildCount()-1);
            for(int empty=labels.length;empty<3;empty++){LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(0,-1,1);gap.leftMargin=dp(6);pills.addView(new View(content.getContext()),gap);}
            if(row>0)group.setPadding(0,0,0,group.getPaddingBottom());
        }
        Button save=new Button(content.getContext());save.setText("Save current layout…");styleSettingsButton(save);
        save.setOnClickListener(v->askLayoutName());
        LinearLayout.LayoutParams saveParams=new LinearLayout.LayoutParams(-1,dp(46));saveParams.topMargin=dp(6);content.addView(save,saveParams);
        SettingsKit.note(content,"Saved layouts keep which widgets show, their order and their sizes.");
    }
    private void confirmLayout(String name,String[] layout,String savedName,String presetId){
        DashSheet sheet=new DashSheet(dialogContext(),"Use "+name+"?");
        sheet.note("Your current widgets, order and sizes are replaced. Save the current layout first if you want to keep it.");
        // The layout's type names Game Mode (Focus Mode on Music first).
        sheet.option("Use "+name,false,true,v->{sheet.dialog.dismiss();getSharedPreferences("ui",MODE_PRIVATE).edit().putString("dashboardPreset",presetId).apply();applyDashboardPreset(layout);message(name+" layout applied");});
        if(savedName!=null)sheet.option("Delete "+name,false,true,v->{sheet.dialog.dismiss();SavedLayouts.remove(this,savedName);refreshSettingsPage();});
        sheet.option("Cancel",false,true,v->sheet.dialog.dismiss());
        showSheet(sheet,440);
    }
    private void askLayoutName(){
        if(controller==null)return;
        DashSheet sheet=new DashSheet(dialogContext(),"Save layout");
        EditText name=new EditText(sheet.context);name.setSingleLine(true);name.setHint("Layout name");name.setTextSize(14);styleSettingsEditText(name);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(30)});
        sheet.body.addView(name,new LinearLayout.LayoutParams(-1,dp(48)));
        sheet.option("Save",false,true,v->{
            String value=name.getText().toString().trim();if(value.isEmpty())value="My layout";
            UiState s=controller.state;SavedLayouts.save(this,new SavedLayouts.Layout(value,s.controlOrder,s.hiddenControls,s.controlSizes,s.controlCells));
            sheet.dialog.dismiss();message("Saved "+value);refreshSettingsPage();
        });
        sheet.option("Cancel",false,true,v->sheet.dialog.dismiss());
        showSheet(sheet,440);
        name.requestFocus();
    }
    /** Dashboard → Layout: layouts, sliders and the status bar. */
    private void buildDashboardSettings(LinearLayout content){
        buildLayoutSettings(content);
        sectionLabel(content,"Layout");
        String layout=controller.layoutKey();
        SettingsKit.choice(content,"Slider layout",new String[]{"Horizontal","Vertical"},controller.state.horizontalSliders?0:1,index->controller.style(layout,index==0,controller.state.compactControls));
        SettingsKit.note(content,"Vertical gives tall sliders side by side, like the RG DDS panel. Saved for this output.");
        sectionLabel(content,"Status bar");settingSwitch(content,"Show charger and battery power",controller.state.showHeaderPower,controller::showHeaderPower);settingSwitch(content,"Show refresh rate",controller.state.showHeaderHz,controller::showHeaderHz);settingSwitch(content,"Show Wi-Fi status",controller.state.showHeaderWifi,controller::showHeaderWifi);settingSwitch(content,"Show clock",controller.state.showHeaderClock,controller::showHeaderClock);settingSwitch(content,"Show estimated battery time",controller.state.showBatteryTime,controller::showBatteryTime);
    }
    /** Dashboard → Behaviour: how it opens, input and the floating button. */
    private void buildBehaviourSettings(LinearLayout content){
        sectionLabel(content,"Opening and closing");
        SettingsKit.choice(content,"Appears from",ENTRY_FROM_LABELS,java.util.Arrays.asList(ENTRY_FROM).indexOf(entryDirection()),index->getSharedPreferences("ui",MODE_PRIVATE).edit().putString("entryFrom",ENTRY_FROM[index]).apply());
        SettingsKit.choice(content,"Speed",ENTRY_SPEED_LABELS,java.util.Arrays.asList(ENTRY_SPEEDS).indexOf(entrySpeed()),index->getSharedPreferences("ui",MODE_PRIVATE).edit().putString("entrySpeed",ENTRY_SPEEDS[index]).apply());
        SettingsKit.slider(content,"Fade out",0,1000,fadeOutMs()," ms",(value,done)->{if(done)getSharedPreferences("ui",MODE_PRIVATE).edit().putInt("fadeOutMs",value).apply();}).step=20;
        SettingsKit.note(content,"Fade brings the dashboard in where it is; Left, Right, Top and Bottom slide it in from that edge to cover the screen. Speed sets how quickly it arrives (Instant shows it straight away). It opens the same way when it returns you to a Settings page.");
        sectionLabel(content,"Dashboard buttons");
        settingSwitch(content,"Edit button (pencil)",DashboardView.editButtonShown(this),on->{getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean(DashboardView.EDIT_BUTTON,on).putInt(DashboardView.HOLD_EDITS,on?4:0).apply();refreshDashboard();});
        SettingsKit.note(content,"Opens moving and resizing. It goes by itself once you have done that three times by holding a widget.");
        sectionLabel(content,"Launcher and input");
        settingSwitch(content,"Pocket_Dash icon in the launcher",LauncherIcons.wanted(this),on->LauncherIcons.set(this,on));
        SettingsKit.note(content,"On: the Pocket_Dash icon opens the dashboard and the Pocket_Tweak icon opens Settings. Off: one icon, which opens the dashboard.");
        settingSwitch(content,"Touch only",touchOnlyEnabled(),enabled->{getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("touchOnly",enabled).apply();applyTouchOnlyMode(enabled);});
        SettingsKit.note(content,"Touch only: the controller stays with your game while the dashboard is open.");
        sectionLabel(content,"Floating button");
        settingSwitch(content,"Floating launch button",floatingEnabled(),v->{getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("floatingButton",v).apply();if(!v&&handle!=null){mainWindows.removeView(handle);handle=null;}else if(v&&handle==null)addHandle();refreshSettingsPage();});
        if(floatingEnabled()){
            SettingsKit.slider(content,"Floating button transparency",0,90,handleTransparency(),"%",(value,done)->{handlePrefs().edit().putInt("handleTransparency",value).apply();if(handle!=null)handle.invalidate();});
            SettingsKit.slider(content,"Floating button size",36,96,handleSizeDp(),"dp",(value,done)->{if(!done)return;handlePrefs().edit().putInt("handleSize",value).apply();rebuildHandle();});
            LedSettings.colourPicker(this,content,"Outline colour",handleOutline()==0?ControlStyle.OUTLINE:handleOutline(),colour->{handlePrefs().edit().putInt("handleOutline",colour|0xff000000).apply();if(handle!=null)handle.invalidate();refreshSettingsPage();});
            LinearLayout imageRow=new LinearLayout(content.getContext());imageRow.setOrientation(LinearLayout.HORIZONTAL);
            Button pickImage=new Button(content.getContext());pickImage.setText(FloatingImage.has(this)?"Change image":"Use your own image");styleSettingsButton(pickImage);
            Button resetLook=new Button(content.getContext());resetLook.setText("Default look");styleSettingsButton(resetLook);
            imageRow.addView(pickImage,new LinearLayout.LayoutParams(0,dp(48),1));imageRow.addView(resetLook,new LinearLayout.LayoutParams(0,dp(48),1));
            content.addView(imageRow,new LinearLayout.LayoutParams(-1,dp(52)));
            pickImage.setOnClickListener(v->startActivity(new Intent(this,PickImageActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            resetLook.setOnClickListener(v->{FloatingImage.clear(this);handlePrefs().edit().remove("handleOutline").remove("handleSize").apply();rebuildHandle();refreshSettingsPage();});
            SettingsKit.note(content,"Your own image: pick a PNG (transparent ones look best); it fills the button's circle.");
            LinearLayout place=new LinearLayout(content.getContext());place.setOrientation(LinearLayout.HORIZONTAL);
            Button move=new Button(content.getContext());move.setText("Move floating button");styleSettingsButton(move);
            Button reset=new Button(content.getContext());reset.setText("Reset position");styleSettingsButton(reset);
            place.addView(move,new LinearLayout.LayoutParams(0,dp(48),1));place.addView(reset,new LinearLayout.LayoutParams(0,dp(48),1));
            content.addView(place,new LinearLayout.LayoutParams(-1,dp(52)));
            move.setOnClickListener(v->moveFloatingButton());reset.setOnClickListener(v->{resetFloatingButton();message("Floating button moved back to the bottom");});
            SettingsKit.note(content,"You can also hold the button and drag it anywhere.");
        }
    }
    private void buildAnimationSettings(LinearLayout content){
        sectionLabel(content,"Dual-screen animation");
        settingSwitch(content,"Animate the top screen",DualScreenAnimation.enabled(this),v->{DualScreenAnimation.setEnabled(this,v);dualAnimation.hide();updateDualAnimation();});
        SettingsKit.note(content,"The animation needs the top screen set up as a second display: turn on Second screen → Use as a second display.");
        SettingsKit.slider(content,"Animation transparency",0,90,DualScreenAnimation.transparency(this),"%",(value,done)->{if(!done)return;DualScreenAnimation.setTransparency(this,value);dualAnimation.hide();updateDualAnimation();});
        {
            int styleIndex=java.util.Arrays.asList(DualScreenAnimation.STYLES).indexOf(DualScreenAnimation.style(this));
            for(int row=0;row<DualScreenAnimation.STYLE_LABELS.length;row+=3){
                final int first=row;
                SettingsKit.choice(content,row==0?"Animation":null,java.util.Arrays.copyOfRange(DualScreenAnimation.STYLE_LABELS,row,Math.min(DualScreenAnimation.STYLE_LABELS.length,row+3)),
                    styleIndex>=row&&styleIndex<row+3?styleIndex-row:-1,
                    index->{DualScreenAnimation.setStyle(this,DualScreenAnimation.STYLES[first+index]);dualAnimation.hide();updateDualAnimation();refreshSettingsPage();});
            }
            int weatherIndex=java.util.Arrays.asList(DualScreenAnimation.WEATHER).indexOf(DualScreenAnimation.weather(this));
            SettingsKit.choice(content,"Weather",DualScreenAnimation.WEATHER_LABELS,weatherIndex,
                index->{DualScreenAnimation.setWeather(this,DualScreenAnimation.WEATHER[index]);dualAnimation.hide();updateDualAnimation();refreshSettingsPage();});
        }
        SettingsKit.note(content,"While the dashboard is open on the handheld, the top screen shows a slow animation in your theme's colours. Higher transparency lets the game show through.");
    }
    private void buildHapticSettings(LinearLayout content){
        sectionLabel(content,"Haptics");
        settingSwitch(content,"Haptics",Haptics.on(this),on->{Haptics.setOn(this,on);if(on)Haptics.click(content);});
        SettingsKit.note(content,"A short vibration for taps, sliders and moving around with the D-pad.");
    }
    /** Power → Game mode: the same options as the widget's sheet. */
    private void buildGameModeSettings(LinearLayout content){
        String name=GameMode.name(this);
        sectionLabel(content,name);
        settingSwitch(content,name,GameMode.active(this),v->{if(!controller.state.bridgeReady){message("Connect system controls first");refreshSettingsPage();return;}GameMode.set(this,controller,v);refreshDashboard();});
        SettingsKit.note(content,GameMode.description(this)+" Switching it off puts everything back.");
        sectionLabel(content,"What it turns on");
        for(int i=0;i<GameMode.OPTIONS.length;i++){final String option=GameMode.OPTIONS[i];settingSwitch(content,GameMode.LABELS[i],GameMode.option(this,option),v->GameMode.setOption(this,controller,option,v));}
        UiState.ControlStatus assistant=controller.state.controls.get("game_assistant");
        if(assistant!=null&&assistant.available){sectionLabel(content,"Retroid");DeviceSwitches.links(this,content,"game_assistant");}
    }
    /** Controls → Controller: the firmware's own controller options. */
    private void buildGamepadSettings(LinearLayout content){
        DeviceSwitches.modes(this,content,"Button layout","controller_style");
        DeviceSwitches.modes(this,content,"Triggers","trigger_mode");
        DeviceSwitches.section(this,content,"Mouse",DeviceSwitches.on("gamepad"));
    }
    private void buildPerformanceSettings(LinearLayout content){
        for(String id:new String[]{"fan","performance"}){
            UiState.ControlStatus mode=controller.state.controls.get(id);if(mode==null||!mode.available||mode.optionValues.isEmpty())continue;
            sectionLabel(content,"fan".equals(id)?"Fan":"Performance mode");
            SettingsKit.choice(content,null,mode.optionLabels.toArray(new String[0]),mode.optionValues.indexOf(mode.value),index->controller.nativeMode(id,mode.optionValues.get(index)));
        }
        DeviceSwitches.section(this,content,"Battery",DeviceSwitches.on("performance"));
        sectionLabel(content,"Allow changes");
        settingSwitch(content,"Allow performance mode changes",controller.state.performanceChangesAllowed,v->{controller.state.performanceChangesAllowed=v;getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("performanceChangesAllowed",v).apply();controller.refreshView();});
        SettingsKit.note(content,"Off: Pocket_Tweak never changes Standard, Performance or High Performance, so tunings from other apps (such as Pulse) stay as they are.");
    }
    boolean touchOnlyEnabled(){return getSharedPreferences("ui",MODE_PRIVATE).getBoolean("touchOnly",false);}
    int fadeInMs(){return entrySpeedMs();}
    // ---- How the dashboard appears: from where, and how quickly ----------------------------------
    static final String[] ENTRY_FROM={"fade","left","right","top","bottom"};
    static final String[] ENTRY_FROM_LABELS={"Fade","Left","Right","Top","Bottom"};
    static final String[] ENTRY_SPEEDS={"instant","fast","normal","relaxed"};
    static final String[] ENTRY_SPEED_LABELS={"Instant","Fast","Normal","Relaxed"};
    private boolean quietSettingsOpen;
    String entryDirection(){
        String from=getSharedPreferences("ui",MODE_PRIVATE).getString("entryFrom","fade");
        return java.util.Arrays.asList(ENTRY_FROM).contains(from)?from:"fade";
    }
    String entrySpeed(){
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        String speed=ui.getString("entrySpeed",null);
        if(speed==null){
            // Older builds had a fade-in length; pick the nearest speed.
            int old=ui.getInt("fadeInMs",160);
            speed=old<=0?"instant":old<=180?"fast":old<=280?"normal":"relaxed";
        }
        return java.util.Arrays.asList(ENTRY_SPEEDS).contains(speed)?speed:"fast";
    }
    int entrySpeedMs(){
        switch(entrySpeed()){case "instant":return 0;case "normal":return 220;case "relaxed":return 340;default:return 140;}
    }
    private void enterAnimation(View target){
        if(target==null)return;
        int ms=entrySpeedMs();float alpha=target.getAlpha();
        target.animate().cancel();target.setTranslationX(0);target.setTranslationY(0);
        if(ms<=0)return;
        String from=entryDirection();
        if("fade".equals(from)){target.setAlpha(0);target.animate().alpha(alpha).setDuration(ms).start();return;}
        android.util.DisplayMetrics metrics=uiContext.getResources().getDisplayMetrics();
        float dx=0,dy=0;
        switch(from){case "left":dx=-metrics.widthPixels;break;case "right":dx=metrics.widthPixels;break;case "top":dy=-metrics.heightPixels;break;default:dy=metrics.heightPixels;}
        target.setTranslationX(dx);target.setTranslationY(dy);
        target.animate().translationX(0).translationY(0).setDuration(ms).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }
    // ---- Developer builds: letterbox the panel to another screen shape ----------------------------
    void devShapeChanged(){applyDevShape();}
    private void applyDevShape(){
        if(!DevTools.ENABLED||panelRoot==null)return;
        View root=panelRoot;
        root.post(()->{
            if(panelRoot!=root)return;
            int display=0;try{display=uiContext.getDisplay().getDisplayId();}catch(RuntimeException ignored){}
            float ratio=DevTools.shape(this,display);int w=root.getWidth(),h=root.getHeight();
            if(ratio<=0||w==0||h==0){root.setPadding(0,0,0,0);root.setBackgroundColor(Color.TRANSPARENT);return;}
            int tw=w,th=h;if((float)w/h>ratio)tw=Math.round(h*ratio);else th=Math.round(w/ratio);
            root.setPadding((w-tw)/2,(h-th)/2,w-tw-(w-tw)/2,h-th-(h-th)/2);root.setBackgroundColor(Color.BLACK);
        });
    }
    int fadeOutMs(){return Math.max(0,Math.min(1000,getSharedPreferences("ui",MODE_PRIVATE).getInt("fadeOutMs",0)));}
    private void buildScreenshotSettings(LinearLayout content){
        sectionLabel(content,"Capture now");
        LinearLayout now=new LinearLayout(content.getContext());
        Button shot=new Button(content.getContext());shot.setText("Take screenshot");shot.setAllCaps(false);styleSettingsButton(shot);shot.setOnClickListener(v->performControl("screenshot"));now.addView(shot,new LinearLayout.LayoutParams(0,dp(52),1));
        UiState.ControlStatus recording=controller==null?null:controller.state.controls.get("screenrecord");boolean running=recording!=null&&recording.active;
        Button record=new Button(content.getContext());record.setText(running?"Stop recording":"Start recording");record.setAllCaps(false);styleSettingsButton(record);now.addView(record,new LinearLayout.LayoutParams(0,dp(52),1));content.addView(now,new LinearLayout.LayoutParams(-1,-2));
        record.setOnClickListener(v->{if(controller==null||!controller.state.bridgeReady){message("Connect system controls first to record the screen");return;}if(!running)closeForSystem();controller.control("screenrecord");});
        SettingsKit.note(content,"Pocket_Tweak itself stays out of the picture. Recordings and screenshots use the screen chosen below; Both films the top screen and the handheld in one video, top screen above. Videos have no sound and are saved in Movies/PocketTweak.");
        sectionLabel(content,"Which screen");
        SettingsKit.note(content,"For screenshots and recordings. On the dashboard, press Y (or hold) on the screenshot widget to switch.");
        String[] targets={ScreenshotTargetPolicy.MAIN,ScreenshotTargetPolicy.EXTERNAL,ScreenshotTargetPolicy.BOTH};
        int current=java.util.Arrays.asList(targets).indexOf(ScreenshotOptions.target(this));
        SettingsKit.choice(content,"Capture",new String[]{"Main","External","Both"},Math.max(0,current),index->{ScreenshotOptions.setTarget(this,targets[index]);controller.refreshView();});
        sectionLabel(content,"Both screens");
        SettingsKit.choice(content,"Save as",new String[]{"Two images","One image"},ScreenshotOptions.combineBoth(this)?1:0,index->ScreenshotOptions.setCombineBoth(this,index==1));
        SettingsKit.note(content,"One image stacks the external screen above the main screen, as they sit on the device.");
        DeviceSwitches.section(this,content,"Recording",DeviceSwitches.on("screenshots"));
        sectionLabel(content,"Overlay");
        settingSwitch(content,"Include Pocket_Tweak",ScreenshotOptions.includeDuoDash(this),value->ScreenshotOptions.setIncludeDuoDash(this,value));
    }
    private void addDiagnostics(LinearLayout content){
        sectionLabel(content,"Diagnostics");
        Button log=new Button(content.getContext());log.setText("Save crash log");styleSettingsButton(log);content.addView(log,new LinearLayout.LayoutParams(-1,dp(48)));
        log.setOnClickListener(v->{
            if(controller==null||!controller.state.bridgeReady){message("Reconnect system controls first");return;}
            controller.helperRequest("crash_log",new org.json.JSONObject(),result->message(result==null?"Could not save the log":result.optString("message","Saved")));
        });
        SettingsKit.note(content,"Saves recent crash and error lines (for example when an app closes while moving screens) to Download/PocketTweak-log.txt, so you can send it in a bug report.");
    }
    private void buildConnectionSettings(LinearLayout content){
        sectionLabel(content,"System controls");connectionStatusView=new TextView(content.getContext());connectionStatusView.setTextSize(14);connectionStatusView.setTextColor(ControlStyle.TEXT);content.addView(connectionStatusView,new LinearLayout.LayoutParams(-1,dp(34)));
        connectionHelpView=new TextView(content.getContext());connectionHelpView.setTextSize(12);connectionHelpView.setTextColor(ControlStyle.MUTED);content.addView(connectionHelpView,new LinearLayout.LayoutParams(-1,-2));
        restoreControlsButton=new Button(content.getContext());styleSettingsButton(restoreControlsButton);content.addView(restoreControlsButton,new LinearLayout.LayoutParams(-1,dp(48)));restoreControlsButton.setOnClickListener(v->startRestoreControls());updateConnectionStatus();
        addRedoSetup(content);
        LinearLayout usb=settingsRow(content);rowText(usb,"USB debugging","Keep on for controls with Wi-Fi off. No cable needed.");usbDebuggingButton=new Button(content.getContext());styleSettingsButton(usbDebuggingButton);usb.addView(usbDebuggingButton,new LinearLayout.LayoutParams(dp(100),dp(44)));usbDebuggingButton.setOnClickListener(v->{try{UsbDebugging.ensureEnabled(this);restoreFailure="";updateConnectionStatus();controller.refreshConnection();}catch(Exception blocked){restoreFailure=nonempty(blocked.getMessage(),"Turn on USB debugging in Developer options.");updateConnectionStatus();openDeveloperOptions();}});updateConnectionStatus();
        Button developer=new Button(content.getContext());developer.setText("Open Developer options");styleSettingsButton(developer);content.addView(developer,new LinearLayout.LayoutParams(-1,dp(48)));developer.setOnClickListener(v->openDeveloperOptions());
        sectionLabel(content,"Permissions and notifications");boolean accessibilityEnabled=SetupReadiness.isAccessibilityServiceEnabled(this);LinearLayout access=settingsRow(content);rowText(access,"Always-visible controls",accessibilityEnabled?"Enabled":"Off");Button accessButton=new Button(content.getContext());accessButton.setText(accessibilityEnabled?"Manage":"Set up");styleSettingsButton(accessButton);access.addView(accessButton,new LinearLayout.LayoutParams(dp(100),dp(44)));accessButton.setOnClickListener(v->openSettings(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
        LinearLayout notify=settingsRow(content);rowText(notify,"Background notification","Hide this category in Android settings. Controls will keep working.");Button notifyButton=new Button(content.getContext());notifyButton.setText("Manage");styleSettingsButton(notifyButton);notify.addView(notifyButton,new LinearLayout.LayoutParams(dp(100),dp(44)));notifyButton.setOnClickListener(v->openControlsNotificationSettings());
    }
    private void addCanvasPicker(LinearLayout parent,UiState.DisplayCanvas canvas,String layoutKey){
        Context ctx=parent.getContext();LinearLayout group=new LinearLayout(ctx);group.setOrientation(LinearLayout.VERTICAL);group.setPadding(dp(4),dp(4),dp(4),dp(4));
        LinearLayout row=new LinearLayout(ctx);row.setGravity(Gravity.CENTER_VERTICAL);group.addView(row,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout labels=new LinearLayout(ctx);labels.setOrientation(LinearLayout.VERTICAL);labels.setGravity(Gravity.CENTER_VERTICAL);row.addView(labels,new LinearLayout.LayoutParams(0,-1,1));
        TextView heading=new TextView(ctx);String screenName=canvas.mirroredPrimary?"TV mirror":canvas.id==0?"Main screen":"External screen";heading.setText(screenName);heading.setTextSize(14);heading.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));heading.setTextColor(ControlStyle.TEXT);labels.addView(heading);
        TextView current=new TextView(ctx);current.setText(canvas.currentWidth>0&&canvas.currentHeight>0?canvas.currentWidth+" × "+canvas.currentHeight+" · "+aspect(canvas.currentWidth,canvas.currentHeight):"Current resolution unavailable");current.setTextSize(12);current.setTextColor(ControlStyle.MUTED);labels.addView(current);
        Button change=new Button(ctx);change.setText("Change");styleSettingsButton(change);change.setMinWidth(0);change.setMinimumWidth(0);row.addView(change,new LinearLayout.LayoutParams(dp(84),dp(44)));
        LinearLayout choices=new LinearLayout(ctx);choices.setOrientation(LinearLayout.VERTICAL);choices.setVisibility(View.GONE);group.addView(choices,new LinearLayout.LayoutParams(-1,-2));
        change.setContentDescription("Change resolution for "+screenName);change.setOnClickListener(v->{boolean open=choices.getVisibility()!=View.VISIBLE;choices.setVisibility(open?View.VISIBLE:View.GONE);change.setText(open?"Done":"Change");});
        if(canvas.options.isEmpty()){
            TextView none=new TextView(ctx);none.setText("No supported resolutions available");none.setTextSize(12);none.setTextColor(ControlStyle.MUTED);choices.addView(none,new LinearLayout.LayoutParams(-1,dp(40)));
        }else for(UiState.CanvasOption choice:canvas.options){
            Button option=new Button(ctx);styleSettingsButton(option);option.setMinWidth(0);option.setMinimumWidth(0);option.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);
            String label=(choice.label==null||choice.label.isEmpty()?"Resolution":choice.label)+" · "+choice.width+" × "+choice.height+" · "+aspect(choice.width,choice.height);
            boolean selected=choice.id.equals(canvas.savedOptionId);
            boolean currentChoice=canvas.currentWidth==choice.width&&canvas.currentHeight==choice.height;
            option.setText(label+(selected?" · Saved":currentChoice?" · Current":""));option.setTextSize(13);option.setMinHeight(dp(44));choices.addView(option,new LinearLayout.LayoutParams(-1,dp(44)));
            option.setOnClickListener(v->{
                UiState.ResolutionPreview active=controller.pendingResolution();if(active!=null&&active.ok){message("Keep or revert the current screen-size preview first");return;}
                option.setEnabled(false);controller.previewResolution(layoutKey,canvas.id,canvas.identity,choice.id,result->{
                    option.setEnabled(true);
                    if(result.ok&&result.transactionId!=null&&!result.transactionId.isEmpty()){resolutionUiTransaction=result.transactionId;resolutionUiDeadline=SystemClock.uptimeMillis()+14_000;showSetup();}
                    else message(result.message==null?"Could not preview this resolution":result.message);
                });
            });
        }
        parent.addView(group,new LinearLayout.LayoutParams(-1,-2));
    }
    private void addResolutionConfirmation(LinearLayout parent,UiState.ResolutionPreview preview){
        if(preview.transactionId==null||preview.transactionId.isEmpty())return;
        Context ctx=parent.getContext();if(!preview.transactionId.equals(resolutionUiTransaction)){resolutionUiTransaction=preview.transactionId;resolutionUiDeadline=SystemClock.uptimeMillis()+14_000;}
        LinearLayout confirm=new LinearLayout(ctx);confirm.setOrientation(LinearLayout.VERTICAL);confirm.setPadding(dp(8),dp(8),dp(8),dp(4));
        TextView title=new TextView(ctx);title.setText("Preview: "+preview.width+" × "+preview.height+" · "+aspect(preview.width,preview.height));title.setTextSize(14);title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));title.setTextColor(ControlStyle.TEXT);confirm.addView(title,new LinearLayout.LayoutParams(-1,dp(36)));
        TextView countdown=new TextView(ctx);countdown.setTextSize(12);countdown.setTextColor(ControlStyle.MUTED);confirm.addView(countdown,new LinearLayout.LayoutParams(-1,dp(28)));
        LinearLayout actions=new LinearLayout(ctx);actions.setGravity(Gravity.CENTER_VERTICAL|Gravity.RIGHT);confirm.addView(actions,new LinearLayout.LayoutParams(-1,dp(48)));
        Button revert=new Button(ctx);revert.setText("Revert");styleSettingsButton(revert);actions.addView(revert,new LinearLayout.LayoutParams(dp(96),dp(44)));
        Button keep=new Button(ctx);keep.setText("Keep");styleSettingsButton(keep);actions.addView(keep,new LinearLayout.LayoutParams(dp(96),dp(44)));
        keep.setOnClickListener(v->{keep.setEnabled(false);controller.confirmResolution(controller.layoutKey(),preview.transactionId,ok->{resolutionUiTransaction="";resolutionUiDeadline=0;if(ok){controller.refreshConnection();showSetup();}else message("Could not save this screen size");});});
        revert.setOnClickListener(v->{revert.setEnabled(false);controller.revertResolution(preview.transactionId,ok->{resolutionUiTransaction="";resolutionUiDeadline=0;controller.refreshConnection();showSetup();});});
        parent.addView(confirm,new LinearLayout.LayoutParams(-1,-2));
        Runnable tick=new Runnable(){@Override public void run(){
            if(!settingsOpen||!preview.transactionId.equals(resolutionUiTransaction))return;
            long remaining=resolutionUiDeadline-SystemClock.uptimeMillis();
            if(remaining<=0){resolutionUiTransaction="";resolutionUiDeadline=0;controller.revertResolution(preview.transactionId,ok->{controller.refreshConnection();if(settingsOpen)showSetup();});return;}
            countdown.setText("Reverting in "+Math.max(1,(remaining+999)/1000)+" seconds unless you keep it");resolutionUiHandler.postDelayed(this,250);
        }};tick.run();
    }
    private static String aspect(int width,int height){if(width<=0||height<=0)return "ratio unavailable";int a=width,b=height;while(b!=0){int r=a%b;a=b;b=r;}return (width/a)+":"+(height/a);}
    void openDeveloperOptions(){
        AlertDialog dialog=activeDialog;
        Intent intent=new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        controller.wakeHandheldForActivity(targetPackage(intent));
        if(dialog!=null){dialog.setOnDismissListener(null);dialog.dismiss();activeDialog=null;}
        clearRecording();closePanel();
        try{startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
        catch(Exception error){message("Open Android Settings → Developer options → Wireless debugging");}
    }
    private void openAppNotificationSettings(){
        Intent intent=new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        controller.wakeHandheldForActivity(targetPackage(intent));
        AlertDialog dialog=activeDialog;if(dialog!=null){dialog.setOnDismissListener(null);dialog.dismiss();activeDialog=null;}
        clearRecording();closePanel();
        try{startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
        catch(Exception error){message("Open Android Settings → Apps → Pocket_Tweak → Notifications");}
    }
    void bridgeActivationFinished(boolean connected,String detail){
        if(controller!=null)controller.refreshConnection();
        if(activationLaunched||restoreRequested){
            activationLaunched=false;restoreRequested=false;
            restoreFailure=connected?ConnectionStatusPolicy.RESTORE_VERIFYING:nonempty(detail,"System controls could not be restored");
            updateConnectionStatus();return;
        }
        if(backgroundRebindPending){
            if(connected&&DeckAccessibilityService.connected!=null)requestReadyEntry("background_rebind");
            else if(!connected){backgroundRebindPending=false;resolutionUiHandler.removeCallbacks(stopBackgroundRebind);stopForeground(true);stopSelf();}
            return;
        }
        if(!connected)message(detail);
    }
    void showDialog(AlertDialog dialog){
        clearRecording();
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        if(home==null&&!panelShowing)showPanel();activeDialog=dialog;
        if(home==null)dialog.getWindow().setType(windowType);
        dialog.show();
        Window dialogWindow=dialog.getWindow();
        boolean visibleOnExternal=controller.includePanelInMirror();
        Window.Callback originalCallback=dialogWindow.getCallback();
        Window.Callback guardedCallback=guardDialogCallback(originalCallback,visibleOnExternal);
        if(guardedCallback!=null)dialogWindow.setCallback(guardedCallback);
        dialog.setOnDismissListener(d->{if(guardedCallback!=null&&dialogWindow.getCallback()==guardedCallback)dialogWindow.setCallback(originalCallback);dialogDismissed(dialog);});
        dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        dialog.getWindow().setDimAmount(0f);
        GradientDrawable background=new GradientDrawable();background.setColor(ControlStyle.SURFACE);background.setCornerRadius(dp(24));background.setStroke(Math.max(1,dp(1)),ControlStyle.OUTLINE);
        dialog.getWindow().setBackgroundDrawable(background);
        themeDialogText(dialog);
        localScreenOnly(dialog.getWindow().getDecorView(),!visibleOnExternal);
        dialog.getWindow().setLayout(Math.min(dp(560),mainDisplayBounds().width()-dp(32)),WindowManager.LayoutParams.WRAP_CONTENT);
    }
    private void themeDialogText(AlertDialog dialog){
        int titleId=getResources().getIdentifier("alertTitle","id","android");
        View title=titleId==0?null:dialog.findViewById(titleId);if(title instanceof TextView)((TextView)title).setTextColor(ControlStyle.TEXT);
        View message=dialog.findViewById(android.R.id.message);if(message instanceof TextView)((TextView)message).setTextColor(ControlStyle.TEXT);
        for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){Button button=dialog.getButton(which);if(button!=null)button.setTextColor(ControlStyle.TEXT);}
    }
    private void updatePanelPresentation(){
        if(panel==null||panelRoot==null)return;boolean dashboardFull=controller.state.fullScreen;boolean full=settingsOpen||dashboardFull;Rect bounds=mainDisplayBounds();
        int width=dashboardFull?WindowManager.LayoutParams.MATCH_PARENT:Math.min(dp(620),bounds.width()-dp(24));
        int height=dashboardFull?WindowManager.LayoutParams.MATCH_PARENT:Math.min(dp(406),bounds.height()-dp(68));
        FrameLayout.LayoutParams child=(FrameLayout.LayoutParams)panel.getLayoutParams();child.width=width;child.height=height;child.gravity=Gravity.CENTER;panel.setLayoutParams(child);
        WindowManager.LayoutParams params=(WindowManager.LayoutParams)panelRoot.getLayoutParams();
        params.width=full?WindowManager.LayoutParams.MATCH_PARENT:width;params.height=full?WindowManager.LayoutParams.MATCH_PARENT:height;
        // The open dashboard always takes key focus (unless touch-only), so controller buttons reach it
        // even when Android's accessibility key filter is not delivering them.
        boolean controllerTarget=settingsOpen||!touchOnlyEnabled();
        params.flags=PanelImePolicy.flags(controllerTarget)|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|(full?WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS:WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        if(panelImeVisible)params.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        params.setFitInsetsTypes(full?0:android.view.WindowInsets.Type.systemBars());
        params.gravity=full?Gravity.TOP|Gravity.LEFT:Gravity.CENTER;params.y=full?0:-dp(8);params.layoutInDisplayCutoutMode=full?WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES:WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
        panelRoot.setSystemUiVisibility(full?View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION:0);
        windows.updateViewLayout(panelRoot,params);panel.render(controller.state);
    }
    private void installPanelImeInsets(FrameLayout root){
        root.setOnApplyWindowInsetsListener((view,insets)->{
            boolean imeShown=android.os.Build.VERSION.SDK_INT>=30&&insets.isVisible(WindowInsets.Type.ime());
            handleImeVisible=imeShown;
            // Typing into PocketTweak's own Settings fields: stay visible and lift the page above the keyboard.
            boolean ownField=imeShown&&settingsOpen;
            if(settingsPage!=null){
                int bottom=ownField?insets.getInsets(WindowInsets.Type.ime()).bottom:0;
                if(settingsPage.getPaddingBottom()!=bottom)settingsPage.setPadding(settingsPage.getPaddingLeft(),settingsPage.getPaddingTop(),settingsPage.getPaddingRight(),bottom);
            }
            boolean visible=PanelImeViewportPolicy.hidePanel(imeShown,settingsOpen);
            if(panelImeVisible!=visible){
                panelImeVisible=visible;
                root.setAlpha(PanelImeViewportPolicy.panelAlpha(visible));
                if(root.getLayoutParams() instanceof WindowManager.LayoutParams){
                    WindowManager.LayoutParams params=(WindowManager.LayoutParams)root.getLayoutParams();
                    if(visible)params.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                    else params.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                    try{windows.updateViewLayout(root,params);}catch(IllegalArgumentException ignored){}
                }
                syncHandleVisibility();
                logPanelImeState(root,visible);
            }
            return insets;
        });
    }
    private void logPanelImeState(View root,boolean visible){
        if((getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)==0)return;
        int signature=Objects.hash(visible,root.getWidth(),root.getHeight());
        if(signature==lastImeGeometryHash)return;
        lastImeGeometryHash=signature;
        int flags=root.getLayoutParams() instanceof WindowManager.LayoutParams?((WindowManager.LayoutParams)root.getLayoutParams()).flags:0;
        android.util.Log.i("NovaDeckIme","visible="+visible+" root="+root.getWidth()+"x"+root.getHeight()+" alpha="+root.getAlpha()+" notTouchable="+((flags&WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)!=0));
    }
    void dialogDismissed(AlertDialog dialog){if(activeDialog==dialog){activeDialog=null;clearRecording();if(current==this)showPanel();}}
    void dismissForLaunch(){if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}clearRecording();closePanel();}
    @Override public void message(String text){String visible=text==null?"":text.replaceAll("(?i)\\bupper (screen|display|app|audio)\\b","external $1");Toast.makeText(uiContext,visible,Toast.LENGTH_SHORT).show();}
    private void ensureDashboard(){
        chooseWindowContext();
        if(controller==null){
            controller=new DeckController(this,this);
            controller.state.fullScreen=true;
            getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("fullScreen",true).apply();
        }
        if(floatingEnabled()&&android.provider.Settings.canDrawOverlays(this)&&handle==null)addHandle();
    }
    private void routeToSetup(){
        dashboardReady=false;
        if(controller!=null)controller.wakeHandheldForActivity(getPackageName());
        if(activeDialog!=null){
            activeDialog.setOnDismissListener(null);
            activeDialog.dismiss();
            activeDialog=null;
        }
        settingsOpen=false;
        clearRecording();
        closePanel();
        if(handle!=null){try{mainWindows.removeView(handle);}catch(IllegalArgumentException ignored){}handle=null;}
        try{
            Intent setup=new Intent(this,MainActivity.class).putExtra("setup",true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(setup,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());
        }catch(Exception ignored){}
        if(controller==null){stopForeground(true);stopSelf();}
    }
    private void requestReadyEntry(String action){
        pendingEntryAction=OverlayEntryPolicy.merge(pendingEntryAction,action);
        if(!Features.on(this,Features.DASHBOARD)){
            // No dashboard to open: keep the background features running and show nothing.
            pendingEntryAction=null;pendingControlShortcuts.clear();backgroundRebindPending=false;resolutionUiHandler.removeCallbacks(stopBackgroundRebind);
            dashboardReady=true;try{ensureDashboard();}catch(RuntimeException unavailable){android.util.Log.w("NovaDeck","Background start failed",unavailable);}
            return;
        }
        if(readinessCheckPending)return;
        readinessCheckPending=true;
        SetupReadiness.refresh(this,status->{
            readinessCheckPending=false;
            if(current!=this)return;
            String next=pendingEntryAction;pendingEntryAction=null;
            if(SetupReadiness.shouldRouteToSetup(status)){
                if(RUN_SHORTCUT.equals(next))pendingControlShortcuts.clear();
                if("background_rebind".equals(next)){
                    // Wait quietly for accessibility to finish rebinding; never open a
                    // setup Activity from Android's sticky background-service restart.
                    if(status.isCompleted()&&status.paired&&status.accessibilityEnabled&&!status.accessibilityBound)return;
                    backgroundRebindPending=false;resolutionUiHandler.removeCallbacks(stopBackgroundRebind);stopForeground(true);stopSelf();return;
                }
                routeToSetup();return;
            }
            if(status.canFinish())SetupReadiness.complete(this,status);
            dashboardReady=true;
            try{ensureDashboard();}catch(Exception error){routeToSetup();return;}
            if("background_rebind".equals(next)){backgroundRebindPending=false;resolutionUiHandler.removeCallbacks(stopBackgroundRebind);return;}
            if(RUN_SHORTCUT.equals(next)){resolutionUiHandler.removeCallbacks(dispatchPendingShortcuts);resolutionUiHandler.post(dispatchPendingShortcuts);return;}
            if(RESET.equals(next)){restoreMainScreen();controller.restore();}
            else if(STOP_RECORDING.equals(next))controller.stopScreenRecording();
            else if("settings".equals(next)){if(!panelShowing)showPanel();showSetup();}
            else if(TOGGLE.equals(next)){restoreMainScreen();togglePanel();}
            else if(SHOW.equals(next)){restoreMainScreen();resumeOnShow=true;showPanel();resumeOnShow=false;}
        });
    }
    public static void dispatchShortcut(Context context,String action,String source){
        OverlayService overlay=current;
        if(overlay!=null&&overlay.inlineShortcutEditor!=null&&overlay.inlineShortcutEditor.isRecording())return;
        if(!SetupReadiness.dashboardActive(context))return;
        Intent intent=new Intent(context,OverlayService.class).putExtra("shortcut_source",source);
        if(ShortcutBindings.TOGGLE.equals(action))intent.setAction(TOGGLE).putExtra("shortcut",true);
        else intent.setAction(RUN_SHORTCUT).putExtra("control",action);
        context.startForegroundService(intent);
    }
    private void drainControlShortcuts(){
        if(current!=this||controller==null||pendingControlShortcuts.isEmpty())return;
        if(!controller.state.bridgeReady&&SystemClock.uptimeMillis()<shortcutReadyDeadline){resolutionUiHandler.postDelayed(dispatchPendingShortcuts,80);return;}
        while(!pendingControlShortcuts.isEmpty()){
            String action=pendingControlShortcuts.removeFirst();
            // D-pad hotkeys the shield already ran arrive again from the helper: drop those.
            if(Hotkeys.isAction(action)&&Hotkeys.inner(action)==null&&SystemClock.uptimeMillis()-HotkeyShield.lastHandled<2500)continue;
            if(Hotkeys.perform(this,controller,action))continue;
            ShortcutBindings saved=new ShortcutBindings(getSharedPreferences("ui",0).getString("shortcuts",""),getSharedPreferences("ui",0).getString(ShortcutBindings.PREF,""));
            if(saved.shortcuts(action).isEmpty()||!ShortcutActions.valid(action,controller.state))continue;
            if(ShortcutActions.requiresExternal(action)&&!controller.state.externalConnected)continue;
            ShortcutActions.perform(controller,controller.state,action);
        }
    }
    // ---- Hotkeys -----------------------------------------------------------------------------
    private void buildHotkeySettings(LinearLayout content){
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        sectionLabel(content,"Hotkeys");
        settingSwitch(content,"Hotkeys",Hotkeys.enabled(ui),on->{ui.edit().putBoolean("hotkeysOn",on).apply();hotkeysChanged();refreshSettingsPage();});
        SettingsKit.note(content,"Tap your dashboard shortcut to open the dashboard. Hold it and press → or ← to change brightness, ↑ or ↓ to change the system volume, or one of the buttons below for the action you choose.");
        if(!Hotkeys.enabled(ui))return;
        SettingsKit.note(content,"Brightness hotkeys change every connected screen, by Display → Screen → Brightness step. Volume hotkeys use Sound → Volume step, rounded to Android's own volume levels: the Retroid Pocket 5 has 15 (about 7% each), so a 5% step moves one level at a time.");
        sectionLabel(content,"Shortcut + button");
        UiState state=controller==null?null:controller.state;
        for(int i=0;i<Hotkeys.BUTTONS.length;i++){
            final int button=Hotkeys.BUTTONS[i];final String name=Hotkeys.BUTTON_LABELS[i];
            String current=Hotkeys.assigned(ui,button);
            LinearLayout row=new LinearLayout(content.getContext());row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.addView(SettingsKit.label(content.getContext(),"Shortcut + "+name,14,ControlStyle.TEXT),new LinearLayout.LayoutParams(0,-2,1));
            Button pick=new Button(content.getContext());pick.setText(current.isEmpty()?"Nothing":ShortcutActions.label(current,state));pick.setTextSize(13);styleSettingsButton(pick);
            pick.setOnClickListener(v->showHotkeyPicker(button,name));
            row.addView(pick,new LinearLayout.LayoutParams(ControlStyle.dp(this,190),ControlStyle.dp(this,44)));
            LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);rowParams.topMargin=ControlStyle.dp(this,4);content.addView(row,rowParams);
        }
        SettingsKit.note(content,"Hotkeys use your first dashboard shortcut. A button that is part of the shortcut itself can't be a hotkey.");
    }
    private void showHotkeyPicker(int button,String name){
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        String current=Hotkeys.assigned(ui,button);
        DashSheet sheet=new DashSheet(dialogContext(),"Shortcut + "+name);
        java.util.function.Consumer<String> save=action->{ui.edit().putString("hotkey."+button,action).apply();hotkeysChanged();sheet.dialog.dismiss();refreshSettingsPage();};
        sheet.option("Nothing",current.isEmpty(),true,v->save.accept(""));
        for(java.util.Map.Entry<String,String> option:ShortcutActions.options(controller==null?null:controller.state).entrySet())
            sheet.option(option.getValue(),option.getKey().equals(current),true,v->save.accept(option.getKey()));
        showSheet(sheet,420);
    }
    private void hotkeysChanged(){
        if(controller!=null)controller.configureShortcuts();
        if(DeckAccessibilityService.connected!=null)DeckAccessibilityService.connected.reloadShortcuts();
    }
    private void openShortcutsPage(){
        settingsCategory="shortcuts";
        if(settingsPage!=null){settingsPage.selectCategory("shortcuts");return;}
        showSetup();
    }
    private void disposeShortcutEditors(){
        if(shortcutSettings!=null){shortcutSettings.dispose();shortcutSettings=null;}
        if(inlineShortcutEditor!=null){inlineShortcutEditor.dispose();inlineShortcutEditor=null;}
    }
    @Override public void performControl(String id){
        switch(id){
            case "charging":{boolean on=!ChargeSeparation.enabled(this);if(on&&!Features.on(this,Features.CHARGING))Features.set(this,Features.CHARGING,true);setChargeSeparation(on);return;}
            case "black_main":if(mainBlank!=null)restoreMainScreen();else blackMainScreen();return;
            case "shortcuts":openShortcutsPage();return;
            case "apps":chooseApp(false);return;
            case "keyboard":controller.wakeHandheldForActivity("");dismissForLaunch();((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker();return;
            case "screenshot":
                takeSystemScreenshot();return;
            case "audio_output":openAudioOutput();return;
            case "quick_settings":openSettings(android.provider.Settings.ACTION_SETTINGS);return;
            case "quick_panel":openQuickSettings();return;
            case "display_settings":openSettings(android.provider.Settings.ACTION_DISPLAY_SETTINGS);return;
            case "audio_settings":openSettings(android.provider.Settings.ACTION_SOUND_SETTINGS);return;
            case "cast":openSettings(android.provider.Settings.ACTION_CAST_SETTINGS);return;
            case "hotspot":openSettings("android.settings.TETHER_SETTINGS");return;
            case "performance":showPerformanceSheet();return;
            case "fan":case "controller_style":case "trigger_mode":case "refresh_mode":showNativeMode(id);return;
            case "clock":HomeWidgets.setAnalog(this,!HomeWidgets.analog(this));controller.refreshView();return;
            case "media":
                if(HomeWidgets.mediaAllowed()){HomeWidgets.playPause();return;}
                mediaGrantedAt=SystemClock.uptimeMillis();
                if(controller.state.bridgeReady)controller.helperRequest("allow_media_listener",new org.json.JSONObject(),result->{HomeWidgets.startMedia(this);if(!HomeWidgets.mediaAllowed()){closePanel();openSettings("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");}else message("Media access allowed");});
                else{closePanel();openSettings("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");}
                return;
            case "weather":if(HomeWidgets.placeName(this).isEmpty()&&!HomeWidgets.useLocation(this)){settingsCategory="widgetoptions";showSetup();}else{HomeWidgets.refreshWeather(this,true);message("Updating weather");}return;
            case "player":
                // Allowing media access must not start paused music: a second press arriving
                // right after the access was granted (same tap or A press) is ignored.
                if(SystemClock.uptimeMillis()-mediaGrantedAt<2500)return;
                if(HomeWidgets.mediaAllowed()){HomeWidgets.playPause();return;}
                performControl("media");return;
            case "player_open":openPlayingApp();return;
            case "player_next":HomeWidgets.next();return;
            case "player_previous":HomeWidgets.previous();return;
            case "mixer":showMixerSheet();return;
            case GameMode.ID:{boolean next=!GameMode.active(this);GameMode.set(this,controller,next);if(controller.state.bridgeReady)message(GameMode.name(this)+(next?" on":" off"));return;}
            case "launch_top":{
                if(!controller.state.externalConnected){message("Connect the top screen first");return;}
                boolean on=!watchPrefs().getBoolean("launchTop",false);
                watchPrefs().edit().putBoolean("launchTop",on).apply();sendWatch();
                message(on?"New apps will open on the top screen":"Apps open where Android puts them");controller.refreshView();return;
            }
            case "lock_input":{
                if(!controller.state.externalConnected){message("Connect the top screen first");return;}
                int next=LaunchTopPolicy.nextLock(watchPrefs().getInt("lockInput",-1));
                watchPrefs().edit().putInt("lockInput",next).apply();
                message(next<0?"Controls follow the screen you touch":"Controls locked to the "+LaunchTopPolicy.lockLabel(next).toLowerCase(java.util.Locale.ROOT));
                controller.refreshView();return;
            }
            case "lights":
                if(!StickLights.supported(this)){message("No stick LEDs found on this device");return;}
                settingsCategory=LedSettings.tab(this);showSetup();return;
            case "lights_toggle":{
                if(!StickLights.supported(this)){message("No stick LEDs found on this device");return;}
                boolean on=!StickLights.on(this);
                StickLights.setOn(this,on,lightsFallback());message(on?"LEDs on":"LEDs off");
                new Handler(Looper.getMainLooper()).postDelayed(()->{if(controller!=null)controller.refreshView();},400);
                return;
            }
            case "move_dashboard":{
                if(!controller.state.externalConnected){message("Connect the top screen first");return;}
                // Go by the screen the panel is really on, not only the saved choice.
                boolean onTop=panelRoot!=null&&panelRoot.getDisplay()!=null?panelRoot.getDisplay().getDisplayId()!=android.view.Display.DEFAULT_DISPLAY:controller.panelTargetsExternal();
                boolean toTop=!onTop;
                android.util.Log.i("NovaDeck","Move dashboard: onTop="+onTop+" saved="+controller.panelTargetsExternal()+" docked="+controller.dockedMode());
                new Handler(Looper.getMainLooper()).post(()->moveDashboard(toTop,0));
                return;
            }
        }
        for(UiState.AppShortcut app:controller.state.pinnedApps)if(app.id.equals(id)){launchApp(android.content.ComponentName.unflattenFromString(app.component),app.upper);return;}
        message("This control is no longer available");
    }
    /**
     * The dashboard's screenshot button: close everything, then ask Android for its own
     * screenshot (same result as power + volume down, saved to Pictures/Screenshots).
     */
    private void takeSystemScreenshot(){
        closeForSystem();
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            DeckAccessibilityService service=DeckAccessibilityService.connected;
            if(service!=null&&service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT))return;
            new Thread(()->{
                try{RootShell.exec("input keyevent 120");return;}catch(Exception noRoot){}
                new Handler(Looper.getMainLooper()).post(()->{
                    if(controller!=null&&controller.state.bridgeReady)controller.helperRequest("system_screenshot",new org.json.JSONObject(),result->{if(result==null)message("Could not take a screenshot");});
                    else message("Turn on Pocket_Tweak's accessibility service to take screenshots");
                });
            },"pockettweak-screenshot").start();
        },350);
    }
    /** Pocket_Capture (own recorder, both screens) waits for a later version. */
    static final boolean OWN_CAPTURE=false;
    private boolean helperShotFailed;
    private void startScreenshotCapture(){
        if(screenshotCapture!=null){message("A screenshot is already being saved");return;}
        // Both screens at the same moment through the helper; it can't show Pocket_Tweak itself, so that goes the other way.
        if(controller!=null&&controller.state.bridgeReady&&!ScreenshotOptions.includeDuoDash(this)&&OWN_CAPTURE&&!helperShotFailed){
            try{
                controller.helperRequest("screens_shot",new org.json.JSONObject().put("target",ScreenshotOptions.target(this)).put("combine",ScreenshotOptions.combineBoth(this)),reply->{
                    if(reply!=null&&reply.optInt("count",0)>0)message(reply.optInt("count")==1?"Screenshot saved":"Both screenshots saved");
                    else{helperShotFailed=true;startScreenshotCapture();}
                });
                return;
            }catch(org.json.JSONException impossible){/* the other way then */}
        }
        helperShotFailed=false;
        DeckAccessibilityService service=DeckAccessibilityService.connected;
        if(service==null){message("Enable always-visible controls to take screenshots");return;}
        final ScreenshotCapture[] holder=new ScreenshotCapture[1];
        ScreenshotCapture capture=new ScreenshotCapture(this,service,ScreenshotOptions.target(this),
            ScreenshotOptions.includeDuoDash(this),screenshotSurfaces(),result->{
                if(screenshotCapture==holder[0])screenshotCapture=null;
                message(result);
            });
        holder[0]=capture;screenshotCapture=capture;capture.start();
    }
    private List<View> screenshotSurfaces(){
        List<View> result=new ArrayList<>(4);
        if(mainBlank!=null)result.add(mainBlank);
        if(handle!=null)result.add(handle);
        if(panelRoot!=null)result.add(panelRoot);
        if(activeDialog!=null&&activeDialog.getWindow()!=null)result.add(activeDialog.getWindow().getDecorView());
        return result;
    }
    /**
     * Performance profiles (from the widget or a tap on CPU/GPU). Always opens: with profile
     * changes turned off the profiles are greyed out and the switch reads "Disabled".
     */
    private void showPerformanceSheet(){
        DashSheet sheet=new DashSheet(dialogContext(),"Performance");
        UiState.ControlStatus status=controller.state.controls.get("performance");
        boolean detected=status!=null&&status.available&&!status.optionLabels.isEmpty();
        boolean allowed=controller.state.performanceChangesAllowed;
        LinearLayout row=new LinearLayout(sheet.context);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=new TextView(sheet.context);label.setText("Profile changes");label.setTextSize(15);label.setTextColor(ControlStyle.TEXT);label.setTypeface(ControlStyle.MEDIUM);
        row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        android.widget.Switch toggle=new android.widget.Switch(sheet.context);toggle.setChecked(allowed);toggle.setText(allowed?"Enabled":"Disabled");toggle.setTextColor(ControlStyle.MUTED);toggle.setTextSize(13);toggle.setSwitchPadding(sheet.dp(10));
        row.addView(toggle,new LinearLayout.LayoutParams(-2,sheet.dp(48)));
        sheet.body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        String[] labels=detected?status.optionLabels.toArray(new String[0]):new String[]{"Standard","Performance","High Performance"};
        java.util.List<TextView> options=new ArrayList<>();
        for(int i=0;i<labels.length;i++){
            final int index=i;
            boolean selected=detected&&status.optionValues.get(i)==status.value;
            options.add(sheet.option(labels[i],selected,detected&&allowed,v->{controller.nativeMode("performance",status.optionValues.get(index));sheet.dialog.dismiss();}));
        }
        TextView hint=sheet.note(!detected?(controller.state.bridgeReady?"Performance profiles were not detected on this firmware.":"Reconnect system controls to change profiles."):allowed?"":"Profile changes are off, so other apps' tunings (such as Pulse) stay as they are.");
        hint.setVisibility(hint.getText().length()==0?View.GONE:View.VISIBLE);
        toggle.setOnCheckedChangeListener((b,on)->{
            controller.state.performanceChangesAllowed=on;getSharedPreferences("ui",MODE_PRIVATE).edit().putBoolean("performanceChangesAllowed",on).apply();
            toggle.setText(on?"Enabled":"Disabled");
            for(int i=0;i<options.size();i++){TextView option=options.get(i);boolean enabled=detected&&on;option.setEnabled(enabled);option.setClickable(enabled);option.setFocusable(enabled);option.setAlpha(enabled?1f:.38f);
                final int index=i;option.setOnClickListener(enabled?v->{controller.nativeMode("performance",status.optionValues.get(index));sheet.dialog.dismiss();}:null);}
            hint.setText(!detected?hint.getText():on?"":"Profile changes are off, so other apps' tunings (such as Pulse) stay as they are.");hint.setVisibility(hint.getText().length()==0?View.GONE:View.VISIBLE);
            Haptics.click(toggle);UiSounds.click(this);
        });
        showSheet(sheet,400);
    }
    private boolean watchSent;
    private android.content.SharedPreferences watchPrefs(){return getSharedPreferences("watch",MODE_PRIVATE);}
    /** Sends launch-on-top and the controls lock to the helper; the lock pauses while the dashboard is open. */
    void sendWatch(){
        if(controller==null||!controller.state.bridgeReady)return;
        try{controller.helperRequest("watch",new org.json.JSONObject().put("launchTop",watchPrefs().getBoolean("launchTop",false)).put("lock",panelShowing?-1:watchPrefs().getInt("lockInput",-1)),null);}catch(org.json.JSONException ignored){}
    }
    /** Volume mixer sheet: master volume plus a slider for each app playing sound. */
    private void showMixerSheet(){
        DashSheet sheet=new DashSheet(dialogContext(),"Volume mixer");
        android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
        int max=audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
        SettingsKit.slider(sheet.body,"Master volume",0,100,Math.round(audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)*100f/Math.max(1,max)),"%",(value,done)->{
            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,Math.round(value*max/100f),0);
            if(done&&controller!=null){controller.state.volume=value;controller.refreshView();}
        });
        LinearLayout rows=new LinearLayout(sheet.context);rows.setOrientation(LinearLayout.VERTICAL);sheet.body.addView(rows,new LinearLayout.LayoutParams(-1,-2));
        if(controller==null||!controller.state.bridgeReady)SettingsKit.note(rows,"Reconnect system controls to set each app's volume.");
        else{SettingsKit.note(rows,"Looking for apps playing sound…");controller.helperRequest("mixer",new org.json.JSONObject(),result->fillMixer(rows,result));}

        showSheet(sheet,460);
    }
    private void showNativeMode(String id){
        if("performance".equals(id)&&!controller.state.performanceChangesAllowed){message("Performance changes are off. Turn them on in Settings → Pocket_Control.");return;}
        UiState.ControlStatus status=controller.state.controls.get(id);ControlCatalog.Entry entry=ControlCatalog.find(id);
        if(status==null||!status.available||status.optionLabels.isEmpty()){message("This native control has not been detected");return;}
        int selected=status.optionValues.indexOf(status.value);
        AlertDialog dialog=new AlertDialog.Builder(dialogContext()).setTitle(entry.label).setSingleChoiceItems(status.optionLabels.toArray(new String[0]),selected,(d,which)->{controller.nativeMode(id,status.optionValues.get(which));d.dismiss();}).setNegativeButton("Cancel",null).create();showDialog(dialog);
        dialog.getWindow().setLayout(Math.min(dp(360),mainDisplayBounds().width()-dp(32)),WindowManager.LayoutParams.WRAP_CONTENT);
    }
    private String targetPackage(Intent intent){android.content.pm.ResolveInfo resolved=getPackageManager().resolveActivity(intent,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);return resolved==null||resolved.activityInfo==null?"":resolved.activityInfo.packageName;}
    private void openSettings(String action){Intent intent=new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);int target=controller.dockedMode()?0:controller.dashboardDisplayId();if(target==0&&!controller.dockedMode())controller.wakeHandheldForActivity(targetPackage(intent));dismissForLaunch();try{startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(target).toBundle());}catch(ActivityNotFoundException error){message("Android settings are unavailable");}}
    /** Opens a link (or another app's deep link) on the screen the dashboard is on. Returns false if nothing can open it. */
    boolean openUri(android.net.Uri uri){
        Intent intent=new Intent(Intent.ACTION_VIEW,uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if(intent.resolveActivity(getPackageManager())==null)return false;
        int target=controller==null||controller.dockedMode()?0:controller.dashboardDisplayId();
        dismissForLaunch();
        try{startActivity(intent,ActivityOptions.makeBasic().setLaunchDisplayId(target).toBundle());return true;}
        catch(RuntimeException failed){try{startActivity(intent);return true;}catch(RuntimeException ignored){return false;}}
    }
    /** Opens the app the player is following, on the screen the dashboard is on. */
    private void openPlayingApp(){
        String pkg=HomeWidgets.playingApp();
        if(pkg.isEmpty()){message("Nothing is playing");return;}
        int target=controller.dockedMode()?0:controller.dashboardDisplayId();
        if(target==0&&!controller.dockedMode())controller.wakeHandheldForActivity(pkg);
        dismissForLaunch();
        ActivityOptions options=ActivityOptions.makeBasic().setLaunchDisplayId(target);
        if(Build.VERSION.SDK_INT>=34)options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
        android.app.PendingIntent session=HomeWidgets.sessionActivity();
        if(session!=null)try{session.send(this,0,null,null,null,null,options.toBundle());return;}catch(Exception fallBack){}
        Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
        if(launch==null){message("Could not open "+pkg);return;}
        try{startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),options.toBundle());}
        catch(RuntimeException failed){message("Could not open the playing app");}
    }
    private void openQuickSettings(){
        DeckAccessibilityService accessibility=DeckAccessibilityService.connected;
        if(accessibility==null){message("Enable Pocket_Tweak in Accessibility to open Quick settings.");return;}
        controller.wakeHandheldForActivity("com.android.systemui");
        dismissForLaunch();
        resolutionUiHandler.postDelayed(()->{
            if(current==this&&!accessibility.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS))message("Android could not open Quick settings.");
        },180);
    }
    private void openAudioOutput(){
        Intent systemUi=new Intent(ACTION_LAUNCH_MEDIA_OUTPUT_DIALOG).setPackage(PACKAGE_SYSTEM_UI)
            .putExtra(EXTRA_MEDIA_OUTPUT_PACKAGE,getPackageName());
        if(hasSystemBroadcastReceiver(systemUi)){
            controller.wakeHandheldForActivity(PACKAGE_SYSTEM_UI);dismissForLaunch();
            resolutionUiHandler.postDelayed(()->{
                if(current!=this)return;
                try{sendBroadcast(systemUi);}catch(RuntimeException failure){message("Android's audio output chooser could not be opened");}
            },200);
            return;
        }

        Intent settingsPanel=new Intent(ACTION_SETTINGS_MEDIA_OUTPUT)
            .putExtra(EXTRA_SETTINGS_MEDIA_OUTPUT_PACKAGE,getPackageName())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        android.content.pm.ResolveInfo targetInfo=getPackageManager().resolveActivity(settingsPanel,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        if(isSystemActivity(targetInfo)){
            int display=controller.dockedMode()?0:controller.dashboardDisplayId();
            String packageName=targetInfo.activityInfo.packageName;
            if(display==0&&!controller.dockedMode())controller.wakeHandheldForActivity(packageName);
            dismissForLaunch();
            try{startActivity(settingsPanel,ActivityOptions.makeBasic().setLaunchDisplayId(display).toBundle());}
            catch(ActivityNotFoundException|SecurityException failure){message("Android's audio output chooser is unavailable");}
            return;
        }
        message("Android's audio output chooser is unavailable");
    }
    private boolean hasSystemBroadcastReceiver(Intent intent){
        for(android.content.pm.ResolveInfo receiver:getPackageManager().queryBroadcastReceivers(intent,0)){
            android.content.pm.ActivityInfo info=receiver.activityInfo;
            if(info!=null&&isSystemApplication(info.applicationInfo))return true;
        }
        return false;
    }
    private boolean isSystemActivity(android.content.pm.ResolveInfo resolved){
        return resolved!=null&&resolved.activityInfo!=null&&isSystemApplication(resolved.activityInfo.applicationInfo);
    }
    private boolean isSystemApplication(android.content.pm.ApplicationInfo application){
        return application!=null&&(application.flags&(android.content.pm.ApplicationInfo.FLAG_SYSTEM|android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0;
    }
    private void openControlsNotificationSettings(){
        Intent channel=new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName())
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,"controls")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        controller.wakeHandheldForActivity(targetPackage(channel));dismissForLaunch();
        try{startActivity(channel,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}
        catch(ActivityNotFoundException error){try{Intent app=new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(app,ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle());}catch(Exception ignored){message("Android notification settings are unavailable");}}
    }
    void chooseApp(boolean pin){new AppPicker(this,controller).show(pin);}
    void launchApp(android.content.ComponentName component,boolean upper){
        if(component==null){message("This app shortcut is invalid");return;}
        int target=controller.dockedMode()?0:upper?controller.externalDisplay():0;if(target<0){message("Connect an external display first");return;}
        try{android.content.pm.ActivityInfo info=getPackageManager().getActivityInfo(component,0);if(!info.exported||!info.enabled)throw new ActivityNotFoundException();
            if(target==0&&!controller.dockedMode())controller.wakeHandheldForActivity(component.getPackageName());dismissForLaunch();ActivityOptions options=ActivityOptions.makeBasic().setLaunchDisplayId(target);
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),options.toBundle());
        }catch(Exception error){message("Android could not open this app on that screen");}
    }
    private void clearRecording(){if(DeckAccessibilityService.connected!=null)DeckAccessibilityService.connected.recorder=null;if(controller!=null)controller.recordGamepad(false);}
    void recordGamepad(boolean enabled){controller.recordGamepad(enabled);}
    void shortcutsChanged(){if(DeckAccessibilityService.connected!=null)DeckAccessibilityService.connected.reloadShortcuts();controller.configureShortcuts();}
    private void blackMainScreen(){
        if(mainBlank!=null)return;
        View blank=new GuardedView(mainUiContext,false,"main-screen-shield");blank.setBackgroundColor(Color.BLACK);blank.setContentDescription("Main screen black. Tap to restore.");
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(-1,-1,mainWindowType,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,PixelFormat.OPAQUE);
        params.setFitInsetsTypes(0);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;params.setTitle("DuoDash main screen black");
        blank.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        blank.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP)restoreMainScreen();return true;});
        mainWindows.addView(blank,params);mainBlank=blank;controller.state.mainBlack=true;localScreenOnly(blank);render(controller.state);
    }
    void restoreMainScreen(){if(mainBlank!=null){try{mainWindows.removeView(mainBlank);}catch(IllegalArgumentException ignored){}mainBlank=null;}if(controller!=null){controller.state.mainBlack=false;render(controller.state);}}
    /** Screenshot exclusion also prevents these surfaces appearing on mirrored outputs. */
    private void localScreenOnly(View view){localScreenOnly(view,EXCLUDE_CONTROLS_FROM_CAPTURE,0);}
    private void localScreenOnly(View view,boolean excludeFromCapture){localScreenOnly(view,excludeFromCapture,0);}
    private void localScreenOnly(View view,boolean excludeFromCapture,int attempt){
        view.post(()->{
            Object transaction=null;
            try{
                Object root=view.getRootSurfaceControl();
                if(root==null){if(attempt<5)view.postDelayed(()->localScreenOnly(view,excludeFromCapture,attempt+1),80);return;}
                Object surface=org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(root.getClass(),root,"getSurfaceControl");
                if(!((SurfaceControl)surface).isValid()){if(attempt<5)view.postDelayed(()->localScreenOnly(view,excludeFromCapture,attempt+1),80);return;}
                Class<?> surfaceClass=Class.forName("android.view.SurfaceControl"),txClass=Class.forName("android.view.SurfaceControl$Transaction");
                transaction=txClass.getConstructor().newInstance();
                org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(txClass,transaction,"setSkipScreenshot",surface,excludeFromCapture);
                txClass.getMethod("apply").invoke(transaction);
                android.util.Log.i("NovaDeck",excludeFromCapture?"Control surface excluded from screenshots and mirroring":"Control surface included in screenshots and mirroring");
            }catch(Exception error){android.util.Log.w("NovaDeck","Mirror exclusion unavailable: "+error);}
            finally{if(transaction!=null)try{transaction.getClass().getMethod("close").invoke(transaction);}catch(Exception ignored){}}
        });
    }
    @Override public void promptOutputName(String identity,String suggestion,boolean rename,Consumer<String> result){
        Context dialogUi=dialogContext();
        EditText name=new EditText(dialogUi);name.setSingleLine(true);name.setText(suggestion);name.setSelectAllOnFocus(true);
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
        LinearLayout content=new LinearLayout(dialogUi);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(24),dp(4),dp(24),0);
        TextView note=new TextView(dialogUi);note.setText(rename?"Brightness, volume and screen size stay with this display.":"Give this display a name. Brightness, volume and screen size return automatically when it reconnects.");
        note.setTextColor(ControlStyle.MUTED);note.setTextSize(14);content.addView(note);content.addView(name,new LinearLayout.LayoutParams(-1,dp(56)));
        AlertDialog dialog=new AlertDialog.Builder(dialogUi).setTitle(rename?"Rename output":"New display connected").setView(content)
            .setPositiveButton("Save",null).setNegativeButton(rename?"Cancel":"Later",(d,w)->result.accept(null)).create();
        showDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(name.getText().toString().trim().isEmpty()){name.setError("Enter a display name");return;}
            result.accept(ControlLogic.normalizeName(name.getText().toString(),suggestion));dialog.dismiss();
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    @Override public void closeSheet(){if(activeDialog!=null)activeDialog.dismiss();}
    @Override public void addWidgets(){if(controller!=null)WidgetAdder.show(this,controller);}
    @Override public void showEditor(){new ControlEditor(this,controller).show();}
    void refreshEditLayout(){if(panel!=null)panel.refreshEditingLayout(controller.state);}
    // ---- Hold a widget: size sheet ----------------------------------------------------------------
    @Override public void controlOptions(String key,String id){
        if(controller==null)return;
        if(GameMode.ID.equals(id)){showGameModeSheet(key);return;}
        String label=labelFor(id);
        DashSheet sheet=new DashSheet(dialogContext(),label);
        fillSizeSheet(sheet,key,id,null);
        showSheet(sheet,440);
    }
    /** Hold Game / Focus Mode: what it does, what it turns off, and its size. */
    private void showGameModeSheet(String key){
        String name=GameMode.name(this);
        DashSheet sheet=new DashSheet(dialogContext(),name);
        sheet.note(GameMode.description(this)+" Choose what it turns off; switching it off puts everything back.");
        LinearLayout row=new LinearLayout(sheet.context);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=new TextView(sheet.context);title.setText(name);title.setTextSize(15);title.setTextColor(ControlStyle.TEXT);title.setTypeface(ControlStyle.MEDIUM);
        row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        android.widget.Switch main=new android.widget.Switch(sheet.context);boolean on=GameMode.active(this);main.setChecked(on);main.setText(on?"On":"Off");main.setTextColor(ControlStyle.MUTED);main.setTextSize(13);main.setSwitchPadding(sheet.dp(10));
        row.addView(main,new LinearLayout.LayoutParams(-2,sheet.dp(48)));
        sheet.body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        main.setOnCheckedChangeListener((b,value)->{GameMode.set(this,controller,value);main.setText(value?"On":"Off");Haptics.click(main);UiSounds.click(this);});
        for(int i=0;i<GameMode.OPTIONS.length;i++){
            final String option=GameMode.OPTIONS[i];
            LinearLayout line=new LinearLayout(sheet.context);line.setGravity(Gravity.CENTER_VERTICAL);
            TextView label=new TextView(sheet.context);label.setText(GameMode.LABELS[i]);label.setTextSize(14);label.setTextColor(ControlStyle.TEXT);
            line.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            android.widget.Switch toggle=new android.widget.Switch(sheet.context);toggle.setChecked(GameMode.option(this,option));
            toggle.setOnCheckedChangeListener((b,value)->{GameMode.setOption(this,controller,option,value);Haptics.click(toggle);UiSounds.click(this);});
            line.addView(toggle,new LinearLayout.LayoutParams(-2,sheet.dp(44)));
            sheet.body.addView(line,new LinearLayout.LayoutParams(-1,-2));
        }
        if(!controller.state.bridgeReady)sheet.note("Connect system controls to use "+name+".");
        sheet.option("Size…",false,true,v->{sheet.dialog.dismiss();DashSheet size=new DashSheet(dialogContext(),name);fillSizeSheet(size,key,GameMode.ID,null);showSheet(size,440);});
        Fonts.apply(sheet.body);
        showSheet(sheet,440);
    }
    private String labelFor(String id){
        ControlCatalog.Entry entry=ControlCatalog.find(id);if(entry!=null)return entry.label;
        if(controller!=null)for(UiState.AppShortcut app:controller.state.pinnedApps)if(app!=null&&id.equals(app.id))return app.label;
        return "Widget";
    }
    private void fillSizeSheet(DashSheet sheet,String key,String id,String focus){
        while(sheet.body.getChildCount()>1)sheet.body.removeViewAt(1);
        UiState s=controller.state;
        if(HomeWidgets.PLAYER.equals(id)){
            // Music sleep timer: fades out over 15 seconds, then pauses.
            int chosen=java.util.Arrays.stream(SleepTimer.MINUTES).boxed().collect(java.util.stream.Collectors.toList()).indexOf(SleepTimer.chosenMinutes());
            sheet.note(SleepTimer.active()?"Sleep timer: "+SleepTimer.label().toLowerCase(java.util.Locale.ROOT)+". The music fades out over 15 seconds, then pauses.":"Sleep timer: the music fades out over 15 seconds, then pauses.");
            for(int row=0;row<SleepTimer.LABELS.length;row+=3){
                final int first=row;
                sheet.pills(java.util.Arrays.copyOfRange(SleepTimer.LABELS,row,row+3),chosen>=row&&chosen<row+3?chosen-row:-1,null,index->{
                    SleepTimer.start(this,SleepTimer.MINUTES[first+index]);
                    if(SleepTimer.MINUTES[first+index]>0)message("Music stops in "+SleepTimer.LABELS[first+index]);else message("Sleep timer off");
                    fillSizeSheet(sheet,key,id,SleepTimer.LABELS[first+index]);
                });
            }
        }
        int[] size=ControlSizePolicy.current(id,s.smallControls,s.wideControls,s.controlSizes,s.actionColumns);
        boolean large=WidgetSizes.isLarge(id,size[0],size[1]);
        WidgetSizes.Spec spec=WidgetSizes.of(id,large);
        sheet.note(WidgetSizes.describe(size[0],size[1]));
        sheet.pills(new String[]{"Small","Large"},large?1:0,null,index->{
            WidgetSizes.Spec pick=WidgetSizes.of(id,index==1);
            controller.setControlSize(key,id,pick.width,pick.height);
            fillSizeSheet(sheet,key,id,index==1?"Large":"Small");
        });
        int w=spec.clampWidth(size[0]),h=spec.clampHeight(size[1]);
        boolean[] widths={w>spec.minWidth||size[0]!=w,w<spec.maxWidth||size[0]!=w};
        sheet.pills(new String[]{"Narrower","Wider"},-1,widths,index->{
            int[] next=WidgetSizes.nudge(id,large,size[0],size[1],index==0?-1:1,0);
            if(next!=null)controller.setControlSize(key,id,next[0],next[1]);
            fillSizeSheet(sheet,key,id,index==0?"Narrower":"Wider");
        });
        if(spec.maxHeight>spec.minHeight){
            boolean[] heights={h>spec.minHeight,h<spec.maxHeight};
            sheet.pills(new String[]{"Shorter","Taller"},-1,heights,index->{
                int[] next=WidgetSizes.nudge(id,large,size[0],size[1],0,index==0?-1:1);
                if(next!=null)controller.setControlSize(key,id,next[0],next[1]);
                fillSizeSheet(sheet,key,id,index==0?"Shorter":"Taller");
            });
        }
        if(id.equals("wifi")||id.equals("bluetooth"))
            sheet.option(id.equals("wifi")?"Wi-Fi settings":"Bluetooth settings",false,true,v->{sheet.dialog.dismiss();openControlSettings(id);}).setTag("native");
        if(id.equals(HomeWidgets.LIGHTS)&&StickLights.supported(this))
            sheet.option(StickLights.on(this)?"Turn LEDs off":"Turn LEDs on",false,true,v->{sheet.dialog.dismiss();performControl("lights_toggle");});
        sheet.option("Move and arrange…",false,true,v->{sheet.dialog.dismiss();if(panel!=null)panel.startMove(id,key);}).setTag("arrange");
        Fonts.apply(sheet.body);
        View target=focus==null?sheet.body.findViewWithTag(large?"Large":"Small"):sheet.body.findViewWithTag(focus);
        if(target!=null&&target.isFocusable())target.requestFocus();
    }
    @Override public void editControl(String id){if(panel!=null)panel.startMove(id,controller.layoutKey());}
    @Override public int onStartCommand(Intent intent,int flags,int id) {
        String action=intent==null?"":intent.getAction();
        if(STOP.equals(action)){stopSelf();return START_NOT_STICKY;}
        if(RUN_SHORTCUT.equals(action)){
            String control=intent.getStringExtra("control");
            if(control!=null&&!new ShortcutBindings(getSharedPreferences("ui",0).getString("shortcuts",""),Hotkeys.merged(getSharedPreferences("ui",0))).shortcuts(control).isEmpty()){
                if(pendingControlShortcuts.size()<16)pendingControlShortcuts.add(control);
                shortcutReadyDeadline=SystemClock.uptimeMillis()+3000;requestReadyEntry(RUN_SHORTCUT);
            }
            return START_STICKY;
        }
        if(RESUME.equals(action)||action.isEmpty()&&SetupReadiness.hasCompletedSetup(this)&&!OnDeviceBridge.isPaired(this)){
            // Background features only (after a restart, or for the home screen): opens nothing.
            requestReadyEntry("rebind");
            if(Features.on(this,Features.SYSTEM)&&OnDeviceBridge.isPaired(this)&&!BridgeActivationService.helperReady&&!BridgeActivationService.isConnecting())BridgeActivationService.connect(this);
            return START_STICKY;
        }
        if(action.isEmpty()){
            SetupReadiness.Status local=SetupReadiness.inspect(this,false);
            if(!local.canReconnectInBackground()){stopForeground(true);stopSelf(id);return START_NOT_STICKY;}
            backgroundRebindPending=true;
            resolutionUiHandler.removeCallbacks(stopBackgroundRebind);
            resolutionUiHandler.postDelayed(stopBackgroundRebind,30_000L);
            BridgeActivationService.connect(this);
            return START_STICKY;
        }
        if(SHOW.equals(action))controllerEntryRequested=intent.getBooleanExtra("controller",false);
        if(TOGGLE.equals(action)){
            long now=SystemClock.uptimeMillis();boolean shortcut=intent.getBooleanExtra("shortcut",false);
            ShortcutTogglePolicy.Decision decision=ShortcutTogglePolicy.decide(shortcut,panelShowing,activeDialog!=null,
                now,lastShortcutToggle,hasShortcutToggle);
            if(decision==ShortcutTogglePolicy.Decision.IGNORE_DUPLICATE){
                android.util.Log.i("NovaDeck","Dropped duplicate dashboard shortcut uptime="+now+
                    " source="+intent.getStringExtra("shortcut_source")+
                    " target="+(controller==null?0:controller.panelWindowDisplayId())+
                    " showing="+panelShowing+" dialog="+(activeDialog!=null));
                return START_STICKY;
            }
            controllerEntryRequested=shortcut;
            if(shortcut){lastShortcutToggle=now;hasShortcutToggle=true;}
            android.util.Log.i("NovaDeck","Dashboard toggle uptime="+now+" shortcut="+shortcut+
                " source="+intent.getStringExtra("shortcut_source")+
                " target="+(controller==null?0:controller.panelWindowDisplayId())+
                " showing="+panelShowing+" dialog="+(activeDialog!=null));
            // Explicit toggles close immediately; duplicate shortcut notifications were
            // filtered above even if the first request has already opened the panel.
            if(decision==ShortcutTogglePolicy.Decision.CLOSE){togglePanel();return START_STICKY;}
        }
        if(STOP_RECORDING.equals(action)||RESET.equals(action)||SHOW.equals(action)||TOGGLE.equals(action)){
            boolean openConnection=intent.getBooleanExtra("open_connection",false);
            if(openConnection)settingsCategory="connection";
            requestReadyEntry(openConnection||intent.getBooleanExtra("open_settings",false)?"settings":action);
        }
        return START_STICKY;
    }
    private static volatile long toggleSuppressedUntil;
    private long mediaGrantedAt;
    /** A hotkey was used while the shortcut was held: its release doesn't open the dashboard. */
    static void suppressToggle(long ms){toggleSuppressedUntil=SystemClock.uptimeMillis()+ms;}
    boolean panelOpen(){return panelShowing;}
    /** Runs a hotkey from the shield, then hands back the new level for its readout (main thread). */
    void runHotkey(String action,Consumer<String> readout){new Handler(Looper.getMainLooper()).post(()->{Hotkeys.perform(this,controller,action);readout.accept(hotkeyReadout(action));});}
    /** "Brightness 62%" / "Volume 40%" after the change. */
    String hotkeyReadout(String action){
        if(controller==null)return "";
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);UiState s=controller.state;
        if(action.startsWith(Hotkeys.LOUDER)||action.startsWith(Hotkeys.QUIETER))return "Volume "+s.volume+"%";
        return "Brightness "+s.main+"%";
    }
    private void togglePanel(){
        if(SystemClock.uptimeMillis()<toggleSuppressedUntil){toggleSuppressedUntil=0;return;}
        userShowRequestedAt=SystemClock.uptimeMillis();
        if(mainBlank!=null){restoreMainScreen();showPanel();return;}
        clearRecording();
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;closePanel();}
        else if(panelShowing)closePanel();else{resumeOnShow=true;showPanel();resumeOnShow=false;}
    }
    @Override public void onDestroy() {
        AlbumTheme.onColoursChanged=null;resolutionUiHandler.removeCallbacks(albumRetheme);
        try{unregisterReceiver(screenOffReceiver);}catch(RuntimeException ignored){}
        try{getContentResolver().unregisterContentObserver(nightLightObserver);}catch(RuntimeException ignored){}
        burnIn.stop();ChargeSeparation.onChange=null;ChargeSeparation.stopDraining();
        try{unregisterReceiver(audioSessions);}catch(RuntimeException ignored){}
        try{unregisterReceiver(batteryReceiver);}catch(RuntimeException ignored){}
        resolutionUiHandler.removeCallbacks(dispatchPendingShortcuts);pendingControlShortcuts.clear();
        current=null;
        resolutionUiHandler.removeCallbacks(stopBackgroundRebind);
        if(screenshotCapture!=null){screenshotCapture.cancel();screenshotCapture=null;}
        if(controller!=null)controller.prepareForStop();
        restoreMainScreen();
        clearRecording();
        if(activeDialog!=null){activeDialog.setOnDismissListener(null);activeDialog.dismiss();activeDialog=null;}
        closePanel();
        if(handle!=null){try{mainWindows.removeView(handle);}catch(IllegalArgumentException ignored){}handle=null;}
        if(controller!=null)controller.stop();
        stopForeground(true);super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent){return null;}

    /**
     * The floating launch button: PocketTweak's icon in a round button. Hold and drag (or use
     * Settings → Dashboard → Move floating button) to place it; its see-through level is a setting.
     */
    private final class HandleView extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final android.graphics.drawable.Drawable icon;
        boolean connected,moving,dragging;
        private float downRawX,downRawY;private int startX,startY;
        private final Runnable startDrag=()->{dragging=true;Haptics.longPress(this);invalidate();};
        HandleView(Context context){
            super(context);setContentDescription("Open Pocket_Tweak. Hold and drag to move.");setClickable(true);setFocusable(true);
            icon=context.getDrawable(R.drawable.ic_stat).mutate();
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            if(consumeHiddenExternalTouch(event,false,"handle"))return true;
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    downRawX=event.getRawX();downRawY=event.getRawY();startX=handleParams.x;startY=handleParams.y;dragging=moving;
                    if(!moving)postDelayed(startDrag,android.view.ViewConfiguration.getLongPressTimeout());
                    break;
                case MotionEvent.ACTION_MOVE:{
                    float dx=event.getRawX()-downRawX,dy=event.getRawY()-downRawY;
                    if(!dragging&&Math.hypot(dx,dy)>android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop())removeCallbacks(startDrag);
                    if(dragging){moveHandleTo(startX+Math.round(dx),startY+Math.round(dy));return true;}
                    break;
                }
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(startDrag);
                    if(dragging){
                        boolean moved=Math.hypot(event.getRawX()-downRawX,event.getRawY()-downRawY)>android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                        dragging=false;saveHandlePosition();invalidate();
                        if(moved||!moving){setPressed(false);return true;}
                    }
                    break;
                default:break;
            }
            return super.dispatchTouchEvent(event);
        }
        @Override protected void onDraw(Canvas canvas) {
            float d=getResources().getDisplayMetrics().density;
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-2*d;
            setAlpha(moving||dragging?1f:1f-handleTransparency()/100f);
            android.graphics.Bitmap custom=FloatingImage.bitmap(getContext());
            paint.setStyle(Paint.Style.FILL);paint.setColor(ControlStyle.palette().background|0xff000000);
            canvas.drawCircle(cx,cy,r,paint);
            if(custom!=null){
                // The user's image, centre-cropped into the circle.
                android.graphics.BitmapShader shader=new android.graphics.BitmapShader(custom,android.graphics.Shader.TileMode.CLAMP,android.graphics.Shader.TileMode.CLAMP);
                android.graphics.Matrix m=new android.graphics.Matrix();float scale=Math.max(2*r/custom.getWidth(),2*r/custom.getHeight());
                m.setScale(scale,scale);m.postTranslate(cx-custom.getWidth()*scale/2f,cy-custom.getHeight()*scale/2f);shader.setLocalMatrix(m);
                paint.setShader(shader);canvas.drawCircle(cx,cy,r,paint);paint.setShader(null);
            }
            int outline=handleOutline()==0?ControlStyle.OUTLINE:handleOutline();
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth((moving||dragging?2.5f:handleOutline()==0?1f:2f)*d);
            paint.setColor(moving||dragging?ControlStyle.RED:outline);canvas.drawCircle(cx,cy,r,paint);
            paint.setStyle(Paint.Style.FILL);
            if(custom==null){
                int inset=Math.round(r*.58f);
                icon.setBounds(Math.round(cx)-inset,Math.round(cy)-inset,Math.round(cx)+inset,Math.round(cy)+inset);
                icon.setTint(ControlStyle.palette().text|0xff000000);icon.draw(canvas);
            }
            if(!connected){paint.setColor(ControlStyle.RED);canvas.drawCircle(cx+r*.62f,cy-r*.62f,3.2f*d,paint);}
        }
    }
}
