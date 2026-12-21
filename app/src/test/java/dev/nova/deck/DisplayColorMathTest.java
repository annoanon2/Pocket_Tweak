package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class DisplayColorMathTest {
    @Test public void neutralSettingsGiveTheIdentityMatrix(){
        float[] m=DisplayColorMath.matrix(100,100,100,100,100);
        float[] identity={1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
        assertArrayEquals(identity,m,1e-6f);
        assertTrue(DisplayColorMath.isIdentity(100,100,100,100,100));
    }
    @Test public void contrastPivotsAroundMidGreyAndWhiteBalanceScalesChannels(){
        float[] m=DisplayColorMath.matrix(100,120,100,90,80);
        // Mid grey (0.5) stays 0.5 on the red channel at 120% contrast.
        assertEquals(.5f,.5f*m[0]+m[12],1e-5f);
        assertEquals(.9f*1.2f,m[5],1e-5f);
        assertEquals(.8f*1.2f,m[10],1e-5f);
        assertEquals(1f,m[15],0f);
    }
    @Test public void valuesAreClampedAndFormattedForTheShell(){
        assertEquals("1.30",DisplayColorMath.saturationArgument(130));
        assertEquals("2.00",DisplayColorMath.saturationArgument(500));
        String[] args=DisplayColorMath.matrixCallArguments(DisplayColorMath.matrix(100,100,100,100,100));
        assertEquals(34,args.length);assertEquals("i32",args[0]);assertEquals("f",args[2]);assertEquals("1.00000",args[3]);
        assertEquals(1.5f*1f,DisplayColorMath.matrix(400,100,100,100,100)[0],1e-6f);
    }
    @Test public void rootCommandIsShort(){
        assertEquals("1",DisplayColorMath.compact(1f));
        assertEquals("0",DisplayColorMath.compact(0f));
        assertEquals("0.95",DisplayColorMath.compact(.95f));
        String command=DisplayColorMath.matrixCommand(DisplayColorMath.matrix(90,110,100,95,80));
        assertTrue(command.startsWith("service call SurfaceFlinger 1015 i32 1 f "));
        assertTrue(command.length()<200);
    }
}
