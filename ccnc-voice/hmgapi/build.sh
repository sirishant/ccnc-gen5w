#!/bin/bash
# Build ccNC Voice and a resource-only English reply pack independently of the NEMESIS toolchain.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${HMGAPI_SDK:?}" "${VOICE_TTS:?}"
sdk=$(realpath "$HMGAPI_SDK")
SDK=${ANDROID_HOME:-$HOME/Android/Sdk}
BT="$SDK/build-tools/36.0.0"
PLATFORM="$SDK/platforms/android-36/android.jar"
NDK=${NDK:-$SDK/ndk/25.2.9519653}
CC=$(echo "$NDK"/toolchains/llvm/prebuilt/*/bin/clang)
COMMON=../ccnc-common
w=$(mktemp -d)
trap 'rm -rf "$w"' EXIT
mkdir -p "$w"/{voice/app,replies/app,res,classes,assets/tts,gen,bank/tts}
abi=armeabi-v7a
triple=armv7a-linux-androideabi21
target=19
debug=()
if [ "${1:-}" = emulator ]; then
  abi=x86_64; triple=x86_64-linux-android30; target=30; debug=(--debug-mode)
else
  : "${SIGN_KS:?}" "${SIGN_PASS_FILE:?}" "${MOD_KEY:?}"
fi
v=${VOSK_DIR:-vosk}
L=$w/lib/$abi
mkdir -p "$L"
unzip -q -j "$v/vosk-android-0.3.75.aar" "jni/$abi/libvosk.so" -d "$L"
flags=(--target="$triple" -shared -fPIC -O2 -Wall -Werror -Wl,--hash-style=both -Wl,-z,noexecstack)
if [ "$abi" = armeabi-v7a ]; then
  python3 -I jni/needed.py "$L/libvosk.so" liblog.so libvc.so
  "$CC" "${flags[@]}" -fvisibility=hidden -Wl,-soname,libvc.so -o "$L/libvc.so" jni/vc.c -llog
fi
"$CC" "${flags[@]}" -Wl,-soname,libccncvosk.so -o "$L/libccncvosk.so" jni/ccncvosk.c -L"$L" -lvosk
cp -R "$v/vosk-model-small-en-us-0.15" "$w/assets/vosk"
python3 -I model/grammar.py "$w/assets/vosk/grammar.json"
python3 -I hmgapi/queries.py "$w/assets/vosk/grammar.json"
if [ ! -s "${VOICE_BRAIN:-assets/brain.bin}" ]; then mkdir -p assets; python3 -I model/train.py; fi
cp "${VOICE_BRAIN:-assets/brain.bin}" "$w/assets/brain.bin"
cp -R "$COMMON/fonts" "$w/assets/fonts"
cp -R "$COMMON/assets/." "$w/assets/"
cp "$VOICE_TTS"/{NOTICE.txt,listen.pcm,done.pcm} "$w/assets/tts/"
cp "$VOICE_TTS"/{bank.idx,bank.*.dat,NOTICE.txt} "$w/bank/tts/"
cp ../LICENSE "$w/assets/LICENSE-ccnc"
cp /usr/share/common-licenses/Apache-2.0 "$w/assets/LICENSE-Vosk"
echo 'Vosk Android 0.3.75 and small US English model 0.15 by Alpha Cephei (Apache 2.0).' > "$w/assets/NOTICE"
"$BT/aapt2" compile --dir src/main/res -o "$w/res/"
"$BT/aapt2" link -I "$PLATFORM" --manifest hmgapi/voice/AndroidManifest.xml -A "$w/assets" --custom-package dev.ccnc.voice --java "$w/gen" --min-sdk-version 19 --target-sdk-version "$target" "${debug[@]}" -o "$w/voice.apk" "$w"/res/*.flat
"$BT/aapt2" link -I "$PLATFORM" --manifest hmgapi/replies/AndroidManifest.xml -A "$w/bank" -0 dat --min-sdk-version 19 --target-sdk-version "$target" -o "$w/replies.apk"
(cd "$w/classes"; jar xf "$sdk/lib/hmgapi-client.jar" hmgapi/client)
javac --release 8 -encoding UTF-8 -cp "$PLATFORM:$w/classes" -d "$w/classes" $(find src/main/java -name '*.java' ! -name Windows.java) $(find src/hmgapi "$COMMON/java" "$w/gen" -name '*.java')
"$BT/d8" --min-api 19 --release --lib "$PLATFORM" --output "$w" $(find "$w/classes" -name '*.class')
(cd "$w"; zip -qr voice.apk classes.dex lib)
for mod in voice replies; do
  name=Preview; [ "$mod" != replies ] || name=Replies
  "$BT/zipalign" -f -p 4 "$w/$mod.apk" "$w/aligned.apk"
  if [ "$abi" = x86_64 ]; then
    mkdir -p build/avd
    "$BT/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "build/avd/$mod.apk" "$w/aligned.apk"
    continue
  fi
  apk="$w/$mod/app/$name.apk"
  "$BT/apksigner" sign --ks "$SIGN_KS" --ks-pass "file:$SIGN_PASS_FILE" --ks-key-alias "${SIGN_ALIAS:-hmgapi}" --min-sdk-version 19 --v4-signing-enabled false --out "$apk" "$w/aligned.apk"
  "$BT/apksigner" verify --print-certs --min-sdk-version 19 "$apk" |grep SHA-256
  cp hmgapi/"$mod"/*.json "$w/$mod/"
  HMGAPI_MOD_BUILD="$w/$mod" sh "$sdk/bin/mkmodpkg.sh" "$w/$mod" "$MOD_KEY"
done
