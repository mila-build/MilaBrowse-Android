# Mila Browse for Android

**Package:** `com.milagro.browser`  
**Reference baseline:** signed v0.42.0 APK (version code 44)  
**Current release candidate:** v0.51.0 (version code 53)  
**Default branch:** `main`  
**Current implementation:** Major browser UI rebuild candidate v0.51.0

## Source status

This repository contains a maintainable Kotlin and Jetpack Compose Android project under `app/`. It is a reconstruction informed by the supplied v0.42.0 APK and recorded recovery analysis. It is **not** the original, unrecovered Android Studio source project; reconstructed behavior must continue to be verified against the reference APK and on physical devices.

The v0.42.0 APK remains an immutable reference input. Its package is `com.milagro.browser`; the recorded SHA-256 is `fa715b17ce60e5d4ced9dd16fa551ef4deaced9795efc5a0926f26cc6b480550`.

## Current implementation

- A shared Compose UI and browser controller serve regular and private browsing. The browser engine is Android System WebView; GeckoView is not included.
- Regular tabs, navigation, tab switching, title updates, renderer-death recovery, downloads, bookmarks, history, site permissions and user scripts are connected to the shared controller. History can be searched by page title or address, entries can be removed individually, and the active profile's history can be cleared without touching other profiles.
- The Tabs screen is a tab-grid destination only. The browser toolbar's profile icon opens an anchored profile menu for switching, adding and editing profiles without replacing the current screen. Profiles use AndroidX WebKit `MULTI_PROFILE` stores when the installed WebView provider supports them. WebView profile selection happens before other WebView operations, and cookie operations use that WebView's profile-specific CookieManager. Named profiles fail closed when isolated storage is unavailable instead of silently sharing cookies or website data.
- Script-created and user-gesture popup windows are allowed when the Pop-up windows setting is enabled. Each popup receives a visible browser surface and shares the opener tab's profile and website data. Closing a popup returns to the remaining tab. This does not spoof sign-in identity or bypass website/provider restrictions.
- Live tab WebViews remain stored with their tab records instead of being destroyed by a small in-memory cache limit. Switching between tabs or opening Settings no longer forces an avoidable page reload.
- Private browsing runs in its own `:private` Android process and WebView data directory. It uses the same presentation/search preferences as regular browsing while keeping website data, tabs, history and scripts isolated. A full provider data-clear operation must complete before its first WebView is created. Startup and exit now have bounded failure paths; the app offers a Close action while cleanup is pending and retries cleanup before another private session is opened.
- Profile-specific browser data and profile accent colors use the same tab and browser UI. Twenty palettes are defined.
- The toolbar's three-dot button opens an independent browser-tools sheet that closes directly to the browser. The Profiles sheet has its own More tools entry, which returns to Profiles when dismissed or backed out. Both surfaces share the same browser action grid without forcing the toolbar route through Profiles.
- Settings is the single preferences destination: search, privacy/security, website content, appearance, compact palette, accent strength, toolbar item visibility and browser layout are grouped there. Profile selection and editing use the profile icon's anchored menu and editor sheet. The page-title address display switches into URL editing only when tapped; the toolbar's More button opens a bottom tools/settings sheet.
- Android file-picker callbacks and origin-scoped camera, microphone and location permission handling are connected to the browser controller.

Google account and OAuth URLs follow the same in-profile WebView navigation policy as other HTTP(S) pages. Google may reject OAuth in embedded WebViews under its identity policy; Mila does not spoof its user agent, bypass that policy, or transfer cookies to another browser. A compliant Android identity or system-browser flow may be required for Google sign-in, and that separate session does not share Mila's isolated profile cookie jar.

Key source files:
- `app/src/main/java/com/milagro/browser/BrowserController.kt`
- `app/src/main/java/com/milagro/browser/MilaBrowseUi.kt`
- `app/src/main/java/com/milagro/browser/BrowserModels.kt`
- `app/src/main/java/com/milagro/browser/browser/BrowserActivity.kt`
- `app/src/main/AndroidManifest.xml`

## Build and verification

The clean-source workflow is `.github/workflows/rebuild-v1.yml`. It runs Gradle compilation, Android lint, JVM unit tests, then emulator smoke tests on Android API 31 and 36. It checks rendered screenshots, address/search entry and navigation, the More bottom sheet and Settings entry, tab-grid/document-retention behavior, the anchored profile dropdown, user-gesture and timer-created popups, script execution, profile storage separation when supported, private-session cleanup and crash logs.

**Release validation status (December 18, 2026):** v0.49.0 is already publicly released. v0.51.0 (version code 53) is the next candidate and includes the toolbar, complete tab previews, no-reload in-app navigation and independent toolbar overflow fixes. It must pass Gradle compilation, Android lint, JVM unit tests, independent Android API 31 and API 36 emulator acceptance, APK size/integrity checks, and signing-certificate verification before the protected workflow can publish it.

## Release and signing

The original production signing key was not recovered from the reference APK and must never be reconstructed from the APK itself. The repository's release workflow keeps a separate private signing identity in the private GitHub repository and verifies the certificate used to sign the output. Do not commit private keys, passwords, tokens, browsing credentials or personal browsing data.

A new signing identity is not automatically compatible with an installation signed by a different certificate. Back up important app data and confirm the signing certificate of the installed app before attempting an update. Do not claim an in-place update for older installations unless the certificate fingerprints match.

A release-signed v0.51.0 APK will be produced only after the v0.51.0 build, lint, unit tests, API 31/API 36 emulator checks and signing-certificate verification pass.

## Remaining verification priorities

1. Re-run build, lint, JVM tests and the API 31/API 36 emulator matrix against the latest release candidate.
2. Test profile and cookie isolation on WebView providers that advertise `MULTI_PROFILE`, and verify the explicit unsupported-provider behavior.
3. Test real Google and other identity-provider sign-in flows without spoofing, plus file upload, downloads, permissions and tab recovery on physical Android devices.
4. Compare the restored multicolour Mila M against the Simular reference and confirm its intended proportions on the launch and start pages.
5. Measure startup, memory including WebView renderer PSS, frame timing, crashes and ANRs on lower-memory devices before calling the app production-ready.
