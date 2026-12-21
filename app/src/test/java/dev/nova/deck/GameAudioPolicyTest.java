package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class GameAudioPolicyTest {
    @Test public void offLeavesEverythingAudible(){
        assertArrayEquals(new float[]{1,1},GameAudioPolicy.levels(false,true,false,true,"a","b"),0f);
    }
    @Test public void withoutKeepEveryForegroundAppIsMuted(){
        assertArrayEquals(new float[]{0,0},GameAudioPolicy.levels(true,false,false,false,"game","other"),0f);
    }
    @Test public void dualScreenGameKeepsPlayingWhenOnlyTheBottomIsCovered(){
        assertArrayEquals(new float[]{1,1},GameAudioPolicy.levels(true,true,false,false,"citra","citra"),0f);
    }
    @Test public void animationOnTheTopScreenCoversADualScreenGame(){
        assertArrayEquals(new float[]{0,0},GameAudioPolicy.levels(true,true,false,true,"citra","citra"),0f);
    }
    @Test public void gameOnTheOtherScreenKeepsPlaying(){
        assertArrayEquals(new float[]{0,1},GameAudioPolicy.levels(true,true,false,false,"launcher","game"),0f);
        assertArrayEquals(new float[]{1,0},GameAudioPolicy.levels(true,true,true,false,"game","launcher"),0f);
    }
}
