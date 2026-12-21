package dev.nova.deck;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class ControlSizeHeightTest {
    private static ControlLogic.GridPlacement find(List<ControlLogic.GridPlacement> all, String id) {
        for (ControlLogic.GridPlacement placement : all)
            if (placement.id.equals(id))
                return placement;
        throw new AssertionError(id);
    }

    @Test public void storedSizesKeepWidthAndHeight() {
        assertEquals(4, ControlSizePolicy.widthOf(ControlSizePolicy.store(4, 2)));
        assertEquals(2, ControlSizePolicy.heightOf(ControlSizePolicy.store(4, 2)));
        assertEquals(6, ControlSizePolicy.store(6, 1));
        assertEquals(4, ControlSizePolicy.explicitSize("player", "player:14"));
        assertEquals(2, ControlSizePolicy.explicitHeight("player", "player:14"));
        assertEquals(1, ControlSizePolicy.explicitHeight("wifi", "player:14"));
    }

    @Test public void growingTallerKeepsTheWidth() {
        ControlSizePolicy.Sizes taller = ControlSizePolicy.resizeHeight("player", "", "", "player:4", 3, true);
        assertTrue(taller.changed);
        assertEquals(4, ControlSizePolicy.explicitSize("player", taller.explicit));
        assertEquals(2, ControlSizePolicy.explicitHeight("player", taller.explicit));
        ControlSizePolicy.Sizes wider = ControlSizePolicy.resize("player", "", "", taller.explicit, 3, true);
        assertEquals(5, ControlSizePolicy.explicitSize("player", wider.explicit));
        assertEquals(2, ControlSizePolicy.explicitHeight("player", wider.explicit));
    }

    @Test public void tallControlsPushLaterOnesAroundThem() {
        // Lifestyle: a 4-wide, 2-tall player with the clock and weather stacked beside it.
        List<ControlLogic.GridPlacement> placements = ControlSizePolicy.pack(
                Arrays.asList("player", "clock", "weather", "lights"), "", "", "player:14,clock:2,weather:2,lights:3", 3, 1);
        ControlLogic.GridPlacement player = find(placements, "player"), clock = find(placements, "clock"),
                weather = find(placements, "weather"), lights = find(placements, "lights");
        assertEquals(2, player.rows);
        assertEquals(0, clock.row);
        assertEquals(16, clock.column);
        assertEquals(1, weather.row);
        assertEquals(16, weather.column);
        assertEquals(2, lights.row);
        assertEquals(0, lights.column);
    }

    @Test public void oneRowLayoutsPackExactlyAsBefore() {
        List<ControlLogic.GridPlacement> placements = ControlSizePolicy.pack(
                Arrays.asList("wifi", "bluetooth", "night", "dark"), "", "", "", 3, 1);
        assertEquals(0, find(placements, "night").row);
        assertEquals(16, find(placements, "night").column);
        assertEquals(1, find(placements, "dark").row);
    }

    @Test public void aGapKeepsItsSpaceAndCanBeTakenBack() {
        List<ControlLogic.GridPlacement> placements = ControlSizePolicy.pack(
                Arrays.asList("wifi", ControlSizePolicy.GAP_PREFIX + "bluetooth", "night", "dark"), "", "", "", 3, 1);
        assertEquals(16, find(placements, "night").column);
        assertEquals(Arrays.asList("bluetooth"), GapPolicy.gapsAbove(ControlSizePolicy.pack(
                Arrays.asList("wifi", ControlSizePolicy.GAP_PREFIX + "bluetooth", "night", "dark", "rotation"), "", "", "", 3, 1), "rotation"));
        assertEquals("gap:bluetooth", GapPolicy.gapAfter(placements, "wifi").id);
    }

    @Test public void musicEffectFollowsTheLevel() {
        LedConfig config = new LedConfig();
        config.effect = LedConfig.MUSIC;
        int quiet = config.frame(0f, 0, 0, 50, false, null, 0f), loud = config.frame(0f, 0, 0, 50, false, null, 1f);
        assertTrue(LedConfig.red(loud) + LedConfig.green(loud) + LedConfig.blue(loud)
                > 3 * (LedConfig.red(quiet) + LedConfig.green(quiet) + LedConfig.blue(quiet)));
    }
}
