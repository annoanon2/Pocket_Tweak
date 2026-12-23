package dev.nova.deck.bridge;

import java.util.Set;

/** Test access to InputActivity's package-private parsing. */
public final class InputActivityProbe {
    private InputActivityProbe() {}
    public static boolean counts(String line, Set<String> devices) { return InputActivity.countsAsInput(line, devices); }
    public static boolean ignored(String name) { return InputActivity.ignoredDevice(name); }
}
