# ccNC Voice on the Creta Electric

SU2IEV India 260902, HMG-API alpha.18 and ccNC 2.1.1-creta.3. Install ccNC first, then ccNC Voice Replies and ccNC Voice. The Voice package updates the old voice-preview mod and dev.ccnc.voice.preview APK in place. Keep the existing settings. A first launch unpacks the model. Allow 500 MiB free for installer staging and model expansion. The unpack step checks for at least 180 MiB free.

## Activation

Open ccNC Voice from Home or Setup → General → ccNC System Changes. For the wheel, use Projection Extras 2.0.0-creta.4. Turn off **Swap voice press and hold** there, then enable **Hold for ccNC Voice** in the Voice mod. Apply changes. A short press calls the phone assistant. Hold for 800 ms to open Voice and listen. Hold again to dismiss. The app can also listen for a follow-up. Voice has no boot receiver. The microphone closes on dismissal.

## Scope

Recognition and the 38-intent classifier run locally in English. The signature-matched data APK supplies prerecorded speech. The app can show a result when its wording is absent from the bank. EV questions about charge, remaining range and minimum cell temperature use HMG-API readings. Some navigation and weather answers depend on the other apps having data. Vehicle adjustments require confirmed Park. Unsupported controls such as windows and seat heating remain unavailable. Check the actual response while parked before relying on any control. See the Creta README for receiver limits.

## Rebuild

Follow the ccNC Creta signing and private artwork setup. Use Android SDK 36, build-tools 36.0.0, NDK r25c and the same signing certificate for all apps. Export HMGAPI_SDK, MOD_KEY, SIGN_KS and SIGN_PASS_FILE. Fetch the Vosk assets as in ccnc-voice/fetch-vosk.sh or point VOSK_DIR at the directory with the AAR and model. The English brain is trained locally if missing. Set VOICE_TTS to the absolute directory containing the verified English bank, index, listening chimes and notice from ccNC Voice 1.0.0. Keep artwork and speech data outside version control.

Run `bash ccnc-voice/hmgapi/build.sh`. The two signed mods appear under ccnc-voice/out/packages. Each fits HMG-API's 64 MiB unpacked package limit. The replies APK contains no code, services or permissions. The voice app opens its assets only after matching certificates. The emulator build uses a debug key, x86_64 and an explicit fixture input. Run `bash ccnc-voice/hmgapi/build.sh emulator` for that build. Never stage the debug APKs.

Run `bash creta/test/voice-actions.sh` and `python3 creta/test/voice-receivers.py` after building the ccNC apps. On the head unit, check dismissal, phone assistant tap, spoken greeting, battery query, microphone release, call and camera priority, and one supported climate command in Park.
