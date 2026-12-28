package dev.ccnc.automation;

import hmgapi.client.HmgApi;

/** One catch-up read per pair, through the car's named map. Read ignition last. */
final class BeltSource {
    static Belt.Sample read() {
        try {
            return new Belt.Sample(HmgApi.connect().vehicle("belt.driver", "belt.passenger", "ignition"));
        } catch (java.io.IOException | RuntimeException unavailable) {
            return Belt.Sample.UNKNOWN;
        }
    }
}
