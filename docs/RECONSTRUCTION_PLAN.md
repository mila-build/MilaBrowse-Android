> **Historical record.** This APK-only plan describes the early reconstruction stage before the maintained Gradle/Kotlin project and dual-emulator workflows were established. It is retained for provenance; follow [the current rebuild execution plan](MILA_BROWSE_REBUILD_EXECUTION_PLAN.md) and [dual-emulator acceptance matrix](MILA_BROWSE_DUAL_EMULATOR_ACCEPTANCE.md) for the active implementation and status.

# APK-only reconstruction plan

## Input

- Baseline: Mila Browse v0.42.0 signed APK.
- Package: `com.milagro.browser`.
- The original Kotlin/Java project and Gradle build files have not been supplied.

## Stage 1 — Preserve and inventory

- Keep the supplied APK immutable.
- Verify ZIP integrity and record SHA-256.
- Extract the binary Android manifest, resources table, assets, DEX files and native libraries.
- Record package/version/minimum SDK/target SDK, launcher activity, permissions, exported components and signing-certificate fingerprints.
- Inventory embedded AndroidX, Compose, WebView and other dependency metadata.

## Stage 2 — Recover code and resources

- Decode resources and manifest with a current APK resource decoder.
- Decompile every DEX file to readable Java/Kotlin-like output.
- Export assets and inspect Compose/resource references.
- Separate recoverable application logic from generated code, compiler output and third-party libraries.
- Keep a traceable mapping from recovered classes to package/module responsibilities.

**Important:** decompilation does not restore the original source. Names, comments, build scripts and some control-flow details may be lost. Native code and obfuscated sections may need separate treatment.

## Stage 3 — Reconstruct an Android project

- Recreate Gradle settings, module configuration, manifest and dependency declarations from evidence.
- Rebuild the package structure and resources.
- Restore a deterministic Android SDK/JDK/Gradle toolchain.
- Compile an unmodified reconstruction before making product changes.
- Compare app behavior and resources against the baseline APK.

## Stage 4 — Implement fixes in controlled increments

Prioritize the reported regressions:

1. Correct private-mode exit and cleanup.
2. Remove black navigation flashes and hidden/transparent WebView overlays.
3. Restore the two-column tab grid and correct tab close/open behavior.
4. Use one navigation/back dispatcher and one shared dialog/menu/label system.
5. Keep profile management in the tabs experience, not general settings.
6. Put New Tab search beneath the Mila brand header; retain the website address bar for web pages.
7. Ensure site information, browser tools and customizations use consistent components.
8. Place user-script import/create/edit in Customizations and test matching/injection safely.
9. Correct palette alignment and keyboard focus/IME timing.
10. Validate authentication flows against current Android and identity-provider requirements; do not force OAuth through unsupported embedded WebViews.

Each fix should have a regression test where feasible and a device test where behavior depends on Android/WebView.

## Stage 5 — Release verification

- Run clean Gradle build, unit tests, lint and instrumentation tests.
- Install and launch on a physical Android device.
- Verify tab operations, profile isolation, private-mode cleanup, navigation/back, uploads/downloads, permissions, keyboard, WebView renderer recovery and sign-in handoff.
- Record APK SHA-256, signing certificate, build logs and test evidence.
- Confirm signing compatibility before expecting an update install over an existing Mila Browse installation.

## Current blockers

- The baseline APK is available; original source code is not.
- Android build tools and the Daytona workspace still need to be provisioned.
- The APK must be placed in the development workspace for decompilation.
- The original release keystore is not part of this repository and must not be uploaded here.
