package dev.ccnc.voice;

/** Standalone Voice has no HMG-API vehicle data. Its signed receivers handle commands. */
final class EvQuery {
    static EvQuery classify(String text) { return null; }
    static boolean needsPark(String intent) { return false; }
    static boolean parked() { return false; }
    Act.Answer read() { throw new AssertionError(); }
}
