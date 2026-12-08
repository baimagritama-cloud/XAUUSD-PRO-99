# Stage 14C — Physical Android monitoring acceptance (Gate 11)

Status: NOT RUN. Emulator evidence does not substitute for physical hardware. Use a debug APK from a verified CI build, not a final release. No paid service required.

## Setup
Record commit, APK build/run, phone model, Android version, battery optimization state, notification permission, network type and local/UTC time. Use an open XAUUSD market. Enable monitoring in Notifications; verify persistent notification and LIVE quote. Do not change battery exemption silently. Record original settings and restore them afterward.

## Cases
| Case | Procedure | Acceptance evidence |
|---|---|---|
| Background | Press Home, lock screen for 15 minutes | Persistent notification; fresh quote on recovery; record any gap |
| Network | Disable connectivity for 60 seconds, restore while app remains backgrounded | No false LIVE during loss; actual fresh quote after reconnect |
| Enabled reboot | Enable monitoring, reboot, unlock device without opening app | Persistent notification returns; fresh LIVE evidence without manual launch |
| Disabled reboot | Disable monitoring, verify notification removed, reboot and unlock | No monitoring notification or service restart for at least 60 seconds |
| Battery policy | Repeat background test under normal OEM policy; separately record any user-approved exemption | Record actual behavior and restrictions, do not claim exemption-free pass if exempted |

For precise tick age <=15 seconds and service/heartbeat timestamps, collect runtime diagnostics via ADB if available; otherwise mark these numerical checks NOT VERIFIED, even if visible notification returns. Screen recordings and screenshots with timestamps support observable behavior only. Never use force-stop as a proxy for spontaneous LMK; spontaneous process death remains separate unless observed and documented. Do not claim locked-screen Doze merely from screen-off; verify actual idle state via Android diagnostics when available.

## Result record
For each case record start/end times, expected and actual result, evidence filenames, PASS/FAIL/NOT VERIFIED, and any OEM restrictions. Stop on unsafe device conditions. Restore original monitoring and battery settings. Gate 11 physical acceptance remains open until evidence is reviewed.
