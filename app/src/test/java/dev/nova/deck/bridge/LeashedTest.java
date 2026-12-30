package dev.nova.deck.bridge;

import static org.junit.Assert.*;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import org.junit.Test;

public class LeashedTest {
    private static boolean alive(String pid) throws Exception { return new ProcessBuilder("kill", "-0", pid).redirectErrorStream(true).start().waitFor() == 0; }

    /** The command prints its own number and then runs for a long time, like getevent does. */
    @Test(timeout = 10000) public void theCommandEndsWithThePipe() throws Exception {
        Process process = Leashed.start("sh", "-c", "echo $$; exec sleep 60");
        String pid = new BufferedReader(new InputStreamReader(process.getInputStream())).readLine();
        assertTrue(alive(pid));
        Leashed.stop(process);
        process.waitFor();
        for (int i = 0; i < 50 && alive(pid); i++) Thread.sleep(50);
        assertFalse(alive(pid));
    }

    @Test(timeout = 10000) public void readingEndsWhenTheCommandDoes() throws Exception {
        Process process = Leashed.start("echo", "done");
        BufferedReader output = new BufferedReader(new InputStreamReader(process.getInputStream()));
        assertEquals("done", output.readLine());
        assertNull(output.readLine());
        Leashed.stop(process);
    }

    @Test public void readsTheKernelsOwnEvents() {
        java.nio.ByteBuffer events = java.nio.ByteBuffer.allocate(72).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int[] e : new int[][] {{1, 304, 1}, {3, 0, -5}, {1, 304, 0}}) events.putLong(1).putLong(2).putShort((short) e[0]).putShort((short) e[1]).putInt(e[2]);
        java.util.Map<Integer, Integer> layout = java.util.Map.of(304, 96, 0, 7);
        dev.nova.deck.ControllerKeyParser.Key down = GamepadMonitor.key(events.array(), 0, 24, layout), up = GamepadMonitor.key(events.array(), 48, 24, layout);
        assertTrue(down.code == 96 && down.down); assertTrue(up.code == 96 && !up.down);
        assertNull("a stick is no button", GamepadMonitor.key(events.array(), 24, 24, layout));
        java.nio.ByteBuffer small = java.nio.ByteBuffer.allocate(16).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(1).putInt(2).putShort((short) 1).putShort((short) 304).putInt(1);
        assertEquals(96, GamepadMonitor.key(small.array(), 0, 16, layout).code);
    }
}
