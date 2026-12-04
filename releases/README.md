# Preserved release archive

This directory is tracked in Git and is part of the permanent local project. It preserves the actual delivered binary, independently of expiring GitHub Actions downloads. Do not replace an existing version's APK with a rebuild.

## v1.1.0

| File in `v1.1.0/` | Purpose |
|---|---|
| [FiatMediaControl-v1.1.0-debug.apk](v1.1.0/FiatMediaControl-v1.1.0-debug.apk) | Exact installable debug-signed APK from the successful final workflow |
| [SHA256SUMS.txt](v1.1.0/SHA256SUMS.txt) | SHA256 hashes for every release payload/metadata file listed below |
| [release.json](v1.1.0/release.json) | Version, source commit, workflow URL, APK size/hash, signer and test evidence scope |
| [SOURCE_SHA256SUMS.txt](v1.1.0/SOURCE_SHA256SUMS.txt) | Pre-documentation hashes of local tracked source, resources, tests, build scripts/configuration and workflow |
| [Upgrade-FiatMediaControl.ps1](v1.1.0/Upgrade-FiatMediaControl.ps1) | Exact copy of the settings-preserving upgrade helper in `scripts/` |
| [validation.zip](v1.1.0/validation.zip) | Offline test/lint reports and Android 16 emulator evidence |

Source commit: `293b22da704520725144632e9494ee38fb7cad79`. Successful workflow: [47329896043](https://github.com/edgard-sayah/FiatMediaControl/actions/runs/47329896043). The APK is 936,534 bytes; version name 1.1.0, version code 2. APK SHA256:

```text
77e0704e1a03c1299d51a6f8a2ebd4601ebfaf29b5f91bb2ce704890a2820fca
```

The signer certificate SHA256 is `7051396b4521c1694fb5bee181444267399a1d0d8a9ca7c8fdb572723c508243`. This is **not** the file hash. Private signing material is excluded from this directory and Git. The archived helper is executable source, not a phone backup; read [upgrade instructions](../README.md#preserve-settings-when-upgrading-the-original-cloud-apk) first.

## Verify files offline

From the project root in PowerShell:

```powershell
$releaseDirectory = Join-Path $PWD 'releases/v1.1.0'
Get-Content (Join-Path $releaseDirectory 'SHA256SUMS.txt') | ForEach-Object {
    $parts = $_ -split '  ', 2
    $actual = (Get-FileHash (Join-Path $releaseDirectory $parts[1]) -Algorithm SHA256).Hash
    if ($actual -ine $parts[0]) { throw "Checksum mismatch: $($parts[1])" }
    "Verified $($parts[1])"
}
```

On systems with `sha256sum`, run `sha256sum -c SHA256SUMS.txt` inside `releases/v1.1.0`. Hashes establish identity/integrity against this manifest, not independent proof of trust.

`SOURCE_SHA256SUMS.txt` paths are relative to the project root, not this release directory. It records raw local working-file bytes at preservation time. Git line-ending conversion may change their bytes on another machine; the source commit is the portable repository identity. Documentation is not included in that source manifest because it was written after the application build.

## Validation contents and limits

Extract `validation.zip` into a temporary folder. Open `verification/tests/testDebugUnitTest/index.html` for the 46-test report and `verification/lint-results-debug.html` for lint. The `android-16-smoke/` directory contains API level, installation/launch output, process/logcat evidence, UI hierarchy and a screenshot. Its `migration/` directory contains differing-signature migration and normal-update results plus synthetic preference fixtures/backups used in CI.

Those fixture files are **not the owner's phone settings**. The reports demonstrate automated software checks, not real Bluetooth RF, vehicle operation or electrical silence. The owner separately reports that the app works. Original physical terminal capture files and actual phone preferences were not supplied for this archive. The local `.gitattributes` disables text conversion for versioned archive contents so their checksums survive Windows/Linux Git checkouts.

The source/build files remain in their normal project layout. `deliverables/` is an ignored development download area; no future session needs it to locate the release or validation evidence. The versioned files here are the durable copies. The preserved APK was not rebuilt during the documentation-only task.
