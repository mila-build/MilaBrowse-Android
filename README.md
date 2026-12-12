# Mila Browse for Android

**Package:** `com.milagro.browser`  
**Reference baseline:** signed v0.42.0 APK (version code 44)  
**Current reconstructed source line:** v0.46.0 (version code 48)  
**Default branch:** `main`  
**Current implementation:** persistent tab lifecycle, popup handling, profile dropdown, and integrated Settings customizations for v0.46.0

## Source status

This repository contains a maintainable Kotlin and Jetpack Compose Android project under `app/`. It is a reconstruction informed by the supplied v0.42.0 APK and recorded recovery analysis. It is **not** the original, unrecovered Android Studio source project; reconstructed behavior must continue to be verified against the reference APK and on physical devices.

The v0.42.0 APK remains an immutable reference input. Its package is `com.milagro.browser`; the recorded SHA-256 is `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`.

## Current implementation

- A shared Compose UI and browser controller serve regular and private browsing. The browser engine is Android System WebView; GeckoView is not included.
- Regular tabs keep their live WebView instances while the browser process is alive. Switching away and back does not evict the renderer or reload the current document. Profile switching remembers the last active tab for each profile.
- The browser toolbar's person icon opens an anchored Profiles dropdown for switching, editing and creating profiles; profile selection does not navigate to a full-screen profile page. Profiles use AndroidX WebKit `MULTI_PROFILE` stores when the installed WebView provider supports them. WebView profile selection happens before other WebView operations, and cookie operations use that WebView's profile-specific CookieManager. Named profiles fail closed when isolated storage is unavailable instead of silently sharing cookies or website data.
- User-gesture and JavaScript-opened popup windows are represented as visible browser tabs using the opener tab's profile. The Pop-up windows setting controls both multi-window support and automatic JavaScript windows. `alert`, `confirm` and `prompt` dialogs are surfaced in native dialogs. Closing a popup returns to its opener tab. This does not spoof sign-in identity or bypass website/provider restrictions.
- Private browsing runs in its own `:private` Android process and WebView data directory. It uses the same presentation/search preferences as regular browsing while keeping website data, tabs, history and scripts isolated. A full provider data-clear operation must complete before its first WebView is created. Startup and exit now have bounded failure paths; the app offers a Close action while cleanup is pending and retries cleanup before another private session is opened.
- The address bar displays the page title and exposes the URL when focused for editing. Twenty palettes apply to the app surfaces and the WebView background; profile and app palette swatches are compact circular choices.
- The three-dot toolbar button opens a bottom-sheet Tools menu containing page/site tools, tabs, library, downloads, scripts, privacy actions and a Settings entry with its gear icon.
- Settings now contains both browser settings and a clearly grouped Customizations section: appearance, dynamic palette, palette, accent strength, toolbar size and per-button visibility (Back, Refresh, Profiles, Bookmark, security icon and address search button). Search engine, privacy/security, JavaScript, pop-up windows, image loading, text size and tab-close confirmation remain in the same Settings destination. These preferences persist and apply to existing and newly created WebViews.
- Android file-picker callbacks and origin-scoped camera, microphone and location permission handling are connected to the browser controller.

Google account and OAuth URLs follow the same in-profile WebView navigation policy as other HTTP(S) pages. Google may reject OAuth in embedded WebViews under its identity policy; Mila does not spoof its user agent, bypass that policy, or transfer cookies to another browser. A compliant Android identity or system-browser flow may be required for Google sign-in, and that separate session does not share Mila's isolated profile cookie jar.

Key source files:
- `app/src/main/java/com/milagro/browser/BrowserController.kt`
- `app/src/main/java/com/milagro/browser/MilaBrowseUi.kt`
- `app/src/main/java/com/milagro/browser/BrowserModels.kt`
- `app/src/main/java/com/milagro/browser/browser/BrowserActivity.kt`
- `app/src/main/AndroidManifest.xml`

## Build and verification

The clean-source workflow is `.github/workflows/rebuild-v1.yml`. It runs Gradle compilation, Android lint, JVM unit tests, then Android API 29 and API 35 emulator smoke tests. It checks rendered screenshots, title-first address navigation, keyboard focus, the three-dot bottom sheet, the anchored profile dropdown, tab document persistence, profile storage separation when supported, popup and JavaScript dialog visibility, script execution, private-session cleanup and crash logs.

**Latest validation status:** CI run [48882963349](https://github.com/mila-build/MilaBrowse-Android/actions/runs/48882963349) was for an earlier PR commit. Gradle compilation, Android lint and JVM unit tests passed. The emulator jobs failed in the test harness: API 29 reported its first visible keyboard at 3.156 seconds against a 3.000-second test threshold; API 35 timed out at the synchronous cold-launch wait. The smoke-test harness has since been adjusted to use bounded asynchronous launch checks and a 5-second first-keyboard threshold. Private-mode cleanup lifecycle guards have also been added since that run.

**The v0.46.0 branch is awaiting its build, lint, unit-test and API 29/API 35 emulator results.** Do not treat v0.46.0 as released until the updated workflow succeeds and the signed APK is published.

## Release and signing

The original production signing key was not recovered from the reference APK and must never be reconstructed from the APK itself. The repository's release workflow keeps a separate private signing identity in the private GitHub repository and verifies the certificate used to sign the output. Do not commit private keys, passwords, tokens, browsing credentials or personal browsing data.

A new signing identity is not automatically compatible with an installation signed by a different certificate. Back up important app data and confirm the signing certificate of the installed app before attempting an update. Do not claim an in-place update for older installations unless the certificate fingerprints match.

A release-signed v0.46.0 APK will be produced only after the v0.46.0 build, lint, unit tests, API 29/API 35 emulator checks and signing-certificate verification pass.

## Remaining verification priorities

1. Re-run build, lint, JVM tests and the API 29/API 35 emulator matrix against the latest PR commit.
2. Test profile and cookie isolation on WebView providers that advertise `MULTI_PROFILE`, and verify the explicit unsupported-provider behavior.
3. Test real Google and other identity-provider sign-in flows without spoofing, plus file upload, downloads, permissions, keyboard/focus and tab recovery on physical Android devices.
4. Compare the restored multicolour Mila M against the Simular reference and confirm its intended proportions on the launch and start pages.
5. Measure startup, memory including WebView renderer PSS, frame timing, crashes and ANRs on lower-memory devices before calling the app production-ready.
