package dev.ccnc.hmgapi;

import android.content.Context;
import android.net.Uri;
import android.os.*;
import hmgapi.hook.*;
import java.io.*;

/** Observe the existing projection listener. No IPC, file access or decoding on the AA thread. */
final class RouteHook extends Handler {
    private final ModContext mod;
    private final Context app;
    // Only numeric fields on the existing route worker. Android can replace
    // the charge APK mid-route without restarting the projection process.
    private int[] summary;
    private long received;
    private static final Uri URI = Uri.parse("content://dev.ccnc.charge.route");

    static void install(ModContext mod, LoadedApp app) {
        HandlerThread thread = new HandlerThread("ccnc-route", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        final RouteHook hook = new RouteHook(thread.getLooper(), mod, app.context);
        for (final String point : new String[]{"androidauto.NavigationStatus.status", "androidauto.Receiver.destroy",
                "androidauto.ReceiverService.disconnected"}) {
            try {
                mod.hook(app.classLoader, point, new MethodHook() {
                    @Override protected void beforeHookedMethod(Param p) {
                        if (!point.endsWith(".status") || p.args.length == 0 || !Integer.valueOf(1).equals(p.args[0]))
                            hook.reset();
                    }
                });
            } catch (Throwable missing) { mod.error("Route reset unavailable for " + point, missing); }
        }
        mod.hook(app.classLoader, "androidauto.NavigationStatus.nextTurn", new MethodHook() {
            @Override protected void beforeHookedMethod(Param p) {
                if (p.args.length > 2 && Integer.valueOf(33).equals(p.args[2]) && p.args[0] instanceof String)
                    hook.receive((String)p.args[0]);
            }
        });
    }
    private RouteHook(Looper looper, ModContext m, Context c) { super(looper); mod = m; app = c; }

    private synchronized void reset() {
        removeCallbacksAndMessages(null);
        sendEmptyMessage(0);
    }
    private synchronized void receive(String dump) {
        if (dump.length() < 2) return;
        int type = dump.startsWith("E ") ? 0x8008 : dump.startsWith("S ") ? 0x8006 : dump.startsWith("P ") ? 0x8007 : 0;
        if (type == 0) return;
        removeMessages(type);
        if (type == 0x8006) removeMessages(0x8007);
        obtainMessage(type, dump.length() <= 1212 ? dump : "").sendToTarget();
    }
    private int capacity() {
        try {
            BufferedReader r = new BufferedReader(new FileReader(new File(app.getFilesDir(), "capacity_wh")));
            try { return Integer.parseInt(r.readLine().split(" ")[0]); }
            finally { r.close(); }
        } catch (Exception unavailable) { return -1; }
    }
    @Override public void handleMessage(Message event) {
        try {
            if (event.what == 0 || SystemClock.elapsedRealtime() - received > 90000) summary = null;
            if (!mod.enabled()) { summary = null; return; }
            byte[] data = EnergyForecast.unpack((String)event.obj);
            if (event.what == 0x8008) {
                EnergyForecast f = EnergyForecast.parse(data);
                summary = f == null ? null : f.summary();
                received = SystemClock.elapsedRealtime();
            }
            if (!CcncHooks.ours(app, "dev.ccnc.charge")) return;
            Bundle b = new Bundle();
            b.putInt("type", event.what);
            if (event.what == 0x8006 || event.what == 0x8008) {
                b.putInt("capacity", capacity());
                if (summary != null) {
                    b.putIntArray("waypoints", summary);
                    b.putLong("received", received);
                }
            }
            if (event.what != 0x8008) b.putByteArray("data", data);
            app.getContentResolver().call(URI, "stock", null, b);
        } catch (Throwable unavailable) { /* Optional display. Expire on lost updates. */ }
    }
}
