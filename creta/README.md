# ccNC for Gen5W, Creta fork (private)

Upstream ccNC v2.0.5 (39e2635) plus only what the Hyundai Creta Electric India (SU2IEV.IND, firmware 260430) needs
for correctness or safety. Every change outside this folder is marked "Creta fork" and, except the ones marked
generic, only acts when `dev.ccnc.common.Creta.is()` (ro.build.product starts with SU2IEV).

| # | Change | Files | Why |
|---|---|---|---|
| 2 | Creta climate encodings: SYNC 2 on / 1 off, fan as BLOWER_UP_DN presses, modes 1 and 2 only, Driver Only 0x18 1 on / 0 off; nothing else sent | climate `DatcSource.sendCreta` | Read test 26 Nov 2026; upstream's SYNC 1 turns Sync off here. Driver Only: the stock HKMC_Climate's own call (InteriorClimateNew.hs), seen as HU_DATC_DrvOnlySet / DATC_DriverOnlyDisp in the logs |
| 3 | Equipment on the Creta: dual zone + SYNC (+ 2.0.5's Driver Only) only (no seat buttons, wheel, rear, AUTO); no OFF button | climate `Equipment.creta`, `ClimateView` | USM answers -1 for every option, which upstream reads as "show everything"; seats are set by the car's own buttons; AUTO and its levels not confirmed here |
| 4 | `owner_press` marker before each press | climate `OwnerPress` | HMG-API climate-creta mod tells ccNC presses from the car's |
| 5 | Settings > Vehicle / EV: only SmartControl items written and shown on the Creta (2.0.5's EV tabs included: none allow-listed, so the EV page is the read-only charge limits, without the "not readable" note) | settings `SmartControl`, `VehicleSectionUsm`, `VehicleSection`, `EvSection` | Upstream writes every stock item ("not tested on car"), driver assistance included. AC charge limit read-only (owner) |
| 6 | Media notification helper found by signature (upstream-able) | settings `GeneralStock`, `GeneralSection` | Creta has dx.H/j, not dv.H/i |
| 7 | SU2IEV -> Hyundai fonts (upstream-able) | common `Fonts` | No entry upstream |
| 8 | Uninstall gives the right-screen panel back (upstream-able) | home `SplitScreenHider`, `SplitRestoreReceiver`, manifest, `preun.sh` | Upstream leaves the stock panel off after uninstall |
| 9 | Package `ccnc.creta`: installs only on SU2IEV.IND 260430, `!ccnc.gen5w`; our signing key | `livepatch/gen5w/template/*`, `mkgen5w.sh` (PKG_ID, CCNC_PREBUILT), `creta/build.sh` | Same signer as the apps already on the car |
| 10 | Quick Control / Setup brightness through setUserBrightness in both modes; Quiet Mode followed by the stock sound app's two broadcasts | common `QuickCar`, settings `DisplaySection` | The Creta has the new light sensor; its stock Illumination screen (DisplayIlluminationNew.aY) then always uses setUserBrightness + user_bright; stock Utils.setRearSleepMode sends CHANGED_RSM_STATUS and QUIET_MODE |
| 11 | No SiriusXM, no ccNC Plug-in Hybrid on the Creta | radio `MainActivity`, home `AppRepo` | India FM / AM; an EV (no stock PHEV app either) |
| 12 | Start-up chooser follows ACC (generic, upstream-able) | common `StartupScreen`, `StartupChooser`, home `StartupProfile` | 15 of 20 failed (logs 222-233): door wake at ACC 6, stock screen continues only at ACC 0; reopened on switch-off (7 / 255) |
| 13 | EV Electricity Use from getDrivingHistory / getCO2Rdc on CAN DB generation < 2 (upstream-able) | ev `EvData.cretaEnergy` | The Creta reports generation 0; its stock EV3 (a.f.cu) uses those, the trip-sum flags ccNC read stay 0 (screen showed 0) |
| 14 | EV range (ccNC EV and the Home EV card) from HEV flag ADDED_DIST_DATC_OFF (0x26): bits 8..23 = km, "--" while DISPLAY_DTE_OFF (0x27) is 1, miles when the trip unit is 2; logged as `ccncEv ... dte=N (Creta 0x26=... 0x27=... 0x9/0xb=...)` and `ccncHome ev card range=...` | common `Creta.range`, ev `EvData.snapshot`, home `HomeActivity.evTick` | The Creta never sends ELECTRIC_DTE / TOTAL_DTE (0x9 reads 0, 0xb 65535; no HEVService set for either in any log), so the screen showed 0 km. Its stock EV3 (a.f.g, ui.f.dW) takes the range from 0x26 this way; 32 EV3 log lines (19-26 Nov) give dte_cur = bits 8..23, and HSCAN ableDriveDistance (ev-routing-creta logs) reads the same km at the same charge |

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

Build: `creta/private-assets.sh <unzipped upstream package>` once (e.g. `ext/ccnc-gen5w-store-2.0.5/extracted`), then
`V=2.0.5.2 creta/build.sh` (2.0.5.2 = 2.0.5.1 + #14). The SmartControl rows can be checked with the host test of the 2.0.0.x branch
(`creta-ccnc/ccnc-settings/test/smartcontrol.py`) against the car's HKMC_VehicleSetting and framework.
The start-up profile screen (LivePatch consent step on SystemUI.odex) is upstream's; the tool leaves SystemUI stock if
its code doesn't match exactly, and then the car's own start-up screen shows.
