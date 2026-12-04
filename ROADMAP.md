# Prioritized roadmap

Baseline: working v1.1.0. These are future options, not implemented features or authorization to change the app. The current preservation task changes documentation and release archives only. Preserve the owner's working setup and make focused changes only when requested.

## Priority 0 — protect the working baseline and evidence

1. Keep the permanent local project, exact versioned APK, checksums and matching private debug key backed up. Preserve existing `fiat.xml` preferences during upgrades. Never silently change signing identity or overwrite an archived release.
2. Expand physical test evidence when the owner performs tests: exact phone/Android build, adapter, player, trigger device, lock state and observed result. Individually validate the remaining configurable buttons. Keep owner reports distinct from automated/emulator results.
3. For permanent driving use, establish an electrically compatible listen-only hardware path. Current generic-clone silence is unverified. Investigate actual wiring and electrical characteristics before choosing a transceiver; see [HARDWARE.md](HARDWARE.md). This is not a request for new software gating, telemetry or hardware purchases.

## Priority 1 — focused reliability validation

| Opportunity | Evidence needed before changing code |
|---|---|
| Android 16/Samsung background behavior | Locked-screen and activity-closed trigger tests, reboot/unlock, force-stop, battery restrictions and permission revocation |
| Trigger/ELM race conditions | Real duplicate ACL events, trigger flapping, stop while connecting, trigger loss during reconnect, dual-mode LE events |
| Media-player compatibility | Manual and steering-wheel controls in YouTube Music, Apple Music, Spotify; one vs multiple active players |
| Long monitoring sessions | Receive/log growth, battery use, socket losses, clone buffer behavior and absence of duplicate track actions |
| Additional integration tests | Recorded/synthetic serial streams and lifecycle failures that demonstrate a real regression risk; no vehicle transmission |

Retain the existing pure Kotlin tests and Android 16 migration/install smoke tests. Add meaningful coverage when a demonstrated defect or requested feature requires it; avoid implementation-mirroring tests or broad refactors for their own sake.

## Priority 2 — maintainability and usability

- Consider a user-requested, versioned settings export/import to reduce reliance on ADB for future recovery. It must preserve unknown preference keys and avoid exposing device identifiers in public artifacts. No such UI is implemented now.
- Improve diagnostics only from actual support needs: for example, clearer bounded recovery summaries or an explicit user-selected persistent log export. Current logs are bounded and in memory; avoid unsolicited background collection.
- Review accessibility, text sizing and localization with actual feedback. Keep change-only status updates so accessibility/UI automation can reach idle state.
- Profile before optimizing power, allocation or UI refresh. Preserve the no-polling trigger path and no-wake-transmission silence behavior.
- Update SDK/Gradle/Kotlin dependencies deliberately, with tests, lint, signing checks and Android installation verification. Do not combine a routine documentation change with toolchain upgrades.

## Priority 3 — optional hardware/transport work

Evaluate an original-ESP32 SPP bridge, a suitable T-CAN485 revision, or a WiCAN transport only after electrical compatibility and owner demand are established. Current alternatives are untested. Isolate any new transport behind a clear interface; keep the known ELM startup and parser behavior unchanged. BLE/Wi-Fi support would be a new feature, not an assumed drop-in replacement.

An opt-in MediaSession/notification-listener path is a possible investigation only if native dispatch demonstrably fails for a required player. It is not currently necessary or implemented and would require a clear permission benefit.

## Explicit non-goals

- No vehicle-speed detection, GPS, motion sensors, additional vehicle telemetry or diagnostic polling.
- No vehicle CAN-frame transmission or diagnostic requests.
- No return to three safety states, temporary parked-testing timers, electrical-verification records or repeated acknowledgment dialogs. Keep the informational warning and documented hardware limitation.
- No speculative replacement of `ATPBE00A`, arbitrary terminal commands, hidden Bluetooth reflection or blind protocol reset loops.
- No new root requirement, paid plugin, audio-routing interception or mandatory extra hardware for the existing feature set.
