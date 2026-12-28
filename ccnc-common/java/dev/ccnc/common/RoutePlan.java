package dev.ccnc.common;

import java.util.Locale;

/** Live Android Auto guidance for display only. No persisted routes or vehicle commands. */
public final class RoutePlan {
    private static final long LIVE = 30000, MAX_FORECAST = 90000;
    private long update = -1, position = -1, forecast = -1;
    private int capacity, meters, eta, chargers, count;
    private static final int MAX_STOPS = 32;
    // The navigation state owns the charging plan even if estimates expire.
    private final int[] target = new int[MAX_STOPS], power = new int[MAX_STOPS], duration = new int[MAX_STOPS];
    private final String[] stationNames = new String[MAX_STOPS];
    private int[] energy;
    private boolean awaitingState;

    public RoutePlan() { clear(); }
    public void clear() {
        update = position = forecast = -1;
        capacity = meters = eta = -1;
        energy = null;
        java.util.Arrays.fill(stationNames,null);
        count = chargers = 0;
        awaitingState = false;
    }

    private boolean matches(int[] v) {
        if (2 + 6*count != v.length) return false;
        for (int i=0; i<count; i++)
            if (Math.max(0, target[i]) != Math.max(0, v[3 + 6*i])) return false;
        return true;
    }

    /** Bootstrap a newly started provider from the same projection session.
     * stock() below still checks the stop count and the exact departure energy. */
    public void route(byte[] data, int cap, long now, int[] saved, long received) {
        if (update < 0 && saved != null && received >= 0 && received <= now && now-received <= MAX_FORECAST) {
            energy(saved, cap, now);
            if (forecast >= 0) forecast = received;
        }
        stock(0x8006, data, cap, now);
    }

    /** Stock 0x8006 has one destination per waypoint. Never treat a later charger as the next stop. */
    public void stock(int type, byte[] data, int cap, long now) {
        if (!fresh(now)) clear();
        try {
            Wire w = new Wire(data);
            if (type == 0x8006) {
                count = chargers = 0;
                while (w.more()) {
                    if (w.tag() != 18) { w.skip(); continue; }
                    Wire dest = w.part();
                    if (count == MAX_STOPS) throw new IllegalArgumentException();
                    int i = count++;
                    target[i] = power[i] = duration[i] = -1;
                    boolean station = false;
                    Wire label = null;
                    while (dest.more()) {
                        int tag = dest.tag();
                        if (tag == 10) { label = dest.part(); continue; }
                        if (tag != 18) { dest.skip(); continue; }
                        if (station) throw new IllegalArgumentException();
                        station = true;
                        Wire fields = dest.part();
                        int d = -1, p = -1, t = -1;
                        while (fields.more()) {
                            switch (fields.tag()) {
                                case 8: d = fields.number(150000); break;
                                case 16: p = fields.number(2000000); break;
                                case 24: t = fields.number(86400); break;
                                default: fields.skip();
                            }
                        }
                        if (t > 0 || (d > 0 && p > 0)) {
                            chargers++;
                            target[i] = d; power[i] = p; duration[i] = t;
                        }
                    }
                    stationNames[i] = label != null && (duration[i]>0 || target[i]>0) ? label.stationName() : null;
                }
                java.util.Arrays.fill(stationNames,count,MAX_STOPS,null);
                if (count == 0) { clear(); return; }
                // A revised energy forecast can precede the matching navigation state.
                // Only the immediately following state can confirm a new target.
                if (energy != null && (!matches(energy) || (awaitingState && now - forecast > 2000))) energy = null;
                awaitingState = false;
                position = -1;
                capacity = cap >= 30000 && cap <= 55000 ? cap : -1;
                update = now;
            } else if (type == 0x8007 && update >= 0) {
                position = -1;
                while (w.more()) {
                    if (w.tag() != 18) { w.skip(); continue; }
                    Wire next = w.part();
                    meters = eta = -1;
                    while (next.more()) {
                        switch (next.tag()) {
                            case 10:
                                Wire dist = next.part();
                                while (dist.more()) {
                                    if (dist.tag() == 8) meters = dist.number(50000000);
                                    else dist.skip();
                                }
                                break;
                            case 24: eta = next.number(604800); break;
                            default: next.skip();
                        }
                    }
                    position = update = now;
                    break;
                }
            }
        } catch (IllegalArgumentException malformed) { clear(); }
    }

    /** Numeric fields only, from the active receiver. Discard inconsistent forecasts. */
    public void energy(int[] v, int cap, long now) {
        energy = null;
        if (!fresh(now)) clear();
        if (v == null || v.length < 8 || v.length > 2+6*MAX_STOPS || (v.length-2)%6 != 0
                || cap < 30000 || cap > 55000 || v[0] < -1 || v[0] > 50000000 || v[1] < -1 || v[1] > 2) return;
        int[] max = {cap,cap,2000000,86400,50000000,604800};
        boolean arrival = false;
        for (int at=2; at<v.length; at+=6) {
            for (int j=0; j<6; j++) if (v[at+j] < -1 || v[at+j] > max[j]) return;
            if (v[at] >= 0) arrival = true;
        }
        if (!arrival) return;
        if (update < 0) {
            count = (v.length-2)/6;
            for (int i=0; i<count; i++) {
                int at = 2+6*i;
                target[i]=v[at+1]; power[i]=v[at+2]; duration[i]=v[at+3];
                if (duration[i]>0 || (target[i]>0 && power[i]>0)) chargers++;
            }
            meters=v[6]; eta=v[7]; position=update=now;
        }
        awaitingState = !matches(v);
        if (!awaitingState) capacity = cap;
        energy = v.clone();
        forecast = now;
    }
    private boolean fresh(long now) {
        return update >= 0 && now >= update && now-update <= LIVE;
    }
    private String pct(int wh) {
        return wh < 0 || wh > capacity ? "–" : Math.round(100f * wh / capacity) + "%";
    }
    private static String distance(int m, boolean miles) {
        return String.format(Locale.US, "%.1f %s", m / (miles ? 1609.344 : 1000), miles ? "mi" : "km");
    }
    private static String add(String a, String b) { return a.length() == 0 ? b : a + "   ·   " + b; }

    // Only a fresh fix at the first planned charger may trigger a departure cue.
    // Never substitute a later waypoint or the car's own charge limit.
    private int localGoal(long now, int soc) {
        if (!fresh(now) || awaitingState || position < 0 || now < position || now-position > LIVE
                || meters < 0 || meters > 500 || soc < 0 || soc > 100 || target[0] <= 0
                || (duration[0] <= 0 && power[0] <= 0)) return -1;
        return goal(target[0]);
    }

    public String[] dc(long now, int soc, int limit) {
        int goal = localGoal(now,soc);
        if (goal <= 0) return null;
        String[] out = new String[HEADING];
        charging(out,goal,soc,limit);
        return out;
    }

    private static void charging(String[] out, int goal, int soc, int limit) {
        boolean ready = goal > 0 && soc >= goal;
        out[DC_TITLE] = ready ? "Ready to leave" : "";
        out[DC_GOAL] = goal > 0 ? Integer.toString(goal) : "";
        if (goal <= 0) out[DC_NOTE] = "";
        else if (ready) out[DC_NOTE] = limit > soc && limit <= 100 ? "Charging continues to " + limit + "%"
                : limit > 0 && soc >= limit ? "Charge limit reached" : "Still charging";
        else if (limit > 0 && goal > limit) out[DC_NOTE] = "Departure target exceeds charge limit";
        else out[DC_NOTE] = "Departure target " + goal + "%";
    }

    /** Separate numeric field so neither display needs to parse a translated label.
     * The previous provider sent a time label here while the APKs were being replaced. */
    public static int departureTarget(String[] route) {
        if (route == null || route.length <= DC_GOAL) return -1;
        String value = route[DC_GOAL];
        if (value == null || value.length() > 3 || value.isEmpty()) return -1;
        int result = 0;
        for (int i = 0; i < value.length(); i++) {
            int digit = value.charAt(i) - '0';
            if (digit < 0 || digit > 9) return -1;
            result = 10 * result + digit;
        }
        return result > 0 && result <= 100 ? result : -1;
    }

    public String[] home(long now, int soc, int limit, boolean dc, boolean miles) {
        if (!fresh(now)) return null;
        boolean estimate = energy != null && !awaitingState && forecast >= 0 && capacity > 0 && now >= forecast && now - forecast <= MAX_FORECAST;
        if (chargers == 0 && !estimate) return null;
        boolean positioned = position >= 0 && now >= position && now - position <= 30000;
        String confidence = !estimate ? "" : energy[1] == 2 ? "High confidence"
                : energy[1] == 1 ? "Estimate may vary" : "";
        int goal = dc ? localGoal(now,soc) : -1;
        String[] out = new String[HEADER + count * ROW];
        charging(out,goal,soc,limit);
        out[HEADING]="Route overview";
        out[NOTE]=goal <= 0 ? confidence : soc >= goal ? out[DC_TITLE]
                : limit > 0 && goal > limit ? "Above limit" : "+" + (goal-soc) + " pts";
        out[RANGE]=estimate && energy[0] > 0 ? String.valueOf(Math.round(energy[0]/(miles ? 1609.344 : 1000))) : "";
        for (int i=0; i<count; i++) {
            int pos = HEADER + i*ROW;
            int at = 2+6*i;
            boolean charger = duration[i]>0 || (power[i]>0 && target[i]>0);
            boolean destination = i == count-1 && !charger;
            out[pos+NAME] = destination ? "Destination" : stationNames[i] != null ? stationNames[i]
                    : i == 0 ? (charger ? "Next charger" : "Next stop")
                    : (charger ? "Charger " : "Stop ") + (i+1);
            int m = i==0 && positioned ? meters : estimate ? energy[at+4] : -1;
            int t = i==0 && positioned ? eta : estimate ? energy[at+5] : -1;
            String detail = m >= 0 ? distance(m,miles) : "";
            if (t > 0) {
                int min = (t+59)/60;
                detail = add(detail, (min >= 60 ? min/60 + " h " + min%60 : ""+min) + " min");
            }
            out[pos+DETAIL] = detail;
            out[pos+ARRIVE] = estimate && energy[at]>=0 ? pct(energy[at]) : "";
            out[pos+LEAVE] = charger && target[i]>0 ? leave(target[i]) : "";
            out[pos+TIME] = duration[i]>0 ? minutes(duration[i]) : "";
            out[pos+POWER] = charger && power[i]>0 ? rating(power[i]) : "";
        }
        return out;
    }

    // The standalone charging page and EV share the same three display fields.
    public static final int DC_TITLE=0, DC_NOTE=1, DC_GOAL=2;
    public static final int HEADING=3, NOTE=4, RANGE=5, HEADER=6, ROW=6;
    public static final int NAME=0, DETAIL=1, ARRIVE=2, LEAVE=3, TIME=4, POWER=5;

    private int goal(int wh) { return wh <= capacity ? (wh*100+capacity-1)/capacity : -1; }
    private String leave(int wh) {
        return goal(wh)>0 ? goal(wh)+"%" : String.format(Locale.US,"%.1f kWh",wh/1000f);
    }
    private static String minutes(int seconds) { return (seconds+59)/60 + " min"; }
    private static String rating(int watts) { return Math.round(watts/1000f) + " kW"; }

    /** Bounded protobuf reader. Only the numeric fields used above leave this parser. */
    private static final class Wire {
        final byte[] bytes;
        final int end;
        int at, key;
        Wire(byte[] b) {
            if (b == null || b.length > 16384) throw new IllegalArgumentException();
            bytes = b; end = b.length;
        }
        Wire(Wire p, int n) { bytes = p.bytes; at = p.at; end = at+n; p.at = end; }
        // Keep just the short station label before any comma or address line.
        // Never decode the final destination or let malformed text erase the plan.
        String stationName() {
            int stop = at;
            while (stop < end && bytes[stop] != ',' && bytes[stop] != 10 && bytes[stop] != 13) stop++;
            if (stop-at < 2 || stop-at > 144) return null;
            String name = new String(bytes,at,stop-at,java.nio.charset.Charset.forName("UTF-8")).trim();
            if (name.length()<2 || Character.isDigit(name.charAt(0))) return null;
            for (int i=0; i<name.length(); i++) {
                char ch=name.charAt(i);
                if (Character.isISOControl(ch) || ch==0xfffd || Character.getType(ch)==Character.FORMAT) return null;
            }
            return name;
        }
        boolean more() { return at < end; }
        long read() {
            long n = 0;
            for (int shift = 0; shift <= 63 && more(); shift += 7) {
                int b = bytes[at++] & 255;
                if (shift == 63 && b > 1) throw new IllegalArgumentException();
                n |= (long)(b & 127) << shift;
                if (b < 128) return n;
            }
            throw new IllegalArgumentException();
        }
        int tag() {
            long t = read();
            if (t < 8 || t > Integer.MAX_VALUE) throw new IllegalArgumentException();
            return key = (int)t;
        }
        int number(int max) {
            long n = read();
            if (n < -1 || n > max) throw new IllegalArgumentException();
            return (int)n;
        }
        Wire part() {
            int n = number(end-at);
            if (n < 0 || n > end-at) throw new IllegalArgumentException();
            return new Wire(this,n);
        }
        void skip() {
            switch (key & 7) {
                case 0: read(); return;
                case 1: at += 8; break;
                case 2: part(); return;
                case 5: at += 4; break;
                default: throw new IllegalArgumentException();
            }
            if (at > end) throw new IllegalArgumentException();
        }
    }
}
