package dev.nova.deck;

import java.util.ArrayList;
import java.util.List;

/** Which kept spaces a control can take over when it grows. */
final class GapPolicy {
    private GapPolicy() {}

    /** Gaps that end on the row a control starts on and overlap its columns. */
    static List<String> gapsAbove(List<ControlLogic.GridPlacement> placements, String id) {
        List<String> result = new ArrayList<>();
        ControlLogic.GridPlacement self = null;
        for (ControlLogic.GridPlacement placement : placements)
            if (placement.id.equals(id))
                self = placement;
        if (self == null)
            return result;
        for (ControlLogic.GridPlacement placement : placements) {
            if (!ControlSizePolicy.isGap(placement.id) || placement.row + placement.rows != self.row)
                continue;
            boolean overlaps = placement.column < self.column + self.span && self.column < placement.column + placement.span;
            if (overlaps)
                result.add(placement.id.substring(ControlSizePolicy.GAP_PREFIX.length()));
        }
        return result;
    }

    /** The gap straight after a control on its row, which it can grow into sideways. */
    static ControlLogic.GridPlacement gapAfter(List<ControlLogic.GridPlacement> placements, String id) {
        for (int i = 0; i + 1 < placements.size(); i++) {
            ControlLogic.GridPlacement self = placements.get(i), next = placements.get(i + 1);
            if (self.id.equals(id) && ControlSizePolicy.isGap(next.id) && next.row == self.row
                    && next.column == self.column + self.span)
                return next;
        }
        return null;
    }

    static String source(ControlLogic.GridPlacement gap) {
        return gap.id.substring(ControlSizePolicy.GAP_PREFIX.length());
    }
}
