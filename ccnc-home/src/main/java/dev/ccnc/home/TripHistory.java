package dev.ccnc.home;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.lang.reflect.Method;

/** Creta CAN 0. Use Home's existing trip lifecycle. Persist completed intervals only, without raw trip counters. */
public final class TripHistory extends ContentProvider {
    private static final Handler timer = new Handler(Looper.getMainLooper());
    private static final Consumption bins = new Consumption();
    private static Context app;
    private static boolean active, busy, off;
    private static int epoch;
    private static boolean restored;
    private static final String KEY = "halfUnitsV1";
    private static volatile int lastOdo = -1;
    private static long lastMove;
    private static volatile boolean unsupported;
    private static Object manager;
    private static Method status, history, co2;
    private static boolean vcms;

    static void power(Context c, Intent i) {
        if (i == null) return;
        String a = i.getAction();
        if (StartupProfile.ACC.equals(a)) {
            int v = i.getIntExtra("android.ibox.mode.EXTRA_ACC_STATUS", -1);
            if (v == 2 || v == 6 || v == 7 || v == 255) {
                off = true;
                active = false;
                epoch++;
                synchronized (bins) { save(true); bins.endTrip(); lastOdo = -1; }
                timer.removeCallbacks(poll);
                return;
            }
            if (v != 0 && v != 1) return;
        } else if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !StartupProfile.POWER_ON.equals(a)
                && !StartupProfile.SHOW_CONSENT.equals(a)) return;
        if (off && Intent.ACTION_BOOT_COMPLETED.equals(a)) return;
        off = false;
        start(c);
    }

    private static void start(Context c) {
        if (active || off) return;
        app = c.getApplicationContext();
        active = true;
        timer.postDelayed(poll, 3000);
    }

    // Called with bins locked. Batch writes every kilometre and flush on ACC off.
    private static void save(boolean stopping) {
        if (app == null || !bins.needsSave(stopping)) return;
        try {
            app.getSharedPreferences("consumption", Context.MODE_PRIVATE)
                    .edit().putString(KEY, bins.snapshot()).apply();
            bins.saved();
        } catch (RuntimeException ignored) { /* Retry on the next sample. */ }
    }

    private static int read(int flag) throws Exception {
        return ((Number) status.invoke(manager, flag)).intValue();
    }

    // One worker at a time, using Android's pool. Keep vehicle calls off the Home and volume threads.
    private static final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!active || unsupported) return;
            timer.postDelayed(this, SystemClock.elapsedRealtime() - lastMove > 60000 ? 5000 : 2000);
            if (busy) return;
            busy = true;
            final int trip = epoch;
            try { android.os.AsyncTask.THREAD_POOL_EXECUTOR.execute(new Runnable() {
                @Override public void run() {
                    try { sample(trip); }
                    catch (ClassNotFoundException | NoSuchMethodException missing) { unsupported = true; }
                    catch (Exception unavailable) { manager = null; }
                    finally { timer.post(new Runnable() { public void run() { busy = false; } }); }
                }
            }); } catch (java.util.concurrent.RejectedExecutionException full) { busy = false; }
        }
    };

    private static void sample(final int trip) throws Exception {
        // Load once on the sampling worker, even if the vehicle service is still starting.
        if (!restored) {
            try {
                String data = app.getSharedPreferences("consumption", Context.MODE_PRIVATE).getString(KEY, null);
                synchronized (bins) { bins.restore(data); }
            } catch (RuntimeException ignored) { }
            restored = true;
        }
        if (manager == null) {
            Class<?> cls = Class.forName("com.hkmc.hev.HEVManager");
            status = cls.getMethod("getHEVStatus", int.class);
            history = cls.getMethod("getDrivingHistory");
            co2 = cls.getMethod("getCO2Rdc");
            Object candidate = cls.getConstructor(Context.class).newInstance(app);
            int gen = ((Number) cls.getMethod("getCanDBGenerationInfo").invoke(candidate)).intValue();
            if (gen >= 2) unsupported = true;
            if (gen != 0 && gen != 1) return;
            manager = candidate;
        }
        final int odo = read(0x1f);
        if (odo <= 0 || odo >= 0xffffff) return;
        if (odo == lastOdo) {
            synchronized (bins) { bins.stationary(SystemClock.elapsedRealtime()); }
            return;
        }
        final int unit = read(0xc);
        int[] h = (int[]) history.invoke(manager);
        int[] b = (int[]) co2.invoke(manager);
        if (h == null || h.length < 4 || b == null || b.length < 4 || b[3] < 0 || b[3] >= 255
                || h[0] < 0 || h[0] >= 65535 || h[1] < 0 || h[1] >= 65535
                || h[2] < 0 || h[2] >= 65535 || h[3] < 0 || h[3] >= 255 || (unit != 1 && unit != 2)) return;
        vcms |= read(0x3c) == 1;
        int heater = read(0x34);
        if (heater < 0 || heater >= 65535) heater = 0;
        final int draw = h[0], recovered = h[1];
        // Climate includes the heater already. Match EvData.energyGen1 without double counting.
        final int net = draw - recovered + Math.max(h[2], heater) + h[3]*10 + b[3]*(vcms ? 100 : 10);
        final long now = SystemClock.elapsedRealtime();
        timer.post(new Runnable() {
            public void run() {
                if (trip != epoch || !active) return;
                synchronized (bins) {
                    bins.sample(now, unit, odo, draw, recovered, net);
                    lastOdo = odo;
                    lastMove = now;
                    save(false);
                }
            }
        });
    }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        final Context c = getContext();
        if (!"history".equals(method) ||
                c.getPackageManager().checkSignatures(Binder.getCallingUid(), android.os.Process.myUid())
                    != android.content.pm.PackageManager.SIGNATURE_MATCH) return null;
        timer.post(new Runnable() { public void run() { start(c); } });
        Bundle result = new Bundle();
        synchronized (bins) {
            result.putInt("units", bins.units());
            result.putInt("tripTicks", bins.tripTicks());
            result.putFloat("tripMean", bins.tripMean());
            result.putFloatArray("trip", bins.tripValues());
            result.putBooleanArray("tripStarts", bins.tripBreaks());
            result.putBooleanArray("starts", bins.breaks());
            result.putFloatArray("bins", bins.history());

        }
        return result;
    }
    public boolean onCreate() { return true; }
    public String getType(Uri uri) { return null; }
    public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    public int delete(Uri uri, String s, String[] a) { return 0; }
    public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
