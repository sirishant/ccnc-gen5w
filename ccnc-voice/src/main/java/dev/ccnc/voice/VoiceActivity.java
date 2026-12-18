package dev.ccnc.voice;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

/**
 * Opens ccNC Voice's window (VoiceOverlay) and gets out of the way. Voice itself is a window over the current screen,
 * not this activity, so CarPlay or any app underneath keeps running. Kept for starts by hand and for asking for the
 * microphone on Android 6+ (emulator); the wheel button starts KeepWarm directly.
 *   am start -n dev.ccnc.voice/.VoiceActivity --es text "heat my seat"
 */
public final class VoiceActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        boolean fixture = (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && (getIntent().getStringExtra("wav") != null || getIntent().getStringExtra("text") != null);
        if (!fixture && Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.RECORD_AUDIO }, 1);
            return;
        }
        handOff();
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) handOff();
        else finish();
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handOff(); }

    private void handOff() {
        try {
            // HMG-API opens the activity on a hold. Only forward the debug fixture inputs, never arbitrary extras.
            Intent i = new Intent(this, KeepWarm.class).setAction(KeepWarm.OPEN);
            if (VoiceFiles.integrated(this) || getIntent().getStringExtra(VoiceOverlay.EXTRA_KEY) != null)
                i.putExtra(VoiceOverlay.EXTRA_KEY, "hold");
            if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                if (getIntent().hasExtra("text")) i.putExtra("text", getIntent().getStringExtra("text"));
                if (getIntent().hasExtra("wav")) i.putExtra("wav", getIntent().getStringExtra("wav"));
            }
            startService(i);
        } catch (Throwable t) { android.util.Log.w(Brain.TAG, "voice", t); }
        finish();
    }
}
