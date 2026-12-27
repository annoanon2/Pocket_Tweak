package dev.nova.deck.bridge;

import static org.junit.Assert.*;

import dev.nova.deck.ControlLogic.Task;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class MoveSettlementTest {
    @Test public void seesAGameCoveredByAFrontend() {
        List<Task> tasks = Arrays.asList(new Task(7, 2, "frontend", true, false), new Task(9, 2, "game", false, true), new Task(3, 0, "home", true, false));
        assertEquals(MoveSettlement.Step.COVERED, MoveSettlement.check(tasks, 9, 2));
        assertEquals("frontend", MoveSettlement.front(tasks, 2));
    }
    @Test public void tellsClosedAndMovedBackApart() {
        List<Task> tasks = Arrays.asList(new Task(9, 0, "game", true, true));
        assertEquals(MoveSettlement.Step.ELSEWHERE, MoveSettlement.check(tasks, 9, 2));
        assertEquals(MoveSettlement.Step.GONE, MoveSettlement.check(tasks, 4, 2));
        assertEquals(MoveSettlement.Step.OK, MoveSettlement.check(tasks, 9, 0));
        assertEquals("none", MoveSettlement.front(tasks, 2));
    }
}
