# Mila Browse for Android

Mila Browse is a profile-based Android browser built on Android System WebView, with profile-scoped browsing data and a native Android interface.

## Latest published release

- **Version:** v0.51.0
- **Published:** December 20, 2026
- **Package:** `com.milagro.browser`
- **Version code:** 53
- **APK:** 1,663,400 bytes (1.59 MiB)
- **APK SHA-256:** `ca0f033c7410d7bde016c7ce91c5edf88a8c1b4046155a29e2fe27f0754c1be3`

Download the [v0.51.0 APK](https://github.com/mila-build/MilaBrowse-Android/releases/download/v0.51.0/MilaBrowse-v0.51.0-release-signed.apk) or view the [release notes](https://github.com/mila-build/MilaBrowse-Android/releases/tag/v0.51.0).

## Next update: v0.52.0

The v0.52.0 full rebuild is consolidated on `feature/v052-full-rebuild`. It combines the New Tab and Settings work from the v0.52 branch with the cumulative browser/UI, download, interaction and Data Saver work from the v0.53 candidate and the follow-on v0.54 branch.

- Rebuilds the full screen hierarchy as compact, icon-first UI with small secondary labels and consistent action/empty/loading/error states.
- Keeps Tabs as a dedicated tab-management surface with a magnifier-triggered search field, thumbnail-first previews, profile switching, tab groups, selection, recently closed and bulk actions.
- Matches the uploaded omnibox reference: a single capsule with Home, the selected provider mark and small dropdown caret, address field, outlined tab counter and overflow.
- Restores WebView-native page long-press and text selection; pull-to-refresh tracks the finger, refreshes on release and can be cancelled by dragging back up.
- Preserves the five profile-scoped More Tools expanders—Sites, Scripts, Privacy, Saved and Activity—with inline content and directional chevrons.
- Includes the 20 distinct profile glyphs and per-profile persisted settings.
- Uses persistent, isolated download queues for each regular profile, parallel transfers, status/progress/speed/ETA, pause/resume/retry/priority and per-profile queue selection. Active queues are handed to Android 14+ user-initiated transfer jobs or the Android 8–13 dataSync foreground-service fallback; Private Mode remains session-only.
- Carries New Tab saved pages/quick links, visible Settings summaries and contextual help, centralizes visual configuration under Settings → Appearance, and includes network-image Data Saver controls with WebView platform limits clearly stated.

## Browser capabilities

The current implementation includes profile-aware tabs, cross-origin child tabs, tab search/reordering/pinning/groups, recently closed tabs, per-tab Desktop Site, local-first address suggestions, reader mode, translation handoff, bookmarks and HTML import/export, Reading List, profile-aware downloads, native file uploads, and profile-scoped privacy controls.

Private browsing runs in an isolated Android process and does not persist session tabs to normal history, bookmarks, downloads, offline reading or Recently Closed after the session ends.

## Platform boundaries

Mila Browse uses Android System WebView; it is not Chrome and does not claim general Chrome extension compatibility. Offline reading stores extracted article text rather than a complete copy of every image, video, script or interactive resource. New regular-profile downloads use the app-managed Fetch queue, with pause/resume and parallel transfer handling where the server supports the required HTTP behavior. Legacy Android DownloadManager entries remain visible for compatibility but retain the platform's limited controls. Private Mode uses a separate ephemeral queue.

Android WebView does not expose reliable public switches for disabling WebGL, blocking only animated images, enforcing a global page FPS cap, or providing Chrome's retired compression-proxy Data Saver. Mila does not present unsupported controls as working features. Normal images and website media stay enabled unless the user changes an applicable setting.

## Repository layout

- `app/` — Android application source, resources and unit tests.
- `tools/browser-fixtures/` — deterministic browser and site-behavior fixtures.
- `analysis/` — reconstruction and release audit notes.
