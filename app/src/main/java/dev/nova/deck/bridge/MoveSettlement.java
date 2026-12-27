package dev.nova.deck.bridge;

import dev.nova.deck.ControlLogic;
import java.util.List;

/** What became of an app after it was moved to another display. Tasks come in front-to-back order. */
final class MoveSettlement {
    enum Step { OK, COVERED, ELSEWHERE, GONE }

    private MoveSettlement() {}

    static Step check(List<ControlLogic.Task> tasks, int task, int display) {
        for (ControlLogic.Task found : tasks)
            if (found.id == task) return found.display != display ? Step.ELSEWHERE : found.visible ? Step.OK : Step.COVERED;
        return Step.GONE;
    }

    /** The package in front on a display, for the log. */
    static String front(List<ControlLogic.Task> tasks, int display) {
        for (ControlLogic.Task found : tasks) if (found.display == display && found.visible) return found.pkg;
        return "none";
    }
}
