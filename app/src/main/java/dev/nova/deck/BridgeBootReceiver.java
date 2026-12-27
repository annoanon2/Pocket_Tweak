package dev.nova.deck;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Best-effort reconnect for completed installations with a saved paired identity. */
public final class BridgeBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        String action=intent==null?"":intent.getAction();
        if(!Intent.ACTION_BOOT_COMPLETED.equals(action)&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))return;
        SetupReadiness.Status readiness=SetupReadiness.inspect(context,false);
        if(readiness.canReconnectInBackground())BridgeActivationService.connectAfterBoot(context);
        // LEDs, charging and colour must come back after a restart too, also when no dashboard will be opened.
        if(readiness.isCompleted()&&(!readiness.canReconnectInBackground()||!readiness.usesDashboard()))try{context.startForegroundService(new Intent(context,OverlayService.class).setAction(OverlayService.RESUME));}catch(RuntimeException notNow){}
    }
}
