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
