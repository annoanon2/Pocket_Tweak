package dev.nova.deck;

import java.util.Locale;

/**
 * Screen colour adjustments as SurfaceFlinger takes them. Saturation goes through transaction
 * 1022 (the call OdinTools uses); brightness, contrast and white balance go through the 4x4
 * colour matrix of transaction 1015. Values are percentages; 100 everywhere means "unchanged".
 */
public final class DisplayColorMath {
    private DisplayColorMath(){}

    /** Column-major matrix: per-channel gain = white balance x contrast x brightness, plus the contrast offset. */
    public static float[] matrix(int brightness,int contrast,int red,int green,int blue){
        float b=clamp(brightness,50,150)/100f,c=clamp(contrast,50,150)/100f;
        float[] gains={clamp(red,50,100)/100f,clamp(green,50,100)/100f,clamp(blue,50,100)/100f};
        float offset=.5f*(1f-c)*b;
        float[] m=new float[16];
        for(int i=0;i<3;i++){m[i*4+i]=gains[i]*c*b;m[12+i]=offset*gains[i];}
        m[15]=1f;
        return m;
    }

    public static boolean isIdentity(int brightness,int contrast,int red,int green,int blue){
        return brightness==100&&contrast==100&&red==100&&green==100&&blue==100;
    }

    /** Arguments for "service call SurfaceFlinger 1015 ...", ready to append after the code. */
    public static String[] matrixCallArguments(float[] m){
        String[] args=new String[2+32];args[0]="i32";args[1]="1";
        for(int i=0;i<16;i++){args[2+i*2]="f";args[3+i*2]=String.format(Locale.ROOT,"%.5f",m[i]);}
        return args;
    }

    /**
     * The 1015 call as one short shell line for Retroid's PServer, which only takes short
     * commands: zeros and whole numbers are written without decimals.
     */
    public static String matrixCommand(float[] m){
        StringBuilder out=new StringBuilder("service call SurfaceFlinger 1015 i32 1");
        for(float value:m)out.append(" f ").append(compact(value));
        return out.toString();
    }

    static String compact(float value){
        String text=String.format(Locale.ROOT,"%.4f",value);
        text=text.replaceAll("0+$","");
        if(text.endsWith("."))text=text.substring(0,text.length()-1);
        return text.equals("-0")?"0":text;
    }

    public static String saturationArgument(int saturation){
        return String.format(Locale.ROOT,"%.2f",clamp(saturation,0,200)/100f);
    }

    static int clamp(int value,int min,int max){return Math.max(min,Math.min(max,value));}
}
