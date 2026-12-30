package dev.nova.deck.bridge;
import dev.nova.deck.*;
import android.view.KeyEvent;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Read-only internal-controller listener, independent of game/emulator event consumption. Reads the
 * device itself: the getevent tool spins at 100% of a core for ever once its device is taken away.
 */
final class GamepadMonitor {
    private final ShellDevice device;private final String token;
    private volatile boolean running=true,recording,available;
    private ShortcutMatcher matcher=new ShortcutMatcher("");
    private final Map<Integer,Integer> layout=new HashMap<>();
    GamepadMonitor(ShellDevice device,String token){this.device=device;this.token=token;Thread thread=new Thread(this::listen,"nova-gamepad");thread.setDaemon(true);thread.start();}
    synchronized void configure(String keys,String controls){matcher=new ShortcutMatcher(keys,controls);}
    void record(boolean value){synchronized(this){if(recording!=value)matcher.reset();recording=value;}}
    boolean available(){return available;}
    private void listen(){
        try{
            for(String line:Files.readAllLines(Paths.get("/system/usr/keylayout/Generic.kl"))){String[] parts=line.trim().split("\\s+");if(parts.length>=3&&parts[0].equals("key"))try{int scan=Integer.parseInt(parts[1]),key=KeyEvent.keyCodeFromString("KEYCODE_"+parts[2]);if(key>0)layout.put(scan,key);}catch(NumberFormatException ignored){}}
        }catch(IOException unreadable){android.util.Log.w("NovaDeckBridge","Internal gamepad listener unavailable: "+unreadable.getClass().getSimpleName());return;}
        // The firmware takes the controller away and brings it back, for example with another button layout.
        boolean seen=false;
        while(running){
            Path controller=controller();
            if(controller!=null)try(FileInputStream input=new FileInputStream("/dev/input/"+controller.getFileName())){
                available=true;byte[] block=new byte[EVENT*64];
                for(int n;running&&(n=input.read(block))>0;)for(int at=0;at+EVENT<=n;at+=EVENT)pressed(key(block,at,EVENT,layout));
            }catch(IOException gone){/* taken away: look for it again */}
            available=false;synchronized(this){matcher.reset();}
            // It is back within a few seconds. A device that never had one is asked less often.
            seen|=controller!=null;try{Thread.sleep(seen?1000:15000);}catch(InterruptedException stopped){return;}
        }
    }
    private static Path controller(){
        try(DirectoryStream<Path> paths=Files.newDirectoryStream(Paths.get("/sys/class/input"),"event*")){for(Path path:paths)try{if(new String(Files.readAllBytes(path.resolve("device/name")),StandardCharsets.UTF_8).trim().equals("Retroid Pocket Controller"))return path;}catch(IOException ignored){}}catch(IOException none){}
        return null;
    }
    /** The kernel's input_event: a time of two longs, then type, code and value. */
    private static final int EVENT=android.os.Process.is64Bit()?24:16;
    static ControllerKeyParser.Key key(byte[] block,int at,int size,Map<Integer,Integer> layout){
        java.nio.ByteBuffer event=java.nio.ByteBuffer.wrap(block,at,size).order(java.nio.ByteOrder.LITTLE_ENDIAN);event.position(at+size-8);
        int type=event.getShort()&0xffff,scan=event.getShort()&0xffff,value=event.getInt();
        return ControllerKeyParser.parse(Integer.toHexString(type)+" "+Integer.toHexString(scan)+" "+Integer.toHexString(value),layout);
    }
    private void pressed(ControllerKeyParser.Key key){
        if(key==null||key.code==KeyEvent.KEYCODE_HOME||key.code==KeyEvent.KEYCODE_POWER)return;
        boolean capture;ShortcutMatcher.Result matched=null;
        synchronized(this){capture=recording;if(capture)matcher.reset();else matched=matcher.event(key.code,key.down,key.repeat);}
        if(capture)device.sendGamepad(token,key.code,key.down?KeyEvent.ACTION_DOWN:KeyEvent.ACTION_UP,false);
        else if(matched.action!=null)device.sendShortcut(token,key.code,matched.action);
    }
    void close(){running=false;}
}
