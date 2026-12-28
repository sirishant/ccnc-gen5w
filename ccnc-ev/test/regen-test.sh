#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:-$HOME/Android/Sdk}
jar=$(ls "$sdk"/platforms/android-*/android.jar | tail -1)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
javac --release 8 -cp "$jar:$HMGAPI_SDK/lib/hmgapi-client.jar" -d "$tmp" src/main/java/dev/ccnc/ev/EvFields.java src/main/java/dev/ccnc/ev/EvData.java src/main/java/dev/ccnc/ev/TripEnergy.java ../ccnc-home/src/main/java/dev/ccnc/home/Consumption.java ../ccnc-common/java/dev/ccnc/common/Creta.java ../ccnc-common/java/dev/ccnc/common/Charge.java test/RegenTest.java test/ConsumptionTest.java
java -ea -cp "$tmp:$jar" dev.ccnc.ev.RegenTest
java -ea -cp "$tmp:$jar" dev.ccnc.home.ConsumptionTest
echo "Regen checks passed"
