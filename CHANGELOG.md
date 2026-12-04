# Changelog

Dates are session dates. Source commits identify application builds; later documentation commits do not change the APK version.

## 1.1.0 — 2026-12-04

Version code: **2**. Final application source: `293b22da704520725144632e9494ee38fb7cad79`.

### Added

- Optional paired Bluetooth Classic trigger device, such as D300.
- Android Companion Device Manager authorization and manifest ACL event handling for background starts, subject to Android/OEM restrictions.
- Optional disconnect and service shutdown when the selected trigger loses its Classic link.
- Persistent trigger-edge state, stale-generation checks, duplicate suppression, manual-stop suppression, 30-second flapping cooldown, and single-session ownership through cleanup.
- Persistent automation status and actionable blocked-start notifications.
- Settings-preserving PowerShell/ADB upgrade helper for the original cloud signing-key transition.
- Eight automation policy tests, bringing the total to **46**.
- Android 16 CI coverage of differing-key migration and normal update.
- Explicit stable debug signing selection and certificate verification in Actions.

### Changed

- Replaced the original per-session acknowledgment gate with a single non-blocking informational warning about unsupported/unverified silent monitoring.
- Removed draft safety acceptance/verification states and temporary testing authorizations before release. No GPS, motion sensing, speed detection or other vehicle telemetry added.
- Kept a saved ELM address when it is temporarily absent from the paired-device listing.
- Updated status text only when it changes, avoiding repeated accessibility events.
- Documented parked testing for unverified adapters and compatible listen-only hardware for permanent driving use.

### Preserved

- Exact known CAN startup configuration, including `ATPBE00A`, body CAN 50 kbps, filter `06284000`, and constrained serial writes.
- CAN/parser/button/media implementation and existing settings/mapping keys.
- Standard SPP transport, foreground service, manual controls, diagnostic export, release arming, duplicate-track suppression and fresh-frame volume repeats.
- No vehicle CAN-frame transmissions or diagnostic requests from the application.

Validation: [successful run 47329896043](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47329896043); 46 tests, lint, signature check, API-36 installation/launch and migration checks passed. Owner subsequently reported the app works wonderfully. No development-agent physical phone/vehicle test was performed.

## 1.0.0 — 2026-12-04

Version code: **1**. Delivered source: `f0a6572`.

- Initial complete Kotlin Android app and debug APK.
- Paired-device Classic SPP selection and persistence; secure/insecure option, connection timeout, reconnect.
- Confirmed ELM startup, silent-mode probe, prompt discipline and constrained command editor.
- Streaming parser, exact identifier/length validation, diagnostics and controlled monitor recovery.
- Configurable wheel mappings, one non-volume action per press, volume repeat settings, release arming.
- Native media volume, mute and media-key dispatch with independent manual test controls.
- Dark UI, settings, logs/copy/export, connected-device foreground service and socket cleanup.
- Initial per-session safety acknowledgment (removed in 1.1.0).
- Gradle wrapper, Java/Android build configuration, 38 unit tests and GitHub Actions APK delivery.

Validation: [successful run 47324166416](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47324166416). Owner reported successful use. Original cloud debug signing key was ephemeral; see migration guidance before updating that APK.

## Documentation and local preservation — 2026-12-04

No application version change. Added the full root-level documentation set, local-release archive, APK/file checksums, source-file inventory, build provenance, offline validation evidence and instructions for future sessions. Preserved the matching signing key locally under an ignored directory. Application source, runtime resources, Gradle build configuration, tests and executable scripts are unchanged by this preservation pass.
