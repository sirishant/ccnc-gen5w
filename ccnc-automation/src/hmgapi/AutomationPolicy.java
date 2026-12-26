package dev.ccnc.automation;

import android.content.Context;
import android.os.IBinder;

/** Screen changes also check the Creta factory camera, including manual AVM. */
final class AutomationPolicy {
    private AutomationPolicy() {}

    // Only invoked on the routine worker, never on idle ticks or from the UI.
    static boolean canRun(Context c) {
        try {
            if (Runner.reversing || !Signals.onCar(c)) return false;
            // ModeManager.isRearViewOn() masks a missing service or RemoteException as false.
            // Read the same named method through the typed interface to distinguish failure.
            Object binder = Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class).invoke(null, "com.hkmc.micom.mode");
            if (binder == null) return false;
            Object svc = Class.forName("com.hkmc.mode.IModeManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, binder);
            return svc != null && Boolean.FALSE.equals(Class.forName("com.hkmc.mode.IModeManager")
                    .getMethod("isRearViewOn").invoke(svc)) && !Runner.reversing;
        } catch (Exception | LinkageError unavailable) {
            return false;
        }
    }
}
