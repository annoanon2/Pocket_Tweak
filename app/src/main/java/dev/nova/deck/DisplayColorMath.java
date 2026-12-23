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

    /**
     * Night light's tint for a colour temperature, the way Android's ColorDisplayService works it
     * out: each channel is a*t^2 + b*t + c from the device's nine coefficients. Null if the
     * coefficients are missing or unusable.
     */
    public static float[] nightTint(int kelvin,float[] coefficients){
        if(coefficients==null||coefficients.length<9)return null;
        float t=kelvin,square=t*t;float[] tint=new float[3];
        for(int i=0;i<3;i++){
            tint[i]=square*coefficients[i*3]+t*coefficients[i*3+1]+coefficients[i*3+2];
            if(Float.isNaN(tint[i])||tint[i]<=0f||tint[i]>1.5f)return null;
        }
        return tint;
    }

    /** The colour matrix followed by a per-channel tint (Night light on top of PocketTweak's colours). */
    public static float[] tinted(float[] m,float[] tint){
        if(tint==null)return m;
        float[] out=m.clone();
        // Column-major 4x4: element (row r, column c) is at c*4+r; scaling row r scales output channel r.
        for(int r=0;r<3;r++)for(int c=0;c<4;c++)out[c*4+r]*=tint[r];
        return out;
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
