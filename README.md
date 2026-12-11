# Mila Browse for Android

**Package:** `com.milagro.browser`  
**Reference baseline:** signed v0.42.0 APK (version code 44)  
**Reconstructed app:** v0.43.1 (version code 46)  
**Default branch:** `main`

## Source status

This repository now contains a maintainable Kotlin and Jetpack Compose Android project under `app/`. It is a reconstruction informed by the supplied v0.42.0 APK and the recorded recovery analysis. It is **not** the original, unrecovered Android Studio source project, and reconstructed behavior must be verified against the reference APK and on devices.

The v0.42.0 APK remains an immutable reference input. Its package is `com.milagro.browser`; the recorded SHA-256 is `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`.

## Current implementation

- A shared Compose UI and browser controller serve the personal and private browser activities.
- Browser tabs use a two-column preview grid; profile switching and profile creation are available from the Tabs screen.
- Browser tabs are powered by GeckoView. Each tab has a GeckoSession, and each persistent profile uses a distinct Gecko session `contextId` so its cookies, storage and sign-in state remain separate from other profiles.
- Private browsing uses Gecko private sessions and a dedicated private context; its data is cleared when Private Mode closes.
- The reconstruction includes Gecko navigation, tab and profile persistence, bookmarks, history, downloads, profile-scoped user scripts, site information, permission prompts and browser settings.
- New Tab quick actions are presented on one compact line: Bookmarks, History, Tabs, Customize and Tools. There is no additional Browser Tools row.
- Twenty accent palettes and profile-specific accent colors are defined.
- Gecko permission and file prompts are connected to Android's permission and document-picker flows.
- Google Accounts navigation and popup windows stay inside the selected Gecko profile, so their cookies are stored in that profile instead of an external browser.
- GeckoView is a browser engine rather than Android WebView. Actual interactive Google sign-in still needs device acceptance with Google's live authentication endpoints; the automated cookie-isolation test checks the profile storage boundary, not a Google account login.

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

The original release signing identity was recovered from the private owner-recovery artifact. Its certificate was verified against the already-published v0.43.0 release APK. The v0.43.1 release workflow restores that exact key and verifies the certificate again before signing; it does not generate or rotate the signer. The APK uses version code 46 so Android can accept it as an update over version code 45. Do not commit or publish the keystore/password, tokens, browsing credentials, or personal browsing data.

The release pipeline is configured to publish v0.43.1 only after the Gradle build, lint, JVM tests, profile-cookie instrumentation, and both API 29/API 35 emulator acceptance runs pass. It publishes the signed APK, checksum and public signing certificate; the private keystore recovery remains in the private repository's restricted Actions artifact.

## Remaining verification priorities

1. Confirm the clean v0.43.1 Gradle build, lint, and unit-test tasks plus the Gecko context cookie-isolation instrumentation test.
2. Pass the Android 10 and Android 15 emulator smoke tests.
3. Test tabs, private-mode exit, Gecko session lifecycle, Google sign-in/popup flows, file upload, permissions, keyboard/focus, and profile switching on a physical Android device.
4. Compare the reconstructed UI against the supplied APK and resolve remaining visual or behavioral differences.
5. Complete the original-signer v0.43.1 release gate and verify its certificate matches the existing v0.43.0 release.
