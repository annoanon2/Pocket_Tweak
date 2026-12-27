package dev.nova.deck;

/** What the two pairing keypads have in common. */
interface PairingPad {
    void showResult(boolean success, String detail);
    void clearSensitive();
}
