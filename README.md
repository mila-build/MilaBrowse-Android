# Mila Browse for Android

Mila Browse is a profile-based Android browser built on Android System WebView, with profile-scoped browsing data and a native Android interface.

## Latest published release

- **Version:** v0.51.0
- **Published:** December 20, 2026
- **Package:** `com.milagro.browser`
- **Version code:** 53
- **Signed APK:** 1,663,400 bytes (1.59 MiB)
- **APK SHA-256:** `ca0f033c7410d7bde016c7ce91c5edf88a8c1b4046155a29e2fe27f0754c1be3`
- **Signing certificate SHA-256:** `51B43512C9D1A62CEF3957525152746AC4DBECA79792340070B2E00FB424B948`

Download the [signed v0.51.0 APK](https://github.com/mila-build/MilaBrowse-Android/releases/download/v0.51.0/MilaBrowse-v0.51.0-release-signed.apk) or view the [release notes and validation report](https://github.com/mila-build/MilaBrowse-Android/releases/tag/v0.51.0).

The release uses the established v0.43.0 signing identity. Existing installs signed with a different certificate must be backed up and uninstalled before installing this APK.

## Next update: v0.53.0

The v0.53.0 rebuild is on `feature/v053-visual-system` and is not yet released. It replaces the partial visual polish with a full icon-first layout rebuild, repairs the WebView long-press and pull-to-refresh interactions, and integrates persistent profile-scoped downloads. It focuses on a consistent visual hierarchy and verified browser behavior across every screen:

- A start page with local profile bookmarks, recently visited pages and direct shortcuts to bookmarks, history, tabs and downloads.
- Settings categories that show their purpose at a glance, with consistent compact controls and visible selected values.
- Functional, anchored question-mark help for settings and choices. Long explanations stay out of the main layout and open only when requested.
- The five profile-only More Tools categories remain exactly Sites, Scripts, Privacy, Saved and Activity. Their guides expand in place without blocking the rest of the menu.
- A quieter toolbar outline and clearer spacing, icon containers and labels.
- Appearance and visual customization remain centralized under Settings → Appearance, including New Tab visibility controls (Quick links, Saved pages and Recently visited) and Compact / Comfortable start-page density.

## Browser capabilities

The current implementation includes profile-aware tabs, cross-origin child tabs, tab search/reordering/pinning/groups, recently closed tabs, per-tab Desktop Site, local-first address suggestions, reader mode, translation handoff, bookmarks and HTML import/export, Reading List, profile-aware downloads, native file uploads, and profile-scoped privacy controls.

Private browsing runs in an isolated Android process and does not persist session tabs to normal history, bookmarks, downloads, offline reading or Recently Closed after the session ends.

## Platform boundaries

Mila Browse uses Android System WebView; it is not Chrome and does not claim general Chrome extension compatibility. Offline reading stores extracted article text rather than a complete copy of every image, video, script or interactive resource. Android DownloadManager does not expose app-controlled pause/resume for ordinary profile downloads; the system manages those transfers, while private downloads can resume only when the server supports valid byte ranges.

Android WebView does not expose reliable public switches for disabling WebGL, blocking only animated images, enforcing a global page FPS cap, or providing Chrome's retired compression-proxy Data Saver. Mila does not present unsupported controls as working features. Normal images and website media stay enabled unless the user changes an applicable setting.

## Build and release validation

Release builds use Gradle, Android Gradle Plugin, Kotlin and Jetpack Compose, with R8 minification and resource shrinking. The protected release workflow requires:

- Clean Gradle compilation, Android Lint and JVM unit tests.
- Browser acceptance on Android API 31 and API 36.
- APK ZIP/integrity checks, signature verification and the established signing certificate.
- Unsigned and signed APK sizes strictly below 15,000,000 bytes, with size and largest-entry reports retained as release evidence.

## Repository layout

- `app/` — Android application source, resources and unit tests.
- `.github/workflows/` — clean builds, browser acceptance, APK audits and protected signing/release.
- `tools/browser-fixtures/` — deterministic browser and site-behavior fixtures.
- `tools/rebuild-v1-smoke-test.sh` — emulator acceptance suite used by API 31/API 36 jobs.
- `analysis/` — reconstruction and release audit notes.
