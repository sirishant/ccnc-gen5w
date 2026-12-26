package dev.ccnc.charge;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import dev.ccnc.common.ChargeLight;

/** HMG Home hosts just the ambient worker. It never starts the parked power script. */
public final class ChargeWake extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!ChargeLight.on(c) && !c.getSharedPreferences("glow", Context.MODE_PRIVATE).contains("colour")) return;
        try { c.getPackageManager().getPackageInfo("com.hkmc.daudio.app.ev3", 0); }
        catch (android.content.pm.PackageManager.NameNotFoundException e) { return; }
        // The worker reads ignition itself. A broadcast cannot assert that the car is on.
        int s = i.getIntExtra("android.ibox.mode.EXTRA_ACC_STATUS", -1);
        if (s == 2 || s == 6 || s == 7 || s == 255) GlowService.start(c, false);
        else GlowService.start(c, true);
    }
}
