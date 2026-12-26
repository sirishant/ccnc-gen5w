package dev.ccnc.home;

import java.util.Arrays;

/** Raw Wh per distance unit. Each slot covers a tenth of a km or mile. */
final class Consumption {
    private static final int SIZE = 500;
    private final float[] bins = new float[SIZE];
    private final boolean[] starts = new boolean[SIZE];
    private int count, unit, last = -1, dirty;
    private long lastTime, base, lastDraw, lastRecovered;
    private boolean anchored, newRun = true;

    // Bound the provider payload for long drives. Completed adjacent distance
    // intervals merge in pairs, and the unfinished tail keeps its true weight.
    private final float[] trip = new float[SIZE];
    private final boolean[] tripStarts = new boolean[SIZE];
    private int tripSize, stride = 1, tail;
    private double sum;
    int tripTicks() { return tripSize == 0 ? 0 : (tripSize - 1) * stride + tail; }
    float tripMean() { return tripSize == 0 ? Float.NaN : (float)(sum / tripTicks()); }
    float[] tripValues() { return Arrays.copyOf(trip, tripSize); }
    boolean[] tripBreaks() { return Arrays.copyOf(tripStarts, tripSize); }
    void endTrip() {
        disconnect();
        tripSize = tail = 0;
        stride = 1;
        sum = 0;
    }
    private void record(float value, boolean start) {
        if (tripSize == SIZE && tail == stride) {
            tripSize /= 2;
            for (int i = 0; i < tripSize; i++) {
                trip[i] = (trip[2*i] + trip[2*i+1]) * .5f;
                tripStarts[i] = tripStarts[2*i] || tripStarts[2*i+1];
            }
            stride *= 2;
            tail = stride;
        }
        if (tripSize == 0 || tail == stride) {
            tripStarts[tripSize] = false;
            trip[tripSize++] = 0;
            tail = 0;
        }
        tripStarts[tripSize-1] |= start;
        trip[tripSize-1] += (value - trip[tripSize-1]) / ++tail;
        sum += value;
    }

    float[] history() { return Arrays.copyOf(bins, count); }
    boolean[] breaks() { return Arrays.copyOf(starts, count); }
    int units() { return unit; }
    boolean needsSave(boolean stopping) { return dirty >= 10 || (stopping && dirty > 0); }
    void saved() { dirty = 0; }

    void stationary(long now) { if (now - lastTime <= 20000) lastTime = now; }
    void disconnect() { last = -1; anchored = false; newRun = true; }

    String snapshot() {
        StringBuilder out = new StringBuilder("v2,").append(unit);
        for (int i = 0; i < count; i++) {
            out.append(',');
            if (starts[i]) out.append('|');
            out.append(bins[i]);
        }
        return out.toString();
    }

    void restore(String data) {
        if (data == null || data.length() > 10000) return;
        String[] parts = data.split(",", -1);
        boolean old = !"v2".equals(parts[0]);
        if (parts.length < 2 || parts.length > (old ? 22 : SIZE + 2)) return;
        try {
            int u = Integer.parseInt(parts[old ? 0 : 1]);
            int mask = old ? Integer.parseInt(parts[1]) : 0;
            if ((u != 1 && u != 2) || mask < 0 || (old && mask >= (1 << (parts.length - 2)))) return;
            Consumption parsed = new Consumption();
            for (int i = 2; i < parts.length; i++) {
                String token = parts[i];
                boolean start = old ? (mask & (1 << (i-2))) != 0 : token.startsWith("|");
                float v = Float.parseFloat(!old && start ? token.substring(1) : token);
                if (Math.abs(v) > 2000000f) return;
                // Preserve the distance and energy of each legacy half-unit mean.
                parsed.append(v, old ? 5 : 1, start);
            }
            disconnect();
            count = parsed.count;
            unit = u;
            System.arraycopy(parsed.bins, 0, bins, 0, count);
            System.arraycopy(parsed.starts, 0, starts, 0, count);
            dirty = 0;
        } catch (NumberFormatException ignored) { }
    }

    void sample(long now, int units, int odo, long draw, long recovered, long net) {
        if ((units != 1 && units != 2) || odo <= 0 || odo >= 0xffffff || draw < 0 || recovered < 0) {
            disconnect();
            return;
        }
        if (units != unit) {
            if (count > 0) dirty = 10;
            count = 0;
            unit = units;
            endTrip();
        }
        if (last >= 0 && (odo < last || now - lastTime > 20000 || draw < lastDraw
                || recovered < lastRecovered || odo > last + 3)) disconnect();
        if (last >= 0 && odo != last) {
            // First transition anchors a complete interval. For missed ticks
            // assign the measured interval mean without inventing peaks.
            int ticks = odo - last;
            if (anchored) {
                float value = 10f * (net - base) / ticks;
                append(value, ticks, newRun);
                for (int i = 0; i < ticks; i++) record(value, newRun && i == 0);
                newRun = false;
            }
            else anchored = true;
            base = net;
        }
        last = odo;
        lastTime = now;
        lastDraw = draw;
        lastRecovered = recovered;
    }

    private void append(float value, int ticks, boolean start) {
        int drop = count + ticks - SIZE;
        if (drop > 0) {
            count -= drop;
            System.arraycopy(bins, drop, bins, 0, count);
            System.arraycopy(starts, drop, starts, 0, count);
        }
        for (int i = 0; i < ticks; i++) {
            bins[count] = value;
            starts[count++] = start && i == 0;
        }
        dirty += ticks;
    }
}
