package dev.ccnc.charge;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import dev.ccnc.common.RoutePlan;

/** Volatile, read-only vehicle data. No queryable route history. */
public final class RouteProvider extends ContentProvider {
    private static final RoutePlan plan = new RoutePlan();

    @Override public boolean onCreate() { return true; }
    private boolean caller(int uid, String pkg) {
        try { return getContext().getPackageManager().getApplicationInfo(pkg, 0).uid == uid; }
        catch (PackageManager.NameNotFoundException absent) { return false; }
    }

    static String[] dc(int soc, int limit) {
        synchronized (plan) { return plan.dc(SystemClock.elapsedRealtime(), soc, limit); }
    }

    @Override public Bundle call(String method, String arg, Bundle in) {
        int uid = Binder.getCallingUid();
        Bundle out = new Bundle();
        if ("read".equals(method) && caller(uid, "dev.ccnc.ev") &&
                getContext().getPackageManager().checkSignatures(uid, android.os.Process.myUid()) == PackageManager.SIGNATURE_MATCH) {
            synchronized (plan) {
                out.putStringArray("itinerary",plan.home(SystemClock.elapsedRealtime(),in.getInt("soc",-1),
                        in.getInt("limit",-1),in.getBoolean("dc"),in.getBoolean("miles")));
            }
        } else if ("stock".equals(method) && caller(uid, "com.google.android.projection.sink")) {
            synchronized (plan) {
                int type = in.getInt("type");
                long now = SystemClock.elapsedRealtime();
                int cap = in.getInt("capacity",-1);
                if (type == 0x8008) plan.energy(in.getIntArray("waypoints"), cap, now);
                else if (type == 0x8006) plan.route(in.getByteArray("data"), cap, now,
                        in.getIntArray("waypoints"), in.getLong("received",-1));
                else if (type != 0) plan.stock(type, in.getByteArray("data"), cap, now);
                else plan.clear();
            }
        } else throw new SecurityException("Unsupported route caller");
        return out;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri uri,String[] columns,String where,String[] args,String order) { return null; }
    @Override public Uri insert(Uri uri,ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri,ContentValues v,String where,String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri,String where,String[] args) { throw new UnsupportedOperationException(); }
}
