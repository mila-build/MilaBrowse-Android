# Mila Browse rebuild execution plan

**Status:** draft implementation under review; not release-ready.  
**Repository PR:** [#26](https://github.com/mila-build/MilaBrowse-Android/pull/26)  
**Target matrix:** Android 12 / API 31 and Android 16 / API 36.

## Scope and source baseline

The repository contains a reconstructed Gradle/Kotlin application, not the original authored source project. The reconstruction preserves existing app behavior while replacing the browser shell, tab/profile flows, navigation state handling, and customization surfaces. Decompiled APK artifacts remain evidence only; they are not treated as authoritative source.

The current working branch is `wip/mila-browser-final-qa`. Do not merge until the same candidate passes a clean build, lint, JVM tests, Android 12 acceptance and Android 16 acceptance.

## Architecture decisions

### Browser Activity and lifecycle
- `BrowserActivity` is the owner of one `BrowserController`; it forwards Activity resume/pause/stop/window-focus/new-intent and permission callbacks.
- `BrowserController.dispose()` owns cleanup of Activity-scoped WebViews, callbacks, file chooser requests, permissions and coroutine scopes.
- WebViews are created through one factory and cached by tab ID. On cold restore, only the selected tab's WebView is constructed; inactive persisted tabs keep their tab metadata, preview and saved navigation bundle until first selection. Once a WebView has been created, ordinary tab switches rebind that same instance rather than reloading the page, preserving its DOM, form values, scroll position and JavaScript state.
- Navigation-state serialization is kept per tab and outside the Activity saved-state Bundle to avoid unbounded Binder transactions.

### Navigation
- The navigation controller reads capabilities from the live WebView history, not cached tab flags.
- Back resolution is centralized in the Activity's OnBackPressedDispatcher fallback across app screens and live WebView history. The callback is disabled at the ordinary browser root and enabled only while an app-owned Back destination exists, preserving Android 16 predictive back-to-home. More-specific Compose address-editor and ModalBottomSheet handlers are registered after it and retain priority.
- `doUpdateVisitedHistory` keeps SPA/history URLs and direction state synchronized without calling `loadUrl`.
- Process restoration tests cover a real page, SPA push/replace, WebView restore, then Back and Forward.

### Tabs and start page
- The native new-tab page is Mila-branded and no longer includes a Bookmarks panel.
- One tab record per ID owns URL, title, profile, saved history, preview and error state. Cold restore materializes only the selected WebView; previously live WebViews remain cached while inactive and are reused on selection.
- Tab actions debounce accidental rapid duplicate taps per profile; an intentional immediate tab action in another profile remains valid. Programmatic popup/new-tab operations are not throttled.
- Preview captions prefer document titles and fall back to a host label. A blank tab uses the native Mila Browse card; an `about:blank` WebView must never replace it with a white screenshot.
- Page thumbnails are captured after WebView visual-state completion. SPA route and title updates request a new visual-state snapshot; capture versions prevent stale callbacks overwriting newer images.
- Default card dimensions are 112dp high × 128dp wide. Height and width remain profile-scoped, persisted, clamped to the supported UI range, and migrated without replacing explicit saved height choices.

### Profiles and tools
- The product limit is exactly **50 total profiles: Personal + 49 additional profiles**. The controller enforces this before creation, the Add control disables at 50, and restore normalization keeps one permanent Personal/default profile, removes duplicate IDs and caps the active list at 50.
- Website behavior preferences (search provider, JavaScript, third-party cookies, popups, images and text zoom) use profile-qualified storage keys.
- Profile-specific toolbar/tab appearance is applied when switching profiles.
- Safe Browsing remains app-wide as a baseline security control.
- Profiles and tab previews share the profile manager surface; profile tools are separated from app-wide settings.
- Secondary profile WebView data is only enabled when the installed provider reports Jetpack WebKit `MULTI_PROFILE`. Unsupported providers must fail closed; never silently reuse Personal cookies/storage.
- Private Mode uses a separate process and requires complete browsing-data deletion support before creating its first WebView.

### Keyboard overlay and webpage input
- Android owns the software keyboard and InputConnection. Mila does not render a custom keyboard, inject keyboard JavaScript, call `showSoftInput()` manually, clear webpage focus on viewport changes, or apply a Compose IME bottom inset to the page.
- The soft-input strategy is selected from the installed WebView provider version before the browser UI is created:
  - **M139+:** the Activity uses `adjustNothing`; the WebView receives native `ime()` insets and adjusts only the visual viewport. The page's CSS layout viewport remains unchanged, so responsive layout and fixed elements do not reflow as though the whole page were made shorter.
  - **Pre-M139 or unknown provider:** the Activity uses `adjustPan`. Android pans the window just enough to keep the focused webpage editor visible, without resizing the WebView or its page layout viewport. This avoids the legacy full-page shrink; using `adjustNothing` alone is insufficient because old WebViews cannot interpret keyboard occlusion and can leave the focused field hidden.
- The manifest defaults to `adjustPan`; the Activity selects `adjustNothing` only for providers with native visual-viewport IME support. The selected WebView and Android window policies are logged and asserted in emulator acceptance.
- Acceptance opens the native IME in both the address editor and a real webpage `contenteditable` field, enters text, captures the page with the keyboard visible, asserts that the layout viewport did not shrink while the field was focused, and checks a five-minute stability window after dismissal. It does not claim a 1–100ms physical keyboard-startup target without device timing evidence.

### Settings, Customizations and toolbar
- General Settings owns app behavior and security controls.
- Settings → Customizations owns configurable visual elements: palette, dynamic color, accent strength, toolbar density/height/radius/gradient/buttons, tab dimensions and preview visibility.
- Preference changes must persist at the correct scope and update the visible Compose/WebView/system-bar appearance without Activity recreation.
- The toolbar is a rounded pill with Home, address/search field, search-engine affordance, tab counter and overflow tools. Its supported dimensions and appearance are profile-customizable.
- Current implementation includes 43 palette presets and 24 distinct gradient presets; accent strength is a real color blend rather than a label-only option.

## Implementation stages

| Stage | Scope | Completion evidence |
|---|---|---|
| 1 | Source/APK audit, dependency and lifecycle inventory | Reproducible Gradle source build; manifest/DEX audit retained |
| 2 | Activity lifecycle, WebView ownership, Back/Forward, per-tab restore | Unit tests plus process-restart Back/Forward emulator test |
| 3 | Start page, duplicate-tab prevention, previews, tab switching/close/restore | Two-column tab grid, branded blank card, title caption and thumbnail-update tests |
| 4 | Profile isolation, profile tools, app-wide settings ownership | API 36 isolation test; API 31 provider capability/fail-closed result |
| 5 | Native IME and webpage editor behavior | Exact address input; contenteditable input; viewport stability after IME dismissal |
| 6 | Customizations, palettes, accent, toolbar and tab dimensions | UI interaction and persisted-value assertions on both API levels |
| 7 | Regression and release audit | Clean source build, lint, JVM tests, both emulator jobs, APK manifest/DEX audit |

## Acceptance-script correction

The tab-preview height and width tests now parse real integer preferences and accept changed profile-scoped values within the respective supported ranges (height 96–208dp, width 112–240dp). The previous height parser searched for a literal escaped digit token and reported a persisted 185dp value as missing; the width test uses the same corrected numeric matcher. The restart test now requires an observed Activity `onStop` marker and a successful `SAVE_STATE … saved=true` write before using `am force-stop`, then confirms the process is gone before relaunch.

## Tab renderer and navigation recovery

Before switching tabs or profiles, Mila now snapshots the outgoing WebView's live URL, title and bounded Back/Forward Bundle. Inactive tab views remain attached to preserve document state, but become `INVISIBLE`; their renderer priority is waived while they are not visible. If Android reclaims an inactive renderer, the tab is silently reconstructed from its last saved navigation state when selected. An active renderer loss still presents an explicit recovery action rather than claiming that unsaved in-page form state can be recovered. Private tabs do not use persistent navigation snapshots.

This is a bounded lifecycle improvement, not a full renderer-memory policy. The browser still needs measured memory profiling and explicit pressure-driven eviction/recovery coverage before release.

## Dual-emulator workflow scope

Automatic PR acceptance runs exactly two OS/API targets: Android 12 / API 31 and Android 16 / API 36. The legacy multi-version workflow is manual-only and uses those same two targets; API 29, 32 and 35 are not part of the acceptance matrix for this directive.

## Remaining architecture debt

`MilaBrowseUi.kt` is now the composition root and the browser feature UI is split by responsibility: `BrowserChromeUi.kt` owns the active browser surface, address toolbar and tab previews; `ProfileToolsUi.kt` owns profile editing, tab overview and tool sheets; `SettingsScreen.kt` owns General and Customizations. Shared Material/setting rows remain small internal UI helpers. `BrowserController.kt` is still a large stateful coordinator (roughly 3,100 lines) and is the largest remaining architectural debt. The next extraction should move durable profile/tab preference storage, permission/download coordination and lifecycle ownership behind testable interfaces, with API 31/API 36 tests after each move. Do not pretend that this controller extraction or a clean ViewModel/repository architecture is complete.

Cold restore remains lazy: only the selected persisted tab creates a WebView at startup. A previously created inactive WebView stays attached during ordinary tab switching to preserve its DOM/form state, but it is now marked `INVISIBLE` and uses `RENDERER_PRIORITY_WAIVED` while not visible. The outgoing tab's current URL/title and bounded WebView history are saved before tab/profile handoff. If Android reclaims an inactive renderer, the saved navigation state is retained and restored on next selection. This is an OS-cooperative reclamation policy, not a strict in-app LRU or guaranteed memory cap; active renderer loss still requires explicit recovery.

## Latest source organization

The browser UI extraction is a structural refactor, not a product-completion claim. It preserves the same `BrowserController` callbacks and shared Compose state while separating composable ownership into feature files. The Gradle/Android build and dual emulator tests are the integration gate for this change; no UI screenshot comparison or device acceptance is inferred from the file split itself.

## Acceptance gates

1. `:app:assembleDebug`, `:app:lintDebug` and `:app:testDebugUnitTest` pass from a clean checkout.
2. API 31 and API 36 each complete the full emulator script against the exact same application source snapshot.
3. Tests verify real state and observable behavior; they do not pass on mere compilation, labels alone or unsupported assumptions such as background JavaScript timers continuing to run.
4. The release APK is decoded and audited for package, manifest, permissions, WebView/IME paths and expected implementation symbols.
5. The PR remains draft until all gates pass and the known limitations below have been resolved or explicitly accepted.

## Known limitations (must not be represented as passing)

- The supplied API 31 emulator currently reports Android System WebView 91.0.4472.114 and `MULTI_PROFILE=false`; named isolated profiles cannot be exercised there without a newer provider. The app must continue to fail closed. API 36 reports WebView 133.0.6943.137 and `MULTI_PROFILE=true`.
- The supplied API 31 WebView 91 and API 36 WebView 133 providers both use Mila's legacy single-resize compatibility path. The M139+ native visual-viewport path is unit-tested by provider-version selection but still needs a device run on WebView M139 or newer.
- No separate toolbar reference screenshot was present in the working files; the toolbar has been checked against the written rounded-pill specification and emulator captures, not pixel-compared to a user-provided reference.
- The PR's latest emulator runs have exposed acceptance-script defects (scrolling in the wrong direction for the toolbar reset action, and a SPA test that typed before the new InputConnection was ready). Those have been corrected in the latest candidate and require a successful rerun.
