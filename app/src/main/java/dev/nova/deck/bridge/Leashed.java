package dev.nova.deck.bridge;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A command that never outlives the helper. A small shell holds it and waits on a pipe from us:
 * when we close it, or die in any way at all, the pipe ends and the command is stopped. A
 * getevent left behind by a killed helper can otherwise run, or even spin, for days.
 */
final class Leashed {
    /** The shell lets go of the output, so reading still ends when the command itself does. */
    static final String SCRIPT="\"$@\" </dev/null & p=$!; exec >/dev/null 2>&1; read x; kill $p";

    private Leashed(){}

    static Process start(String... command)throws IOException{
        List<String> all=new ArrayList<>(Arrays.asList("sh","-c",SCRIPT,"sh"));all.addAll(Arrays.asList(command));
        return new ProcessBuilder(all).redirectErrorStream(true).start();
    }

    /** Not destroy(): that would only stop the shell and leave the command alone in the world. */
    static void stop(Process process){
        if(process!=null)try{process.getOutputStream().close();}catch(IOException alreadyGone){}
    }

    /** Listeners an older version left behind: ours by their exact arguments, and without a parent. */
    static void sweep(){
        try{new ProcessBuilder("pkill","-P","1","-f","^getevent -(t /dev/input/event[0-9]+|l -q)$").start().waitFor();}
        catch(IOException missing){}catch(InterruptedException stopped){Thread.currentThread().interrupt();}
    }
}
