package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class ScreenshotCombinePolicyTest {
    @Test public void stacksExternalAboveMainAndCentresTheNarrowerOne(){
        assertArrayEquals(new int[]{1920,2160,0,0,1080},ScreenshotCombinePolicy.layout(1920,1080,1920,1080));
        assertArrayEquals(new int[]{1920,1824,0,120,1080},ScreenshotCombinePolicy.layout(1920,1080,1680,744));
        assertArrayEquals(new int[]{1920,1824,120,0,744},ScreenshotCombinePolicy.layout(1680,744,1920,1080));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsEmptyImages(){ScreenshotCombinePolicy.layout(0,1080,1920,1080);}
}
