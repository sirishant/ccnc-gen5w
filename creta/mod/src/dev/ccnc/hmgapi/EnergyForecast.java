package dev.ccnc.hmgapi;

/**
 * Navigation 0x8008, phone to head unit. Experimental field numbers from
 * mrmees/open-android-auto 61eab61, oaa/navigation/VehicleEnergyForecastMessage.proto.
 * Read-only estimates. Never retain opaque authorization fields.
 */
final class EnergyForecast {
    static final int LIMIT = 16384;
    static final class Stop {
        int meters = -1, wh = -1, seconds = -1;
        int departureWh = -1, watts = -1, chargeSeconds = -1;
    }
    final Stop next = new Stop(), empty = new Stop();
    final Stop[] stops = new Stop[32];
    int count, quality = -1;

    // The existing navigation callback limits its dump to 600 bytes.
    // Never decode truncated data or log its contents.
    static byte[] unpack(String line) {
        if (line == null || line.length() > 1212 || line.length() < 4) return null;
        int sp = line.indexOf(' ', 2);
        if (sp < 3 || sp > 5 || line.charAt(1) != ' ') return null;
        int count = 0;
        for (int i=2; i<sp; i++) {
            int d = line.charAt(i)-'0';
            if (d < 0 || d > 9) return null;
            count = count * 10 + d;
        }
        if (count > 600 || count*2 != line.length()-sp-1) return null;
        byte[] data = new byte[count];
        for (int i=0; i<count; i++) {
            int hi = Character.digit(line.charAt(++sp),16);
            int lo = Character.digit(line.charAt(++sp),16);
            if (hi < 0 || lo < 0) return null;
            data[i] = (byte)(hi*16+lo);
        }
        return data;
    }
    // Range and quality, then six numeric fields per waypoint in route order.
    // RoutePlan consumes this array. No location strings or opaque fields.
    int[] summary() {
        if (count == 0) return null;
        int[] out = new int[2+6*count];
        out[0] = empty.meters;
        out[1] = quality;
        for (int i=0; i<count; i++) {
            Stop s = stops[i];
            int at = 2 + i*6;
            out[at] = s.wh;
            out[at+1] = s.departureWh;
            out[at+2] = s.watts;
            out[at+3] = s.chargeSeconds;
            out[at+4] = i == 0 && next.meters >= 0 ? next.meters : s.meters;
            out[at+5] = i == 0 && next.seconds >= 0 ? next.seconds : s.seconds;
        }
        return out;
    }

    static EnergyForecast parse(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > LIMIT) return null;
        try {
            Cursor wrapper = new Cursor(bytes, 0, bytes.length);
            EnergyForecast result = null;
            while (wrapper.more()) {
                int key = wrapper.tag();
                if (key != 10) { wrapper.skip(key); continue; }
                if (result != null) return null;
                result = new EnergyForecast();
                Cursor body = wrapper.part();
                while (body.more()) {
                    int tag = body.tag();
                    switch (tag) {
                        case 10: read(body.part(), result.next, false); break;
                        case 18: read(body.part(), result.empty, false); break;
                        case 24: result.quality = body.number(2); break;
                        case 34: read(body.part(), result.next, true); break;
                        case 42:
                            if (result.count == result.stops.length) return null;
                            Stop stop = new Stop();
                            Cursor details = body.part();
                            while (details.more()) {
                                int k = details.tag();
                                if (k == 10 || k == 18) read(details.part(), stop, k == 18);
                                else details.skip(k);
                            }
                            result.stops[result.count++] = stop;
                            break;
                        default: body.skip(tag);
                    }
                }
            }
            if (result == null || (result.next.wh < 0 && result.empty.meters < 0 &&
                    result.next.chargeSeconds < 0 && result.count == 0)) return null;
            return result;
        } catch (IllegalArgumentException invalid) { return null; }
    }

    private static void read(Cursor c, Stop stop, boolean charger) {
        while (c.more()) {
            int tag = c.tag();
            if (tag == 8 && charger) stop.departureWh = c.number(2000000);
            else if (tag == 8) stop.meters = c.number(50000000);
            else if (tag == 16 && charger) stop.watts = c.number(5000000);
            else if (tag == 16) stop.wh = c.number(2000000);
            else if (tag == 24 && charger) stop.chargeSeconds = c.number(604800);
            else if (tag == 32 && !charger) stop.seconds = c.number(31536000);
            else c.skip(tag);
        }
    }

    private static final class Cursor {
        final byte[] data;
        final int end;
        int pos;
        Cursor(byte[] data, int start, int end) { this.data = data; pos = start; this.end = end; }
        boolean more() { return pos < end; }
        int tag() {
            int tag = number(Integer.MAX_VALUE);
            if (tag < 8) throw new IllegalArgumentException();
            return tag;
        }
        int number(int max) {
            long v = 0;
            for (int shift = 0; shift < 35 && more(); shift += 7) {
                int b = data[pos++] & 255;
                v |= (long)(b & 127) << shift;
                if (v > max) break;
                if (b < 128) return (int)v;
            }
            throw new IllegalArgumentException();
        }
        Cursor part() {
            int len = number(LIMIT);
            if (len > end - pos) throw new IllegalArgumentException();
            int start = pos;
            pos += len;
            return new Cursor(data, start, pos);
        }
        void skip(int tag) {
            switch (tag & 7) {
                case 0:
                    for (int i = 0; i < 10 && more(); i++) if (data[pos++] >= 0) return;
                    throw new IllegalArgumentException();
                case 1: pos += 8; break;
                case 2: part(); return;
                case 5: pos += 4; break;
                default: throw new IllegalArgumentException();
            }
            if (pos > end) throw new IllegalArgumentException();
        }
    }
}
