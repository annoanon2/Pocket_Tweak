package dev.nova.deck;

/** Where two screenshots go when they are saved as one image: external screen above the main one. */
final class ScreenshotCombinePolicy {
    private ScreenshotCombinePolicy(){}

    /** Returns {width, height, externalX, mainX, mainY}; narrower images are centred. */
    static int[] layout(int externalWidth,int externalHeight,int mainWidth,int mainHeight){
        if(externalWidth<=0||externalHeight<=0||mainWidth<=0||mainHeight<=0)throw new IllegalArgumentException("Empty screenshot");
        int width=Math.max(externalWidth,mainWidth);
        return new int[]{width,externalHeight+mainHeight,(width-externalWidth)/2,(width-mainWidth)/2,externalHeight};
    }
}
