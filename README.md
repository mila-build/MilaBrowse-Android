# Mila Browse for Android

**Package:** `com.milagro.browser`  
**Reference baseline:** signed v0.42.0 APK (version code 44)  
**Current reconstructed source line:** v0.44.0 (version code 46)  
**Default branch:** `main`  
**Current implementation:** [PR #10](https://github.com/mila-build/MilaBrowse-Android/pull/10)

## Source status

This repository contains a maintainable Kotlin and Jetpack Compose Android project under `app/`. It is a reconstruction informed by the supplied v0.42.0 APK and recorded recovery analysis. It is **not** the original, unrecovered Android Studio source project; reconstructed behavior must continue to be verified against the reference APK and on physical devices.

The v0.42.0 APK remains an immutable reference input. Its package is `com.milagro.browser`; the recorded SHA-256 is `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`.

## Current implementation

- A shared Compose UI and browser controller serve regular and private browsing. The browser engine is Android System WebView; GeckoView is not included.
- Regular tabs, navigation, tab switching, title updates, renderer-death recovery, downloads, bookmarks, history, site permissions and user scripts are connected to the shared controller.
- The Tabs screen owns profile switching and profile creation/editing. Profiles use AndroidX WebKit `MULTI_PROFILE` stores when the installed WebView provider supports them. WebView profile selection happens before other WebView operations; named profiles fail closed when isolated storage is unavailable instead of silently sharing cookies or website data.
- User-gesture popup windows are represented as tabs using the opener tab's profile. They share that profile's WebView cookie and website-storage context; closing a popup closes its associated tab. This does not spoof sign-in identity or bypass website/provider restrictions.
- Private browsing runs in its own `:private` Android process and WebView data directory. A full provider data-clear operation must complete before its first WebView is created. Startup and exit now have bounded failure paths; the app offers a Close action if cleanup cannot complete, and cleanup is retried before another private session is opened.
- Profile-specific browser data and profile accent colors use the same tab and browser UI. Twenty palettes are defined.
- Settings and Customizations are separate destinations. Profile management is in the Tabs area rather than a Profile category in Settings.
- Android file-picker callbacks and origin-scoped camera, microphone and location permission handling are connected to the browser controller.

Google account and other identity flows remain subject to the identity provider's WebView policies. Mila handles user-initiated popup plumbing in the same profile, but local popup tests cannot certify successful real-account OAuth. No sign-in identity spoofing or provider-policy bypass is implemented.

Key source files:
- `app/src/main/java/com/milagro/browser/BrowserController.kt`
- `app/src/main/java/com/milagro/browser/MilaBrowseUi.kt`
- `app/src/main/java/com/milagro/browser/BrowserModels.kt`
- `app/src/main/java/com/milagro/browser/browser/BrowserActivity.kt`
- `app/src/main/AndroidManifest.xml`

## Build and verification

The clean-source workflow is `.github/workflows/rebuild-v1.yml`. It runs Gradle compilation, Android lint, JVM unit tests, then Android API 29 and API 35 emulator smoke tests. It checks rendered screenshots, address/search navigation, the keyboard, tab grid, profile navigation, popup creation/close, script execution, profile storage separation when supported, private-session cleanup and crash logs.

**Latest validation status:** CI run [48882963349](https://github.com/mila-build/MilaBrowse-Android/actions/runs/48882963349) was for an earlier PR commit. Gradle compilation, Android lint and JVM unit tests passed. The emulator jobs failed in the test harness: API 29 reported its first visible keyboard at 3.156 seconds against a 3.000-second test threshold; API 35 timed out at the synchronous cold-launch wait. The smoke-test harness has since been adjusted to use bounded asynchronous launch checks and a 5-second first-keyboard threshold. Private-mode cleanup lifecycle guards have also been added since that run.

**The latest source revision has not yet been rebuilt or re-run through the emulator matrix.** Do not treat v0.44.0 as release-verified until the updated workflow succeeds and physical-device checks are complete.

## Release and signing

The original production signing key was not recovered from the reference APK and must never be reconstructed from the APK itself. The repository's release workflow keeps a separate private signing identity in the private GitHub repository and verifies the certificate used to sign the output. Do not commit private keys, passwords, tokens, browsing credentials or personal browsing data.

A new signing identity is not automatically compatible with an installation signed by a different certificate. Back up important app data and confirm the signing certificate of the installed app before attempting an update. Do not claim an in-place update for older installations unless the certificate fingerprints match.

A release-signed v0.44.0 APK has **not** been produced from the latest PR revision.

## Remaining verification priorities

1. Re-run build, lint, JVM tests and the API 29/API 35 emulator matrix against the latest PR commit.
2. Test profile and cookie isolation on WebView providers that advertise `MULTI_PROFILE`, and verify the explicit unsupported-provider behavior.
3. Test real Google and other identity-provider sign-in flows without spoofing, plus file upload, downloads, permissions, keyboard/focus and tab recovery on physical Android devices.
4. Compare the reconstructed UI and original Mila logo against the actual supplied reference asset; the correct original logo reference is not present among the currently available repository image assets.
5. Measure startup, memory including WebView renderer PSS, frame timing, crashes and ANRs on lower-memory devices before calling the app production-ready.
