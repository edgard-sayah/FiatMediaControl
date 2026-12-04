# Development history and evidence ledger

Consolidated on 2026-12-04 from the owner's instructions and acceptance reports, repository history, build outputs and Actions evidence. This document is the durable session record; future work must not depend on chat history. Current product behavior is defined by [ARCHITECTURE.md](ARCHITECTURE.md), not by abandoned experiments below.

## Starting objective and environment

Build and deliver an installable Android application translating factory Fiat 500 steering-wheel button states to Android media controls, using the owner's existing generic Bluetooth ELM327 and yellow Fiat adapter. No root, Tasker, paid plugin or additional hardware was required for the delivered application. The phone is a Samsung Galaxy S25 Ultra on Android 16. Audio travels from Samsung to a Bluetooth D300 receiver, then optical TOSLINK to a Musway D8 V2 DSP.

The GitHub repository `edgard-sayah/FiatMediaControl` was initially empty. The local directory was created at:

```text
C:\Users\edgar\Documents\Codex\2026-12-04\build-fiat-media-control-android-application
```

That directory is now the permanent source of truth. GitHub is its synchronized remote, and `releases/` contains durable deliverables rather than relying on expiring Actions artifacts.

## Owner experiments before implementation

| Experiment / observation | Result | What it established |
|---|---|---|
| Windows Tera Term with the ELM clone and yellow adapter | Steering-wheel frames received | Hardware path could receive these messages |
| Modern Android Bluetooth serial terminal | Connection and frame reception succeeded | Android Classic serial transport was feasible on the phone |
| CarBusInterface Android application | Installed, but could not connect over Bluetooth | That application's connection path failed; exact cause unknown |
| Known 12-command sequence including `ATPBE00A` | Successful captures | Preserve this clone-specific baseline |
| `ATCSM1` | Clone replied `?` | That command is unsupported on this adapter; electrical silence remains unknown |
| Earlier incorrect initialization | Repeated `000 RTR` and `BUFFER FULL` | Configuration changes can produce unusable output; exact causality not isolated |
| Volume up and down | Individually confirmed in vehicle | Payload byte 1 bits `80` and `40` |

The owner supplied a zero-filled idle example, body-CAN rate 50 kbps, extended identifier `06284000`, and vehicle-side routing to pins 1/9. Other button mappings were based on observed frames and the reference project, not a complete independent validation matrix. Original raw terminal files, oscilloscope traces and exact adapter schematics were not supplied. See [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md) for the complete preserved findings and constructed examples clearly labeled as such.

## Version 1.0.0: implementation and first delivered APK

Implemented Kotlin layers for Bluetooth transport, serial framing, ELM protocol, constrained commands, CAN parsing, button state, native media actions, foreground lifecycle, preferences and a dark native UI. The initial app included paired-device selection, remembered adapter, secure/insecure SPP choice, reconnect, diagnostics, manual controls, configurable mappings and volume repeats. It retained the known CAN setup and used no notification listener or competing MediaSession.

Important decisions:

- Use public RFCOMM APIs and the standard SPP UUID rather than hidden channel-number reflection.
- Preserve `ATPBE00A`; do not substitute `ATPB600A` based on theory about a genuine ELM chip.
- Add a silent-mode capability probe, but never call `OK` electrical verification.
- Guard writes with a prompt and allowlist. Never send CAN payloads, diagnostic requests or a bare-CR synchronization repeat.
- Require release after a new connection and keep track actions edge-triggered; repeat volume only with fresh data.
- Separate transport retries from protocol faults; only prompt-confirmed `ATMA` restarts recover recognized monitor stops.
- Use native `AudioManager` APIs. Log dispatch without claiming player acknowledgment.

The first implementation required a per-session safety acknowledgment before monitoring. **That flow is historical and was removed in 1.1.0 at the owner's explicit request.**

### Tooling and build problems resolved

| Problem | Resolution / evidence boundary |
|---|---|
| GitHub connector requested an unavailable `link_id` | Used the already authenticated GitHub CLI instead |
| Initial git push stalled in credential-manager handling | Configured GitHub CLI credential integration and pushed successfully; stopped the redundant stalled process |
| Java/Gradle absent from PATH | Used Android Studio's bundled JBR (Java 17) and checked-in Gradle wrapper |
| Only Android SDK 34 initially installed | Gradle installed platform 36 and build-tools 35 with existing accepted SDK licenses |
| Idle ELM may buffer a space and never emit a prompt | Added safe local `ATI\r` synchronization fallback; tested with a fake serial link. This was an engineering edge case, not a new vehicle experiment |
| Theme used an API-27 attribute with minSdk 26 | Moved it to a version-qualified resource |
| Windows SDK path lint error | Escaped the drive colon in ignored `local.properties` |
| Transient lint indentation reports during overlapping edits/build reads | Subsequent complete verification passed after edits settled; no vehicle behavior was inferred |
| SDK setup action tried to install obsolete package `tools` | Requested supported `platform-tools` explicitly |
| Generated Kotlin session marker briefly entered the first commit | Removed it and ignored `.kotlin/`; it is not project source |

The delivered v1.0.0 passed 38 unit tests, Android lint and APK-signature verification. Its APK installed and launched on an Android 16 emulator. Successful workflow: [47324166416](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47324166416), source `f0a6572`.

The owner then reported: **“The application works wonderfully.”** This is an owner acceptance report, not a claim that the development agent operated the car or phone.

## Version 1.1.0: automatic connection and final safety simplification

The owner requested adapter-specific remembered acknowledgment, a paired-device trigger such as D300, optional disconnect-on-trigger-loss, Android 16 background operation and duplicate/loop prevention.

The safety requirements evolved during development:

1. An initial draft separated saved risk acceptance from a temporary parked-test authorization.
2. The owner ruled out speed detection, GPS, motion sensors and new telemetry; asked to keep saved acceptance separate from temporary parked-test authorization; and allowed unrestricted monitoring once silent operation was verified. A verification record was part of the draft implementation approach, not an independently established hardware result.
3. Before release, the owner explicitly simplified the design: **remove all three states, testing timers, verification records and repeated acknowledgment dialogs; keep one informational warning**.

The final v1.1.0 follows step 3. The temporary draft safety machinery was removed before the published v1.1.0 implementation commit. Do not resurrect it as unfinished work. The latest direction is parked-testing documentation for unverified adapters and electrically compatible listen-only hardware for permanent driving use, with no software motion gating.

Delivered changes:

- Paired Classic trigger selection, distinct from ELM selection.
- One-time Companion Device Manager authorization for supported background foreground-service starts.
- Manifest ACL connection/disconnection receiver; exact-address and Classic-transport filtering.
- Optional trigger-loss shutdown; durable event generations, duplicate suppression, manual-stop suppression and a 30-second flapping cooldown.
- Atomic single-session ownership through socket cleanup and rejection of stale automatic starts.
- Persistent automation status and notification fallback if Android blocks background startup.
- Informational `ATCSM1` warning; monitoring continues after a recognized `?` or `OK` probe response.
- Retention of a saved adapter when it is temporarily absent from the paired-device list.
- UI text updates only when values change.
- Version code 2, version name 1.1.0; existing CAN/parser/button/media code retained.

### Signing and settings-preserving upgrade work

The original cloud APK used a transient runner debug key. Its certificate fingerprint differs from the locally available stable debug key; the original private key was not retained. Android cannot update across those signatures while retaining private data through an ordinary APK installation.

Implemented `scripts/Upgrade-FiatMediaControl.ps1`: back up and validate the old debug app's `fiat.xml` through ADB `run-as`, try an ordinary update, and only with the explicit migration flag and a valid backup perform a reinstall/restore. Verify the restored bytes before launching. The helper requires authorized ADB, not root. Runtime grants must be approved again after reinstall.

Stored the stable key as GitHub repository secret `ANDROID_DEBUG_KEYSTORE`. A subsequent certificate check caught that simply restoring a file did not make Gradle select it. Fixed this by explicitly setting `FIAT_DEBUG_KEYSTORE` in the build and pinning the expected signer fingerprint in Actions. No assumption about the runner's default keystore path is now necessary.

### Later CI failures and fixes

| Run | Outcome / cause | Resolution |
|---|---|---|
| [47328773804](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47328773804) | Build/tests passed; emulator job could not find `sdkmanager` on PATH | Use the runner SDK manager's explicit path |
| [47329113178](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47329113178) | Migration and normal update succeeded, app launched, but UI Automator could not obtain idle state | Stop assigning identical status text every 500 ms; this also avoids accessibility event churn |
| [47329896043](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47329896043) | All jobs successful, including stable certificate check | Final preserved v1.1.0 artifact |

Final v1.1.0 evidence: 46 unit tests, zero failures, lint passing, expected signer, successful API-36 install and launch, visible UI without fatal exception, settings preserved through a differing-key migration and a subsequent same-key update. Source commit: `293b22da704520725144632e9494ee38fb7cad79`.

The owner again reported that the application works wonderfully before requesting this local handoff. This supports overall usability of the delivered application. It does not establish which exact music players, trigger edge cases, non-volume buttons or electrical conditions were individually tested.

## Commit chronology

All implementation commits below were made during the 2026-12-04 development session:

| Commit | Main purpose |
|---|---|
| `c630674` | Initial complete Android app and APK CI |
| `e15a3d6` | Idle-ELM synchronization test, wake-lock renewal after initial waiting, compiler-session cleanup |
| `f0a6572` | Android 8 theme compatibility and supported SDK tools; delivered v1.0.0 |
| `e0282c4` | Bluetooth-triggered sessions, simplified safety, v1.1.0, migration helper and tests |
| `b5eef9f` | Emulator job SDK manager path |
| `293b22d` | Explicit signing configuration/certificate check and change-only UI text updates; final v1.1.0 |

## Final documentation-only preservation pass

Created the root-level handoff documents requested by the owner, copied the exact validated APK into `releases/v1.1.0`, retained its source commit, checksums, upgrade helper and compressed validation evidence, and preserved the matching signing key locally in an ignored folder. Source and build-file hashes are checked against the pre-documentation baseline. This pass does not change application behavior or increment its version. Its Git commit is a documentation/archive commit, distinct from the APK's source commit; CI can be skipped for that preservation commit without claiming a new binary build.

## Remaining evidence limits

No development-agent physical vehicle/phone operation, oscilloscope test, verified listen-only electrical test, ESP32 firmware experiment, LILYGO installation, or WiCAN connection occurred. Hardware alternatives in [HARDWARE.md](HARDWARE.md) are source-reviewed candidates, not tested substitutions. No complete physical capture log was available to archive. Emulator migration fixtures contain synthetic addresses and settings, not a backup from the owner's phone. The actual phone's current preferences and music state were not extracted during this handoff.
