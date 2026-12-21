package dev.nova.deck.bridge;

import android.os.IBinder;
import dev.nova.deck.ControlLogic;
import org.json.*;
import java.util.*;

/** Per-player multipliers for foreground apps, never a substitute master-volume control. */
final class ShellAudio {
    private Object audio,packages;
    private Class<?> audioInterface,packageInterface;
    private final Map<Integer,Object> controlled=new HashMap<>();
    private final Map<Integer,Integer> applied=new HashMap<>();
    private final Map<String,Integer> uids=new HashMap<>();
    private int mainGain=100,upperGain=100;
    // Fade multipliers for game mute (1 = normal, 0 = silent) and per-app mixer gains by UID.
    private float mainDuck=1f,upperDuck=1f;
    private final Map<Integer,Integer> uidGains=new HashMap<>();
    private final Set<Integer> activeUids=new LinkedHashSet<>();
    private String unavailable="Audio controls are not connected";
    private final boolean apiAvailable;
    private final AudioStatusRecovery recovery;
    ShellAudio(){
        boolean available;
        try{
            Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"audio");
            audioInterface=Class.forName("android.media.IAudioService");
            audio=Class.forName("android.media.IAudioService$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
            packages=Class.forName("android.app.AppGlobals").getMethod("getPackageManager").invoke(null);
            packageInterface=Class.forName("android.content.pm.IPackageManager");
            available=((Number)packageInterface.getMethod("checkUidPermission",String.class,int.class).invoke(packages,"android.permission.MODIFY_AUDIO_ROUTING",2000)).intValue()==0;
            if(!available)unavailable="This firmware does not expose app-audio control";
        }catch(Exception failure){unavailable="App-audio API is unavailable on this firmware";available=false;}
        apiAvailable=available;
        recovery=new AudioStatusRecovery(apiAvailable);
    }
    synchronized void gains(int main,int upper){mainGain=main;upperGain=upper;}
    synchronized void duck(float main,float upper){mainDuck=Math.max(0f,Math.min(1f,main));upperDuck=Math.max(0f,Math.min(1f,upper));}
    synchronized float mainDuck(){return mainDuck;}
    synchronized float upperDuck(){return upperDuck;}
    /** Experimental mixer: a gain for one app (by UID); 100 removes the override. */
    synchronized void uidGain(int uid,int percent){int value=Math.max(0,Math.min(100,percent));if(value==100)uidGains.remove(uid);else uidGains.put(uid,value);}
    /** Apps that played audio recently, with their mixer gain and package names. */
    synchronized JSONArray mixer()throws JSONException{
        JSONArray apps=new JSONArray();Set<Integer> uids=new LinkedHashSet<>(activeUids);uids.addAll(uidGains.keySet());
        for(int uid:uids){
            String[] names=null;try{names=(String[])packageInterface.getMethod("getPackagesForUid",int.class).invoke(packages,uid);}catch(Exception ignored){}
            JSONArray list=new JSONArray();if(names!=null)for(String name:names)list.put(name);
            apps.put(new JSONObject().put("uid",uid).put("packages",list).put("gain",uidGains.containsKey(uid)?uidGains.get(uid):100).put("playing",activeUids.contains(uid)));
        }
        return apps;
    }
    synchronized boolean needsRefresh(){return mainGain!=100||upperGain!=100||!controlled.isEmpty()||mainDuck<1f||upperDuck<1f||!uidGains.isEmpty();}
    private int uid(String pkg){
        if(pkg==null||pkg.isEmpty())return -1;
        Integer old=uids.get(pkg);if(old!=null)return old;
        try{int uid=((Number)packageInterface.getMethod("getPackageUid",String.class,long.class,int.class).invoke(packages,pkg,0L,0)).intValue();if(uid>=0)uids.put(pkg,uid);return uid;}catch(Exception failure){return -1;}
    }
    synchronized JSONObject status(List<ControlLogic.Task> tasks,int external)throws Exception{
        ControlLogic.Task main=ControlLogic.foreground(tasks,0),upper=ControlLogic.foreground(tasks,external);
        int mainUid=uid(main==null?"":main.pkg),upperUid=uid(upper==null?"":upper.pkg);
        boolean shared=mainUid>=0&&mainUid==upperUid,mainActive=false,upperActive=false;
        boolean queryHealthy=true;
        if(apiAvailable){
            try{
                List<?> players=(List<?>)audioInterface.getMethod("getActivePlaybackConfigurations").invoke(audio);
                Set<Integer> seen=new HashSet<>();activeUids.clear();
                for(Object player:players){
                    int id=-1;
                    try{
                        Class<?> type=player.getClass();int playerUid=((Number)type.getMethod("getClientUid").invoke(player)).intValue();
                        id=((Number)type.getMethod("getPlayerInterfaceId").invoke(player)).intValue();
                        Object proxy=type.getMethod("getPlayerProxy").invoke(player);if(proxy==null||playerUid<0)continue;
                        seen.add(id);if(playerUid>=10000)activeUids.add(playerUid);
                        int base=playerUid==mainUid?mainGain:playerUid==upperUid&&!shared?upperGain:100;
                        float duck=shared&&playerUid==mainUid?Math.min(mainDuck,upperDuck):playerUid==mainUid?mainDuck:playerUid==upperUid?upperDuck:1f;
                        int desired=Math.round(base*duck*(uidGains.containsKey(playerUid)?uidGains.get(playerUid):100)/100f);
                        if(playerUid==mainUid)mainActive=true;if(playerUid==upperUid)upperActive=true;
                        if(desired!=100||controlled.containsKey(id)){
                            if(!Objects.equals(applied.get(id),desired))proxy.getClass().getMethod("setVolume",float.class).invoke(proxy,desired/100f);
                            if(desired==100){controlled.remove(id);applied.remove(id);}else{controlled.put(id,proxy);applied.put(id,desired);}
                        }
                    }catch(Exception stalePlayer){
                        // A player can disappear between enumeration and proxy call. Retire only that player.
                        Object old=controlled.remove(id);applied.remove(id);
                        if(old!=null)try{old.getClass().getMethod("setVolume",float.class).invoke(old,1f);}catch(Exception ignored){}
                    }
                }
                controlled.keySet().retainAll(seen);applied.keySet().retainAll(seen);
            }catch(Exception failure){unavailable="App-audio player information is temporarily unavailable";queryHealthy=false;}
        }
        recovery.recordQuery(queryHealthy);
        boolean supported=recovery.available();
        return new JSONObject().put("supported",supported).put("mainAvailable",supported&&mainUid>=0)
            .put("upperAvailable",supported&&upperUid>=0&&!shared).put("mainGain",mainGain).put("upperGain",upperGain)
            .put("mainReason",!supported?unavailable:mainUid<0?"Open an app on the main screen":mainActive?"App audio":"Applies when this app plays audio")
            .put("upperReason",!supported?unavailable:shared?"One app shares a single audio stream":upperUid<0?"Open an app on the upper screen":upperActive?"App audio":"Applies when this app plays audio");
    }
    synchronized void reset(){for(Object proxy:controlled.values())try{proxy.getClass().getMethod("setVolume",float.class).invoke(proxy,1f);}catch(Exception ignored){}controlled.clear();applied.clear();mainDuck=1f;upperDuck=1f;}
}
