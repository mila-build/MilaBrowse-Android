# Mila Browse for Android

Mila Browse is a lightweight, profile-based Android browser built on Android System WebView. The published v0.50.0 release remains untouched while the v0.52.0 toolbar and performance candidate is validated.

## Published release

- **Latest published version:** v0.50.0
- **Package:** `com.milagro.browser`
- **Version code:** 52
- **Signed APK:** 13,679,317 bytes
- **APK size ceiling:** strictly below 15,000,000 bytes
- **Signing certificate SHA-256:** `51B43512C9D1A62CEF3957525152746AC4DBECA79792340070B2E00FB424B948`

The published APK is available from the [GitHub Releases page](https://github.com/mila-build/MilaBrowse-Android/releases/tag/v0.50.0).

## v0.52.0 candidate

The current development branch is `feature/v052-floating-browser-toolbar`. It builds on the browser-completion work in issue #36 and the v0.51.0 candidate. It is **not released** until clean/protected builds, Android API 31/API 36 acceptance, signing and size gates pass.

### Floating browser toolbar

- Material 3 Expressive-inspired floating address/action pills with three placements: **Top**, **Bottom** and **Split**.
- Rounded square icon actions, compact spacing, subtle surface tint and restrained elevation. Blur is not required by the default design.
- Collapsed address label can show page title, registrable domain or full host/subdomain. Editing reveals the complete URL.
- Selected search engine can be switched from the address field. Optional provider suggestions supplement local tab/bookmark/history results; Private Mode uses local suggestions only.
- Website favicons are captured from WebView when available.
- Pull down at the top of a page to refresh, with movement threshold and cooldown to avoid accidental reloads.
- App screen and suggestion transitions use brief fades/slides and can be turned off.

### Tab layout and loading

- Tab preview cards use one small, consistent dp footprint across profiles and screens.
- The previous tab viewport is captured before switching away; the existing WebView remains attached and continues running instead of reloading.
- The WebView HTTP cache can be enabled or disabled under Settings → Customizations. When enabled, the browser uses Android System WebView's standard cache; ordinary tab switching does not clear it.
- Clear browsing data remains explicit and profile-scoped where the installed WebView provider supports the relevant APIs.

### User customization

Settings → **Customizations** controls toolbar position, address label, toolbar density, website icons, search suggestions, WebView cache, swipe-to-refresh and app transitions. Other app appearance settings remain under Settings → Appearance.

### Browser capabilities retained

- Five profile-only expandable More Tools categories, profile data isolation and private browsing.
- Per-tab Desktop Site, local-first omnibox entries and optional speech input.
- Anchored Link/Video/Image context popup, Reader Mode, offline article-text reading list and language selection for translation.
- Profile-aware downloads and Android photo/document/video uploads, including camera capture.
- Bookmark folders, HTML import/export, editing, search and sorting.
- Android Autofill/WebAuthn when the installed WebView and relying-party association support it.
- Fullscreen media, Android Picture-in-Picture where supported, print/PDF and native sharing.

## Platform boundaries

Offline reading stores extracted article text rather than a complete archive of images, video, scripts and interactive resources. Standard Android DownloadManager transfers use system-managed pause/resume; Mila's private queue can resume when a server supports byte-range requests. Generic Chrome extensions, universal PWA installation, encrypted cross-device sync, a compression proxy/Data Saver mode, WebGL disabling and GIF-only blocking are not claimed as implemented WebView capabilities.

## Build and release safeguards

- Candidate version: **0.52.0 / versionCode 54**.
- Release builds enable R8 minification and resource shrinking.
- CI validates JVM tests, lint, APK metadata/integrity, Android API 31 and API 36 emulators, signing identity and APK size.
- Unsigned and signed APKs must be **smaller than 15,000,000 bytes**.
- CI retains byte and MiB reports, signed-minus-unsigned size delta and largest packaged-entry inventory.
- Only the protected release workflow can publish the signed APK; this candidate branch does not publish.

## Repository layout

- `app/` — Android application source, resources and tests.
- `.github/workflows/` — clean rebuild, emulator acceptance, APK audit and protected signing/release.
- `tools/browser-fixtures/` — deterministic browser acceptance fixtures.
- `tools/rebuild-v1-smoke-test.sh` — API 31/API 36 UI and browser checks.
- `analysis/` — source and release audit records.

Android owns keyboard/input insets. Keep existing WebViews alive during ordinary tab/profile switching, retain cache across tab selection, and do not expose controls for WebView features that lack reliable public APIs.
