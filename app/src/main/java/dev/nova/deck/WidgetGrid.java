package dev.nova.deck;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where each dashboard widget sits, once the user has moved or resized one like on a phone. Until
 * then a layout has no cells and the widgets simply flow in order ({@link ControlSizePolicy#pack}).
 * Columns are the grid's own 24 units, moved and resized two at a time (12 steps across). Pure
 * data, so every rule can be tested.
 */
final class WidgetGrid {
    static final int COLUMNS = ControlSizePolicy.ROW_UNITS, STEP = 2, MAX_HEIGHT = ControlSizePolicy.MAX_HEIGHT, MAX_ROWS = 60;
    static final int MOVE = 0, LEFT = 1, TOP = 2, RIGHT = 3, BOTTOM = 4;

    static final class Cell {
        final String id;
        final int x, y, w, h;

        Cell(String id, int x, int y, int w, int h) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        Cell at(int nx, int ny) { return new Cell(id, nx, ny, w, h); }

        Cell named(String other) { return new Cell(other, x, y, w, h); }

        boolean hits(Cell o) { return x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h; }

        boolean same(Cell o) { return o != null && id.equals(o.id) && x == o.x && y == o.y && w == o.w && h == o.h; }

        boolean valid() { return x >= 0 && y >= 0 && y < MAX_ROWS && w > 0 && x + w <= COLUMNS && h > 0 && h <= MAX_HEIGHT; }
    }

    private WidgetGrid() {}

    /** "id:x:y:w:h", joined by commas. App ids may contain colons, so the numbers are read from the end. */
    static List<Cell> parse(String saved) {
        List<Cell> cells = new ArrayList<>();
        if (saved == null || saved.isEmpty()) return cells;
        Set<String> seen = new HashSet<>();
        for (String item : saved.split(",")) {
            int[] n = new int[4];
            String rest = item;
            boolean fine = true;
            for (int i = 3; i >= 0 && fine; i--) {
                int colon = rest.lastIndexOf(':');
                fine = colon > 0;
                if (!fine) break;
                try {
                    n[i] = Integer.parseInt(rest.substring(colon + 1));
                } catch (NumberFormatException broken) {
                    fine = false;
                }
                rest = rest.substring(0, colon);
            }
            Cell cell = new Cell(rest, n[0], n[1], n[2], n[3]);
            if (fine && ControlLogic.action(rest) && cell.valid() && seen.add(rest)) cells.add(cell);
        }
        return cells;
    }

    static String encode(List<Cell> cells) {
        StringBuilder text = new StringBuilder();
        for (Cell c : cells)
            text.append(text.length() == 0 ? "" : ",").append(c.id).append(':').append(c.x).append(':').append(c.y).append(':').append(c.w).append(':').append(c.h);
        return text.toString();
    }

    static String normalize(String saved) { return encode(parse(saved)); }

    static Cell find(List<Cell> cells, String id) {
        for (Cell cell : cells) if (cell.id.equals(id)) return cell;
        return null;
    }

    /**
     * The shown widgets with a place each: saved places first, then every widget without one (new,
     * or its old place is taken) goes to the first free spot in its {@code size}. Rows with nothing
     * in them close up.
     */
    static List<Cell> resolve(List<Cell> saved, List<Cell> sizes) {
        List<Cell> placed = new ArrayList<>(), waiting = new ArrayList<>();
        for (Cell size : sizes) {
            Cell cell = find(saved, size.id);
            if (cell != null && free(placed, cell)) placed.add(cell);
            else waiting.add(cell == null ? size : cell);
        }
        for (Cell cell : waiting) placed.add(firstFree(placed, cell));
        return closeEmptyRows(placed);
    }

    static Cell firstFree(List<Cell> placed, Cell cell) {
        for (int y = 0; ; y++)
            for (int x = 0; x + cell.w <= COLUMNS; x += STEP)
                if (free(placed, cell.at(x, y))) return cell.at(x, y);
    }

    private static boolean free(Collection<Cell> placed, Cell cell) {
        for (Cell other : placed) if (other.hits(cell)) return false;
        return true;
    }

    static List<Cell> closeEmptyRows(List<Cell> cells) {
        int rows = rows(cells);
        int[] shift = new int[rows + 1];
        int empty = 0;
        for (int y = 0; y < rows; y++) {
            boolean used = false;
            for (Cell cell : cells) used |= y >= cell.y && y < cell.y + cell.h;
            shift[y] = empty;
            if (!used) empty++;
        }
        List<Cell> result = new ArrayList<>();
        for (Cell cell : cells) result.add(cell.at(cell.x, cell.y - shift[cell.y]));
        return result;
    }

    static int rows(List<Cell> cells) {
        int rows = 0;
        for (Cell cell : cells) rows = Math.max(rows, cell.y + cell.h);
        return rows;
    }

    /**
     * Puts one widget exactly where the finger wants it. Widgets it now covers move to the nearest
     * free spot (rather down than up); everything else stays where it is.
     */
    static List<Cell> place(List<Cell> base, Cell moved) {
        List<Cell> placed = new ArrayList<>(), pushed = new ArrayList<>();
        placed.add(moved);
        for (Cell cell : base) if (!cell.id.equals(moved.id)) (cell.hits(moved) ? pushed : placed).add(cell);
        pushed.sort(Comparator.<Cell>comparingInt(c -> c.y).thenComparingInt(c -> c.x));
        int rows = Math.max(rows(base), moved.y + moved.h);
        Cell left = find(base, moved.id);
        for (Cell cell : pushed) {
            Cell best = null;
            float cost = Float.MAX_VALUE;
            // There is always room in the rows below everything.
            for (int y = 0; y <= rows; y++)
                for (int x = 0; x + cell.w <= COLUMNS; x++) {
                    if ((x - cell.x) % STEP != 0 && x % STEP != 0) continue;
                    float c = Math.abs(y - cell.y) * 8 + Math.abs(x - cell.x) + (y < cell.y ? 2 : 0);
                    // Swapping into the place that was just left beats pushing things further down.
                    if (left != null && x >= left.x && x + cell.w <= left.x + left.w && y >= left.y && y + cell.h <= left.y + left.h) c -= 8;
                    if (c < cost && free(placed, cell.at(x, y))) {
                        cost = c;
                        best = cell.at(x, y);
                    }
                }
            placed.add(best);
            rows = Math.max(rows, best.y + best.h);
        }
        List<Cell> result = new ArrayList<>();
        for (Cell cell : base) result.add(find(placed, cell.id));
        return result;
    }

    /**
     * A widget with one edge (or all of it) dragged by whole steps. {@code minimum} is the smallest
     * width in units, {@code lastRow} the lowest row it may start in.
     */
    static Cell drag(Cell cell, int mode, int steps, int rows, int minimum, int lastRow) {
        int dx = steps * STEP, right = cell.x + cell.w, bottom = cell.y + cell.h, least = Math.min(minimum, cell.w);
        switch (mode) {
            case LEFT: {
                int x = clamp(cell.x + dx, 0, right - least);
                return new Cell(cell.id, x, cell.y, right - x, cell.h);
            }
            case RIGHT: return new Cell(cell.id, cell.x, cell.y, clamp(cell.w + dx, least, COLUMNS - cell.x), cell.h);
            case TOP: {
                int y = clamp(cell.y + rows, Math.max(0, bottom - MAX_HEIGHT), bottom - 1);
                return new Cell(cell.id, cell.x, y, cell.w, bottom - y);
            }
            case BOTTOM: return new Cell(cell.id, cell.x, cell.y, cell.w, clamp(cell.h + rows, 1, MAX_HEIGHT));
            default: return cell.at(clamp(cell.x + dx, 0, COLUMNS - cell.w), clamp(cell.y + rows, 0, Math.max(cell.y, lastRow)));
        }
    }

    /** One press on a controller: wider or taller, towards the free side when the edge is reached. */
    static Cell nudge(Cell cell, int dw, int dh, int minimum) {
        Cell next = drag(cell, RIGHT, dw, 0, minimum, 0);
        if (dw > 0 && next.w == cell.w) next = drag(cell, LEFT, -dw, 0, minimum, 0);
        return drag(next, BOTTOM, 0, dh, minimum, 0);
    }

    /** Saved places of the shown widgets, plus those of hidden ones, so they can come back to theirs. */
    static List<Cell> keepHidden(List<Cell> shown, List<Cell> before) {
        List<Cell> all = new ArrayList<>(shown);
        for (Cell cell : before) if (find(shown, cell.id) == null) all.add(cell);
        return all;
    }

    /** The control order with the shown widgets sorted as they are seen, from top left to bottom right. */
    static String order(String order, List<Cell> shown) {
        List<Cell> sorted = new ArrayList<>(shown);
        sorted.sort(Comparator.<Cell>comparingInt(c -> c.y).thenComparingInt(c -> c.x));
        List<String> ids = new ArrayList<>();
        int next = 0;
        for (String id : order.split(",")) ids.add(find(shown, id) == null || next >= sorted.size() ? id : sorted.get(next++).id);
        return String.join(",", ids);
    }

    private static int clamp(int value, int low, int high) { return Math.max(low, Math.min(high, value)); }
}
