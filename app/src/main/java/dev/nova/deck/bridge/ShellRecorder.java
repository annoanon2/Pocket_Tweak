package dev.nova.deck.bridge;
import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * User-started screen video only, into a fixed folder. Our own recorder films any screen or both;
 * Android's (handheld screen, three minutes) steps in when it can't start.
 */
final class ShellRecorder {
    /** Our own recorder (both screens) is finished with the rest of Pocket_Capture in a later version. */
    private static final boolean OWN=false;
    private java.lang.Process wrapper;private int pid;private String output="";private ScreenFilm film;private String note="";
    synchronized boolean active(){return film!=null&&film.running()||wrapper!=null&&wrapper.isAlive();}
    synchronized String note(){return note;}
    synchronized void start(List<ScreenFilm.Source> screens)throws Exception{
        if(active())return;Path folder=Paths.get("/sdcard/Movies/PocketTweak");Files.createDirectories(folder);output=folder.resolve("PocketTweak-"+System.currentTimeMillis()+".mp4").toString();
        if(OWN)try{
            film=new ScreenFilm(output,screens);film.start();note=screens.size()>1?"Both screens":"One screen";
            android.util.Log.i("NovaDeckBridge","Recording "+screens.size()+" screen(s) to "+output);return;
        }catch(Exception refused){
            android.util.Log.w("NovaDeckBridge","Own recorder unavailable, using Android's",refused);film=null;Files.deleteIfExists(Paths.get(output));
        }
        note="Android's recorder, up to 3 min";
        wrapper=new ProcessBuilder("sh","-c","screenrecord --time-limit 180 \"$1\" > /data/local/tmp/nova-deck-recording.log 2>&1 & child=$!; echo \"$child\"; wait \"$child\"","nova-record",output).redirectErrorStream(true).start();
        String value=new BufferedReader(new InputStreamReader(wrapper.getInputStream())).readLine();
        try{pid=Integer.parseInt(value);}catch(Exception invalid){wrapper.destroy();wrapper=null;throw new IOException("Android could not start recording");}
        if(wrapper.waitFor(250,TimeUnit.MILLISECONDS)){wrapper=null;throw new IOException("Android could not start recording");}
    }
    /** Returns the finished video, or "" when nothing was running. */
    synchronized String stop(){
        if(film!=null){
            ScreenFilm done=film;film=null;
            try{done.stop();}catch(Exception failure){android.util.Log.w("NovaDeckBridge","Recording end",failure);}
            android.util.Log.i("NovaDeckBridge","Recorded "+done.frames()+" frames");scan(output);return output;
        }
        if(wrapper==null||!wrapper.isAlive()){wrapper=null;return "";}
        try{java.lang.Process signal=new ProcessBuilder("kill","-2",Integer.toString(pid)).start();signal.waitFor(1,TimeUnit.SECONDS);if(!wrapper.waitFor(3,TimeUnit.SECONDS))wrapper.destroy();scan(output);
        }catch(Exception failure){wrapper.destroy();}finally{wrapper=null;}
        return output;
    }
    static void scan(String file){
        try{new ProcessBuilder("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+file).redirectOutput(new File("/dev/null")).redirectError(new File("/dev/null")).start();}catch(IOException ignored){}
    }
}
