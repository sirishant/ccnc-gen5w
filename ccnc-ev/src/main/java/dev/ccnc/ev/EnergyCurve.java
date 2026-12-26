package dev.ccnc.ev;

/** Smooth the trace only. Missing samples and ignition boundaries split runs. */
final class EnergyCurve {
    final float[] values = new float[500];
    int count;
    float mean;

    void update(float[] raw, boolean[] starts, int offset, int size, int radius) {
        double sum = 0;
        count = 0;
        for (int i = 0; i < size; i++) {
            int index = offset + i;
            float v = raw[index];
            if (Float.isNaN(v)) { values[i] = v; continue; }
            count++;
            sum += v;
            int weight = radius + 1;
            float total = v * weight;
            for (int direction = -1; direction <= 1; direction += 2) {
                for (int d = 1; d <= radius; d++) {
                    int k = i + direction * d;
                    if (k < 0 || k >= size || Float.isNaN(raw[offset+k])) break;
                    if (starts != null && starts[offset+k+(direction < 0 ? 1 : 0)]) break;
                    int w = radius + 1 - d;
                    total += raw[offset+k] * w;
                    weight += w;
                }
            }
            values[i] = total / weight;
        }
        mean = count == 0 ? Float.NaN : (float)(sum / count);
    }
}
