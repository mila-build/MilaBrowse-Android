# Mila Browse for Android

**Package:** `com.milagro.browser`  
**Reference baseline:** signed v0.42.0 APK (version code 44)  
**Reconstructed app:** v0.43.0 (version code 45)  
**Default branch:** `main`

## Source status

This repository now contains a maintainable Kotlin and Jetpack Compose Android project under `app/`. It is a reconstruction informed by the supplied v0.42.0 APK and the recorded recovery analysis. It is **not** the original, unrecovered Android Studio source project, and reconstructed behavior must be verified against the reference APK and on devices.

The v0.42.0 APK remains an immutable reference input. Its package is `com.milagro.browser`; the recorded SHA-256 is `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`.

## Current implementation

- A shared Compose UI and browser controller serve the personal and private browser activities.
- Browser tabs use a two-column preview grid; profile switching and profile creation are available from the Tabs screen.
- Private browsing runs in a separate Android process and exposes a Close private mode action.
- The reconstruction includes WebView navigation, tab and profile persistence, bookmarks, history, downloads, user scripts, site information, and browser settings.
- Twenty accent palettes and profile-specific accent colors are defined.
- Android file-picker callbacks and origin-scoped camera, microphone, and location permission handling are connected to the browser controller.
- Named WebView profiles have independent cookie managers, web storage and caches when the installed WebView provider supports `MULTI_PROFILE`. Google account navigation stays in the selected profile instead of redirecting to an unrelated browser session.
- Platform limitation: Android WebView is still an embedded user agent. Google's OAuth security policy may reject sign-in inside WebView with `disallowed_useragent`; profile isolation does not override Google's policy. Google sign-in must be tested with Google's current supported browser policy and cannot be assumed from cookie isolation alone.

Key source files:
- `app/src/main/java/com/milagro/browser/BrowserController.kt`
- `app/src/main/java/com/milagro/browser/MilaBrowseUi.kt`
- `app/src/main/java/com/milagro/browser/BrowserModels.kt`
- `app/src/main/java/com/milagro/browser/browser/BrowserActivity.kt`
- `app/src/main/AndroidManifest.xml`

## Build and verification

The clean-source workflow is `.github/workflows/rebuild-v1.yml`. It is intended to run Gradle compilation, Android lint, unit tests, and Android 10 (API 29) and Android 15 (API 35) emulator smoke tests. A successful APK build is not equivalent to a successful emulator test or a real-device verification.

A previous CI attempt failed before compilation because the legacy Kotlin Android plugin was still applied alongside Android Gradle Plugin 9.5.0. The obsolete plugin has now been removed from both Gradle plugin declarations. The next workflow run must confirm that configuration, compilation, lint, tests, and emulator checks succeed before this reconstruction is treated as build-verified.

## Release and signing

The original production signing key was not recovered from the APK and must never be reconstructed from the APK itself. Do not commit signing keys, passwords, tokens, browsing credentials, or personal browsing data. A debug APK or APK signed with a temporary key is not a compatible production update over an app signed by the original key.

The latest verified APK-only rebuild from the v0.42.0 baseline was unsigned:
- Artifact: `MilaBrowse-v0.42.0-patched-unsigned.apk`
- Size: 1,781,369 bytes
- SHA-256: `5dd6483c1dead9adce70d3ba963c23a99e549c182a1217143e6faa2339fa952d`
- Workflow: [APK build run](https://github.com/mila-build/MilaBrowse-Android/actions/runs/48597486154)

## Remaining verification priorities

1. Confirm the clean v0.43.0 Gradle build, lint, and unit-test tasks.
2. Pass the Android 10 and Android 15 emulator smoke tests.
3. Test tabs, private-mode exit, WebView lifecycle, OAuth sign-in, file upload, permissions, keyboard/focus, and profile switching on a physical Android device.
4. Compare the reconstructed UI against the supplied APK and resolve remaining visual or behavioral differences.
5. Produce a release-signed APK only after the correct production signing key is available and compatibility is verified.
