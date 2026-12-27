package dev.nova.deck;

import static org.junit.Assert.*;

import dev.nova.deck.WidgetGrid.Cell;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class WidgetGridTest {
    private static Cell c(String id, int x, int y, int w, int h) { return new Cell(id, x, y, w, h); }

    private static void sound(List<Cell> cells) {
        for (int i = 0; i < cells.size(); i++) {
            assertTrue(cells.get(i).id, cells.get(i).valid());
            for (int j = 0; j < i; j++) assertFalse(cells.get(i).id + " on " + cells.get(j).id, cells.get(i).hits(cells.get(j)));
        }
    }

    @Test public void savesAndReads() {
        String saved = "player:0:0:16:2,app:com.x/.Main:16:0:8:1";
        List<Cell> cells = WidgetGrid.parse(saved);
        assertEquals("player", cells.get(0).id);
        assertEquals(16, cells.get(0).w);
        assertEquals(saved.split(",").length, cells.size() + (ControlLogic.action("app:com.x/.Main") ? 0 : 1));
        assertEquals("", WidgetGrid.normalize(null));
        assertEquals("", WidgetGrid.normalize("junk,wifi:1:2,wifi:a:b:c:d,wifi:20:0:12:1,nothing:0:0:4:1"));
        assertEquals("wifi:0:0:6:1", WidgetGrid.normalize("wifi:0:0:6:1,wifi:6:0:6:1"));
    }

    @Test public void pushesOnlyWhatIsInTheWay() {
        List<Cell> base = Arrays.asList(c("player", 0, 0, 16, 2), c("clock", 16, 0, 8, 1), c("weather", 16, 1, 8, 1), c("wifi", 0, 2, 6, 1), c("bluetooth", 6, 2, 6, 1));
        List<Cell> next = WidgetGrid.place(base, WidgetGrid.drag(base.get(0), WidgetGrid.RIGHT, 2, 0, 12, 9));
        sound(next);
        assertEquals(20, next.get(0).w);
        assertTrue(base.get(3).same(next.get(3)));
        assertTrue(base.get(4).same(next.get(4)));
        assertEquals("The clock goes down into free room", 2, next.get(1).y);
        // Dragging back gives the start again, because every step counts from the start.
        List<Cell> back = WidgetGrid.place(base, WidgetGrid.drag(base.get(0), WidgetGrid.RIGHT, 0, 0, 12, 9));
        for (int i = 0; i < base.size(); i++) assertTrue(base.get(i).same(back.get(i)));
    }

    @Test public void movingOntoAnotherSwaps() {
        List<Cell> next = WidgetGrid.place(Arrays.asList(c("clock", 0, 0, 8, 1), c("weather", 8, 0, 8, 1), c("wifi", 0, 1, 6, 1)), c("clock", 8, 0, 8, 1));
        assertEquals(0, next.get(1).x);
        assertEquals(0, next.get(1).y);
    }

    @Test public void edgesStopAtTheLimits() {
        Cell tile = c("wifi", 6, 1, 6, 1);
        assertEquals(18, WidgetGrid.drag(tile, WidgetGrid.RIGHT, 99, 0, 4, 9).w);
        assertEquals(4, WidgetGrid.drag(tile, WidgetGrid.RIGHT, -99, 0, 4, 9).w);
        Cell left = WidgetGrid.drag(tile, WidgetGrid.LEFT, -99, 0, 4, 9);
        assertEquals(0, left.x);
        assertEquals(12, left.w);
        assertEquals(3, WidgetGrid.drag(tile, WidgetGrid.BOTTOM, 0, 99, 4, 9).h);
        Cell top = WidgetGrid.drag(tile, WidgetGrid.TOP, 0, -99, 4, 9);
        assertEquals(0, top.y);
        assertEquals(2, top.h);
        assertEquals(2, WidgetGrid.drag(tile, WidgetGrid.MOVE, 0, 99, 4, 2).y);
        assertEquals(18, WidgetGrid.drag(tile, WidgetGrid.MOVE, 99, 0, 4, 2).x);
        assertEquals("At the right edge it grows to the left", 14, WidgetGrid.nudge(c("wifi", 16, 0, 8, 1), 1, 0, 4).x);
    }

    @Test public void hiddenWidgetsComeBackAndHolesStay() {
        List<Cell> saved = Arrays.asList(c("wifi", 0, 0, 6, 1), c("bluetooth", 12, 0, 6, 1), c("clock", 0, 2, 8, 1));
        List<Cell> shown = WidgetGrid.resolve(saved, Arrays.asList(c("wifi", 0, 0, 6, 1), c("clock", 0, 0, 6, 1)));
        assertEquals("An empty row closes", 1, shown.get(1).y);
        List<Cell> all = WidgetGrid.resolve(saved, Arrays.asList(c("wifi", 0, 0, 6, 1), c("bluetooth", 0, 0, 6, 1), c("weather", 0, 0, 6, 1)));
        assertEquals(12, all.get(1).x);
        assertEquals("A new widget takes the first free spot", 6, all.get(2).x);
        assertEquals(3, WidgetGrid.keepHidden(shown, saved).size());
        assertEquals("main,clock,wifi", WidgetGrid.order("main,wifi,clock", Arrays.asList(c("wifi", 0, 1, 6, 1), c("clock", 0, 0, 6, 1))));
    }

    /** Thousands of random drags never overlap, lose or shrink a widget. */
    @Test public void neverBreaksALayout() {
        String[] ids = {"player", "clock", "weather", "wifi", "bluetooth", "performance", "fan", "lights", "night", "dnd"};
        Random random = new Random(7);
        List<Cell> cells = new ArrayList<>();
        for (String id : ids) cells.add(WidgetGrid.firstFree(cells, c(id, 0, 0, id.equals("player") ? 14 : 6, id.equals("player") ? 2 : 1)));
        for (int i = 0; i < 4000; i++) {
            Cell pick = cells.get(random.nextInt(cells.size()));
            Cell next = WidgetGrid.drag(pick, random.nextInt(5), random.nextInt(25) - 12, random.nextInt(9) - 4, 4, WidgetGrid.rows(cells));
            List<Cell> after = WidgetGrid.place(cells, next);
            assertEquals(ids.length, after.size());
            sound(after);
            for (Cell cell : cells) if (!cell.id.equals(pick.id)) assertEquals(cell.w * 10 + cell.h, WidgetGrid.find(after, cell.id).w * 10 + WidgetGrid.find(after, cell.id).h);
            cells = WidgetGrid.closeEmptyRows(after);
            assertEquals(WidgetGrid.encode(cells), WidgetGrid.normalize(WidgetGrid.encode(cells)));
        }
    }
}
