# Troubleshooting

Applies to v1.1.0 and the preserved hardware setup. First distinguish **Bluetooth connection**, **ELM initialization**, **CAN reception**, **media dispatch**, and **trigger startup**. Diagnostics labels each layer; a successful Bluetooth connection does not prove CAN reception, and a dispatched media key does not prove player receipt.

## Capture useful evidence

Record the app version, phone/Android version, adapter identity, selected trigger, approximate failure time and whether the app was visible, locked, backgrounded or force-stopped. Export Diagnostics before process death: logs are bounded to 2,000 in-memory entries, with the newest 150 displayed. Copy/export does not upload anything. The latest automation status persists separately.

Preserve the existing working settings before changing anything. Compare the exact command sequence with [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md). A log containing the command and response is better evidence than a description such as “CAN failed.” Do not add diagnostic requests as a connectivity test.

## Bluetooth connection failures

| Symptom | Checks and interpretation |
|---|---|
| No OBDII device listed | Pair in Android Bluetooth settings; allow Nearby devices; refresh paired devices. The app supports Classic SPP, not BLE-only adapters. A saved address is retained even when temporarily absent. |
| Connect waits then fails | Confirm adapter power, selected address and phone Bluetooth state. Close Android/Windows serial terminals that may already own the adapter connection. Socket timeout is 12 seconds. |
| Terminal works but app connection fails | Try the explicit **Insecure RFCOMM** setting while disconnected. The app does not silently switch connection modes. Export the BLUETOOTH error. |
| CarBusInterface failed in earlier experiments | That failure is historical and does not prove this adapter cannot connect to Android; modern terminals and this app were reported working. Its exact cause is unknown. |
| Repeated transport retries | Reconnect preference uses 2/4/8/16/30-second backoff. Disconnect stops it. Check power/range and trigger-loss setting; do not confuse an ongoing retry with a new connection for every event. |
| D300 audio stopped | Confirm Android still routes media to D300. This app does not select audio outputs or alter A2DP. Distinguish the D300 trigger address from the OBDII ELM address. |

There is no discovery loop, location permission, hidden RFCOMM channel-number call or Bluetooth-stack reset in the app.

## Initialization fails before monitoring

- Every command must be its own CR-terminated transmission. Semicolon lists are not supported.
- Preserve `ATPBE00A`, `ATTPB`, and `ATCRA06284000`. Do not replace them with guessed alternatives.
- The editor intentionally permits only `ATL0/1`, `ATS0/1`, and the receive identifier within the confirmed sequence. A rejected custom command is an application safety constraint, not a Bluetooth fault.
- `ATZ`/`ATI` are expected to return an ELM327 banner; configuration commands expect `OK`. Unexpected output is logged and stops initialization.
- A missing `>` times out rather than allowing blind writes. The app initially sends a space and, if needed, the local identity query `ATI`; it never uses a bare CR that might repeat an older diagnostic request.
- If a clone emits a different legitimate banner or format, preserve the raw transcript for a narrowly tested compatibility change. Do not broadly accept arbitrary responses.

## Unsupported `ATCSM1`

The owner's clone returns `?`. v1.1.0 shows **UNSUPPORTED** and continues to `ATMA`, without an acknowledgment dialog. `OK` is shown as reported support only; it is not proof of electrical silence. Another unexpected probe response still fails initialization.

Unverified adapters are intended for parked testing. Permanent driving use requires electrically compatible listen-only hardware. There are no testing timers, stored verification records, GPS, speed detection or motion-sensor gates to configure. Do not try to silence the warning by sending `ATCSM0` or relaxing the command allowlist.

## `000 RTR`, `CAN ERROR`, and malformed records

`000 RTR` is not the expected steering-wheel data format. Earlier incorrect initialization produced this output, but its exact root cause was not measured. The parser rejects RTR and the service stops; it must not convert such output into a button press.

Check the working yellow routing adapter and exact initialization. Confirm the filter remains `06284000` and the capture format has four identifier bytes plus eight payload bytes. The app does not accept a DLC column or arbitrary 11-bit records. Do not assume a 50 kbps setting alone establishes physical-layer compatibility. See the pinout evidence limits in [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md).

`CAN ERROR`, `BUS ERROR`, `DATA ERROR`, `RX ERROR`, monitoring `?`, unexpected prompts and oversized lines halt processing. Do not “repair” them by sending CAN frames, requests, alternate baud rates or flow-control commands. Collect the error transcript and review before reconnecting.

## `BUFFER FULL` and `STOPPED`

The implemented recovery is deliberately bounded:

1. Record the status and wait up to six seconds for the actual ELM prompt.
2. Once that prompt arrives, wait 500 ms and restart only `ATMA`.
3. Permit at most three restarts for that transport connection, retaining pressed-button state.
4. If no prompt appears or the limit is reached, stop for review.

Check whether the receive filter was applied and accepted. A wrong configuration may flood a clone with unsuitable traffic. A queue overflow is separately classified as a transport I/O problem; reconnect may occur if enabled, after fresh synchronization. High logging/frame rates and slow clone firmware are possible contributors, not proven diagnoses. Silence by itself never triggers a write or reset.

## Connected but no CAN frames

Check the yellow adapter, vehicle bus activity and the selected identifier. The status changes to “no matching frames” after five seconds. That is informational, not proof that the socket failed. The app never sends wake-up traffic to obtain data. Wrong-ID frames are ignored. Export logs to distinguish silence from malformed frames or status messages.

Only the supplied vehicle, pins 1/9 arrangement and terminal sequence are the known working baseline. No other vehicle model, cable color, transceiver or OBD pin pair has been validated by this project.

## Frames arrive but music does not respond

- Release every wheel button once after each new connection; `00/00` arms input. This is required duplicate suppression, not a safety dialog.
- Check the configurable mappings. Right middle and voice default to disabled. Only volume-up/down were individually confirmed in the original vehicle experiment.
- Start playback in the intended music app, then test Previous, Play/pause, Next and Mute without relying on CAN. Test media volume in Settings.
- Android chooses the active media consumer. Stop competing players if necessary. Dispatch logs cannot confirm receipt by Spotify, Apple Music, YouTube Music or another app.
- Track changes should occur once per press. Volume repeats require fresh frames; a low frame rate can make repeats slower than the configured interval. There is no catch-up burst.
- Mute applies to Android's media stream, not a direct command to the D300 or DSP. The app sends no call-control or assistant-launch action by default.

Do not immediately add notification-listener access, a competing MediaSession or audio-focus requests to solve a single-player report; first reproduce and identify the failing layer.

## Bluetooth trigger does not start or stop the service

| Situation | Expected behavior / remedy |
|---|---|
| Trigger selected but not authorized | Save Settings, then approve **Authorize background trigger** through Android Companion Device Manager |
| Background operation disabled | Enable it before saving a trigger; automatic background starts are intentionally disabled otherwise |
| Trigger already connected when configured | Disconnect/reconnect it once; configuring it does not fabricate an event |
| ELM selected as its own trigger | Not allowed; use D300 or another distinct paired Classic device |
| Duplicate connection broadcast | No new socket; expected deduplication |
| Rapid disconnect/reconnect | Starts inside the 30-second cooldown are suppressed, not deferred; reconnect after cooldown or Connect manually |
| Manual Disconnect was pressed | Auto-start stays suppressed until the trigger actually disconnects and reconnects |
| Trigger disappeared but ELM keeps running | Enable the optional disconnect-on-trigger-loss setting; it is off by default |
| Only the audio profile disconnected | Another Classic profile may keep the ACL link alive; ACL disconnection is the trigger, not pausing music or merely changing audio routing |
| LE portion of a dual-mode device disconnected | Ignored, to avoid ending a Classic audio session |
| Android refuses background FGS start | Read the persistent automation status and notification, confirm association/permissions, and open the app to connect; no alarm/retry workaround is scheduled |
| App was force-stopped | Open it again before expecting events; force-stop differs from normally closing/swiping the activity |
| Phone rebooted | Unlock once and reconnect the trigger. No boot receiver or pre-unlock service start is implemented |

Locked-screen and closed-activity behavior uses supported Android mechanisms, but Samsung battery management and permission state still matter. The owner reported the application works; an exhaustive locked-screen/force-stop/trigger matrix was not captured. Do not present emulator testing as RF validation.

## Android installation, signing and upgrades

The APK is debug-signed, minSdk 26 and targetSdk 36. Android 16 install/launch was verified in CI. Allow installation from the browser/file manager when sideloading. Nearby devices is required; notification access here means ordinary notification display permission, not a notification listener.

**Signature conflict updating the original cloud v1.0.0:** that APK used an ephemeral CI key. Do not uninstall first if settings matter. Use [README's ADB migration instructions](README.md#preserve-settings-when-upgrading-the-original-cloud-apk). The helper saves and validates preferences before any optional reinstall. It requires authorized ADB, not root. After reinstall, grant permissions again. If recovery fails, retain the backup path printed by the helper.

New main-branch builds must match signer SHA256:

```text
7051396b4521c1694fb5bee181444267399a1d0d8a9ca7c8fdb572723c508243
```

This is a **certificate fingerprint**, not the APK file checksum. Use `releases/v1.1.0/SHA256SUMS.txt` for the latter. Different-key fork/PR builds are not upgrade replacements for the main release.

## Build/CI issues already encountered

- Use Java 17 and the wrapper, not a random system Gradle version. `JAVA_HOME` can point at the installed Android Studio JBR on this computer.
- `local.properties` is local-only. Windows SDK paths need the colon escaped, e.g. `sdk.dir=C\:/Users/edgar/AppData/Local/Android/Sdk`.
- SDK platform 36 and build-tools 35.0.0 must exist with licenses accepted. The obsolete SDK package `tools` is not used.
- Some CI jobs lack `sdkmanager` on PATH; the workflow uses the explicit SDK path where needed.
- Do not assume restoring a debug keystore is sufficient: set `FIAT_DEBUG_KEYSTORE` and verify the signer. CI enforces the expected fingerprint.
- UI Automator previously could not obtain idle state because unchanged text was repeatedly assigned. The current UI avoids that; do not reinstate redundant updates.
- After source edits settle, run the appropriate complete checks. Do not interpret stale intermediate lint output from files changing during analysis as a vehicle defect.

The documentation/archive pass does not rebuild or replace the known working APK. Its provenance and offline reports are in [releases/v1.1.0](releases/v1.1.0/).
