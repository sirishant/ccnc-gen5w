#!/bin/bash
# Exercise the offline question matcher and Park check without a vehicle or microphone.
set -eu
cd "$(dirname "$0")/../../ccnc-voice"
d=$(mktemp -d)
trap 'rm -rf "$d"' EXIT
cat >"$d/HmgApi.java" <<'JAVA'
package hmgapi.client;
import java.util.*;
public final class HmgApi {
    public static final Map<String,String> values=new HashMap<>();
    public static boolean disconnected;
    public static HmgApi connect() throws java.io.IOException {
        if (disconnected) throw new java.io.IOException();
        return new HmgApi();
    }
    public Map<String,String> vehicle(String... keys) {
        assert keys.length==1;
        return Collections.singletonMap(keys[0], values.get(keys[0]));
    }
}
JAVA
cat >"$d/Checks.java" <<'JAVA'
package dev.ccnc.voice;
import hmgapi.client.HmgApi;
class Act {
    static class Answer {
        final String reply;
        String big;
        Answer(String msg) { reply=msg; }
        Answer card(String icon,String title,String sub,String text) { big=text; return this; }
    }
}
class Checks {
    public static void main(String[] args) {
        String[][] variants={{"battery level","battery percentage","state of charge"},
            {"range","remaining range"},{"minimum cell temperature","battery temperature"}};
        for(EvQuery q:EvQuery.values()) {
            for(String phrase:variants[q.ordinal()])
                for(String prefix:new String[]{"","what is my ","what is the ","what's my ","what's the "})
                    assert EvQuery.classify(prefix+phrase)==q;
            for(String raw:new String[]{null,"","N/A","-51","65535","255.1","NaN"}) {
                HmgApi.values.put(q.key,raw);
                assert "unavailable".equals(q.read().big);
            }
        }
        assert EvQuery.classify("how much battery do i have")==EvQuery.SOC;
        assert EvQuery.classify("how far can i drive")==EvQuery.RANGE;
        assert EvQuery.classify("how much range do i have")==EvQuery.RANGE;
        assert EvQuery.classify("how warm is the battery")==EvQuery.TEMP;
        for(String text:new String[]{"[unk]","start battery conditioning","navigate home","battery level up"})
            assert EvQuery.classify(text)==null;
        HmgApi.values.put("hv.soc","42.5");
        HmgApi.values.put("range","261");
        HmgApi.values.put("hv.battery_temp_min","-3");
        assert "42.5%".equals(EvQuery.SOC.read().big);
        assert "261 km".equals(EvQuery.RANGE.read().big);
        assert "-3 °C".equals(EvQuery.TEMP.read().big);
        for(String command:new String[]{"climate.fan","seat.heat","ev.conditioning","wheel.heat","ambient.color"})
            assert EvQuery.needsPark(command);
        for(String value:new String[]{null,"0","invalid","P","1"}) {
            HmgApi.values.put("gear.park",value);
            assert EvQuery.parked()=="1".equals(value);
        }
        HmgApi.disconnected=true;
        assert !EvQuery.parked();
        assert "unavailable".equals(EvQuery.SOC.read().big);
        System.out.println("PASS 39 EV questions, result cards, invalid readings, Park checks and HMG-API disconnect");
    }
}
JAVA
javac --release 8 -d "$d" "$d/HmgApi.java" "$d/Checks.java" src/hmgapi/EvQuery.java
java -ea -cp "$d" dev.ccnc.voice.Checks
