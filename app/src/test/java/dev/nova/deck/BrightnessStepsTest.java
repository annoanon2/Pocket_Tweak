package dev.nova.deck;

import static org.junit.Assert.*;
import org.junit.Test;

public class BrightnessStepsTest {
    @Test public void stepsGetFinerInTheDark() {
        float[] down = {11, 6, 5, 4, 3, 2, 1.5f, 1, 1};
        float now = 16;
        for (float want : down) { now = BrightnessSteps.next(now, -1, 5); assertEquals(want, now, .001f); }
        for (int i = down.length - 3; i >= 2; i--) { now = BrightnessSteps.next(now, 1, 5); assertEquals(down[i], now, .001f); }
        assertEquals(10, BrightnessSteps.next(5, 1, 5), 0);
        assertEquals(100, BrightnessSteps.next(98, 1, 5), 0);
    }

    @Test public void readsAsPeopleWriteIt() {
        assertEquals("0.7", BrightnessSteps.text(.7f));
        assertEquals("3", BrightnessSteps.text(3.0001f));
        assertEquals(1, BrightnessSteps.whole(.4f));
    }

    @Test public void fractionsOnlyCountForTheirOwnValue() {
        UiState state = new UiState();
        state.main = 1; state.mainFine = .7f;
        assertEquals(.7f, state.exactMain(), 0);
        state.main = 40;
        assertEquals(40, state.exactMain(), 0);
    }

    @Test public void quietVolumesMoveByOne() {
        assertEquals(5, VolumeStepPolicy.fineStep(8, -1, 5));
        assertEquals(4, VolumeStepPolicy.fineStep(5, -1, 5));
        assertEquals(0, VolumeStepPolicy.fineStep(1, -1, 5));
        assertEquals(3, VolumeStepPolicy.fineStep(2, 1, 5));
        assertEquals(10, VolumeStepPolicy.fineStep(5, 1, 5));
    }
}
