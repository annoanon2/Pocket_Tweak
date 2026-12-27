package dev.nova.deck.bridge;

import static org.junit.Assert.assertArrayEquals;
import org.junit.Test;

public class ScreenFilmTest {
    @Test public void oneScreenKeepsItsSize() {
        assertArrayEquals(new int[] {1920, 1080, 0, 0, 1920, 1080}, ScreenFilm.layout(new int[][] {{1920, 1080}}));
    }

    @Test public void theTopScreenIsAboveTheHandheldOne() {
        assertArrayEquals(new int[] {1920, 2160, 0, 0, 1920, 1080, 0, 1080, 1920, 1080}, ScreenFilm.layout(new int[][] {{1920, 1080}, {1920, 1080}}));
        assertArrayEquals(new int[] {1920, 2520, 0, 0, 1920, 1440, 0, 1440, 1920, 1080}, ScreenFilm.layout(new int[][] {{1280, 960}, {1920, 1080}}));
    }

    @Test public void largeTvsAreScaledDown() {
        assertArrayEquals(new int[] {1920, 1080, 0, 0, 1920, 1080}, ScreenFilm.layout(new int[][] {{3840, 2160}}));
    }
}
