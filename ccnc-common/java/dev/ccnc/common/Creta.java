package dev.ccnc.common;

/**
 * Creta fork: the Hyundai Creta Electric (India, firmware product SU2IEV). The few places where this car needs other
 * values than upstream's (climate encodings seen on the car, settings writes limited to confirmed items) ask this.
 * Everything else is upstream ccNC unchanged. See creta/README in this branch for the list of differences.
 */
public final class Creta {
    private Creta() {}

    private static Boolean is;

    /** True on the Creta Electric (ro.build.product starts with SU2IEV). */
    public static synchronized boolean is() {
        if (is == null) {
            String p = "";
            try {
                Object v = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class)
                        .invoke(null, "ro.build.product", "");
                if (v != null) p = ((String) v).trim();
            } catch (Throwable ignored) { }
            is = p.toUpperCase(java.util.Locale.US).startsWith("SU2IEV");
        }
        return is;
    }
}
