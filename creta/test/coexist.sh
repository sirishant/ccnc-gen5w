#!/bin/sh
# The ccNC mod planned on the Creta Electric's map (real product id) together with every mod on the car: no problems,
# every mod's hooks load, no conflict, and which hook points are shared (info).
#   creta/test/coexist.sh <unpacked ccnc-creta package>
# Environment: HMGAPI_SDK, PRODUCT, CAR_MAP, CAR_MODS (the installed mods' zips).
set -e
P=${1:?usage: coexist.sh <unpacked ccnc-creta package>}
: "${HMGAPI_SDK:?Set HMGAPI_SDK to the unpacked mod SDK}"
PRODUCT=${PRODUCT:-SU2IEV.IND.0000.V103.001.260902}
CAR_MAP=${CAR_MAP:-hyundai/su2iev/ind/260902}
: "${CAR_MODS:?Set CAR_MODS to the local test package paths}"
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
dirs=""; ids=""
for z in $CAR_MODS; do
    [ -f "$z" ] || { echo "FAIL  no $z"; exit 1; }
    d=$T/mods/$(basename "$z" .zip); mkdir -p "$d"; unzip -q "$z" -d "$d"
    id=$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["id"])' "$d/mod.json")
    dirs="$dirs $d"; ids="$ids $id"
done
fail=0
set +u
HMGAPI_SDK=${CAR_SDK:-$HMGAPI_SDK}
. "$HMGAPI_SDK/test/lib.sh"
R=$T/unit
plan_unit "$CAR_MAP" "$PRODUCT" "$P" $dirs || exit 1
# Projection and EQ depend on files missing from the SDK's empty system fixture.
if [ -n "${STOCK:-}" ]; then
    mkdir -p "$R/system/onebin/$PLAN_ONEBIN" "$R/system/etc" "$R/system/lib"
    for file in "onebin/$PLAN_ONEBIN/featurexml.cfg" etc/audio_effects.conf lib/libautoreceiver_infobank.so; do
        if [ -f "$STOCK/$file" ]; then cp "$STOCK/$file" "$R/system/$file"; fi
    done
    plan_eng plan
fi
check "$PRODUCT, all mods: no problems in the plan" "" "$(plan_problems)"
check "$PRODUCT, all mods: HMG-API uses the car's map" "" "$(printf '%s\n' "$out" | grep '^hooks are off' || true)"
for id in ccnc-creta $ids; do
    check "$PRODUCT, all mods: $id's hooks load" "" "$(printf '%s\n' "$out" | grep "^hooks *$id won't load" || true)"
    check "$PRODUCT, all mods: no conflict for $id" "" "$(printf '%s\n' "$out" | grep -i "conflict" | grep "$id" || true)"
done
plan_shared ccnc-creta | sed "s#^#info  ccnc-creta shares #"
printf '%s\n' "$out" | grep -i "launcher\|input\|binding\|panel" | sed 's/^/info  plan: /' || true
[ $fail = 0 ] && echo "all passed" || { printf '%s\n' "$out"; echo FAILED; exit 1; }
