package dev.nova.deck;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.Display;

/** Launcher and mandatory readiness flow for first install and recovery. */
public final class MainActivity extends Activity {
    private static final String STATE_STEP="wizard_step";
    private static final int REQUEST_NOTIFICATIONS=73;
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean forced,resumed,requestPending,opened,stepInitialized,operationBusy;
    private int step;
    private String feedback="";
    private SetupReadiness.Status status;
    private SetupWizardView wizard;
    private SetupShortcutCapture shortcutCapture;
    private final Runnable poll=new Runnable(){@Override public void run(){if(resumed){refreshStatus();main.postDelayed(this,2500);}}};

    @Override public void onCreate(Bundle saved){super.onCreate(saved);InstallDefaults.initialize(this);ThemeStore.applySaved(this);forced=getIntent().getBooleanExtra("setup",false);if(saved!=null){step=Math.max(0,Math.min(SetupWizardView.STEPS-1,saved.getInt(STATE_STEP,0)));stepInitialized=true;}wizard=new SetupWizardView(this,new WizardActions());setContentView(wizard);}
    @Override protected void onSaveInstanceState(Bundle out){out.putInt(STATE_STEP,step);super.onSaveInstanceState(out);}
    @Override protected void onResume(){super.onResume();resumed=true;PairingOverlay.stop();if(SetupReadiness.hasCompletedSetup(this)&&OnDeviceBridge.isPaired(this))BridgeActivationService.clearPairingNotification(this);if(OverlayService.current!=null)OverlayService.current.recoverHiddenDashboard();BottomHint.cancel();refreshStatus();main.removeCallbacks(poll);main.postDelayed(poll,2500);}
    @Override protected void onPause(){resumed=false;main.removeCallbacks(poll);if(wizard!=null)wizard.stopCapture();stopShortcutCapture();SetupShortcutCapture.stopFor(this);super.onPause();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==REQUEST_RESTRICTED_HINT){postRestrictedHint();openAppInfo();return;}if(requestCode==REQUEST_NOTIFICATIONS){feedback=grantResults.length>0&&grantResults[0]==android.content.pm.PackageManager.PERMISSION_GRANTED?"Notifications are enabled for pairing fallback.":"Allow notifications before pairing.";refreshStatus();}}

    private void refreshStatus(){
        if(requestPending||opened)return;requestPending=true;
        SetupReadiness.refresh(getApplicationContext(),fresh->{
            requestPending=false;if(isFinishing()||isDestroyed())return;status=fresh;if(!resumed)return;
            if(status.paired&&status.liveHelperReady)feedback="";
            if(status.canShowDashboard()&&(!forced||status.recoveryMode())){
                openDashboard(forced&&status.recoveryMode());return;
            }
            if(!stepInitialized){
                // Welcome → permissions → pairing → accessibility (switched on by the helper) → the rest.
                boolean permissionsDone=status.overlayAllowed&&status.notificationsPermissionGranted;
                boolean connected=status.paired&&status.liveHelperReady&&status.usbDebuggingEnabled;
                boolean firstRun=!status.paired&&!status.overlayAllowed&&!getPreferences(MODE_PRIVATE).getBoolean("welcomeSeen",false);
                if(firstRun&&!forced)step=SetupWizardView.WELCOME;
                else if(!permissionsDone)step=SetupWizardView.PERMISSIONS;
                else if(!connected)step=SetupWizardView.PAIRING;
                else if(!status.accessibilityBound)step=SetupWizardView.RESTRICTED;
                else step=SetupWizardView.SHORTCUT;
                if(step==SetupWizardView.SHORTCUT)defaultShortcut();
                stepInitialized=true;
            }
            render();
        });
    }
    private void render(){if(wizard!=null){wizard.setPosition(position(step));wizard.render(status,step,feedback,operationBusy);}}
    /**
     * With a second screen, pairing comes before accessibility: the keypad gets the bottom screen
     * to itself and the helper then switches accessibility on. With one screen, accessibility comes
     * first so the keypad can float over Android Settings, as before.
     */
    /**
     * Pairing always comes before accessibility: once paired, one tap lets the helper switch
     * accessibility on, so Android's restricted-settings lock never comes up.
     */
    private int[] stepOrder(){
        return new int[]{SetupWizardView.WELCOME,SetupWizardView.PERMISSIONS,SetupWizardView.PAIRING,SetupWizardView.RESTRICTED,SetupWizardView.SHORTCUT,SetupWizardView.EQUALIZER,SetupWizardView.LOOK,SetupWizardView.PROFILE};
    }
    private int position(int logical){int[] order=stepOrder();for(int i=0;i<order.length;i++)if(order[i]==logical)return i;return 0;}
    /**
     * A mirrored screen (the Dual Screen Add-on without desktop mode) only copies this one, so it
     * can't hold Settings while the keypad sits here: treat the device as one screen then.
     */
    private boolean canHostApps(Display display){
        if(Build.VERSION.SDK_INT<29)return true;
        try{
            Intent settings=new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            android.app.ActivityManager am=getSystemService(android.app.ActivityManager.class);return am==null?DesktopMode.enabled(this):am.isActivityStartAllowedOnDisplay(this,display.getDisplayId(),settings);
        }catch(RuntimeException unknown){return DesktopMode.enabled(this);}
    }
    private Display secondScreen(){
        try{
            DisplayManager manager=getSystemService(DisplayManager.class);
            // Any real, switched-on screen besides the main one (not only "presentation" displays).
            if(manager!=null)for(Display display:manager.getDisplays())
                if(display.getDisplayId()!=Display.DEFAULT_DISPLAY&&display.getState()==Display.STATE_ON&&(display.getFlags()&Display.FLAG_PRIVATE)==0&&canHostApps(display))return display;
        }catch(Exception ignored){}
        return null;
    }
    /** The wizard takes the new theme's colours: rebuild it in place on the same step. */
    private void rebuildWizard(){int scrolled=0;if(wizard!=null){wizard.stopCapture();scrolled=wizard.scrollPosition();}wizard=new SetupWizardView(this,new WizardActions());wizard.restoreScroll(scrolled);setContentView(wizard);render();}
    private boolean accessGrantTried;
    /** Pairing done: the helper switches PocketTweak's accessibility service on (no restricted-settings menu). */
    private void grantAccessWithHelper(){
        if(operationBusy)return;
        operationBusy=true;feedback="";render();
        android.content.Context app=getApplicationContext();
        new Thread(()->{
            boolean on=false;
            try{org.json.JSONObject reply=new BridgeClient(app).request("grant_access",null);on=reply!=null&&reply.optBoolean("accessibility");}catch(Exception ignored){}
            final boolean done=on;
            try{Thread.sleep(done?900:0);}catch(InterruptedException ignored){}
            runOnUiThread(()->{
                operationBusy=false;
                feedback=done?"":"Pocket_Tweak couldn't switch it on automatically. Use Turn it on by hand below.";
                if(isFinishing()||isDestroyed())return;
                refreshStatus();render();
            });
        },"pockettweak-grant-access").start();
    }
    /** THUMBR (right stick click) is the default shortcut: rarely used by games or emulator hotkeys. */
    private void defaultShortcut(){
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);
        if(!ShortcutMatcher.normalize(ui.getString("shortcuts","")).isEmpty()||ui.getBoolean("defaultShortcutOffered",false))return;
        ui.edit().putBoolean("defaultShortcutOffered",true).apply();
        saveShortcut(Integer.toString(android.view.KeyEvent.KEYCODE_BUTTON_THUMBR));
        feedback="THUMBR (press the right stick) is set as your shortcut. Record a different one if you prefer.";
    }
    boolean isSetupRecordingForeground(){return resumed&&hasWindowFocus()&&!isFinishing()&&!isDestroyed();}
    private void stopShortcutCapture(){if(shortcutCapture!=null){shortcutCapture.stop();shortcutCapture=null;}}
    private void saveShortcut(String chord){
        String normalized=ShortcutMatcher.normalize(chord);if(normalized.isEmpty()){feedback="Choose a supported button combination and try again.";render();return;}
        android.content.SharedPreferences ui=getSharedPreferences("ui",MODE_PRIVATE);String existing=ShortcutMatcher.normalize(ui.getString("shortcuts",""));
        int[] keys=java.util.Arrays.stream(normalized.split(",")).mapToInt(Integer::parseInt).toArray();
        if(!ShortcutMatcher.canAdd(existing,keys)){feedback="That overlaps a saved shortcut. Choose a different button combination.";render();return;}
        ui.edit().putString("shortcuts",existing.isEmpty()?normalized:existing+";"+normalized).apply();
        if(DeckAccessibilityService.connected!=null)DeckAccessibilityService.connected.reloadShortcuts();
        feedback="Shortcut saved.";refreshStatus();
    }
    private void openDashboard(){openDashboard(false);}
    private void openDashboard(boolean openConnection){if(opened)return;opened=true;String action=getIntent().getBooleanExtra("tile_toggle",false)?OverlayService.TOGGLE:OverlayService.SHOW;Intent service=new Intent(this,OverlayService.class).setAction(action).putExtra("open_connection",openConnection);startForegroundService(service);finish();}
    private boolean developerOptionsEnabled(){
        try{return Settings.Global.getInt(getContentResolver(),Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,0)==1;}
        catch(Exception ignored){return false;}
    }
    private void openAboutDevice(){
        try{startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));}
        catch(Exception error){feedback="Open Android Settings → About phone/device → tap Build number seven times, then return here.";render();}
    }
    private void openDeveloperOptions(){
        if(!developerOptionsEnabled()){openAboutDevice();return;}
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
        catch(ActivityNotFoundException error){feedback="Open Android Settings → Developer options → Wireless debugging.";render();}
    }
    private void openNotificationSettings(){
        Intent intent=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
        try{startActivity(intent);}catch(Exception error){feedback="Open Android Settings → Apps → Pocket_Tweak → Notifications.";render();}
    }
    private void openAccessibilitySettings(){
        android.content.ComponentName service=new android.content.ComponentName(this,DeckAccessibilityService.class);
        Intent details=new Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME,service);
        try{
            // AOSP exposes this per-service page only to privileged callers. Try it when
            // the platform permits it, but always retain the public, supported fallback.
            if(details.resolveActivity(getPackageManager())!=null){startActivity(details);return;}
        }catch(Exception ignored){}
        try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}
        catch(Exception error){feedback="Open Android Settings → Accessibility → Downloaded apps → Pocket_Tweak, then turn on the service.";render();}
    }
    private static final int REQUEST_RESTRICTED_HINT=0x51a;
    /** Restricted-settings step: a notification keeps the steps on screen while App info is open. */
    private void openRestrictedAppInfo(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED
                &&!getPreferences(MODE_PRIVATE).getBoolean("notificationPermissionRequested",false)){
            getPreferences(MODE_PRIVATE).edit().putBoolean("notificationPermissionRequested",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},REQUEST_RESTRICTED_HINT);return;
        }
        postRestrictedHint();openAppInfo();
    }
    private void postRestrictedHint(){
        SetupHints.restricted(this);
        android.widget.Toast.makeText(this,"⋮ → Allow restricted settings, then Back once",android.widget.Toast.LENGTH_LONG).show();
    }
    private void openAppInfo(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
        catch(Exception error){feedback="Open Android Settings → Apps → Pocket_Tweak → App info.";render();}
    }
    private void requestNotificationPermission(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            if(getPreferences(MODE_PRIVATE).getBoolean("notificationPermissionRequested",false)){openNotificationSettings();return;}
            getPreferences(MODE_PRIVATE).edit().putBoolean("notificationPermissionRequested",true).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},REQUEST_NOTIFICATIONS);
        }else openNotificationSettings();
    }
    private void startPairingFlow(boolean rePair){
        if(status==null){refreshStatus();return;}
        if(!rePair&&!status.paired&&!status.notificationsPermissionGranted){
            feedback="Allow notifications before pairing.";render();requestNotificationPermission();return;
        }
        if(!developerOptionsEnabled()){
            feedback="First enable Developer options: open About phone/device and tap Build number seven times. Then return here to pair.";render();openAboutDevice();return;
        }
        boolean allowed=rePair?status.canPairAgain():status.canStartPairing();
        if(!allowed){feedback="This device already has a saved pairing. Use Reconnect or choose the recovery option for a new code.";render();return;}
        boolean notificationReady=BridgeActivationService.preparePairing(MainActivity.this);
        if(secondScreen()!=null){
            // Two screens: Wireless debugging on the top screen, the keypad on this one.
            openPairingSettings();
            try{
                ActivityOptions options=ActivityOptions.makeBasic();options.setLaunchDisplayId(Display.DEFAULT_DISPLAY);
                startActivity(new Intent(this,PairingKeypadActivity.class),options.toBundle());
                feedback="Wireless debugging is open on the top screen. Tap Pair device with pairing code there and type the code on the keypad.";render();return;
            }catch(Exception keypadFailed){/* fall through to the overlay keypad */}
        }
        // One screen: as soon as the pairing code is on screen, PocketTweak's keypad notification
        // pops up (and a floating keypad too, where PocketTweak may draw over other apps).
        DeckAccessibilityService service=DeckAccessibilityService.connected;
        if(service==null||!status.accessibilityBound||!service.showPairingPanel()){
            PairingOverlay.watch(this);
            if(notificationReady){feedback="Developer options opens next: tap Wireless debugging, turn it on, then tap Pair device with pairing code. Pocket_Tweak's keypad pops up as soon as the code shows: swipe down on it and type the six digits.";render();openPairingSettings();return;}
            feedback="Allow Pocket_Tweak's notifications so its pairing keypad can appear, then try again.";render();return;
        }
        feedback=notificationReady
            ?"A keypad is open on the main screen. In Wireless debugging, choose Pair device with pairing code; the notification is an alternate reply path."
            :"A keypad is open on the main screen. In Wireless debugging, choose Pair device with pairing code.";
        render();main.postDelayed(this::openPairingSettings,300);
    }
    private void openPairingSettings(){
        // Settings scrolls to and highlights Wireless debugging when asked for it by key.
        Intent intent=new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(":settings:fragment_args_key","toggle_adb_wireless");
        Display target=secondScreen();
        BottomHint.show(this,(target!=null?"On the top screen: ":"")+"scroll to Wireless debugging, turn it on, then tap “Pair device with pairing code”",3);
        try{
            if(target!=null&&Build.VERSION.SDK_INT>=26){
                ActivityOptions options=ActivityOptions.makeBasic();options.setLaunchDisplayId(target.getDisplayId());
                startActivity(intent,options.toBundle());
            }else startActivity(intent);
        }catch(Exception first){
            try{startActivity(intent);}catch(Exception error){feedback="Open Android Settings → Developer options → Wireless debugging. The keypad remains open.";render();}
        }
    }

    private final class WizardActions implements SetupWizardView.Actions {
        @Override public void overlayPermission(){try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception error){feedback="Allow Pocket_Tweak to display over other apps in Android Settings.";render();}}
        @Override public void accessibilitySettings(){openAccessibilitySettings();}
        @Override public void notificationPermission(){requestNotificationPermission();}
        @Override public void notificationSettings(){openNotificationSettings();}
        @Override public void pairThisDevice(){
            if(status==null){refreshStatus();return;}
            if(status.paired){BridgeActivationService.connect(MainActivity.this);feedback="Reconnecting to this device’s saved pairing…";render();return;}
            startPairingFlow(false);
        }
        @Override public void pairAgain(){startPairingFlow(true);}
        @Override public void reconnect(){BridgeActivationService.connect(MainActivity.this);feedback="Checking the saved pairing and system-controls helper…";render();}
        @Override public void developerOptions(){openDeveloperOptions();}
        @Override public void aboutDevice(){openAboutDevice();}
        @Override public void appInfo(){openRestrictedAppInfo();}
        @Override public void beginShortcutCapture(SetupShortcutCapture.Listener listener){
            stopShortcutCapture();shortcutCapture=new SetupShortcutCapture(MainActivity.this,listener);
            if(!shortcutCapture.start()){shortcutCapture=null;listener.onError("Button recording needs the live system-controls helper. Reconnect and try again.");}
        }
        @Override public void endShortcutCapture(){stopShortcutCapture();}
        @Override public String savedShortcuts(){return ShortcutMatcher.normalize(getSharedPreferences("ui",MODE_PRIVATE).getString("shortcuts",""));}
        @Override public void saveShortcut(String chord){MainActivity.this.saveShortcut(chord);}
        @Override public void refresh(){feedback="Checking permissions and system controls…";render();refreshStatus();}
        @Override public void next(){if(wizard!=null)wizard.stopCapture();if(step==SetupWizardView.WELCOME)getPreferences(MODE_PRIVATE).edit().putBoolean("welcomeSeen",true).apply();
            int[] order=stepOrder();step=order[Math.min(order.length-1,position(step)+1)];feedback="";if(step==SetupWizardView.SHORTCUT)defaultShortcut();render();
            // Arriving at the accessibility step already paired: let the helper switch it on straight away.
            if(step==SetupWizardView.RESTRICTED&&!accessGrantTried&&status!=null&&status.liveHelperReady&&!status.accessibilityEnabled&&!status.accessibilityBound){accessGrantTried=true;grantAccessWithHelper();}}
        @Override public void grantAccess(){accessGrantTried=true;grantAccessWithHelper();}
        @Override public void openJamesDsp(){
            String pkg=JamesDspInstaller.installed(MainActivity.this);
            android.content.Intent launch=pkg==null?null:getPackageManager().getLaunchIntentForPackage(pkg);
            if(launch==null){feedback="PocketJDSP isn't installed yet.";render();return;}
            SetupHints.equalizer(MainActivity.this);
            try{startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));}catch(Exception failed){feedback="PocketJDSP couldn't be opened.";render();}
        }
        @Override public void installJamesDsp(){JamesDspInstaller.install(MainActivity.this,(message,done)->{feedback=message;render();});}
        @Override public void skipJamesDsp(){JamesDspInstaller.setSkipped(MainActivity.this,true);next();}
        @Override public void lookChosen(String themeId,boolean transparent,boolean horizontal){
            ThemeStore.select(MainActivity.this,themeId);
            ThemePalette theme=ThemeStore.find(MainActivity.this,themeId);
            if(theme!=null&&!ThemePalette.glassFamily(theme.style))ThemeStore.setTransparent(MainActivity.this,themeId,transparent);
            ProfileStore profiles=new ProfileStore(MainActivity.this);profiles.style("handheld",horizontal,profiles.compact("handheld"));
            ThemeStore.applySaved(MainActivity.this);
            if(OverlayService.current!=null)OverlayService.current.lookChanged();
            rebuildWizard();
        }
        @Override public void presetChosen(String preset){DashboardPresets.apply(MainActivity.this,preset);}
        @Override public boolean horizontalSliders(){return new ProfileStore(MainActivity.this).horizontal("handheld");}
        @Override public void back(){int at=position(step);if(at>0){if(wizard!=null)wizard.stopCapture();step=stepOrder()[at-1];feedback="";render();}}
        @Override public void finish(){
            if(requestPending||operationBusy)return;
            if(status==null||!status.canFinish()){feedback="Finish is available after all live system checks pass.";render();return;}
            operationBusy=true;feedback="Confirming the live helper and permissions…";render();requestPending=true;
            SetupReadiness.refresh(getApplicationContext(),fresh->{requestPending=false;operationBusy=false;if(isFinishing()||isDestroyed()||!resumed)return;status=fresh;
                if(!status.canFinish()||!SetupReadiness.complete(MainActivity.this,status)){feedback="A permission or system check changed. Review the checks and try again.";render();return;}
                openDashboard();
            });
        }
    }
}
