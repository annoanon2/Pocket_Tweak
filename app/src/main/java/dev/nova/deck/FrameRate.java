package dev.nova.deck;
import java.util.*;

/** Android presentation cadence from SurfaceFlinger latency records, never panel Hz. */
public final class FrameRate {
    private FrameRate(){}
    /**
     * Total frames SurfaceFlinger has composed, from "service call SurfaceFlinger 1013"
     * ("Result: Parcel(0000a3c4    '....')"). Used when an app's own layer has no frame data.
     */
    public static Long parsePageFlipCount(String text){
        if(text==null)return null;int open=text.indexOf("Parcel(");if(open<0)return null;
        String rest=text.substring(open+7).trim();int end=0;while(end<rest.length()&&Character.digit(rest.charAt(end),16)>=0)end++;
        if(end==0||end>16)return null;try{return Long.parseLong(rest.substring(0,end),16);}catch(NumberFormatException e){return null;}
    }
    /** Frames per second between two page-flip counter samples; NaN when they cannot be compared. */
    public static float fromPageFlips(long previousCount,long previousNanos,long count,long nowNanos){
        if(previousCount<0||count<previousCount||nowNanos-previousNanos<250000000L||nowNanos-previousNanos>5000000000L)return Float.NaN;
        float fps=(count-previousCount)*1000000000f/(nowNanos-previousNanos);return fps<=500?fps:Float.NaN;
    }
    public static float fromLatency(String text,long nowNanos){
        TreeSet<Long> times=new TreeSet<>();String[] rows=text.split("\n");
        for(int i=1;i<rows.length;i++){String[] columns=rows[i].trim().split("\\s+");if(columns.length<3)continue;try{long time=Long.parseLong(columns[1]);if(time>0&&time<Long.MAX_VALUE&&time<=nowNanos+100000000L)times.add(time);}catch(NumberFormatException ignored){}}
        if(times.size()<3)return Float.NaN;
        long last=times.last();if(nowNanos-last>1500000000L)return 0f;
        SortedSet<Long> recent=times.tailSet(last-1000000000L);if(recent.size()<3)return Float.NaN;
        float fps=(recent.size()-1)*1000000000f/(last-recent.first());return fps>=0&&fps<=500?fps:Float.NaN;
    }
}
