# Mila Browse for Android

**Package:** `com.milagro.browser`  
**Baseline:** signed APK v0.42.0 (version code 44)  
**Current state:** APK-only reconstruction; original Android source project is not present in this repository yet.

## Baseline APK

The supplied reference artifact is `MilaBrowse-v0.42.0-release-signed.apk`.

- Size: 1,663,156 bytes
- SHA-256: `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`
- ZIP integrity: verified

The APK is the reference artifact, not recovered source code. Decompiled output is an approximation and must be reviewed and rebuilt into a maintainable Android project.

## Reconstruction goals

1. Preserve package identity and existing browser behavior where sound.
2. Recover the manifest, resources, assets, DEX classes, libraries and dependency metadata.
3. Reconstruct a reproducible Gradle/Android Studio project.
4. Add regression tests for tabs, private browsing, navigation, profiles, settings, downloads, keyboard/focus and WebView lifecycle.
5. Build debug and release APKs, then verify installation/signature compatibility and test on a real Android device.

## Security and release handling

- Never commit keystores, signing passwords, API tokens, browser credentials or personal browsing data.
- Keep release-signing keys outside source control and manage them through a protected secret store.
- Keep the baseline APK unchanged. Record a new checksum for every replacement input.
- Do not describe a feature as fixed until code review, automated checks and device verification support that claim.

## Project status

See [docs/RECONSTRUCTION_PLAN.md](docs/RECONSTRUCTION_PLAN.md) for the staged recovery process. The first APK-only inspection is recorded in [analysis/APK_INVENTORY.md](analysis/APK_INVENTORY.md), [analysis/DEX_SUMMARY.md](analysis/DEX_SUMMARY.md), , [analysis/AndroidManifest.decoded.xml](analysis/AndroidManifest.decoded.xml), and [analysis/ICON_RECOVERY.md](analysis/ICON_RECOVERY.md). See [analysis/RECOVERY_FINDINGS.md](analysis/RECOVERY_FINDINGS.md) for the actual decompilation result, signer fingerprint, obfuscation limits and next steps. When the baseline APK is added at the path above, [the APK reconstruction workflow](.github/workflows/apk-reconstruction.yml) verifies and decodes it.

The repository is the source of truth. An experimental CI reconstruction workflow now attempts to compile the recovered Java-like sources with the decoded Android resources; its result is tracked separately from a production release.

## Current patch milestone

The current APK-derived patch script in `patches/apply_patches.py` applies these guarded changes to the v0.42.0 baseline:

- Private-mode Back from the final blank private page invokes the existing owner-profile restoration path instead of unconditionally finishing the Activity.
- A private-exit intent is handled through the same existing restoration path.
- App-level animation preference defaults to off, and an existing installation is migrated once on first updated launch; the existing setting remains available to turn animations back on.
- The general Settings navigation array omits the separate `Profile settings` category; profile tables and profile-scoped storage are not removed.

The latest build run is [APK reconstruction analysis #12](https://github.com/mila-build/MilaBrowse-Android/actions/runs/48596405930). The static patch guards and Apktool rebuild passed. The Android 10 emulator smoke test is still running and has not produced a verified pass/fail result yet.

## Remaining UI reconstruction priorities

1. Restore the two-column tab preview grid. The recovered v0.42 tab list currently emits one tab card per vertical-list item. A safe two-column change must update the parent list/grid and the item composition together.
2. Reposition New Tab search beneath the Mila brand header, while preserving the website address/search toolbar for loaded pages.
3. Consolidate browser navigation, dialogs, site-info, tools, and customization surfaces; this requires deeper Compose control-flow review rather than blind string replacement.
4. Validate keyboard/focus and external sign-in behavior on a real Android device.

No new release APK has been signed with the original production certificate or released. The private signing key is not part of the APK.


## Latest patched APK artifact

- Fast build workflow: https://github.com/mila-build/MilaBrowse-Android/actions/runs/48597486154
- Result: successful Apktool rebuild; package/version and ZIP integrity checks passed.
- APK: MilaBrowse-v0.42.0-patched-unsigned.apk
- APK size: 1,781,369 bytes.
- APK SHA-256: 5dd6483c1dead9adce70d3ba963c23a99e549c182a1217143e6faa2339fa952d
- Status: unsigned; original release keystore not recovered; not a production release or a verified update over an installed v0.42.0 app.

## Runtime-test status

The Android 10 CI emulator did boot under TCG, but the first install attempt failed inside ADB's incremental-install/package-manager path before Mila Browse could be launched. A later no-incremental install workflow edit is under repair; no successful private-mode runtime test is recorded yet. Keep this separate from the successful bytecode rebuild.