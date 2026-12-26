package dev.ccnc.common;

/** Packed range frame used by EV3 when electric and total DTE are unavailable. */
public final class Creta {
    private Creta() {}

    /** HEVManager$HEVFlag ids for the Creta's range: packed range frame, and the car's "don't show the range" bit. */
    public static final int ADDED_DIST_DATC_OFF = 0x26, DISPLAY_DTE_OFF = 0x27;

    /**
     * The range the car shows, from HEVManager.getHEVStatus(ADDED_DIST_DATC_OFF) and (DISPLAY_DTE_OFF). The Creta
     * never sends ELECTRIC_DTE (0x9 reads 0, TOTAL_DTE 0xb 65535: HEVService never logs a set for either); its stock
     * EV3 app (a.f.g) takes the range from this packed frame instead: bits 8..23 = the range now, in km, bits 0..7 =
     * the extra km with the climate off. Its screen shows "---" while DISPLAY_DTE_OFF is 1 and converts km to miles
     * (x 0.6213592) when the trip unit is 2. Car logs: EV3's own "dte_cur" equals bits 8..23 (46082 -> 180, 72465 -> 283)
     * and HSCAN's ableDriveDistance(km) at the same battery level reads the same (147 at 36.5 %, 180-183 at 55 %).
     *
     * @return the range in the trip unit, or -1 when the car reports none (no frame yet, 0 at start-up, or hidden)
     */
    public static int range(int packed, int dteOff, int tripUnit) {
        if (dteOff == 1 || packed <= 0) return -1;
        int km = (packed >> 8) & 0xFFFF;
        if (km > 1000) return -1;   // not a range (no Creta goes 1000 km)
        return tripUnit == 2 ? Math.round(km * 0.6213592f) : km;
    }
}
