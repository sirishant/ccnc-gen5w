package dev.ccnc.automation;

/** Only the Creta HMG build has a verified seatbelt reader. */
final class BeltSource {
    static Belt.Sample read() { return Belt.Sample.UNKNOWN; }
}
