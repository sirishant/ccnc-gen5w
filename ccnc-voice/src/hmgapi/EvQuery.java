package dev.ccnc.voice;

import java.util.Locale;

import hmgapi.client.HmgApi;

enum EvQuery {
    SOC("hv.soc", "Battery level", "%", 0, 100),
    RANGE("range", "Estimated range", " km", 0, 1000),
    TEMP("hv.battery_temp_min", "Minimum cell temperature", " °C", -50, 95);

    final String key, label, unit;
    final int min, max;

    EvQuery(String key,String label,String unit,int min,int max) {
        this.key=key; this.label=label; this.unit=unit; this.min=min; this.max=max;
    }

    static boolean needsPark(String intent) {
        return intent.startsWith("climate.") || intent.startsWith("seat.") || intent.equals("wheel.heat")
                || intent.startsWith("ev.") || intent.equals("ambient.color");
    }

    static boolean parked() {
        try { return "1".equals(HmgApi.connect().vehicle("gear.park").get("gear.park")); }
        catch (Exception unavailable) { return false; }
    }

    Act.Answer read() {
        String raw = null;
        try { raw = HmgApi.connect().vehicle(key).get(key); }
        catch (Exception unavailable) { /* Never announce a cached result on connection failure. */ }
        String value = display(raw);
        return new Act.Answer(value).card("ev", label, "", value.substring(label.length()).trim());
    }

    static EvQuery classify(String heard) {
        String q=heard.toLowerCase(Locale.US).replace("’","").replace("'","").trim();
        if (q.startsWith("whats ")) q="what is "+q.substring(6);
        if (q.startsWith("what is my ") || q.startsWith("what is the ")) q=q.substring(8).replaceFirst("^(the|my) ","");
        switch(q) {
            case "battery level": case "battery percentage": case "state of charge":
            case "how much battery do i have": return SOC;
            case "range": case "remaining range": case "how far can i drive":
            case "how much range do i have": return RANGE;
            case "battery temperature": case "minimum cell temperature":
            case "how warm is the battery": return TEMP;
            default: return null;
        }
    }

    String display(String raw) {
        if (raw!=null && raw.matches("-?[0-9]{1,4}(\\.[05])?")) {
            double v=Double.parseDouble(raw);
            if (v>=min && v<=max && (this==SOC || v==(int)v))
                return label+"   "+(v==(int)v?String.valueOf((int)v):raw)+unit;
        }
        return label+" unavailable";
    }
}
