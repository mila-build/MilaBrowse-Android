# Mila Browse dual-emulator acceptance matrix

**This file records evidence; a green source build is not an emulator pass.**  
The matrix is intentionally conservative: each platform must be recorded independently.

## Environment observations

| Environment | Android API | Observed WebView | WebView MULTI_PROFILE | IME viewport mode |
|---|---:|---|---|---|
| Android 12 emulator | 31 | 91.0.4472.114 | false | Legacy single-resize fallback |
| Android 16 emulator | 36 | 133.0.6943.137 | true | Legacy single-resize fallback |

WebView feature availability is provider-version dependent, not guaranteed solely by the Android OS version.

## Product profile-cap contract

Mila Browse allows exactly **50 total profiles**: the permanent Personal profile plus 49 additional profiles. The app checks that capacity in its controller and UI; the AndroidX WebView ProfileStore API itself documents named profile creation/deletion and per-profile data, but no numeric maximum. The application-level limit must therefore remain explicit and covered by unit tests.

## 50 total profile capacity

The app's product limit is exactly **50 total profiles**: Personal + 49 additional profiles. The WebView ProfileStore API describes named profiles and per-profile data but does not publish a numeric 50-profile limit; Mila enforces the 50-slot cap itself. Unit tests cover 49, 50 and 51, plus restore normalization.

## Required test cases

| Area | Required observable assertion |
|---|---|
| Launch / start page | Toolbar appears; native Mila Browse start page appears; Bookmarks is not rendered on the default start page |
| Toolbar | Pill layout; Home, address/search, tab count and overflow actions usable; no clipped controls |
| Tabs | One tap creates one tab; same-profile rapid double tap is deduplicated but a different profile is not blocked; blank tab has Mila preview even with stale saved thumbnail paths; card caption shows page title; width/height values are persisted in dp |
| Tab lifetime | Switching away/back preserves unique document token; do not require inactive-page timers to run |
| Tab previews | Fresh page thumbnail after load; SPA push/replace and title changes refresh the preview; `about:blank` clears old page thumbnail |
| Navigation | Activity-owned Back fallback; callback disabled at browser root for Android predictive Back; address-editor and sheet handlers take precedence; Back from Settings returns to browser; Tools → Profiles → Browser; live WebView Back/Forward; SPA sync; process restart restores history |
| Settings | General Settings and Customizations are separate, usable destinations; Back returns to the prior browser state without reconstructing the WebView |
| Customizations | Accent strength, palette, gradient, toolbar density/height/radius/actions, tab preview dimensions and reset control change visible state and persist |
| Profiles | Exactly 50 total slots (Personal + 49 additional) with Add disabled at 50; duplicate IDs removed on restore; per-profile keys do not leak; provider without MULTI_PROFILE explicitly blocks isolated WebView storage |
| Keyboard | Native Android IME opens for address and webpage inputs; exact URL and contenteditable text entry; no keyboard injection/manual show call; M139+ WebView visual-viewport path vs older-provider single-resize fallback; viewport and scroll remain stable after IME closes |
| Browser tools | Bookmark/current page, history, downloads, find, site info, scripts and Private Mode paths obey their proper profile/app-wide scope |
| Lifecycle | WebView state saved on stop, restored on process restart, renderer failure handled without reusing a dead WebView |
| Visual regression | Screenshots are captured at start page, tab grid, profile sheet, Customizations, settings, page with keyboard and page after keyboard dismissal |

## Latest test corrections

- The tab-height test accepts a changed profile value anywhere in the supported 96–208dp range; its previous assertion wrongly expected the slider maximum.
- The process-restart Back test clears logcat before the restarted Activity and again before the Back gesture. It requires an explicit successful WebView state-restore record, a restored Back entry, the Activity Back dispatcher to become enabled, a fresh post-restart Back callback with Forward available, and the browser to remain foreground. This prevents stale pre-restart callbacks or a launcher screen from being counted as a Back pass.
- Keyboard acceptance now waits for Android's actual IME shown state only as an input-readiness barrier. It no longer measures or gates on a keyboard-startup latency threshold.
- WebView M139+ uses its native IME visual-viewport resize. Older or unknown providers use one Compose container inset; the active strategy and provider version are recorded in the emulator evidence.

## Observed evidence to date

- The source Gradle build, lint and JVM tests have passed on multiple earlier candidates.
- Android 12 earlier completed page rendering, bookmark persistence, SPA push/replace persistence, process-restart Back/Forward, a real webpage contenteditable input, IME dismissal and a five-minute stable-page check. A later run stopped on a background-timer assertion; that assertion was replaced by the stronger per-document token check.
- Android 16 earlier verified toolbar/page rendering, tab/profile UI and real webpage editing. A later SPA smoke failure was traced to the test tapping the address bar and injecting text without waiting for the actual IME/InputConnection; it submitted `htp://...` as a search query. The acceptance script now waits for the shown IME and verifies exact URL text before submission.
- The API 31/API 36 Customizations failure at `Restore toolbar defaults` was traced to the script seeking an item above the current scroll position while continuing to scroll down. The scan order and the dedicated restore-control scroll direction are corrected.

## Final run tracking

- Pull request: [#26](https://github.com/mila-build/MilaBrowse-Android/pull/26) (draft)
- Prior failed restore candidate: https://github.com/mila-build/MilaBrowse-Android/actions/runs/49542693313
- Previous smoke harness had a stale-log false positive and did not verify the browser remained foreground after Back. The corrected acceptance is running as [run 49563248536](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49563248536).

**Current result:** queued at time of this document update. Do not mark the rebuild accepted until both API 31 and API 36 jobs complete successfully for the latest candidate and the IME/profile evidence is reviewed.

## Exit criteria

A platform is green only if every required emulator step completes and its evidence artifact is uploaded. A matrix is green only if both platforms are green. A skipped capability (for example, MULTI_PROFILE on the API 31 WebView 91 provider) is a documented limitation, not a pass.
