package dev.ccnc.ev;

/** Encode a complete stock schedule in 1 or 2 words for hmgapid. */
final class EvFields {
    private EvFields() {}
    static String[] encode(int[] fields) {
        if (fields == null || (fields.length != 9 && fields.length != 28))
            throw new IllegalArgumentException("EV schedule length");
        StringBuilder s = new StringBuilder();
        for (int x : fields) {
            if (x < 0 || x > 99) throw new IllegalArgumentException("EV schedule field");
            s.append(x / 10).append(x % 10);
        }
        return fields.length == 9 ? new String[] {s.toString()} : new String[] {s.substring(0, 28), s.substring(28)};
    }
}
