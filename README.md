# Fiat Media Control

## Permanent local project and preserved release

The permanent source of truth for future development is this complete local Git working directory:

```text
C:\Users\edgar\Documents\Codex\2026-12-04\build-fiat-media-control-android-application
```

The remote mirror is [edgard-sayah/FiatMediaControl](https://github.com/edgard-sayah/FiatMediaControl). Reopen this directory in a new Codex session and read [AGENTS.md](AGENTS.md) first. Source, resources, tests, Gradle wrapper/configuration, CI and scripts are preserved here. Generated build caches and machine-specific SDK settings are intentionally ignored by Git.

**Latest working release: v1.1.0, version code 2.** The exact validated debug-signed [APK](releases/v1.1.0/FiatMediaControl-v1.1.0-debug.apk) is preserved in `releases/v1.1.0/`, together with [checksums](releases/v1.1.0/SHA256SUMS.txt), [provenance](releases/v1.1.0/release.json), an upgrade helper and [offline verification reports](releases/v1.1.0/validation.zip). This copy is independent of Actions artifact retention. It came from source commit `293b22da704520725144632e9494ee38fb7cad79` and [successful workflow 47329896043](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47329896043); the later documentation commit does not imply a new build.

APK SHA256: `77e0704e1a03c1299d51a6f8a2ebd4601ebfaf29b5f91bb2ce704890a2820fca`.

| Documentation | Contents |
|---|---|
| [README.md](README.md) | Overview, installation, permissions, prerequisites and build instructions |
| [ARCHITECTURE.md](ARCHITECTURE.md) | Implemented layers, lifecycle, automation and preference contract |
| [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md) | Confirmed commands, CAN findings, mappings and evidence boundaries |
| [DEVELOPMENT_HISTORY.md](DEVELOPMENT_HISTORY.md) | Experiments, failed approaches, fixes and acceptance history |
| [TROUBLESHOOTING.md](TROUBLESHOOTING.md) | Connection, CAN, media, Android and upgrade diagnosis |
| [CHANGELOG.md](CHANGELOG.md) | Released versions and documentation preservation |
| [ROADMAP.md](ROADMAP.md) | Prioritized future work; no implied authorization to implement it |
| [HARDWARE.md](HARDWARE.md) | Current installation and untested hardware alternatives |
| [AGENTS.md](AGENTS.md) | Instructions and non-regression rules for future sessions |

All nine documents are at the project root. [Release notes](releases/README.md) explain archive verification and provenance. The owner reports the application works; the preserved automated evidence covers 46 passing JVM tests, lint, signature verification, Android 16 emulator installation/launch, signing-key migration and a normal update. It does not certify physical electrical behavior or every player/trigger scenario.

## Overview

Native Android steering-wheel media controls for a **2013 US Fiat 500 1.4 MultiAir**, a Bluetooth Classic ELM327 clone, and the yellow Fiat adapter routing body CAN to pins 1/9. Kotlin, Android 8–16 (minimum API 26, target/compile API 36), no root, Tasker, paid plugin, network permission, or runtime library dependencies beyond Kotlin.

## Download and install

1. Open [Android APK workflow runs](https://github.com/edgard-sayah/FiatMediaControl/actions/workflows/android.yml) and choose a successful run for `main`.
2. Download **FiatMediaControl-debug** under Artifacts (GitHub sign-in may be required), unzip it, and open `app-debug.apk` on the phone. Allow installation from the browser/file manager when Android asks. This is an installable, debug-signed APK.
3. Pair **OBDII** in Android Bluetooth settings. Keep the D300 paired/connected as the phone's media audio output.
4. Open the app, grant **Nearby devices**, select OBDII, then Connect. Notification permission is optional but makes the foreground-service status and Disconnect action accessible.
5. Monitoring starts after successful initialization. A visible informational warning reports the actual silent-mode response, without confirmation dialogs. Release all steering-wheel buttons once after connecting/reconnecting to arm controls.
6. Start music in YouTube Music, Apple Music, Spotify, or another standard media player. Try the four manual controls before testing steering-wheel input. Settings also provides volume up/down tests.

**Version 1.1.0 upgrade:** the original 1.0.0 cloud build used an ephemeral debug signing key, so a normal in-place update from that APK is not possible. Do not uninstall it if you want to preserve its settings. Use the settings-preserving upgrade helper below. Version 1.1.0 and subsequent main-branch cloud builds use a stable debug key stored in a repository secret; subsequent updates retain settings normally. The original locally built APK already uses this stable key. No production signing key is included.

## Bluetooth-triggered connection (1.1.0)

1. Keep the existing ELM adapter selected. In Settings, enable **Keep working in the background**.
2. Choose D300 (or another paired Bluetooth Classic device) under **Auto-connect trigger device**. The trigger must be different from the ELM adapter. Optionally enable **Disconnect ELM when trigger disconnects**.
3. Save settings, then tap **Authorize background trigger**. Approve Android's one-time Companion Device Manager association for that exact device. This is Android background-execution authorization, not a safety acknowledgment. Existing Bluetooth pairing remains intact; no audio profile is changed.
4. Disconnect and reconnect the trigger. Its Classic ACL connection event starts the connected-device foreground service and ELM initialization, even with the activity closed or the screen locked, when Android permits it. No activity is launched automatically. If authorization or background starting is blocked, the app stores the reason in Diagnostics/main status and posts an actionable notification when notification permission is available.

This uses a manifest receiver for Android's protected `ACTION_ACL_CONNECTED`/`ACTION_ACL_DISCONNECTED` broadcasts, which are exempt from implicit-broadcast restrictions. The Companion Device Manager association plus `REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND` supplies the documented background-FGS exemption. A single tightly filtered system association may scan during setup; the app performs no discovery or polling during normal operation. A2DP is not required for the trigger: ACL means the physical Classic link, not playback starting/stopping. Disconnecting only an audio profile while another Classic profile stays connected may not produce ACL disconnection.

There is one start per connection edge, persisted across process recreation. Repeated events do not open duplicate sockets. A 30-second start cooldown limits link-flapping; no delayed background-start retry is scheduled. Manual Disconnect suppresses further starts until the trigger actually disconnects and reconnects. Disconnect events invalidate queued automatic starts. A session ownership guard prevents overlap while the previous socket closes. ELM transport reconnects retain the original bounded backoff and stop when the service is stopped. Disable the trigger in Settings to remove its companion association.

**Android limitations:** Force-stop prevents broadcast delivery until the app is opened again. Swiping the activity away normally does not force-stop it, but Samsung battery restrictions can behave differently. Unlock once after reboot; this app does not run before credential-protected settings are available and does not invent a connection event at boot. Enabling a trigger while it is already connected requires reconnecting it once. Process death does not automatically recreate the ELM session without a fresh trigger edge. Re-grant Nearby devices if revoked. Keep notifications enabled to see blocked-start guidance; review Samsung battery restrictions if needed. These constraints are reported rather than bypassed with alarms, GPS, motion sensors, or telemetry.

## Preserve settings when upgrading the original cloud APK

The [upgrade helper](scripts/Upgrade-FiatMediaControl.ps1) needs PowerShell 7, Android platform-tools (`adb`), and a phone connected to ADB with debugging authorized (USB or Android wireless debugging). It does not require root. Download the new APK and the **FiatMediaControl-upgrade-helper** workflow artifact, then run:

```powershell
pwsh -File .\Upgrade-FiatMediaControl.ps1 -Apk .\app-debug.apk -AllowSigningKeyMigration
# Optional: -Adb C:\path\to\adb.exe -Serial YOUR_DEVICE_SERIAL
```

It first stops the app, reads the installed debug app's complete `fiat.xml` preferences using `run-as`, validates and saves a uniquely named backup on the computer, and attempts an ordinary update. Only on a signing-key conflict, and only with the explicit migration flag and verified backup, does it reinstall and restore all settings. It reads them back to verify restoration before launching. Existing CAN commands, filter, adapter, button mappings, repeat timing and switches are retained verbatim. Grant Nearby devices and notifications again after the one-time reinstall; Android runtime grants cannot be transferred between signing identities. Keep the backup if any recovery error occurs. In-memory diagnostics are not persisted by the old application.

If ADB is unavailable, Android cannot transfer private settings to an APK with a different signing key: record your settings before a manual uninstall/reinstall. This signing limitation cannot be solved by application code. New settings default to disabled and do not replace existing preference keys. CI exercises the helper against differing signing keys and then a normal same-key update on Android 16.

## Safety and verification boundaries

The user confirmed that their clone receives these frames in Windows and Android terminals and that volume up/down bit mappings work in the vehicle. **That is supplied evidence, not physical testing performed during this implementation.** The other mappings remain configurable. The application and its author cannot establish a generic clone's electrical behavior from serial replies.

* The user's adapter rejects `ATCSM1` with `?`. The app probes it before `ATMA` and displays **UNSUPPORTED** as a non-blocking informational warning. Even `OK` is labeled **electrically unverified**, never “safe.” Genuine ELM documentation describes silent monitoring, but clone firmware need not implement it correctly. Software cannot prove absence of CAN ACK/error bits or other electrical activity.
* There are no safety acknowledgment dialogs, stored acceptance states, verification records, or testing timers. **Unverified adapters are intended for parked testing. Permanent driving use requires electrically compatible listen-only hardware.** No speed detection, GPS, motion sensors, or additional vehicle telemetry are implemented. If the car exhibits unexpected behavior, disconnect the adapter.
* The app never writes CAN frames, diagnostic requests, flow-control configuration, alternate protocols/baud rates, or arbitrary terminal commands. A constrained command allowlist is enforced twice. This limits application writes; it does **not** certify clone electrical silence.
* `CAN ERROR`, RTR output, malformed-response storms, initialization failures, and unexpected monitor prompts halt the session rather than automatically reinitializing the bus. Silence alone is reported, with **no watchdog transmission**.
* Android media dispatch, Samsung power management, physical reconnects, the D300 audio path, and actual ELM behavior require phone/vehicle validation. An emulator install/launch test cannot validate any of these.

## ELM configuration and recovery

Confirmed startup, sent one command at a time with `\r`, awaiting `>` after each response:

```text
ATZ
ATI
ATE0
ATL1
ATH1
ATS1
ATCAF0
ATPBE00A
ATM0
ATTPB
ATCRA06284000
ATMA
```

`ATPBE00A` is preserved exactly; it is **not** replaced by `ATPB600A`. No inference from genuine-chip protocol options overrides the user's successful clone capture.

Before initialization, a single space interrupts any leftover monitoring. An idle interpreter may buffer that space; if no prompt arrives within one second, a local `ATI\r` identity query obtains a prompt. A bare carriage return is never used to synchronize because it might repeat a previous diagnostic request. Initialization then follows the sequence above. Immediately before `ATMA`, the app adds `ATCSM1` as a capability probe. Both `?` (unsupported) and `OK` (reported only) proceed to monitoring with the informational warning visible. Invalid probe responses still stop initialization. `ATMA` does not expect a prompt during streaming. Initialization responses and all writes appear in Diagnostics.

Settings permits only `ATL0/1`, `ATS0/1`, and a valid 29-bit eight-digit CAN filter to change; the filter field updates the `ATCRA` line on Save. It rejects reordered/missing commands, semicolon transmissions, arbitrary CAN hex, changed protocol parameters, and commands that disable silence or set transmit headers. This intentionally constrained editor preserves the receive-only application policy.

For `STOPPED` or `BUFFER FULL`, the app waits up to six seconds for the actual prompt, then may restart **only `ATMA`**, after a 500 ms delay, at most three times per connection. Pressed-button state survives these restarts. It does not run a blind reset sequence. Other ELM/protocol failures require a manual review/reconnect. Transport I/O failures use automatic reconnect, if enabled, with 2/4/8/16/30-second backoff. Each new RFCOMM connection reruns initialization and the silent-mode probe. There is a 12-second socket connection timeout and a six-second command-response timeout.

## Frames and controls

The streaming decoder handles arbitrary Bluetooth chunk boundaries, CR, LF, CRLF, prompts without newlines, and bounded oversized lines. The CAN parser accepts spaced or compact hexadecimal records with exactly **4 identifier bytes + 8 data bytes**, no DLC field. It accepts only the configured identifier (default `06284000`). Payload tail bytes need not be zero. Incorrect lengths, RTR records, and invalid hex are diagnosed. Echoes and known informational status are ignored.

| Button | Payload bytes 1 / 2 | Default action |
|---|---|---|
| Released | `00 / 00` | Release / arm controls |
| Volume up | `80 / 00` | Media volume up (vehicle-confirmed) |
| Volume down | `40 / 00` | Media volume down (vehicle-confirmed) |
| Previous | `10 / 00` | Previous track |
| Next | `08 / 00` | Next track |
| Left middle | `04 / 00` | Play/pause |
| Right middle | `00 / 80` | Disabled; configurable |
| Mute | `20 / 00` | Toggle media-stream mute |
| Voice | `00 / 40` | Disabled; configurable to a media action |

Bits are tracked independently, including simultaneous presses. Next/previous/play/mute fire only on rising edges. Volume repeats initially after 400 ms, then every 150 ms, only on fresh matching CAN frames; it never catches up with a burst after a gap. Repeat settings are configurable or can be disabled. Remapping a volume button to Next still gives one track change per press. A new connection must observe `00 / 00` before dispatching anything, preventing a held button from firing again after reconnection. Optional assistant launching is deliberately omitted: background activity launch restrictions and app-specific assistant routing need separate validation.

## Android media and background behavior

`AudioManager.adjustStreamVolume(STREAM_MUSIC, …)` handles volume and mute. Track/play controls send a matching native `ACTION_DOWN`/`ACTION_UP` pair through `AudioManager.dispatchMediaKeyEvent`. Android chooses the current media consumer. The app does not create a competing MediaSession, steal audio focus, alter Bluetooth A2DP routing, or require notification-listener access.

A media-key call is a dispatch attempt, not proof of player receipt. Diagnostics says so. Start playback in the intended player first; if multiple players are active, stop the others. No app-specific compatibility claim is made without actual phone testing. If a player does not respond, test the manual buttons and export logs before considering a future opt-in MediaSession/notification-listener fallback.

A `connectedDevice` foreground service owns the RFCOMM socket and serial worker. It supports an open music app and locked screen. A bounded, renewed partial wake lock keeps receive processing available while connected; it is released on disconnect/retry. Reconnect happens inside the active foreground service, without Bluetooth discovery or location permission. The process is not sticky-restarted after termination. Samsung can still stop the app; consider setting its battery usage to **Unrestricted** if locked-screen testing shows interruptions. This is a user setting, not a guarantee. Background mode off disconnects when the activity leaves the foreground. The notification's Disconnect action and app shutdown stop monitoring where possible and close the socket, with a 1.5-second close watchdog to unblock stalled I/O.

Permissions: Bluetooth on Android ≤11; `BLUETOOTH_CONNECT` on Android 12+; foreground-service and connected-device service permissions; companion foreground-service background-start permission; optional notifications on Android 13+; wake lock; audio settings. No Bluetooth scan, location, motion sensor, microphone, contacts, notification listener, storage, or Internet permissions.

## Diagnostics and troubleshooting

Diagnostics keeps the last 2,000 timestamped entries in process memory; the screen displays the most recent 150 lines. Copy or export a `.txt` file using the Android document picker. No log upload occurs. Clear removes entries; process death also loses them. The latest automation status is stored separately so blocked starts remain visible after process recreation. Disable detailed logging in Settings if desired. Categories distinguish **BLUETOOTH**, **ELM**, **CAN**, **MEDIA**, **SAFETY**, **TRIGGER**, **SERVICE**, and **CONFIG**. Error and received-frame counters reset on each new connection session.

| Symptom | Check |
|---|---|
| No adapters listed | Pair in Android settings; allow Nearby devices; tap Refresh paired. BLE-only devices are excluded. |
| Connection fails / times out | Close other serial terminals, verify OBDII selection and adapter power. Try Settings → Insecure RFCOMM for clone compatibility. No hidden/reflection channel-1 APIs are used. |
| Connected, not monitoring | Read the initialization response and diagnostics. Unsupported `ATCSM1` alone is informational and does not block monitoring. |
| No matching frames | Check yellow routing adapter, ignition/body-bus activity, filter and known sequence. No requests are sent to wake the bus. |
| RTR / CAN ERROR / BUFFER FULL | Inspect logs. Do not swap protocol parameters speculatively. Repeated buffer errors exhaust the bounded restart policy. |
| Frames but no controls | Release every button once; check mappings and manual player controls. |
| Controls dispatched but player unchanged | Open the intended player and start music; Android selects the current media consumer. |
| Stops after locking | Keep Background operation enabled, inspect notification/logs, and review Samsung battery restrictions. |

## Build and verification

Requirements: Java 17, Android SDK platform 36, build tools 35.0.0, and accepted SDK licenses. The checked-in Gradle 8.13 wrapper validates its distribution SHA-256. Android Gradle Plugin 8.13.2 and Kotlin 2.2.21 are pinned. Set `ANDROID_HOME` or local `sdk.dir` (not committed).

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
# Windows: .\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.

### Rebuild on this Windows computer with the existing signing identity

The installed toolchain is Android Studio JBR at `C:\Program Files\Android\Android Studio\jbr` (Java 17), SDK at `C:\Users\edgar\AppData\Local\Android\Sdk`, and the matching debug key is backed up locally at `.local-signing/debug.keystore`. That folder is **ignored and must never be committed or printed**. A Git clone alone does not contain this private key. Preserve it in a private backup when moving computers. `local.properties` already identifies this SDK and remains local.

Run from the project root:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:FIAT_DEBUG_KEYSTORE = (Resolve-Path '.local-signing/debug.keystore').Path
.\gradlew.bat --no-daemon testDebugUnitTest lintDebug assembleDebug
Get-FileHash app/build/outputs/apk/debug/app-debug.apk -Algorithm SHA256
& "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --print-certs app/build/outputs/apk/debug/app-debug.apk
```

The expected **signer certificate** SHA256 is `7051396b4521c1694fb5bee181444267399a1d0d8a9ca7c8fdb572723c508243`, distinct from the APK file hash. Never overwrite the archived v1.1.0 APK with a rebuild, which may have different bytes. On another OS, set Java/SDK paths and `FIAT_DEBUG_KEYSTORE` to the privately transferred matching key before invoking the wrapper; without it, a default debug key may produce an incompatible update. Initial dependency/tool downloads require network access; application runtime does not.

For the archived upgrade helper on this computer, pass `-Adb "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"` if ADB is not on PATH. Phone preference backups are private local data and ignored by Git. See [TROUBLESHOOTING.md](TROUBLESHOOTING.md) before any signing-key migration.

[GitHub Actions](https://github.com/edgard-sayah/FiatMediaControl/actions/workflows/android.yml) sets up Java, SDK and Gradle, runs unit tests and Android lint, builds `assembleDebug`, and uploads the APK and reports. A dependent job installs and launches that exact APK on an **Android 16/API 36 emulator**, verifies a running process and visible main screen without fatal exceptions, and uploads screenshots/logs. This validates basic Android 16 installation/startup, not Bluetooth, phone, music-player, background, or vehicle behavior.

Unit tests cover spaced/compact frames, wrong identifiers, malformed payloads, every packet split boundary, byte-by-byte input, mixed line endings, overflow recovery, button transitions, held track suppression, volume repeat timing, remapping, simultaneous buttons, release gating on reconnect, exact startup writes, prompt timeouts, rejected commands, unsupported silent mode, safe stop, prompt-gated restart, trigger-edge deduplication, optional disconnect, stale starts, manual suppression and flapping cooldown. Android 16 CI also verifies settings migration and normal updates. Actual locked-screen Bluetooth events on Samsung/D300 require physical testing; an emulator cannot prove RF or OEM behavior.

The main-branch workflow restores `ANDROID_DEBUG_KEYSTORE` from GitHub repository secrets (base64-encoded debug keystore, standard debug alias/password). Keep that secret stable. Fork pull requests build with an ephemeral key and their APKs are for testing, not upgrades of the main-branch build.

Architecture: `bluetooth/` owns SPP; `core/` is pure Kotlin framing, parsing, button state and ELM protocol; `media/` wraps native Android controls; `service/` manages lifecycle and recovery; `data/` stores preferences and bounded diagnostics; `ui/` is a dependency-light native dark interface. There is no server component.

## References and licensing

Original implementation; no source code was copied from the reference projects. The MIT-licensed [SimpleBluetoothTerminal](https://github.com/kai-morich/SimpleBluetoothTerminal) was reviewed for standard SPP behavior. The user-supplied [red-and-me CAN-B documentation](https://github.com/ale-jr/red-and-me/blob/main/can-reverse-engineering/can-b.md) corroborates button bit positions; the vehicle-confirmed identifier and initialization in this task take precedence.

Platform references: [Bluetooth permissions](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions), [connected-device foreground services](https://developer.android.com/develop/background-work/services/fgs/service-types#connected-device), [AudioManager media-key dispatch](https://developer.android.com/reference/android/media/AudioManager#dispatchMediaKeyEvent(android.view.KeyEvent)), [Android 16 SDK](https://developer.android.com/about/versions/16/setup-sdk), and [ELM327 datasheet](https://www.elmelectronics.com/wp-content/uploads/2016/07/ELM327DS.pdf). Genuine ELM silent-mode documentation is not evidence that a clone implements it.

Application source is MIT-licensed; Gradle wrapper files retain their upstream Apache-2.0 notices. Android/Kotlin/JUnit and CI actions retain their respective upstream licenses. Fiat is a vehicle identifier; this project is not affiliated with Fiat or Stellantis.
