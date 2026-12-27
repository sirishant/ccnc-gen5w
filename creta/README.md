# ccNC for Gen5W, Creta fork (HMG-API 2.0)

## Quick Control review

This source branch defers the battery capability read until Quick Control opens. It shares an in-flight request, preserves the last known answer on failure and retries only status reads while the vehicle service starts. Commands are never replayed. Existing Park checks remain. Run `python3 creta/test/quick-battery.py` and `python3 creta/test/conditioning-quick.py` with JDK 17. The tests simulate the service. Check opening, saved widgets, Add Widgets and cancellation in a parked session. These changes are independent of the protocol experiment.

## 2.1.2-creta.1

This build pairs the [ccNC v2.1.2 sources](https://github.com/JacobPantuso/ccnc-gen5w/tree/d2c5c81e70b60d51846035b7be7c79ee2b239434) with the [Creta HMG-API alpha.24 fork](https://github.com/sirishant/HMG-API/tree/creta/2.0). The branch includes the energy history and trip graph, EV and PHEV screens, updated call handling and two experimental parked features. Only the SU2IEV 260902 configuration has been simulated.

Upgrade the matching runtime first and restart before installing this mod. The mod requests parked_dc and parked_dog separately. The vehicle service owns the session and resolves named stock methods. See the [runtime notes](https://github.com/sirishant/HMG-API/blob/creta/2.0/parked/README.md) for the limits of off-car testing. Test with an empty cabin under continuous supervision. Climate operation and power release remain unverified on hardware.

Use the local alpha.24 SDK with the previously shipped alpha.19 client JAR in lib/hmgapi-client.jar. The build deliberately rejects the experimental artwork client. Set V=2.1.2-creta.1 and BASE=2.1.2.0 when running the private build instructions below. No keys, firmware, private artwork or signed builds are distributed here.

## Historical notes


This source port combines Jacob Pantuso’s [ccNC v2.1.1.1](https://github.com/JacobPantuso/ccnc-gen5w/tree/v2.1.1.1)
with his [HMG-API branch](https://github.com/JacobPantuso/ccnc-gen5w/tree/627b8e84bea4210e053a01209ae434296ea7778c).
The Creta build uses HMG-API hooks for the car integrations. The generic upstream tooling remains in the tree.
Use the Creta-specific build and tests below for this variant.

**Vehicle test, 18 December 2026.** This source snapshot corresponds to ccNC 2.1.1-creta.4
on a Hyundai Creta Electric India, SU2IEV 260902, with the Creta HMG-API development fork
2.0.0-alpha.19. The version floor in the manifest alone cannot guarantee that the installed
core implements this fork's extensions. This branch contains source for review. The private
build assets, signing material, firmware dumps, device logs and installers stay local.

The car still ran Voice Preview 0.1.0-creta.1 at the time of the camera test. The separate
ccNC Voice 0.2.0-creta.1 companion in this tree awaits vehicle testing.

## 2.1.1-creta.4 local test build

Based on upstream 2.1.1.4. All 14 apps are packaged, including PHEV for other vehicles.
Quick Control, Setup and Voice can request or cancel a conditioning session during a trip.
Start requires READY, conditioning mode enabled and an inactive indicator. The service
handles approval and battery temperature. Cancellation checks ccNC ownership. Changing
the persistent mode or AC/DC targets still requires Park and readback.

Automation exposes upstream triggers and actions, including reverse, projection, media,
climate and front windows. Existing enabled routines may now execute previously hidden
steps. Review them in Park. Front window commands use the upstream BCM interface
without position feedback. Test equipment support individually. Automation uses the
signed Climate receiver and honours Vehicle control. The optional Only in P condition
is checked again after waits. Projection can open in any gear, other apps require P.
The Creta build checks factory camera state before app, source and notice steps.
No enabled routines means no polling. The physical SETUP button stays stock.

The Creta package excludes ccNC Camera. Home skips CamLaunch on Creta and
HMG-API. The upstream camera startup and keep-warm changes are present in
source only. Instead, [the manifest](mod/mod.json.in) declares a camera_theme folder.
[The artwork builder](camera-theme/build.sh) generates controls and combines them with icons
from locally supplied ccNC camera artwork in `ccnc-camera/assets/ccnc/ui/cam`. Supply that
directory separately, as the private asset helper does not populate it. The fork's HMG-API
core handles eligible drawables inside the protected camera process. The ccNC mod provides
assets and settings, with no mod callbacks there. The factory camera APK stays unchanged.

The driver observed themed controls, repeated manual open and close, reverse to forward
transitions and speed-based dismissal. Intermittent slow closes also occurred in earlier
unthemed captures. These tests did not establish coverage of every warning, signal loss,
early boot handover or recovery path.

Off-car checks cover package signatures, receiver permissions, Creta settings,
hook plans and coexistence. Quick Control needs vehicle testing.

## 2.1.1-creta.3 local test build

Install this before the ccNC Voice companion. The companion keeps the Voice Preview package identity
so the update replaces it. Home lists ccNC Voice. Setup → General → ccNC System Changes offers Open ccNC Voice
when the companion is installed and signed with the same certificate. HMG-API manages the optional wheel binding.

The four command receivers require ordered broadcasts and the signature permission `dev.ccnc.permission.VOICE`.
Home requests a temporary ambient override through HMG-API. Setup checks READY, conditioning mode and
current state before requesting battery conditioning. It can cancel only the request owned by this ccNC mod.
Navigation uses the ccNC Navigation hand-offs and needs working stock navigation for routing.

The Creta climate receiver checks Park and Vehicle control, waits for live readings, then uses the existing
front panel protocol and checks feedback. Try A/C, a fan step or a temperature request in Park. Driver Only
and Sync require support from the car. Voice requests for seat, wheel, defrost, mode or power controls are declined.
Check the screen for the final setting after an interrupted temperature change, which can move partway.

Run `python3 creta/test/voice-receivers.py` after the build to check registration, simulated relative climate
commands, failed readback, ambient and conditioning guards. Actual microphone input, vehicle acknowledgements and
the timing of competing audio and climate sources still need on-car checks.

## 2.1.1-creta.2 local test build

Requires Creta HMG-API 2.0.0-alpha.18 for the SU2IEV colour table and restore checks.
Setup → Vehicle → Lights offers Custom ambient colour when the vehicle reports support.
Request a temporary override in Park. Choose Release to vehicle or change the factory colour to end it.
The display acknowledges dispatch only. Confirm the physical light before relying on the result.

Setup → General → ccNC System Changes → ccNC Valet Screen styles the next supported VRM lock.
The stock app owns the keys, validation, indicators and lockout. Unknown layouts retain their original UI.
Voice Preview is a separate optional mod. The stock camera remains in use.

## 2.1.1-creta.1 local test build

The port builds 13 apps. Setup uses HMG-API for manual battery conditioning, including owner approval,
temperature readback and the engine's warm-pack refusal. The stock systems retain AVM, camera controls,
custom ambient RGB and valet. Projection Extras still owns the voice gestures. The optional NEMESIS
offline voice package, its receivers and the extra CarPlay voice feed are excluded.
Hosted profile selection remains inside SystemUI. The standalone chooser's camera warm-up is disabled on SU2IEV.
With a newer SDK, set HMGAPI_FLOOR_POINTS to the local alpha.12 SDK points.txt to check the private baseline.

## 2.1.0-creta.7 on SU2IEV.IND 260902

This variant needs the Creta HMG-API fork at 2.0.0-alpha.12 or later.
The alpha.11 engine does not recognize the new vehicle commands.

* Setup → EV → Charging uses HMG-API for AC and DC targets (50–100% in 10% steps).
  Battery uses the owner's conditioning setting. A first request can require owner approval and a retry.
  The UI checks Park and reads the setting back. Check the stock screen if a request times out.
* AC current, connector locking and voice levels require supported EV3 rows and a recognized current value.
  The two-mode lock must never offer EV3's third option. Run `python3 creta/test/ev-settings-260902.py <EV3-smali>`
  and `python3 creta/test/vehicle-settings-260902.py <VehicleSetting-smali>` against the stock dump.
* Vehicle settings outside the verified switch list use stock controls where available.
* The side popup toggle covers two extra RightScreenHome calls during the first 60 seconds of system uptime.
  Look for `startup banner skipped` in logs. A warm wake may already be outside that window.
  The stock Media Off refresh is a candidate for the reported No Media banner. Confirm visually on a cold boot.

## The six system changes, as hooks (`creta/mod/src/dev/ccnc/hmgapi/CcncHooks.java`)

Every hook: optional point (`"optional": true`: missing on a car = that change stays stock); switched in ccNC Setup >
General > ccNC System Changes (`Settings.Global ccnc_change_<step>`, "0" = off, read each time the hook acts, unreadable
= off); any error = the car's own behaviour; no ccNC mod hook in the rear camera's, eCall's or telematics' processes.

| Step | Where (process) | Points | What |
|---|---|---|---|
| volume | system_server | `framework.HkmcLoader.automotiveService` (observe), `framework.MicomVolumePanel.onShowVolumeChanged` / `…New` (replace) | The stock strip is skipped only while ccNC Home's bar can draw: both strip methods hooked (then `sys.ccnc.volume_hook=1`, without which Home draws no bar), the switch on, and Home's `VolumeBarAlive` marker running (VolumeOsdService starts it once it reads the car's volume, stops it when it can't; checked about once a second on the mod's own background thread; the hook on the volume path only reads that volatile answer, never a binder call; not checked yet or a failed check = stock strip). Otherwise the stock strip shows: never both, never neither. The bar service starts at boot (StartupProfile's BOOT_COMPLETED and start signals), not only when Home's screen opens; a mute change always shows. The AV-off ("Media off") OSD: `showNotification` is change-only and every other id is shown too on this firmware (SUPPORTED_OSD_PRIORITY: stepofspec 110 > 44), so it's left alone; ccNC Home's notification listener removes it as soon as it's posted (upstream's way) |
| sideosd | RightScreenHome | `rightscreen.SplitScreenService.canShowSsOsd` (replace) | Answers false (all its variants and the binder stub end there), as the NEMESIS step did |
| climate | HKMC_Climate | `climate.ClimateManager.openClimate` / `openSeats` (observe), `framework.ContextImpl.startActivity` (change) | Only on that thread while the key handler runs, only for the exact stock components NewClimateControl / SeatHeatVentPopup, only when ccNC Climate is installed, signed with our key and resolves the stock action: the intent goes to ccNC Climate (same action, extras and flags). The seat key opens ccNC's SeatOverlayActivity (an activity start, as the stock one is; the NEMESIS step's broadcast form isn't possible with a change-only point) |
| welcome | com.mobis.welcome | `framework.VideoView.setVideoUri` (change) | `android.resource://com.mobis.welcome/<welcome_hyundai*>` becomes `/data/ccnc/video/welcome_hyundai.mp4` (setup.sh copies it, 644 in a 755 root folder); goodbye and other videos stay stock |
| consent | SystemUI | `systemui.ConsentScreen.init` / `confirm` (observe), `framework.WindowManagerImpl.addView` (change); called/read: `ConsentScreen.canClose`, `ConsentScreen.container` | The start-up profile chooser inside the stock window (below) |
| usbfiles | USB Music | `usbmusic.AlertPopupView.show` (replace); read: `.type`, `.dismissListener` | For PopupType NOT_SUPPORTED_FILE only: the popup's own close step (onDismiss) without the popup, as the NEMESIS step did; ccNC Home's UsbWatch shows its message |

### Start-up profile chooser (camera-safe design)

- After `ConsentScreen.init()` (SystemUI's main thread, the window just added, no frame drawn yet) the hook loads ccNC
  Home's code from its APK (only when Home is signed with our key) and calls `StartupChooser.host(...)`. The chooser is
  added as the **last child of the stock window's root view** (`container`, a FrameLayout), MATCH_PARENT, opaque and
  clickable: it is in the window's first frame and covers the stock content completely; no touch reaches the stock
  buttons. If the stock screen rebuilds its content (language/layout change: removeAllViews + new content), a hierarchy
  listener puts the chooser back on top in the same pass.
- Experimental in creta.6, the existing addView hook requests hardware drawing for the whole stock startup window.
  Only during init, with the chooser enabled and Home verified, the exact stock container (title ConsentScreen,
  type 2033, flags 0xa20) gets FLAG_HARDWARE_ACCELERATED. This leaves window order, input and confirmation alone.
  The observation-only windowParams point is unused. A same-boot crash marker suppresses the request on recovery.
  Check ccncStartup for first draw canvasHardware and windowHardware, then compare draw timings with creta.5.
  The chooser reads no gear, ACC or reverse state.
- Continue (countdown end or a tap): the selection with the stock CHANGE_FOCUS_CONSENT broadcast, 600 ms later
  `Points.call(canClose)`; only if it answers true, `Points.call(confirm)`. Otherwise "Continuing as X once the car is
  ready…" and it asks again every 2 s. canClose is the stock timer's own gate (screen enabled, no early camera, no
  reverse, power/call state, ACC 0, no locale dialog, no update view, no valet, profile known). The stock 10 s timer
  keeps running underneath. Never HIDE_CONSENT_SCREEN, never CLOSE_CONSENTSCREEN_FORCE.
- Bounded: canClose() also needs the stock screen's ACC status to be 0 (it starts at 5 and changes only on the ACC
  broadcast), no valet, power on or a call, a known profile and no language dialog. The stock Done button doesn't ask
  it, but the chooser covers that button: so when canClose() has said no for 12 s after the tap or countdown, the
  chooser leaves and the stock screen (profile already selected) is what's seen, with its own Done button. The mod
  log then lists the stock screen's own int/boolean fields (canClose()'s inputs among them) for the car visit.
- The screen goes away by its own removal (`dD`: confirm flag, window removed): the chooser goes with it.
- Fail-safe: any point missing, the switch off, Home missing or not ours, an error while opening, drawing or
  continuing → the chooser removes itself and the stock screen is what's seen. One strike: a marker in SystemUI's files
  ("<boot id> <SystemUI pid>") is written when the chooser opens and removed when it leaves or confirm() runs; if
  SystemUI restarted in the same boot with the marker still there (it died with the chooser up), the next start-up
  screen is the stock one, once. A power-off or a soft start with the chooser up is no strike.
- Labelled guess: after the chooser itself continued with another profile, the stock screen shows its "loading"
  popup (individual_loading_popup, an AlertDialog window of the same type) for up to 15 s over everything. The
  `WindowManagerImpl.addView` hook makes only that window invisible and untouchable (alpha 0, no dim): within 20 s
  (elapsedRealtime, so a car off/on never stays inside it) of the chooser's own confirm(), type 2033, a dialog whose
  content holds SystemUI's `id/loading_icon` (only that layout has it on 260902; not the language dialog or the driving
  notice), never a start-up screen's root, added from ConsentScreen's code. A new start-up screen's init() clears the
  last chooser's state first. The chooser
  shows "Continuing as X…" meanwhile. Owner can veto; then drop the point and the popup shows as stock.
- Data: ccNC Profile's provider (photos, default profile, auto-advance), the stock UserProfileManager (names,
  passwords). Theme: last start's copy (no binder call on SystemUI's main thread), refreshed off it for next time.
  Theme packs' own colours/fonts aren't readable from SystemUI (Home's private files): built-in themes only there.
- ccNC Home does nothing of its own at start-up under HMG-API (no default-profile broadcast that could land after
  the driver's tap).

## Root service (least privilege)

`dev.ccnc.common.RootServer` (mod service, root, abstract socket `@ccnc-root`): only ccNC apps' uids (packages.list)
whose package is signed with ccNC's key alone (packages.xml's certificate against the mod's `bin/app-signer`, written
by the build: an app installed later under a removed ccNC app's name is refused),
and only these command shapes (`RootServer.permit`, host-tested): a ccNC setting (`settings put global
ccnc_hardkeys|ccnc_callscreen|ccnc_change_<step> 0|1`); a restart through HMG-API's gear check (`hmgapid reboot`,
exit 75 not in P; an unknown gear is asked again for ~15 s, never taken as P); the requesting app's own scripts in
its own data folder (Storage's scan/clean/usb-delete, the developer menu's log collect/copy) with plain-path
arguments; removing its own temporary folders; the default-home tool from the requesting app's own APK. Anything else:
exit 13, logged. Residual: those scripts' contents are written by the apps themselves, so a compromised ccNC app could
still run its own script as root.

## Build and test

Run `sh creta/test/hooks-test.sh` and `bash ccnc-climate/test/front-panel-test.sh` with a JDK and Android SDK.
The firmware-specific test scripts take locally provided stock files. [NOTES.md](NOTES.md) describes historical
observations from earlier firmware.

For local builds, keep licensed assets in ignored folders. The helper `creta/private-assets.sh` takes
a local unpacked upstream release directory with `files/apks`. Only use assets you have permission to use.
Keep the resulting build private.

Export `ANDROID_HOME`, `HMGAPI_SDK` (unpacked Creta SDK), `MOD_KEY` (with its adjacent .pub), `MOD_UUID`,
`SIGN_KS` (PKCS12), `SIGN_ALIAS`, `SIGN_PASS_FILE`, `STOCK` (local stock system directory for comparison)
and `CAR_MODS` (space-separated paths without spaces for the coexistence test).
Run `bash creta/build.sh` to build and validate locally. The script runs the mod plan on the Creta map
and checks signer identity and coexistence with the supplied mods.
