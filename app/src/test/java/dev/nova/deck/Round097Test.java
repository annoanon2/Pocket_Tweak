package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class Round097Test {
    @Test
    public void onsetFlashesOnKicksAndStaysDarkOnSteadySound() {
        AudioBands.Onset steady = new AudioBands.Onset();
        float value = 1;
        for (int i = 0; i < 200; i++)
            value = steady.update(-20f, 25f);
        assertTrue(value < .02f);

        // 120 BPM: a kick 12 dB above the rest every 500 ms, sampled every 25 ms.
        AudioBands.Onset kicks = new AudioBands.Onset();
        float atKick = 0, beforeNext = 1;
        for (int i = 0; i < 400; i++) {
            boolean kick = i % 20 < 2;
            float v = kicks.update(kick ? -10f : -22f, 25f);
            if (i > 100 && i % 20 == 1)
                atKick = Math.max(atKick, v);
            if (i > 100 && i % 20 == 18)
                beforeNext = Math.min(beforeNext, v);
        }
        assertTrue("each kick is a strong flash", atKick > .8f);
        assertTrue("and it's dark again before the next", beforeNext < .1f);
    }
}
