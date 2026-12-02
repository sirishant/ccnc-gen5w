# ccNC for Gen5W, Creta fork

Upstream ccNC v2.0.6 (213e5ad) plus only what the Hyundai Creta Electric India (SU2IEV.IND, firmware 260430) needs
for correctness or safety. Every change outside this folder is marked "Creta fork" and, except the ones marked
generic, only acts when `dev.ccnc.common.Creta.is()` (ro.build.product starts with SU2IEV).

| # | Change | Files | Why |
|---|---|---|---|
| 2 | Creta climate encodings: SYNC 2 on / 1 off, fan as BLOWER_UP_DN presses, modes 1 and 2 only, Driver Only 0x18 1 on / 0 off; nothing else sent | climate `DatcSource.sendCreta` | Read test 26 Nov 2026 (upstream 2.0.6 now sends SYNC the same way, but still sets the fan by level and sends defrost / other modes, so the Creta path stays). Driver Only: the stock HKMC_Climate's own call (InteriorClimateNew.hs), seen as HU_DATC_DrvOnlySet / DATC_DriverOnlyDisp in the logs |
| 3 | Equipment on the Creta: dual zone + SYNC (+ 2.0.5's Driver Only) only (no seat buttons, wheel, rear, AUTO); no OFF button | climate `Equipment.creta`, `ClimateView` | USM answers -1 for every option, which upstream reads as "show everything"; seats are set by the car's own buttons; AUTO and its levels not confirmed here |
| 4 | `owner_press` marker before each press | climate `OwnerPress` | HMG-API climate-creta mod tells ccNC presses from the car's |
| 5 | Settings > Vehicle / EV: only SmartControl items written and shown on the Creta (2.0.5's EV tabs included: none allow-listed, so the EV page is the read-only charge limits, without the "not readable" note) | settings `SmartControl`, `VehicleSectionUsm`, `VehicleSection`, `EvSection` | Upstream writes every stock item ("not tested on car"), driver assistance included. AC charge limit read-only (owner) |
| 6 | Media notification helper found by signature (upstream-able) | settings `GeneralStock`, `GeneralSection` | Creta has dx.H/j, not dv.H/i |
| 7 | SU2IEV -> Hyundai fonts (upstream-able) | common `Fonts` | No entry upstream |
| 8 | Uninstall gives the right-screen panel back (upstream-able) | home `SplitScreenHider`, `SplitRestoreReceiver`, manifest, `preun.sh` | Upstream leaves the stock panel off after uninstall |
| 9 | Package `ccnc.creta`: installs only on SU2IEV.IND 260430, `!ccnc.gen5w`; our signing key | `livepatch/gen5w/template/*`, `mkgen5w.sh` (PKG_ID, CCNC_PREBUILT), `creta/build.sh` | Same signer as the apps already on the car |
| 10 | Quick Control / Setup brightness through setUserBrightness in both modes; Quiet Mode followed by the stock sound app's two broadcasts | common `QuickCar`, settings `DisplaySection` | The Creta has the new light sensor; its stock Illumination screen (DisplayIlluminationNew.aY) then always uses setUserBrightness + user_bright; stock Utils.setRearSleepMode sends CHANGED_RSM_STATUS and QUIET_MODE |
| 11 | No SiriusXM, no ccNC Plug-in Hybrid on the Creta | radio `MainActivity`, home `AppRepo` | India FM / AM (2.0.6 also counts the SXM tuner service: still gated); an EV, but its firmware does carry the stock PHEV app (`HKMC_TAppPHEV.apk` = com.hkmc.daudio.app.phev2), so upstream's stock-app check alone would show Plug-in Hybrid. ccNC EV stays: upstream 2.0.6 shows it when com.hkmc.daudio.app.ev3 is installed, which the Creta has (`HKMC_TAppEV3.apk`) |
| 12 | Start-up chooser follows ACC (generic, upstream-able) | common `StartupScreen`, `StartupChooser`, home `StartupProfile` | 15 of 20 failed (logs 222-233): door wake at ACC 6, stock screen continues only at ACC 0; reopened on switch-off (7 / 255) |
| 13 | EV Electricity Use from getDrivingHistory / getCO2Rdc on CAN DB generation < 2 (upstream-able) | ev `EvData.cretaEnergy` | The Creta reports generation 0; its stock EV3 (a.f.cu) uses those, the trip-sum flags ccNC read stay 0 (screen showed 0) |
| 14 | EV range (ccNC EV and the Home EV card) from HEV flag ADDED_DIST_DATC_OFF (0x26): bits 8..23 = km, "--" while DISPLAY_DTE_OFF (0x27) is 1, miles when the trip unit is 2; logged as `ccncEv ... dte=N (Creta 0x26=... 0x27=... 0x9/0xb=...)` and `ccncHome ev card range=...` | common `Creta.range`, ev `EvData.snapshot`, home `HomeActivity.evTick` | The Creta never sends ELECTRIC_DTE / TOTAL_DTE (0x9 reads 0, 0xb 65535; no HEVService set for either in any log), so the screen showed 0 km. Its stock EV3 (a.f.g, ui.f.dW) takes the range from 0x26 this way; 32 EV3 log lines (19-26 Nov) give dte_cur = bits 8..23, and HSCAN ableDriveDistance (ev-routing-creta logs) reads the same km at the same charge |
| 15 | No "use the car instead" wording on the Creta: 2.0.6's climate toast for cars without front control (the tap is reverted and logged instead) and the Bluetooth "use the car's own Bluetooth settings" failure toast (shortened) | climate `MainActivity.onChanged`, settings `BluetoothSectionDevices` | Owner rule. The Creta answers supportFrontClimateControl=true in every drive log, so the climate one is a safety net |
| 16 | versionCode of every app from V (2.0.6.1 -> 2000601) through a stand-in aapt2 in the build only | `creta/build.sh` | Upstream keeps its codes between releases (Home 18): each Creta build installs above the last. Going back to an older Creta build than 2.0.6.1 needs an uninstall first |

2.0.6.1 (on upstream 2.0.6): nothing dropped; #2 and #11 kept (see the table), #12 merged with upstream's new start-up
diary (every ACC decision is also a diary line), #15 and #16 new. Upstream 2.0.6 has no LivePatch change (scripts,
bin and patch.jar's classes.dex equal to 2.0.5's). Kept as upstream after a check: the smart ventilation notice
replacement (its id 17040560 is a string resource there; on the Creta 0x010403b0 is autofill_city_re, so it doesn't
fire here and system notices are only logged), battery % without rounding (as the cluster, on upstream's car), EV app
shown by the stock EV3 app, the seat-popup rescue, volume-popup stream rules, SoundHound hidden by default (the
Creta has com.SoundHound), CarPlay play/pause, album-art mask, °F temperature steps (the Creta is °C: 0.5 as before).
Pushed 2.0.6 source covers the release binary (dexdump class, method and field names of the release APKs all present
in this build for home, climate, radio, settings, media, ev).

Dropped in 2.0.5.1: #1, the USM setters by name: upstream 2.0.5's `Usm.code()` reads every code from
`IUSMService$Stub.TRANSACTION_<name>`, and the Creta's stub has all five setters (0xd5 FrontSeatHeatDrvStep, 0xd6 Ast,
0xba / 0xbb rear, 0xd4 wheel; 0xd3 is BlindSpotSafetyWarningSound), so its numeric fallback never runs here; the
car log shows "reads by method name", and Equipment.creta shows no seat or wheel control anyway. Upstream's BCM
front-seat fallback reads by name too (Creta stub: 0x14..0x17 are those getters).

Checked and kept as upstream: the climate-button step (fits the Creta's HKMC_Climate.odex offline: build.sh), the
volume and side-popup steps, the start-up profile screen step (decided on the car), Quick Control's Display Off
(stock DisplaySetting "setDisplayOff" -> MicomPowerManager.setScreenOn(false)) and navigation volumes (the stock sound
app's smart control, type 10, keys 1207 / 1209, range-checked there), the read-only Quick Control climate widget,
Driver Only's display (DatcStatus field 22 is DriverOnly on this firmware). Pushed 2.0.5 source = the store binary
(dexdump class, method and field names equal for climate, home, ev, settings, radio, apart from javac synthetics).

Dropped since 2.0.0.2 because upstream 2.0.3 covers it: right-hand drive (`Drive.rhd`, persist.sys.climate.rhd), live
climate values (worker thread + main-thread draw), DATC reads by name, HMG-API stock copies (post.sh, `nemesis livepatch
stock`), Android Auto / CarPlay tiles (mode manager), Digital Picture Frame tab (removed upstream), climate-button and
welcome steps (shape-based, fit the Creta files), the no-`nemesis-d` change (upstream's uninstall cleanup needs it).
Not carried: the AC charge-limit write through HEVManager (upstream shows the limits read-only).

Build: `creta/private-assets.sh <unzipped upstream package>` once (e.g. `ext/ccnc-gen5w-release-2.0.6/extracted`, the
v2.0.6 GitHub release, SHA256SUMS checked), then `V=2.0.6.1 creta/build.sh`. Its checks: every app builds and is signed
with our key; upstream's patch tool fits the Creta's own volume, sideosd, climate and (since 2.0.6.1, from the
stock copy `~/hmg-private/stock/creta-260430-full`) SystemUI consent files, and a second run finds each done.
The SmartControl rows can be checked with the host test of the 2.0.0.x branch
(`creta-ccnc/ccnc-settings/test/smartcontrol.py`) against the car's HKMC_VehicleSetting and framework.
The start-up profile screen (LivePatch consent step on SystemUI.odex) is upstream's; the tool leaves SystemUI stock if
its code doesn't match exactly, and then the car's own start-up screen shows.

The evidence behind these changes (car readings, encodings, what was tested where): [NOTES.md](NOTES.md).
