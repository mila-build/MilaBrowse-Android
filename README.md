# Mila Browse for Android

Mila Browse is a profile-based Android browser built on Android System WebView. The published v0.50.0 release remains separate from the next v0.51.0 feature branch.

## Published release

- **Latest published version:** v0.50.0
- **Published:** December 18, 2026
- **Package:** `com.milagro.browser`
- **Version code:** 52
- **Signed APK:** 13,679,317 bytes
- **APK size ceiling:** strictly below 15,000,000 bytes
- **Signing certificate SHA-256:** `51B43512C9D1A62CEF3957525152746AC4DBECA79792340070B2E00FB424B948`

The v0.50.0 APK is available from the [GitHub Releases page](https://github.com/mila-build/MilaBrowse-Android/releases/tag/v0.50.0).

## v0.51.0 candidate branch

The current development branch is `feature/v051-browser-completion`. It is **not released**. Its pull request must pass the clean-source and protected-signing builds, JVM tests, Android API 31 and API 36 emulator acceptance, signature verification and the strict APK-size gate before publishing.

### Browser capabilities being validated

- Isolated profiles and private browsing, with profile-scoped cookies, history, bookmarks, downloads, scripts and saved reading data.
- Long-press profile and tab reordering, pinned and grouped tabs, tab search, multi-select, bulk close, recently closed tabs and WebView back/forward restoration where the provider can save it.
- Per-tab Desktop Site, local-only omnibox suggestions and optional explicit voice input.
- A compact long-press context popup with expandable Link, Video and Image categories.
- Built-in Reader Mode with adjustable text size, line spacing and light/dark appearance.
- Offline reading-list entries, profile-scoped clear-data controls, bookmark folders and HTML import/export.
- Android file/photo/video/document uploads, including multi-selection and camera capture.
- A profile-aware Downloads screen. Normal profiles use Android DownloadManager for durable system-managed transfers and notifications; private-mode transfers use a separate resumable in-app queue.
- Site-permission review and revocation, actual TLS certificate details, native sharing, print-to-PDF, translation handoff and pinned home-screen shortcuts.
- WebView's Android Autofill support and WebAuthn for app-associated relying parties where the installed WebView and site Digital Asset Links permit it.

### Platform boundaries

Mila Browse uses Android System WebView; it is not Chromium Chrome and does not claim Chrome extension compatibility. Offline reading stores extracted article text, not a full offline copy of every image, video, script or interactive resource. Android DownloadManager does not expose app-controlled pause/resume controls for ordinary profile transfers; the system manages those transfers, while private-mode transfers have app-level pause/resume. There is no compression proxy or Chrome Lite mode. Ordinary images stay enabled unless the user explicitly disables image loading. Android WebView does not expose reliable public switches for disabling WebGL, blocking only animated GIFs or enforcing an app-controlled page frame-rate cap. Cross-device encrypted sync and generic PWA installation are not advertised as implemented features.

## Build and validation

The release uses Gradle with Android Gradle Plugin, Kotlin and Jetpack Compose. Release builds enable R8 minification and resource shrinking. CI reports APK bytes and the largest APK entries, verifies APK integrity and signing identity, and fails when either unsigned or signed APK size is **15,000,000 bytes or larger**.

The emulator matrix covers API 31 and API 36. CI evidence is retained on each workflow run. The signed release is produced only by the protected release workflow after all gates pass.

## Repository structure

- `app/` — Android application source, resources and unit tests.
- `.github/workflows/` — clean rebuild, Android acceptance, deep APK audit and protected signing/release workflows.
- `tools/browser-fixtures/` — local browser test fixtures.
- `tools/rebuild-v1-smoke-test.sh` — UI and browser acceptance checks used by the API 31/API 36 emulator jobs.
- `analysis/` — versioned architecture and release audit records.

## Contributing

Keep browser state profile-scoped, preserve live WebView instances during ordinary tab/profile switches, and avoid app-level keyboard or viewport workarounds. Android owns text input and window insets. Do not add a UI toggle for a WebView capability unless the installed provider exposes a real, testable API for it. All user-facing surfaces should default to recognizable icons and short labels, with explanatory copy behind a compact question-mark help control.
