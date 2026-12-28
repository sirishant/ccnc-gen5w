package dev.ccnc.automation;

/**
 * When one front seatbelt's triggers fire, from its polled reading. Many people buckle up before the car is on, so a
 * belt found engaged counts as engaged once per start. That waits until the car has been on for a moment
 * ({@code started}): a "Car Turned On" routine goes first, and one for the belt can then change what it did.
 * Switching off isn't a disengage: the car stops reporting its belts then. No Android here (test/belt-test.sh).
 */
final class Belt {
    static final int NOTHING = -1;

    /** Unknown or off ignition invalidates both switches, even if they read zero. */
    static final class Sample {
        static final Sample UNKNOWN = new Sample(-1, -1, -1);
        final int driver, passenger, ignition;
        Sample(java.util.Map<String,String> v) {
            this(bit(v.get("belt.driver")), bit(v.get("belt.passenger")), bit(v.get("ignition")));
        }
        Sample(int d, int p, int i) {
            ignition = i;
            driver = i == 1 ? d : NOTHING;
            passenger = i == 1 ? p : NOTHING;
        }
        private static int bit(String v) { return "1".equals(v) ? 1 : "0".equals(v) ? 0 : NOTHING; }
    }

    /** Engaged has fired, and nothing has ended it yet. */
    boolean on;

    /** The reading (1 engaged, 0 not, -1 unknown): 1 fire Engaged, 0 fire Disengaged, or NOTHING. */
    int step(int v, boolean started) {
        if (v == 1 && !on && started) { on = true; return 1; }
        if (v == 0 && on) { on = false; return 0; }
        return NOTHING;
    }

    /**
     * A seatbelt asked for by an "if" step, read every half second until there is an answer. While the car starts, an
     * unknown reading is waited for, and a 0 has to hold for a moment: the first can be from before the car reported.
     * The wait is over at the same time for every step of a start, and at once when the car goes off.
     */
    static final class Now {
        static final int WAIT = -2;
        private static final long START_MS = 45000, RETRY_MS = 2000, HOLD_MS = 2000, FRESH_MS = 10000;
        private long first = -1, zero = -1;
        private boolean wasOn;

        /** The reading, how long the car has been on (-1 off) and the time: 1, 0, -1 can't be told, or WAIT. */
        int step(int v, long onFor, long now) {
            if (first < 0) first = now;
            if (onFor < 0) return wasOn ? -1 : v;
            wasOn = true;
            if (v == 1) return 1;
            if (v == 0) {
                if (zero < 0) zero = now;
                return onFor >= FRESH_MS && zero == first || now - zero >= HOLD_MS ? 0 : WAIT;
            }
            zero = -1;
            return onFor >= START_MS && now - first >= RETRY_MS ? -1 : WAIT;
        }
    }
}
