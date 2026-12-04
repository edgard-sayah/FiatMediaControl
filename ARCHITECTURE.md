# Application architecture

Baseline: **v1.1.0**, package `com.fiatmediacontrol`, source commit `293b22da704520725144632e9494ee38fb7cad79`. This describes the implemented code, not an intended redesign. [README.md](README.md) identifies the permanent local workspace and release.

## Layers and ownership

```mermaid
flowchart LR
  Wheel[Factory steering-wheel CAN] --> ELM[ELM327 through yellow adapter]
  ELM --> SPP[BluetoothTransport / RFCOMM]
  SPP --> Decode[StreamDecoder]
  Decode --> Protocol[ElmProtocol / service receive loop]
  Protocol --> Parse[CanParser]
  Parse --> Buttons[ButtonTracker]
  Buttons --> Media[NativeMediaController]
  Media --> Android[Android media consumer and volume]
  Trigger[Trigger device ACL event] --> Receiver[TriggerReceiver / TriggerPolicy]
  Receiver --> Service[MediaControlService]
  UI[MainActivity] --> Service
  Service --> SPP
```

| Path under `app/src/main/java/com/fiatmediacontrol/` | Responsibility |
|---|---|
| `bluetooth/BluetoothTransport.kt` | Paired-device RFCOMM connection, socket timeout, reader thread, bounded token queue, closure |
| `bluetooth/TriggerReceiver.kt` | Protected system ACL broadcasts; exact-device/transport filtering; durable trigger decisions; service start/stop and blocked-start notification |
| `bluetooth/TriggerAuthorization.kt` | One-time Android Companion Device Manager association; inspect/revoke that association |
| `core/CanParser.kt` | Serial stream framing and strict CAN record interpretation; pure Kotlin |
| `core/ElmProtocol.kt` | Prompt ownership, initialization validation, local serial command writes and monitoring transitions; pure Kotlin via `ElmLink` |
| `core/CommandPolicy.kt` | Constrained startup sequence and independent wire-command allowlist |
| `core/Buttons.kt` | Mappings, rising-edge state, release arming and volume repeats |
| `core/AutomationPolicy.kt` | Pure trigger-event reducer and stale-generation guard |
| `media/NativeMediaController.kt` | Native media key pairs and media-stream volume/mute |
| `service/MediaControlService.kt` | Foreground lifecycle, one session owner, initialization, receive processing, controlled recovery and transport reconnect |
| `data/AppData.kt` | Existing `fiat` preferences, synchronized observable state and bounded in-memory diagnostics |
| `ui/MainActivity.kt` | Native dark UI, permission requests, settings, manual controls and log export |

There is no server, network transport, database, Compose layer, notification listener, or dependency injection framework. Runtime dependencies are Android APIs and Kotlin. JUnit is test-only.

## Bluetooth transport

`BluetoothManager.adapter.bondedDevices` supplies paired Classic/dual-mode devices. No normal-operation discovery is started. The remembered ELM address is separate from the optional trigger address.

- Standard SPP UUID: `00001101-0000-1000-8000-00805F9B34FB`.
- Secure `createRfcommSocketToServiceRecord` by default; explicit insecure RFCOMM preference for clone compatibility. There is no hidden channel-1 reflection or automatic secure/insecure switching.
- A scheduled 12-second timeout closes a connecting socket to unblock `connect()`.
- A daemon reader consumes up to 1,024 bytes per read, decodes ASCII fragments, and offers tokens to a bounded 2,048-entry queue.
- Queue overflow or physical read/write failure becomes an I/O failure. Socket closure unblocks stalled operations.
- The transport does not touch A2DP, acquire audio focus, or change the D300 audio route.

Android 12+ requires `BLUETOOTH_CONNECT`; the legacy Bluetooth permission ends at API 30. Location and scan permissions are absent. Companion setup uses Android's own tightly filtered chooser; that setup may perform a system-managed scan, unlike normal operation.

## Serial protocol and initialization

The worker synchronizes with a space and, if necessary, a local `ATI` identity query. Every ordinary initialization write requires a known `>` prompt and an allowlisted command. Commands are individual ASCII strings ending in `\r`.

The exact sequence, wire format, probe semantics and experiment provenance are in [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md). The application preserves `ATPBE00A`, `ATTPB`, and `ATCRA06284000`. It adds an `ATCSM1` capability probe immediately before `ATMA`.

`?` and `OK` from that probe are represented as `UNSUPPORTED` and `REPORTED_ONLY`. Neither is an electrical verification result. Both proceed to `ATMA`, with one visible informational warning and no acknowledgment flow. Unexpected initialization output raises `ElmFailure` and ends the session. Prompt waits are bounded to six seconds and at most 128 response lines. The initial space wait is one second.

The editor allows only output line-feed mode, output spaces and the eight-digit 29-bit filter to change within the 12-command sequence. Raw CAN payloads, diagnostic requests, other protocol settings and semicolon command lists are rejected. During monitoring the app sends nothing until an explicit stop or permitted prompt-gated restart.

## Streaming and button processing

`StreamDecoder` accepts partial Bluetooth chunks and recognizes CR, LF and `>` as delimiters. It avoids empty CRLF lines, limits a line to 512 characters, emits an overflow event, and discards the rest of that oversized line until the next delimiter.

`CanParser` normalizes case and spacing. An accepted record has eight hex digits of identifier and sixteen of payload, exactly eight payload bytes, and no DLC field. It checks the 29-bit range and configured identifier. Known echoes/status are ignored; faults are surfaced separately. No interpretation is assigned to the payload tail.

`ButtonTracker` maps independent bits to configured `MediaAction`s. New presses fire once; release removes held state. The service constructs the tracker with `requireInitialRelease = true`, so each new transport session must see payload bytes 1/2 equal to zero. This is duplicate suppression, not a safety acknowledgment. A controlled monitoring restart retains the tracker.

Repeat applies to the **mapped action**, only for volume up/down, on fresh matching frames. Defaults are 400 ms then 150 ms. UI ranges are 200–2,000 ms and 80–1,000 ms. There is no timer that continues raising volume when frames stop, and no catch-up burst after a gap.

## Native media behavior

`AudioManager.adjustStreamVolume(STREAM_MUSIC, …)` implements up/down and toggle mute. Next, previous and play/pause send matching `ACTION_DOWN` and `ACTION_UP` `KeyEvent`s using `dispatchMediaKeyEvent`. Android chooses the media consumer. The app does not promise receipt merely because a dispatch call returned.

The main screen has Previous, Play/pause, Next and Mute tests; Settings includes volume tests. These bypass ELM connectivity, making Bluetooth/CAN failures distinguishable from player behavior. Standard players are the intended targets; no per-player integration is coded. Right middle and voice default to disabled, and assistant activity launching is absent.

## Foreground service and concurrency

The manifest declares a non-exported `connectedDevice` service and corresponding permissions. Manual starts originate in the visible activity. Automatic starts originate in the receiver after companion authorization. `startForeground()` is called promptly, including stale automatic requests, to satisfy Android's start contract.

The worker thread owns initialization, receive handling and reconnect. A process-wide atomic session guard prevents a new service instance from opening a second socket while an old one is closing. `running`, worker ownership, and a trigger generation token provide additional guards. Configuration changes are saved only while disconnected; the active adapter is captured when a session starts.

The notification opens the app or sends Disconnect. Manual Disconnect suppresses trigger starts for the current trigger connection cycle. Shutdown signals the worker, allows a stop space, then closes stalled I/O after 1.5 seconds. A partial wake lock is acquired with a ten-minute bound, renewed during monitoring at roughly nine minutes, and released between attempts or at shutdown. The service returns `START_NOT_STICKY`; no restart is fabricated after process death. Background mode off disconnects on activity departure/task removal.

### Recovery policy

| Condition | Behavior |
|---|---|
| Physical transport `IOException` | Reconnect only if enabled; backoff 2/4/8/16/30 seconds, capped at 30, until stopped |
| Initialization/ELM protocol failure | Stop; no blind reset loop |
| `STOPPED` / `BUFFER FULL` | Wait for real prompt within six seconds; restart only `ATMA`, after 500 ms; maximum three restarts per transport connection |
| Monitoring `CAN ERROR`, `RTR`, `?`, other `ERROR` text | Halt for review |
| Repeated other malformed/fault records | Halt at five; a matching valid frame resets this counter |
| Unexpected prompt / stream overflow | Halt |
| Five seconds without matching CAN frames | Display silence duration; no bus wake-up transmission |

## Automatic connection state machine

The manifest receiver accepts protected `ACTION_ACL_CONNECTED` and `ACTION_ACL_DISCONNECTED`. It checks Nearby devices permission, exact configured device address, and Classic transport. An LE disconnect from a dual-mode device is ignored. The trigger must differ from the ELM to avoid creating its own trigger cycle.

`TriggerPolicy.event` produces `NONE`, `START`, or `STOP`. Its state is persisted **before** starting the service:

- One start per transition to connected; duplicate connected events do nothing.
- A 30-second start cooldown limits flapping. An edge suppressed by cooldown is not retried later by an alarm/job; reconnect the trigger after cooldown or connect manually.
- Manual Disconnect marks the current cycle suppressed. A real disconnect clears suppression.
- Optional trigger loss stops the current ELM service, including one started manually; duplicate disconnects are harmless.
- Each transition increments a generation. The service rejects queued starts if generation, trigger selection, background setting, or connected/suppressed state no longer matches.
- Android boot count invalidates stale persisted edge state after reboot. There is no boot receiver or pre-unlock startup.

Companion association is a one-time **Android background-start authorization**, not safety acceptance and not a new Bluetooth audio profile. Force-stop, revoked permissions and OEM restrictions can prevent operation. Blocked starts persist a reason and notify when allowed; no activity is forcibly opened and no retry storm is scheduled. ACL describes the physical link, so an audio-profile-only disconnect may not stop the service.

## Preferences and diagnostics contract

The preference file is `shared_prefs/fiat.xml`, package-private. Preserve keys and values across upgrades:

| Keys | Meaning/default |
|---|---|
| `adapter`, `filter`, `commands` | Remembered ELM; `06284000`; confirmed startup sequence |
| `reconnect`, `background`, `logging` | Default true |
| `insecure` | Default false |
| `repeat`, `delay`, `interval` | True, 400, 150 |
| `map_<WheelButton.name>` | Action enum name; fallback to each button's default |
| `notificationAsked` | Avoid repeated initial notification permission requests |
| `trigger_device`, `stop_on_trigger_loss` | Empty/disabled, false |
| `trigger_boot`, `trigger_connected`, `trigger_suppressed`, `trigger_generation`, `trigger_last_start` | Durable event reduction state; monotonic timing guarded by boot count |
| `automation_status` | Latest automation outcome, retained across process recreation |

There are no saved safety-acceptance or verification keys used by this release. `AppState` is a volatile immutable snapshot with synchronized updates; it is not disk persistence. Diagnostics retains 2,000 timestamped entries in memory; the screen shows the newest 150 lines. Copy/export uses clipboard/document picker without storage or network permission. Log categories separate Bluetooth, ELM, CAN, media, safety information, trigger, service and config failures. UI refreshes every 500 ms while resumed, assigning text only when it changes to avoid accessibility event churn.

## Tests, packaging and reference material

The four JVM suites total 46 tests: parser 14, buttons 12, ELM protocol 12, automation 8. Android 16 CI tests installation, launch, visible main UI, absence of fatal exceptions, signing-key migration and a normal update. [Release validation](releases/v1.1.0/validation.zip) preserves these reports offline. Emulator success cannot establish RF behavior or electrical silence.

See [README.md](README.md) for pinned toolchain and signing, [DEVELOPMENT_HISTORY.md](DEVELOPMENT_HISTORY.md) for failed approaches, and [AGENTS.md](AGENTS.md) for maintenance constraints. Platform references: [Bluetooth broadcast exceptions](https://developer.android.com/develop/background-work/background-tasks/broadcasts/broadcast-exceptions), [background FGS restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start), [companion association](https://developer.android.com/develop/connectivity/bluetooth/companion-device-pairing), and [native media dispatch](https://developer.android.com/reference/android/media/AudioManager#dispatchMediaKeyEvent(android.view.KeyEvent)).
