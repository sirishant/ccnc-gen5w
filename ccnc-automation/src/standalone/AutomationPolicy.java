package dev.ccnc.automation;

import android.content.Context;

/** Preserve the original action set on standalone builds. */
final class AutomationPolicy {
    private AutomationPolicy() {}
    static boolean canRun(Context c) { return true; }
}
