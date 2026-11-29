package dev.ccnc.ev;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Method;

/**
 * Battery and charging state from the unit's HEV service, read the way the stock EV app does:
 * {@code com.hkmc.hev.HEVManager.getHEVStatus(flag)} with the flag ids of HEVManager$HEVFlag
 * (framework, by reflection). Read-only: nothing here writes to the vehicle.
 * -1 (INVALID_VALUE) means the car hasn't reported that value.
 */
final class EvData {
    static final String TAG = "ccncEv";

    // HEVManager$HEVFlag ids.
    static final int DISPLAY_SOC = 0x19, ELECTRIC_DTE = 0x9, TOTAL_DTE = 0xb, TRIP_UNIT = 0xc,
            CHARGE_STATE = 0x7, CHARGING_REM_TIME = 0x15, TARGET_SOC_SLOW = 0x22, TARGET_SOC_QUICK = 0x23,
            FAST_CHARGING = 0x28, STD_CHA = 0x1c, ODOMETER = 0x1f, ECO_LEVEL = 0x8, DTE_WARNING = 0x18;

    static final class Snapshot {
        boolean live;
        int soc = -1, dte = -1, tripUnit = -1, chargeState = -1, remMin = -1, targetSlow = -1, targetQuick = -1,
                fast = -1, std = -1, odo = -1, eco = -1;
        int dteSlow = -1, dteQuick = -1, whDrive = -1, whElec = -1, whClimate = -1, whBatt = -1;
        String error;
        /** HEVManager.getLastDepartTimeNClimateSet() (28 ints) and getLastEconomicChargeTime() (12 ints), or null. */
        int[] depart, offPeak;

        /** Departure i (0/1): set, with hour, minute (car sends 10-minute steps) and Sun..Sat bits; layout as the stock EV3 DepartureNClimateData. */
        boolean departSet(int i) { return depart != null && depart.length == 28 && depart[i * 10 + 9] == 1; }
        int departHour(int i) { return depart[i * 10]; }
        int departMin(int i) { return depart[i * 10 + 1] * 10; }
        int departDays(int i) { int d = 0; for (int b = 0; b < 7; b++) if (depart[i * 10 + 2 + b] == 1) d |= 1 << b; return d; }
        /** Scheduled climate for departure i: on, temperature (°C or °F as the car sends it), defrost. */
        boolean climateOn(int i) { return depart != null && depart.length == 28 && depart[20 + i * 4] == 1; }
        boolean climateF(int i) { return depart[20 + i * 4 + 2] == 1; }
        float climateTemp(int i) {
            int raw = depart[20 + i * 4 + 1];
            if (raw < 2 || raw > 36) raw = 20;
            return climateF(i) ? 56 + raw : 14f + raw * 0.5f;
        }
        boolean climateDefrost(int i) { return depart[20 + i * 4 + 3] == 1; }
        /** Off-peak hours: mode 0 = not used, 1 = prioritise, 2 = only during off-peak (stock EconomicData). */
        boolean offPeakKnown() { return offPeak != null && offPeak.length == 12; }
        int offStartH() { return offPeak[0]; }
        int offStartM() { return offPeak[1] * 10; }
        int offEndH() { return offPeak[2]; }
        int offEndM() { return offPeak[3] * 10; }
        int offMode() { return offPeak[8]; }

        boolean charging() { return fast > 0 || std > 0; }
        boolean km() { return tripUnit != 2; } // car reported unit=1 with 351 range (km on a metric-market car: 351 mi at 76 % is impossible)
    }

    /**
     * The car reports the battery level and charge limits in 0.5 % steps (200 = 100 %), always: 38 % is 76. (The old
     * "halve only above 100" guess showed anything under 50 % doubled.) Outside 0..200 = no valid reading (-1).
     */
    // Whole percent as the cluster shows it: the half is dropped (157 = 78.5 % shows 78 there, not 79; checked on a car).
    static int half(int v) { return v >= 0 && v <= 200 ? v / 2 : -1; }

    private Object mgr;
    private Method get;
    private String error;

    EvData(Context ctx) {
        try {
            Class<?> c = Class.forName("com.hkmc.hev.HEVManager");
            mgr = c.getConstructor(Context.class).newInstance(ctx);
            get = c.getMethod("getHEVStatus", int.class);
            // Ask the car for the schedule frames once (read requests, as the stock EV app does on start).
            for (String m : new String[]{"getDepartTimeNClimateSet", "getEconomicChargeTime"})
                try { c.getMethod(m).invoke(mgr); } catch (Throwable ignored) { }
        } catch (Throwable t) {
            Log.i(TAG, "no HEV service: " + t);
            error = "unavailable";
        }
    }


    boolean available() { return mgr != null; }

    /** Made-up values for the preview mode (no car): a typical evening at 76 %, charging optional. */
    static Snapshot demo(boolean charging) {
        Snapshot s = new Snapshot();
        s.soc = 76; s.dte = 351; s.tripUnit = 1; s.chargeState = charging ? 1 : 0; s.remMin = charging ? 95 : 0;
        s.targetSlow = 90; s.targetQuick = 80; s.fast = 0; s.std = charging ? 1 : 0; s.dteSlow = 412; s.dteQuick = 366;
        s.whDrive = 8400; s.whElec = 1300; s.whClimate = 2100; s.whBatt = 600;
        s.depart = new int[28];
        int[] d1 = {7, 3, 0, 1, 1, 1, 1, 1, 0, 1}; // 7:30, weekdays, set
        System.arraycopy(d1, 0, s.depart, 0, 10);
        s.depart[20] = 1; s.depart[21] = 12; s.depart[23] = 1; // climate 20.0 °C + defog
        s.offPeak = new int[]{23, 0, 6, 0, 0, 0, 0, 0, 1, 0, 0, 0};
        s.live = true;
        return s;
    }

    private int[] arr(String name) {
        try { Object o = mgr.getClass().getMethod(name).invoke(mgr); return o instanceof int[] ? (int[]) o : null; }
        catch (Throwable t) { return null; }
    }

    private int wh(int flag) { int v = read(flag); return v < 0 || v == 255 || v >= 65535 ? -1 : v; }

    private int read(int flag) {
        try { return ((Number) get.invoke(mgr, flag)).intValue(); } catch (Throwable t) { return -1; }
    }

    private String lastEnergy = "";

    /**
     * Creta fork: the Creta Electric's car reports CAN DB generation 0 (its stock EV3 logs "CanDBGeneration : 0"), and
     * for that the stock EV3 app (a.f.cu(), "Electricity Use") doesn't read the trip-sum flags above (they stay 0 on
     * this car) but HEVManager.getDrivingHistory() and getCO2Rdc(), all in Wh:
     *   drivetrain  = history[0] - history[1]                 (both 65535: no value)
     *   climate     = history[2] - DATC_BATTERYPOWSUM_WH (0x34)
     *   electronics = history[3] x 10                         (2550: none)
     *   battery     = CO2Rdc[3] x 100 when VCMS_RDY (0x3c) reads 1 (stock: once it has), else x 10, + 0x34
     * (generation 2 and later: the flags above, as upstream). Stock's own log of the same sums on this car
     * (mPwrSumMot / Cli / Bat / Other, Nov 2026) rose about 1 Wh per 10 s for climate while parked with A/C on.
     * Read-only (cached values in the HEV service); every change of the raw values is logged as "ccncEv energy".
     */
    private void cretaEnergy(Snapshot s) {
        int gen = -1;
        try { gen = ((Number) mgr.getClass().getMethod("getCanDBGenerationInfo").invoke(mgr)).intValue(); } catch (Throwable ignored) { }
        int[] h = arr("getDrivingHistory"), co2 = arr("getCO2Rdc");
        int bat34 = read(0x34), vcms = read(0x3c);
        String raw = "gen=" + gen + " history=" + java.util.Arrays.toString(h) + " co2Rdc=" + java.util.Arrays.toString(co2)
                + " 0x34=" + bat34 + " vcmsRdy=" + vcms + " flags 0x47/48/49/42/44=" + s.whDrive + "/" + s.whElec + "/" + s.whClimate + "/" + s.whBatt;
        if (gen >= 0 && gen < 2 && h != null && h.length >= 4) {
            boolean b34 = bat34 >= 0 && bat34 < 65535;
            s.whDrive = h[0] == 65535 && h[1] == 65535 ? -1 : pos(h[0] - h[1]);
            s.whClimate = pos(h[2] - (b34 ? bat34 : 0));
            s.whElec = h[3] == 255 ? 0 : pos(h[3] * 10);
            s.whBatt = co2 != null && co2.length >= 4 ? pos(co2[3] * (vcms == 1 ? 100 : 10) + (b34 ? bat34 : 0)) : -1;
            raw += " -> drive/elec/climate/batt " + s.whDrive + "/" + s.whElec + "/" + s.whClimate + "/" + s.whBatt + " Wh (stock EV3 old-generation sums)";
        } else raw += " (upstream flags)";
        if (!raw.equals(lastEnergy)) { lastEnergy = raw; Log.i(TAG, "energy " + raw); }
    }

    private static int pos(int v) { return v < 0 ? -1 : v; }

    Snapshot snapshot() {
        Snapshot s = new Snapshot();
        if (mgr == null) { s.error = error; return s; }
        s.soc = half(read(DISPLAY_SOC));
        int e = read(ELECTRIC_DTE), t = read(TOTAL_DTE);
        s.dte = e >= 0 ? e : t;
        s.tripUnit = read(TRIP_UNIT);
        String dteSrc = "";
        if (dev.ccnc.common.Creta.is()) {
            // Creta fork: ELECTRIC_DTE stays 0 here (the screen showed 0 km); the range is in ADDED_DIST_DATC_OFF.
            int packed = read(dev.ccnc.common.Creta.ADDED_DIST_DATC_OFF), off = read(dev.ccnc.common.Creta.DISPLAY_DTE_OFF);
            s.dte = dev.ccnc.common.Creta.range(packed, off, s.tripUnit);
            dteSrc = " (Creta 0x26=" + packed + " 0x27=" + off + " 0x9/0xb=" + e + "/" + t + ")";
        }
        s.chargeState = read(CHARGE_STATE);
        s.remMin = read(CHARGING_REM_TIME);
        s.targetSlow = half(read(TARGET_SOC_SLOW));
        s.targetQuick = half(read(TARGET_SOC_QUICK));
        s.fast = read(FAST_CHARGING);
        s.std = read(STD_CHA);
        s.odo = read(ODOMETER);
        s.eco = read(ECO_LEVEL);
        s.dteSlow = read(0x20);
        s.dteQuick = read(0x21);
        // Trip energy sums (Wh): motors 0x47/0x48, LDC load 0x49, climate 0x42, battery heating 0x44. 255/65535 = signal invalid.
        int m1 = wh(0x47), m2 = wh(0x48);
        s.whDrive = m1 >= 0 && m2 >= 0 ? m1 + m2 : -1;
        s.whElec = wh(0x49);
        s.whClimate = wh(0x42);
        s.whBatt = wh(0x44);
        if (dev.ccnc.common.Creta.is()) cretaEnergy(s);
        s.depart = arr("getLastDepartTimeNClimateSet");
        s.offPeak = arr("getLastEconomicChargeTime");
        s.live = s.soc >= 0 || s.dte >= 0;
        Log.i(TAG, "soc=" + s.soc + " dte=" + s.dte + dteSrc + " unit=" + s.tripUnit + " chg=" + s.chargeState + " rem=" + s.remMin
                + " tgt=" + s.targetSlow + "/" + s.targetQuick + " fast=" + s.fast + " std=" + s.std + " odo=" + s.odo + " eco=" + s.eco
                + " depart=" + java.util.Arrays.toString(s.depart) + " offpeak=" + java.util.Arrays.toString(s.offPeak));
        return s;
    }
}
