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
| Keyboard | Native Android IME opens for address and webpage inputs; exact URL and contenteditable text entry; no Compose IME resize; M139+ visual-viewport-only mode or legacy window pan; screenshot with keyboard visible; page layout viewport unchanged while focused; five-minute no-jump hold after dismissal |
| Browser tools | Bookmark/current page, history, downloads, find, site info, scripts and Private Mode paths obey their proper profile/app-wide scope |
| Lifecycle | WebView state saved on stop, restored on process restart, renderer failure handled without reusing a dead WebView |
| Visual regression | Screenshots are captured at start page, tab grid, profile sheet, Customizations, settings, page with keyboard and page after keyboard dismissal |

## Latest test corrections

- Tab-preview height and width are both changed through real slider gestures and verified as profile-specific integer preferences: height 96–208dp, width 112–240dp. Both Python parsers use a numeric digit matcher; an earlier double-escaped parser reported a saved 185dp height as missing.
- The process-restart Back test backgrounds the Activity, waits for `ACTIVITY_STOPPED`, and requires a successful per-tab `SAVE_STATE … saved=true` write before terminating the process with `am force-stop`. It verifies the process is gone, clears logcat before the restarted Activity and again before the Back gesture, then requires a successful WebView restore, a restored Back entry, the Activity Back dispatcher to enable, a fresh post-restart Back callback with Forward available, and the browser to remain foreground. This prevents a no-op `am kill`, stale pre-restart callbacks or a launcher screen from being counted as a Back pass.
- Keyboard acceptance now waits for Android's actual IME shown state only as an input-readiness barrier. It no longer measures or gates on a keyboard-startup latency threshold.
- WebView M139+ uses its native IME visual-viewport resize. Older or unknown providers use one Compose container inset; the active strategy and provider version are recorded in the emulator evidence.

## Observed evidence to date

- Commit `41df334` passed a clean Gradle debug/release build, lint and the JVM unit-test task; its release APK build/decompilation audit also passed. Its emulator jobs were cancelled when a follow-up validation guard commit was pushed, so this is source evidence only, not a device pass.
- Android 12 on the earlier `f6b7aee` candidate verified SPA push/replace persistence, process-restart WebView restore, a restored Back entry, Activity Back dispatcher enablement, Back then Forward navigation, real webpage `contenteditable` input and a five-minute stable viewport after IME dismissal. That run stopped later because the height parser rejected a saved 185dp integer.
- Android 16 on the same earlier candidate verified Back from Customizations, Settings and the Tools → Profiles → Browser hierarchy, plus address-bar search, bookmark persistence and SPA push/replace. Its restart test then failed because `am kill` did not actually terminate the backgrounded process; the updated test now verifies `onStop` and a successful state save before force-stop.
- Current candidate `75cba06` has fresh clean-build/emulator, Android 12/16 acceptance and APK audit runs in progress; see the tracking section below.
- The API 31/API 36 Customizations failure at `Restore toolbar defaults` was traced to the script seeking an item above the current scroll position while continuing to scroll down. The scan order and the dedicated restore-control scroll direction are corrected.

## Final run tracking

- Pull request: [#26](https://github.com/mila-build/MilaBrowse-Android/pull/26) (draft; latest source/test commit `d9123a7e4a23c62c980c3981f1401cd02b0413e2`).
- **Keyboard strategy candidate:** commit `2c3dc4aaf7cda362b652b43271c36d37a00ea31b` passed the dedicated build/lint/JVM gate in [run 49619960010](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49619960010); both Android 12 and 16 full acceptance jobs are running on that same app/keyboard source snapshot. A duplicate push validation is [run 49619946013](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49619946013).
- **Latest full UI harness:** [run 49620775035](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49620775035) (PR) and [run 49620758182](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49620758182) (push) are queued for the latest source/test commit, which additionally corrects the popup-return and scroll-to-Private-browsing assertions.
- **APK audit:** [run 49620774678](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49620774678) is queued for the latest candidate.
- The separate clean-source workflow [run 49620775206](https://github.com/mila-build/MilaBrowse-Android/actions/runs/49620775206) stopped before compilation because its Gradle 9.6.0 checksum fetch returned a non-checksum payload; this is a workflow download/checksum failure, not a Kotlin compile result.

**Current result:** the pan/native-visual-viewport source build is green and its two device jobs are running. The latest complete UI script and APK audit remain queued. Do not mark the rebuild accepted until the latest API 31 and API 36 jobs pass and the keyboard-overlay screenshot/layout-viewport evidence is reviewed.

## Exit criteria

A platform is green only if every required emulator step completes and its evidence artifact is uploaded. A matrix is green only if both platforms are green. A skipped capability (for example, MULTI_PROFILE on the API 31 WebView 91 provider) is a documented limitation, not a pass.
