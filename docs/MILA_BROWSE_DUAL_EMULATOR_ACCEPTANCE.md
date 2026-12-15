# Mila Browse dual-emulator acceptance matrix

**This file records evidence; a green source build is not an emulator pass.**  
The matrix is intentionally conservative: each platform must be recorded independently.

## Environment observations

| Environment | Android API | Observed WebView | WebView MULTI_PROFILE |
|---|---:|---|---|
| Android 12 emulator | 31 | 91.0.4472.114 | false |
| Android 16 emulator | 36 | 133.0.6943.137 | true |

WebView feature availability is provider-version dependent, not guaranteed solely by the Android OS version.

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
| Profiles | Per-profile browser/appearance keys do not leak; provider without MULTI_PROFILE explicitly disables isolated profiles |
| Keyboard | Actual IME shown before input; exact URL in focused editor; webpage contenteditable receives text; viewport and scroll remain stable after IME closes |
| Browser tools | Bookmark/current page, history, downloads, find, site info, scripts and Private Mode paths obey their proper profile/app-wide scope |
| Lifecycle | WebView state saved on stop, restored on process restart, renderer failure handled without reusing a dead WebView |
| Visual regression | Screenshots are captured at start page, tab grid, profile sheet, Customizations, settings, page with keyboard and page after keyboard dismissal |

## Latest test correction

The tab-height test now accepts a changed profile value anywhere in the supported 96–208dp range. The previous check wrongly required 200–208dp even though its swipe ended at about 80% of screen width (~188dp).

## Observed evidence to date

- The source Gradle build, lint and JVM tests have passed on multiple earlier candidates.
- Android 12 earlier completed page rendering, bookmark persistence, SPA push/replace persistence, process-restart Back/Forward, a real webpage contenteditable input, IME dismissal and a five-minute stable-page check. A later run stopped on a background-timer assertion; that assertion was replaced by the stronger per-document token check.
- Android 16 earlier verified toolbar/page rendering, tab/profile UI and real webpage editing. A later SPA smoke failure was traced to the test tapping the address bar and injecting text without waiting for the actual IME/InputConnection; it submitted `htp://...` as a search query. The acceptance script now waits for the shown IME and verifies exact URL text before submission.
- The API 31/API 36 Customizations failure at `Restore toolbar defaults` was traced to the script seeking an item above the current scroll position while continuing to scroll down. The scan order and the dedicated restore-control scroll direction are corrected.

## Final run tracking

- Pull request: [#26](https://github.com/mila-build/MilaBrowse-Android/pull/26) (draft)
- Final-source independent device run: https://github.com/mila-build/MilaBrowse-Android/actions/runs/49540036151
- PR validation run: https://github.com/mila-build/MilaBrowse-Android/actions/runs/49535224718

**Current result:** pending at time of this document update. Do not mark the rebuild accepted until both API 31 and API 36 jobs have completed successfully for the latest candidate.

## Exit criteria

A platform is green only if every required emulator step completes and its evidence artifact is uploaded. A matrix is green only if both platforms are green. A skipped capability (for example, MULTI_PROFILE on the API 31 WebView 91 provider) is a documented limitation, not a pass.
