# Instructions for future Codex sessions

## Start here

This local directory is the owner's **permanent source of truth**:

```text
C:\Users\edgar\Documents\Codex\2026-12-04\build-fiat-media-control-android-application
```

Remote: `https://github.com/edgard-sayah/FiatMediaControl.git`, branch `main`. Do not create a second competing project or replace this working tree with a fresh scaffold. Check `git status`, current branch/history and local changes before editing. Preserve unrelated user changes and never force-push or discard work to reconcile the remote.

Read [README.md](README.md), [ARCHITECTURE.md](ARCHITECTURE.md) and [FIAT_CAN_PROTOCOL.md](FIAT_CAN_PROTOCOL.md) before functional changes. Consult [DEVELOPMENT_HISTORY.md](DEVELOPMENT_HISTORY.md) and [TROUBLESHOOTING.md](TROUBLESHOOTING.md) before repeating an experiment. [HARDWARE.md](HARDWARE.md) separates current hardware from untested alternatives. [ROADMAP.md](ROADMAP.md) is optional future work, not authorization or an unfinished mandatory task.

The accepted application baseline is **v1.1.0 / versionCode 2**, package `com.fiatmediacontrol`, source commit `293b22da704520725144632e9494ee38fb7cad79`. The owner reports it works wonderfully. The documentation/archive commit is later than the APK source commit and does not represent a new binary. `releases/v1.1.0/release.json` and `SHA256SUMS.txt` identify the exact artifact and successful Actions run. Prior conversation history is not needed.

## Non-regression requirements

- Preserve body CAN **50 kbps**, extended ID **06284000**, and the exact successful startup sequence, particularly **ATPBE00A**. Do not substitute `ATPB600A` without new evidence and an explicit scoped change.
- Send each permitted local ELM command separately, terminated by CR, after its required prompt. Never send vehicle CAN frames, diagnostic requests, flow-control setup, arbitrary terminal commands or semicolon command batches. Keep both startup validation and wire allowlisting.
- Keep the current informational `ATCSM1` warning. `?` is unsupported; `OK` is a report, not electrical verification. Both recognized responses permit monitoring. Do not restore acknowledgment dialogs, safety acceptance states, verification records or temporary testing timers.
- Unverified adapters are intended for parked testing; permanent driving use requires electrically compatible listen-only hardware. No GPS, motion sensors, vehicle-speed detection or extra telemetry.
- Preserve strict streaming parsing: fragmented packets, CR/LF, spaced/compact text, exact eight-byte payload, configured 29-bit ID, ignored echoes/status and bounded malformed input. Do not add a DLC interpretation without evidence.
- Preserve initial-release arming after a new connection, one track change per physical press, release reset and fresh-frame volume repeats (defaults 400/150 ms). Keep tracker state across controlled `ATMA` recovery.
- Preserve bounded prompt-gated monitor restarts, fatal protocol stops, transport-only reconnect backoff and silence reporting without wake-up writes.
- Preserve public Classic RFCOMM SPP, paired-device selection, secure default/explicit insecure option, connection timeout, no normal-operation discovery and independent D300 audio streaming. Do not steal audio focus or alter A2DP routing.
- Preserve foreground-service cleanup and single-session guards, exact-address/Classic ACL filtering, persisted generations, manual-stop suppression and cooldown. Trigger selection must differ from ELM. Do not add boot/event fabrication or restart loops to bypass Android restrictions.
- Preserve native media APIs, manual controls, settings and diagnostics. Do not introduce notification-listener access without demonstrated need and a user-requested solution.

## Architectural conventions and data

Kotlin with Android platform UI/APIs; minimal dependencies. Pure protocol, parser, button and trigger reducers live in `core/`; Bluetooth transport/receiver/authorization in `bluetooth/`; media API calls in `media/`; lifecycle in `service/`; preferences/log state in `data/`; UI in `ui/`. Keep serial and CAN work off the main thread. Follow existing style and make focused edits rather than unsolicited refactoring.

Preferences are `shared_prefs/fiat.xml`. Do not rename/remove keys, enum names or mapping meanings casually. Existing selections, commands, filter, repeats and mappings must survive updates. New optional automation settings default disabled. See the preference contract in ARCHITECTURE.md. Keep bounded logs and distinguish transport, ELM, CAN and media failures. Do not claim player receipt from a successful dispatch call.

## Build, tests and signing

Pinned baseline: Java 17, Gradle wrapper 8.13, AGP 8.13.2, Kotlin 2.2.21, SDK 36, build tools 35.0.0, minSdk 26. On this computer:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:FIAT_DEBUG_KEYSTORE = (Resolve-Path '.local-signing/debug.keystore').Path
.\gradlew.bat --no-daemon testDebugUnitTest lintDebug assembleDebug
```

The matching private debug key is preserved at `.local-signing/debug.keystore`, ignored by Git. GitHub Actions uses repository secret `ANDROID_DEBUG_KEYSTORE` and explicitly selects it through `FIAT_DEBUG_KEYSTORE`. **Never commit, print, replace or regenerate this key as routine cleanup.** A cloned repository alone cannot reproduce the signing identity. Ask for a private key transfer only when genuinely missing and necessary; do not silently substitute a new key.

Expected signer certificate SHA256: `7051396b4521c1694fb5bee181444267399a1d0d8a9ca7c8fdb572723c508243`. APK output is `app/build/outputs/apk/debug/app-debug.apk`. The signer fingerprint is different from the APK file hash. Verify both when packaging. The original cloud v1.0.0 used a lost ephemeral signing key: use the documented ADB settings-preserving helper for that one-time migration, never an unannounced uninstall. Preserve private phone backups outside Git.

Baseline evidence: 46 unit tests passing, lint passing, signed APK, API-36 emulator install/launch/UI, differing-key migration and same-key update. Workflow: `.github/workflows/android.yml`; helper and emulator checks: `scripts/`. Functional changes require relevant tests, full build/lint and appropriate CI verification before claiming delivery. Documentation-only edits need link/provenance/hash checks, not a rebuilt APK or version bump. Do not broaden/repeat checks without a reason.

## Release and Git discipline

For a requested functional release, increment version appropriately, update documentation, run checks, verify signing, and archive the actual validated artifact under a new version directory. Record source commit, CI URL, version, APK size/hash, signer and test scope. Never overwrite the immutable v1.1.0 archive with a fresh build of the same name. Keep source/build files tracked; generated caches, SDK paths, private keys and phone preference backups remain ignored.

When the user asks for synchronization, inspect staged files for secrets and unintended changes, commit the intended project updates and push normally. Confirm remote/local commit agreement. Existing source is already committed; a documentation task must not manufacture source changes. No separate agents or delegation are requested by this file.

## Evidence and communication

Label owner-confirmed vehicle findings, automated software tests, primary-source hardware specifications and engineering assumptions separately. The agent did not physically test the vehicle or phone. Only volume up/down were individually confirmed in the supplied vehicle evidence; other mappings are configurable. No oscilloscope/silent-mode verification or alternative-board test exists. Do not turn a successful software response or marketing compatibility claim into an electrical safety assertion.

The exact supplied idle frame is archived in FIAT_CAN_PROTOCOL.md. Constructed button-frame examples are not raw captures. No original terminal capture files or owner-phone settings backup were supplied for this archive. Validation migration fixtures are synthetic. Preserve these distinctions in future release notes and support answers.
