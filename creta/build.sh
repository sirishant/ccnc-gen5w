#!/bin/bash
# Creta fork: builds every app (car build, API 19), signs them with our own key, checks upstream's patch tool on the
# Creta Electric's own stock files and makes the NEMESIS package
#   livepatch/gen5w/dist/ccnc.creta-<V>-nemesis-package.zip   (and -nemesis.zip for a USB stick)
#   V=2.0.6.1 creta/build.sh       (run creta/private-assets.sh once first: fonts/artwork/videos aren't in the repo)
# Environment (defaults for this machine): ANDROID_HOME, SIGN_KS (PKCS12), SIGN_PASS_FILE, SIGN_ALIAS, CRETA_READTEST
# (the car's stock app copies), CRETA_FRAMEWORK (its framework odex files), CRETA_STOCK (its full /system copy).
set -euo pipefail
V=${V:?set the package version, e.g. V=2.0.5.2 creta/build.sh}
R=$(cd "$(dirname "$0")/.." && pwd)
export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
SIGN_KS=${SIGN_KS:-$HOME/hmg-private/keys/sirishant-app.p12}
SIGN_PASS_FILE=${SIGN_PASS_FILE:-$HOME/hmg-private/keys/sirishant-app.pass}
SIGN_ALIAS=${SIGN_ALIAS:-hmgapi}
CRETA_READTEST=${CRETA_READTEST:-$HOME/Desktop/gen5w/creta-aa-test/drive-logs/2026-11-26-readtest/run1}
CRETA_FRAMEWORK=${CRETA_FRAMEWORK:-$HOME/Desktop/gen5w/leafia-kit-port/LEAFIA/private/stock/framework}
CRETA_STOCK=${CRETA_STOCK:-$HOME/hmg-private/stock/creta-260430-full/files/system}
BT="$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)"
[ -f "$R/ccnc-common/fonts/hyundai/sans_regular.ttf" ] || { echo "no private assets: run creta/private-assets.sh first"; exit 1; }
[ -f "$SIGN_KS" ] && [ -f "$SIGN_PASS_FILE" ] || { echo "no signing key ($SIGN_KS)"; exit 1; }
APPS="settings climate media weather phone radio voicememo profile ev phev navi home"

# versionCode for every app from V (2.0.6.1 -> 2000601), so each Creta build is above the one before it (upstream's
# own codes, e.g. Home 18, don't change between releases). Upstream's build scripts stay as they are: they run against
# a stand-in SDK folder whose aapt2 adds --version-code/--replace-version to "link"; every other tool is the real one.
VC=$(echo "$V" | awk -F. '{printf "%d", $1*1000000 + $2*10000 + $3*100 + ($4 == "" ? 0 : $4)}')
SDKV=$(mktemp -d); trap 'rm -rf "$SDKV"' EXIT
mkdir -p "$SDKV/build-tools/$(basename "$BT")"
ln -s "$ANDROID_HOME/platforms" "$SDKV/platforms"
for t in "$BT"/*; do ln -s "$t" "$SDKV/build-tools/$(basename "$BT")/"; done
rm "$SDKV/build-tools/$(basename "$BT")/aapt2"
cat > "$SDKV/build-tools/$(basename "$BT")/aapt2" <<EOS
#!/bin/sh
[ "\$1" = link ] && { shift; exec "$BT/aapt2" link --version-code $VC --replace-version "\$@"; }
exec "$BT/aapt2" "\$@"
EOS
chmod +x "$SDKV/build-tools/$(basename "$BT")/aapt2"

echo "== apps (versionCode $VC)"
for a in $APPS; do
    (cd "$R/ccnc-$a" && env -u TARGET_SDK -u DEBUGGABLE -u PREVIEW ANDROID_HOME="$SDKV" ./build.sh > "$R/ccnc-$a/build.log" 2>&1) \
        || { echo "ccnc-$a: build failed (ccnc-$a/build.log)"; tail -20 "$R/ccnc-$a/build.log"; exit 1; }
    f=$R/ccnc-$a/build/ccnc-$a.apk
    # build.sh signs with the debug key; our key replaces it (password from a file, never on the command line)
    "$BT/apksigner" sign --ks "$SIGN_KS" --ks-type PKCS12 --ks-pass "file:$SIGN_PASS_FILE" --ks-key-alias "$SIGN_ALIAS" \
        --v1-signing-enabled true --v2-signing-enabled true --out "$f.signed" "$f" 2>/dev/null
    "$BT/apksigner" verify "$f.signed" 2>/dev/null && mv "$f.signed" "$f"
    echo "  ccnc-$a.apk $(md5sum < "$f" | cut -d' ' -f1) $("$BT/aapt2" dump badging "$f" | grep -o "versionCode='[0-9]*'")"
done
CERT=$("$BT/apksigner" verify --print-certs "$R/ccnc-home/build/ccnc-home.apk" | grep -i 'SHA-256 digest' | head -1 | awk '{print $NF}')

echo "== on-unit tools"
SKIP_TEST=1 "$R/livepatch/tool/build.sh" | tail -1
"$R/ccnc-welcome/build-patch.sh" > /dev/null 2>&1 && echo "built ccnc-welcome/build/patch.jar"
# Upstream's patch tool on the Creta's own stock files: each step must fit (exit 0) and a second run must find it done (10).
T=$(mktemp -d); trap 'rm -rf "$T" "$SDKV"' EXIT
ok=1
for m in "volume $CRETA_FRAMEWORK/automotive-service.odex" "sideosd $CRETA_READTEST/stock/RightScreenHome.odex" \
         "climate $CRETA_READTEST/stock/HKMC_Climate.odex" "consent $CRETA_STOCK/priv-app/SystemUI.odex"; do
    set -- $m
    [ -f "$2" ] || { echo "  $1: no Creta stock file ($2): not checked"; continue; }
    r1=0; java -cp "$R/livepatch/tool/out/classes" ccnc.lp.DexPatch "$1" "$2" "$T/$1" > "$T/$1.log" 2>&1 || r1=$?
    r2=0; java -cp "$R/livepatch/tool/out/classes" ccnc.lp.DexPatch "$1" "$T/$1" "$T/$1.2" > /dev/null 2>&1 || r2=$?
    if [ $r1 = 0 ] && [ $r2 = 10 ]; then echo "  $1 fits the Creta file ($(md5sum < "$T/$1" | cut -c1-8))"
    else echo "  $1: FAIL (first run $r1, second run $r2)"; cat "$T/$1.log"; ok=0; fi
done
[ $ok = 1 ] || exit 1

echo "== package"
PKG_ID=ccnc.creta CCNC_PREBUILT=1 CCNC_CERT_SHA256=$CERT V=$V "$R/livepatch/gen5w/mkgen5w.sh"
