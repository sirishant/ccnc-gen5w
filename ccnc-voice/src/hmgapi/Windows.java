package dev.ccnc.voice;

import android.content.Context;

/** HMG-API has no verified window command or position service for the Creta. */
final class Windows {
    private Windows() {}
    static void watch(Context c) { }
    static Act.Answer run(Context c, String intent, Brain.Meaning m) {
        return new Act.Answer("Window controls are unavailable. Use the door switches.");
    }
}
