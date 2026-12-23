package dev.nova.deck;

/** Produces only the fixed command that starts this APK's restricted bridge. */
final class BridgeBootstrapCommand {
    private BridgeBootstrapCommand(){}
    static String build(String apkPath,int appUid,String token){
        if(apkPath==null||!apkPath.startsWith("/data/app/")||appUid<10000||token==null||!token.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid DuoDash bootstrap inputs");
        // Own process name, so it can't be mixed up with helpers of other apps built from DuoDash.
        // Older Pocket_Tweak helpers ran as nova_deck: stop those too.
        return "for p in $(pidof pockettweak_helper nova_deck 2>/dev/null); do kill \"$p\" 2>/dev/null; done; "
            // setsid moves the helper into its own session so it survives adbd closing the
            // setup connection (some Android builds kill the whole shell process group).
            // Falls back to plain nohup when the device has no setsid.
            +"S=$(command -v setsid 2>/dev/null); "
            +"CLASSPATH="+quote(apkPath)+" $S nohup app_process /system/bin --nice-name=pockettweak_helper dev.nova.deck.bridge.BridgeMain "
            +appUid+" "+quote(token)+" >/data/local/tmp/nova-deck-bridge.log 2>&1 </dev/null & sleep 1; pidof pockettweak_helper";
    }
    static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
}
