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

/** Creta 260902. Keep all vehicle IPC off the UI thread. Only readback changes a selected value. */
final class CretaEv {
    private static final String TAG = "ccncSetup";
    private static final String AC = "charge.target_ac", DC = "charge.target_dc", MODE = "hv.conditioning";
    private static final String EV = VehicleSectionUsm.EV_PKG;
    private static final String[] LIMITS = {"50%", "60%", "70%", "80%", "90%", "100%"};
    private static final AtomicBoolean writing = new AtomicBoolean();
    private final HmgApi api = HmgApi.connect();
    private final VehicleSectionUsm table;
    private final List<Node> nodes = new ArrayList<>();
    private Map<String,String> values = java.util.Collections.emptyMap();
    private boolean loading;
    private long lastRead = -10000;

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
            try { snapshot = api.vehicle(AC, DC, MODE); }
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

    private void charging(Page p) {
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

    private void limit(Page p, String label, String key) {
        if (EvPolicy.percent(values.get(key)) < 0) {
            p.info(label, loading ? "Reading…" : "Unavailable");
            return;
        }
        p.choice(label, LIMITS, () -> {
            int percent = EvPolicy.percent(values.get(key));
            return percent < 0 ? -1 : (percent - 50) / 10;
        }, i -> {
            if (i >= 0 && i < LIMITS.length) change(p.host(), key, 0, 50 + 10 * i);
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
        p.note("This changes the battery conditioning preference. It does not start conditioning.");
        stock(p);
    }

    private void other(Page p) {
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
        if (!writing.compareAndSet(false, true)) {
            Notice.warn(h.activity(), "Wait for the previous setting to be confirmed.");
            return;
        }
        final Context app = h.activity().getApplicationContext();
        new Thread(() -> {
            String message = null;
            try {
                if (!"1".equals(api.vehicle("gear.park").get("gear.park"))) {
                    message = "Select P before changing EV settings.";
                } else if (h.activity().isFinishing() || h.activity().isDestroyed()) {
                    return;
                } else if (reading == null) {
                    if (!EvPolicy.choice(key, desired) || !EvPolicy.choice(key, table.known(key))) return;
                    if (desired == table.known(key)) return;
                    app.sendBroadcast(intent("SET", key).putExtra("statusValue", desired));
                    for (int i = 0; i < 5 && table.known(key) != desired; ++i) {
                        Thread.sleep(350);
                        app.sendBroadcast(intent("GET", key));
                        Thread.sleep(250);
                    }
                    if (table.known(key) != desired) message = "Change not confirmed. Check the vehicle’s EV screen.";
                } else {
                    String answer = MODE.equals(reading)
                            ? api.command("conditioning_setting", desired == 2 ? "on" : "off")
                            : api.command("charge_target", AC.equals(reading) ? "ac" : "dc", String.valueOf(desired));
                    if (!answer.startsWith("ok")) throw new java.io.IOException(answer);
                    message = "Change not confirmed. Check the vehicle’s EV screen.";
                    for (int i = 0; i < 9; ++i) {
                        Thread.sleep(550);
                        String raw = api.vehicle(reading).get(reading);
                        if (MODE.equals(reading) ? String.valueOf(desired).equals(raw) : EvPolicy.percent(raw) == desired) {
                            message = null;
                            break;
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "EV setting request", e);
                String detail = String.valueOf(e.getMessage());
                message = detail.contains("waiting for the owner") ? "Allow the request in HMG-API, then select it again."
                        : detail.startsWith("refused: ") ? detail.substring(9) : "EV setting unavailable. Check HMG-API.";
            } finally {
                final String error = message;
                h.activity().runOnUiThread(() -> {
                    writing.set(false);
                    lastRead = -10000;
                    if (error != null) Notice.warn(app, error);
                    if (!h.activity().isFinishing() && !h.activity().isDestroyed()) read(h);
                });
            }
        }, "ccncEvWrite").start();
    }

    private static Intent intent(String operation, int key) {
        return new Intent("com.mobis.intent.action.SCONTROL_" + operation + "_REQ")
                .setPackage(EV).putExtra("type", 16).putExtra("keyID", key);
    }
}
