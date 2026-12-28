package dev.ccnc.settings.sections;

import android.content.Context;
import android.content.Intent;
import android.util.Log;
import dev.ccnc.common.Notice;
import dev.ccnc.settings.api.Category;
import dev.ccnc.settings.api.Host;
import dev.ccnc.settings.api.Page;
import dev.ccnc.settings.api.Section;
import dev.ccnc.settings.sections.VehicleSectionUsm.Node;
import hmgapi.client.HmgApi;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Creta 260902. Keep all vehicle IPC off the UI thread. Charge limits display the pending selection until readback. */
final class CretaEv {
    private static final String TAG = "ccncSetup";
    private static final String AC = "charge.target_ac", DC = "charge.target_dc", MODE = "hv.conditioning";
    private static final String ACTIVE = "hv.conditioning_active", READY = "hv.ready";
    private static final String TEMP = "hv.battery_temp_min", STATE = "conditioning.state";
    private static final String EV = VehicleSectionUsm.EV_PKG;
    private static final String[] LIMITS = {"50%", "60%", "70%", "80%", "90%", "100%"};
    private static final AtomicBoolean writing = new AtomicBoolean();
    private final HmgApi api = HmgApi.connect();
    private final VehicleSectionUsm table;
    private final List<Node> nodes = new ArrayList<>();
    private Map<String,String> values = java.util.Collections.emptyMap();
    private boolean loading;
    private long lastRead = -10000;

    /** Quick Control polling is read-only. Missing readings never mean the pack is idle. */
    static void status(android.os.Bundle out, boolean check, boolean temp) throws Exception {
        HmgApi h = HmgApi.connect();
        Map<String,String> live;
        // Only retry a read, never a voice command that changes the car.
        for (int attempt=0;;attempt++) {
            try {
                live = temp ? h.vehicle(MODE, ACTIVE, STATE, TEMP) : h.vehicle(MODE, ACTIVE, STATE);
                break;
            } catch (HmgApi.HmgApiException pending) {
                if (attempt >= 2 || !String.valueOf(pending.getMessage()).contains("isn't running")) throw pending;
                Thread.sleep(350L*(attempt+1));
            }
        }
        String mode = live.get(MODE), active = live.get(ACTIVE), state = live.get(STATE);
        if (check && ("1".equals(mode) || "2".equals(mode))) out.putBoolean("offered", true);
        if ("stopping".equals(state)) out.putInt("state", 3);
        else if ("1".equals(active)) out.putInt("state", 2);
        else if ("waiting".equals(state) || "requested".equals(state) || "active".equals(state)) out.putInt("state", 1);
        else if ("0".equals(active) && ("off".equals(state) || "ended".equals(state) || "timed_out".equals(state)))
            out.putInt("state", 0);
        String c = live.get(TEMP);
        if (temp && c != null && c.matches("-?[0-9]{1,2}")) out.putInt("celsius", Integer.parseInt(c));
    }

    static String voice(String[] why, String cmd) {
        boolean start = "ev.condition_on".equals(cmd);
        if (!start && !"ev.condition_off".equals(cmd)) return refusal(why, "unsupported");
        if (!writing.compareAndSet(false, true)) return refusal(why, "busy");
        try {
            HmgApi h = HmgApi.connect();
            if (start) {
                Map<String, String> live = h.vehicle(MODE, READY, ACTIVE, STATE);
                if ("stopping".equals(live.get(STATE))) return refusal(why, "busy");
                if ("1".equals(live.get(MODE))) return refusal(why, "mode_off");
                if ("0".equals(live.get(READY))) return refusal(why, "not_ready");
                if ("1".equals(live.get(ACTIVE))) return refusal(why, "running");
                if (!"2".equals(live.get(MODE)) || !"1".equals(live.get(READY)) || !"0".equals(live.get(ACTIVE)))
                    return refusal(why, "no_reading");
            }
            if (!start) {
                String owner = h.command("conditioning", "status");
                if (!owner.startsWith("ok ")) return refusal(why, reason(owner));
                if (!owner.endsWith(" (ccnc-creta)")) return refusal(why, "other_owner");
            }
            String result = h.command("conditioning", start ? "start" : "stop");
            if (!(start ? "ok conditioning started" : "ok conditioning stopped").equals(result))
                return refusal(why, reason(result));
            return start ? "Battery conditioning requested." : "Cancellation requested.";
        } catch (Exception e) {
            return refusal(why, reason(String.valueOf(e.getMessage())));
        } finally { writing.set(false); }
    }

    private static String refusal(String[] why, String code) {
        if (why != null) why[0] = code;
        return null;
    }

    private static String reason(String text) {
        if (text.contains("allow conditioning")) return "approval_needed";
        if (text.contains("the pack is warm")) return "warm";
        if (text.contains("isn't READY")) return "not_ready";
        if (text.contains("Conditioning is off")) return "mode_off";
        if (text.startsWith("ok already conditioning (") && !text.endsWith(" (ccnc-creta)")) return "other_owner";
        if (text.contains("already conditioning")) return "running";
        if (text.equals("ok not conditioning")) return "not_running";
        return "no_reading";
    }

    static boolean build(Category c) {
        CretaEv panel = new CretaEv(c.context());
        c.tab("Charging", p -> panel.charging(p));
        c.tab("Battery", p -> panel.battery(p));
        c.tab("Driving", p -> panel.other(p));
        return true;
    }

    private CretaEv(Context context) {
        table = VehicleSectionUsm.ev(context);
        List<Node> menus = table.menus();
        for (Node n : menus) collect(n);
        table.prefetch(menus);
    }

    private void collect(Node n) {
        if (n.supported && n.key >= 10000) nodes.add(n);
        for (Node child : n.kids) collect(child);
    }

    private void read(Host h) {
        table.attach(h);
        long now = android.os.SystemClock.elapsedRealtime();
        if (loading || writing.get() || now - lastRead < 2500) return;
        loading = true;
        new Thread(() -> {
            Map<String,String> snapshot = java.util.Collections.emptyMap();
            try { snapshot = api.vehicle(AC, DC, MODE, ACTIVE, READY, TEMP, STATE); }
            catch (Exception e) { Log.w(TAG, "EV readings unavailable", e); }
            final Map<String,String> result = snapshot;
            h.activity().runOnUiThread(() -> {
                loading = false;
                lastRead = android.os.SystemClock.elapsedRealtime();
                values = result;
                refresh(h);
            });
        }, "ccncEvRead").start();
    }

    private static void refresh(Host h) {
        if (!h.activity().isFinishing() && !h.activity().isDestroyed()) h.refresh();
    }

    private static boolean hasOption(List<Node> options, int selected) {
        for (Node o : options) if (o.key == selected) return true;
        return false;
    }

    private boolean checkingLight, lightAvailable;

    // Shared colour tables include absent equipment. Require a live RGB status
    // before offering a new opt-in. Always allow an owner to turn it back off.
    private void light(final Page p) {
        final Context c = p.context().getApplicationContext();
        if (lightAvailable || dev.ccnc.common.ChargeLight.on(c)) {
            EvSection.chargeLight(p);
            return;
        }
        if (checkingLight || dev.ccnc.common.ChargeLight.green() == null) return;
        final String cls = "com.hkmc.micom.VehicleInfoManager";
        Object mgr = dev.ccnc.settings.api.Car.manager(c, cls);
        if (mgr == null) return;
        try {
            mgr.getClass().getMethod("setSMLConfiguration", int.class, int.class);
            mgr.getClass().getMethod("setSMLRGB", byte[].class, byte[].class, byte[].class);
            final java.lang.reflect.Method read = mgr.getClass().getMethod("requestSMLStatus");
            final android.content.BroadcastReceiver reply = new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context context, Intent i) {
                    byte[] b = i.getByteArrayExtra("com.mobis.intent.extra.SML_STATUS");
                    if (b == null || b.length < 7 || b[6] < 2 || b[6] > 11 || lightAvailable) return;
                    lightAvailable = true;
                    refresh(p.host());
                }
            };
            c.registerReceiver(reply, new android.content.IntentFilter("com.mobis.intent.action.SML_STATUS_CHANGED"));
            checkingLight = true;
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                try { c.unregisterReceiver(reply); } catch (IllegalArgumentException ignored) {}
            }, 1800);
            new Thread(() -> { try { read.invoke(mgr); } catch (Exception ignored) {} }, "ccncLightRead").start();
        } catch (Exception ignored) { /* no usable lighting interface */ }
    }

    private void charging(Page p) {
        EvSection.chargeScreen(p);
        light(p);
        read(p.host());
        p.heading("Max. % Charge");
        limit(p, "AC", AC);
        limit(p, "DC", DC);
        for (int key : new int[]{10002, 10007, 10008}) {
            for (Node n : nodes) if (n.key == key && n.type == 16 && EvPolicy.choice(key, table.value(key))) {
                List<Node> options = new ArrayList<>();
                for (Node o : n.kids) if (o.supported && EvPolicy.choice(key, o.key)) options.add(o);
                if (options.size() < 2 || !hasOption(options, table.known(key))) continue;
                String[] labels = new String[options.size()];
                for (int i = 0; i < labels.length; ++i) labels[i] = options.get(i).text;
                p.choice(n.text, labels, () -> {
                    for (int i = 0; i < labels.length; i++) if (options.get(i).key == table.known(key)) return i;
                    return -1;
                }, i -> {
                    if (i >= 0 && i < labels.length) change(p.host(), null, key, options.get(i).key);
                });
                break;
            }
        }
        stock(p);
    }

    // Mirror EV3 and upstream ccNC. Keep separate AC/DC requests, discard stale replies.
    private final int[] limitSerial = new int[2], pendingLimit = {-1, -1};

    private void writeLimit(Host h, String key, int desired) {
        int slot = AC.equals(key) ? 0 : 1;
        int seq = ++limitSerial[slot];
        pendingLimit[slot] = desired;
        refresh(h);
        android.os.AsyncTask.SERIAL_EXECUTOR.execute(() -> {
            try {
                String reply = api.command("charge_target", slot == 0 ? "ac" : "dc", String.valueOf(desired));
                if (!reply.startsWith("ok")) throw new java.io.IOException(reply);
                Log.i(TAG, "Charge limit requested " + key + " " + desired);
                android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
                main.postDelayed(() -> verifyLimit(h, key, slot, seq, desired, false), 2500);
                main.postDelayed(() -> verifyLimit(h, key, slot, seq, desired, true), 7000);
            } catch (Exception failure) {
                Log.w(TAG, "Charge limit rejected " + key, failure);
                h.activity().runOnUiThread(() -> {
                    if (limitSerial[slot] != seq) return;
                    pendingLimit[slot] = -1;
                    String detail = String.valueOf(failure.getMessage());
                    Notice.warn(h.activity(), detail.contains("waiting for the owner")
                            ? "Allow the request in HMG-API, then select it again."
                            : detail.startsWith("refused: ") ? detail.substring(9).split("; add ")[0]
                            : "Couldn't change the charge limit.");
                    refresh(h);
                });
            }
        });
    }

    private void verifyLimit(Host h, String key, int slot, int seq, int desired, boolean last) {
        if (limitSerial[slot] != seq || pendingLimit[slot] < 0) return;
        android.os.AsyncTask.SERIAL_EXECUTOR.execute(() -> {
            int percent = -1;
            try { percent = EvPolicy.reported(api.vehicle(key).get(key)); }
            catch (Exception unavailable) { Log.w(TAG, "Charge limit readback " + key, unavailable); }
            final int actual = percent;
            h.activity().runOnUiThread(() -> {
                if (limitSerial[slot] != seq || pendingLimit[slot] < 0) return;
                if (actual != desired && !last) return;
                pendingLimit[slot] = -1;
                values = new java.util.HashMap<>(values);
                if (actual >= 0) values.put(key, String.valueOf(actual));
                else values.remove(key);
                Log.i(TAG, "Charge limit readback " + key + " " + actual + " requested " + desired);
                if (actual != desired) Notice.warn(h.activity(), actual < 0 ?
                        "Couldn’t confirm the new charge limit." : "The car didn’t accept the new charge limit.");
                refresh(h);
            });
        });
    }

    private void limit(Page p, String label, String key) {
        int current = EvPolicy.reported(values.get(key));
        if (current < 0) {
            p.info(label, loading ? "Reading…" : "Unavailable");
            return;
        }
        if (EvPolicy.percent(values.get(key)) < 0)
            p.info(label + " in the car", current + "%");
        p.choice(label, LIMITS, () -> {
            int requested = pendingLimit[AC.equals(key) ? 0 : 1];
            int percent = requested >= 0 ? requested : EvPolicy.percent(values.get(key));
            return percent < 0 ? -1 : (percent - 50) / 10;
        }, i -> {
            if (i >= 0 && i < LIMITS.length) writeLimit(p.host(), key, 50 + 10 * i);
        });
    }

    private int mode() {
        return "1".equals(values.get(MODE)) ? 0 : "2".equals(values.get(MODE)) ? 1 : -1;
    }

    private void battery(Page p) {
        read(p.host());
        if (mode() < 0) p.info("Battery Conditioning Mode", loading ? "Reading…" : "Unavailable");
        else p.choice("Battery Conditioning Mode", new String[]{"Off", "On"}, this::mode,
                i -> { if (i == 0 || i == 1) change(p.host(), MODE, 0, i + 1); });
        String temp = values.get(TEMP);
        if (temp != null && temp.matches("-?[0-9]{1,2}")) p.info("Minimum cell temperature", temp + " °C");
        String state = values.get(STATE);
        boolean running = "1".equals(values.get(ACTIVE));
        boolean idle = "off".equals(state) || "ended".equals(state) || "timed_out".equals(state);
        boolean pending = "waiting".equals(state) || "requested".equals(state);
        String label = running ? "Active" : pending ? "Awaiting confirmation"
                : "timed_out".equals(state) ? "Start unconfirmed"
                : "stopping".equals(state) ? "Stopping"
                : "0".equals(values.get(ACTIVE)) ? "Inactive" : "Unavailable";
        android.view.View status = p.info("Battery conditioning", label).view;
        if (pending || "active".equals(state)) {
            p.button(pending ? "Cancel request" : "Deactivate", h -> change(h, STATE, 0, 0));
        } else if (idle && !running && mode() == 1 && "0".equals(values.get(ACTIVE))) {
            if ("1".equals(values.get(READY))) p.button("Activate", h -> change(h, STATE, 0, 1));
            else p.note("The vehicle must be READY to start battery conditioning.");
        }
        // Recheck an active request only while this page is visible. Never run a second route service.
        if (pending || running || "active".equals(state) || "stopping".equals(state)) {
            status.postDelayed(() -> { if (status.isShown()) read(p.host()); }, 5000);
        }
        stock(p);
    }

    private void other(Page p) {
        if (EvUtility.has(p.context())) EvUtility.row(p, "Utility Mode");
        table.attach(p.host());
        for (Node n : nodes) {
            if (n.key != 30006 && n.key != 10010 && n.key != 10009 && n.key != 30029) continue;
            int selected = table.value(n.key);
            if (selected < 0) continue;
            if (n.key >= 30000 && selected <= 1) p.info(n.text, selected == 1 ? "On" : "Off");
            else for (Node child : n.kids) if (child.key == selected) p.info(n.text, child.text);
        }
        p.note("Use the vehicle’s EV screen for driving modes and other equipment-specific settings.");
        stock(p);
    }

    private static void stock(Page p) {
        p.activity("Open vehicle EV screen", Section.component(EV, ".MainActivity"));
    }

    private void change(Host h, String reading, int key, int desired) {
        if (loading || !writing.compareAndSet(false, true)) {
            Notice.warn(h.activity(), "Wait for the previous setting to be confirmed.");
            return;
        }
        final Context app = h.activity().getApplicationContext();
        new Thread(() -> {
            String message = null;
            try {
                if (h.activity().isFinishing() || h.activity().isDestroyed()) {
                    return;
                } else if (STATE.equals(reading)) {
                    // HMG-API owns the route request, timeout, approval and warm-pack refusal.
                    // Never issue a global stop for another mod's route.
                    if (desired == 0) {
                        String owner = api.command("conditioning", "status");
                        if (!owner.endsWith(" (ccnc-creta)")) {
                            message = "Only a request started here can be cancelled.";
                            return;
                        }
                    } else {
                        Map<String,String> live = api.vehicle(MODE, READY, ACTIVE);
                        if (!"2".equals(live.get(MODE)) || !"1".equals(live.get(READY)) || !"0".equals(live.get(ACTIVE))) {
                            message = "Check READY and Battery Conditioning Mode in the vehicle.";
                            return;
                        }
                    }
                    String result = api.command("conditioning", desired == 0 ? "stop" : "start");
                    if (!result.startsWith("ok")) throw new java.io.IOException(result);
                } else if (reading == null) {
                    if (!EvPolicy.choice(key, desired) || !EvPolicy.choice(key, table.known(key))) return;
                    if (desired == table.known(key)) return;
                    if (key == 10002) {
                        // EV3 ssearch.b: 20014, 20015, 20016 map to 0, 1, 2.
                        String reply = api.command("charge_current", String.valueOf(desired - 20014));
                        if (!reply.startsWith("ok ")) throw new java.io.IOException(reply);
                    } else {
                        app.sendBroadcast(intent("SET", key).putExtra("statusValue", desired));
                    }
                    for (int i = 0; i < 5 && table.known(key) != desired; ++i) {
                        Thread.sleep(350);
                        app.sendBroadcast(intent("GET", key));
                        Thread.sleep(250);
                    }
                    if (table.known(key) != desired) message = "Change not confirmed. Check the vehicle’s EV screen.";
                } else {
                    String answer = api.command("conditioning_setting", desired == 2 ? "on" : "off");
                    if (!answer.startsWith("ok")) throw new java.io.IOException(answer);
                    message = "Change not confirmed. Check the vehicle’s EV screen.";
                    for (int i = 0; i < 9; ++i) {
                        Thread.sleep(550);
                        String raw = api.vehicle(reading).get(reading);
                        if (String.valueOf(desired).equals(raw)) {
                            message = null;
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "EV setting request", e);
                String detail = String.valueOf(e.getMessage());
                message = detail.contains("waiting for the owner") ? "Allow the request in HMG-API, then select it again."
                        : detail.startsWith("refused: ") ? detail.substring(9).split("; add ")[0] : "EV setting unavailable. Check HMG-API.";
            } finally {
                final String error = message;
                h.activity().runOnUiThread(() -> {
                    writing.set(false);
                    lastRead = -10000;
                    if (error != null) Notice.warn(app, error);
                    if (!h.activity().isFinishing() && !h.activity().isDestroyed()) {
                        if (STATE.equals(reading) && error == null) {
                            // The indicator and state are cached for up to two seconds.
                            h.activity().getWindow().getDecorView().postDelayed(() -> {
                                if (!h.activity().isFinishing() && !h.activity().isDestroyed()) read(h);
                            }, 3000);
                        }
                        read(h);
                    }
                });
            }
        }, "ccncEvWrite").start();
    }

    private static Intent intent(String operation, int key) {
        return new Intent("com.mobis.intent.action.SCONTROL_" + operation + "_REQ")
                .setPackage(EV).putExtra("type", 16).putExtra("keyID", key);
    }
}
