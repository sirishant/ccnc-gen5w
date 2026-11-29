# ccNC for Gen5W, Creta fork (private)

Upstream ccNC v2.0.3 plus only what the Hyundai Creta Electric India (SU2IEV.IND, firmware 260430) needs for
correctness or safety. Every change outside this folder is marked "Creta fork" and, except the USM fix, only acts
when `dev.ccnc.common.Creta.is()` (ro.build.product starts with SU2IEV).

| # | Change | Files | Why |
|---|---|---|---|
| 1 | Seat and wheel-warmer writes looked up by method name (upstream-able) | climate `Usm` | The numbers differ per firmware: on the Creta 0xd3 = blind-spot warning sound, 0xd4 = wheel warmer, 0xd5 = driver seat heat |
| 2 | Creta climate encodings: SYNC 2 on / 1 off, fan as BLOWER_UP_DN presses, modes 1 and 2 only; nothing else sent | climate `DatcSource.sendCreta` | Read test 26 Nov 2026; upstream's SYNC 1 turns Sync off here |
| 3 | Equipment on the Creta: dual zone + SYNC only (no seat buttons, wheel, rear, AUTO); no OFF button | climate `Equipment.creta`, `ClimateView` | USM answers -1 for every option, which upstream reads as "show everything"; seats are set by the car's own buttons |
| 4 | `owner_press` marker before each press | climate `OwnerPress` | HMG-API climate-creta mod tells ccNC presses from the car's |
| 5 | Settings > Vehicle / EV: only SmartControl items written and shown on the Creta | settings `SmartControl`, `VehicleSectionUsm`, `VehicleSection` | Upstream writes every stock item ("not tested on car"), driver assistance included |
| 6 | Media notification helper found by signature (upstream-able) | settings `GeneralStock`, `GeneralSection` | Creta has dx.H/j, not dv.H/i |
| 7 | SU2IEV -> Hyundai fonts (upstream-able) | common `Fonts` | No entry upstream |
| 8 | Uninstall gives the right-screen panel back (upstream-able) | home `SplitScreenHider`, `SplitRestoreReceiver`, manifest, `preun.sh` | Upstream leaves the stock panel off after uninstall |
| 9 | Package `ccnc.creta`: installs only on SU2IEV.IND 260430, `!ccnc.gen5w`; our signing key | `livepatch/gen5w/template/*`, `mkgen5w.sh` (PKG_ID, CCNC_PREBUILT), `creta/build.sh` | Same signer as the apps already on the car |

Dropped since 2.0.0.2 because upstream 2.0.3 covers it: right-hand drive (`Drive.rhd`, persist.sys.climate.rhd), live
climate values (worker thread + main-thread draw), DATC reads by name, HMG-API stock copies (post.sh, `nemesis livepatch
stock`), Android Auto / CarPlay tiles (mode manager), Digital Picture Frame tab (removed upstream), climate-button and
welcome steps (shape-based, fit the Creta files), the no-`nemesis-d` change (upstream's uninstall cleanup needs it).
Not carried: the AC charge-limit write through HEVManager (upstream shows the limits read-only).

Build: `creta/private-assets.sh <unzipped upstream release package>` once, then `V=2.0.3.1 creta/build.sh`.
The start-up profile screen (LivePatch consent step on SystemUI.odex) is upstream's and untested on any car; the
tool leaves SystemUI stock if its code doesn't match exactly, and then the car's own start-up screen shows.
