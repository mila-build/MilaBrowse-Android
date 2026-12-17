# Mila Browse architecture and WebView keyboard audit

Date: 2026-12-13  
Audited source state: PR 17 working tree (shared WebView engine and architecture cleanup)  
Packaged APK examined: `v0.46.0`, package `com.milagro.browser`

## 1. Verified keyboard ownership defect

The browser root applied `WindowInsets.safeDrawing` around the entire browser composition, including the persistent AndroidView/FrameLayout that hosts every live WebView. AndroidX defines `safeDrawing` as the union of system bars, display cutout and IME insets. That means the root layout was being shortened by the keyboard even when the focused editor belonged to a website.

WebView M139 added native `ime()` handling that resizes the **visual viewport** while leaving the layout viewport static. The current browser root was still applying the same IME inset as Compose padding, physically shortening the shared WebView host and making the page reflow. The revised source now checks the installed provider version through `WebView.getCurrentWebViewPackage()`: while the Browser screen is active on M139+, the root keeps only system-bar padding and allows the IME inset to reach WebView, so Chromium owns the page's visual-viewport adjustment while the native page layout remains full-height. The native Settings/Customizations/editor destinations continue to receive root IME padding so their form controls remain accessible. Providers older than M139 retain a single root IME-padding fallback because they cannot provide this behavior themselves. The Activity retains `adjustResize` to deliver platform insets. No page JavaScript, synthetic viewport shim, keyboard timer or second keyboard controller is introduced. This is aligned with Android's current WebView inset guidance, which warns against handling the same IME inset both natively and inside WebView.

## 2. What the APK actually contained

The exact old APK was `0.46.0`, package `com.milagro.browser`, SHA-256 `a38beabc246831192f3cccef74854362e9ebf31533939ca67e1a6d75b35751c4`.

- Apktool decoded the signed APK and the manifest/resources/smali. The binary contained three DEX files, reconstructed as 17,466 smali files.
- JADX produced 19,252 Java-like source reconstructions, including 42 files in the Mila app package. The app-package output was extracted and inspected alongside `AndroidManifest.xml`.
- The decompiled `MilaBrowseUiKt.java` root built its modifier as `imePadding(windowInsetsPadding(fillMaxSize, safeDrawing))`. Compose Foundation in that APK defined `safeDrawing` as the union of `systemBars`, `ime` and `displayCutout`. This establishes the duplicate IME owner directly from the shipped binary; it was not inferred from the recent complaint.
- The app-package search found no references to `visualViewport` or `innerHeight` and no page-level keyboard injection. The `evaluateJavascript()` call in `BrowserController` is the explicit user-script feature, not an IME patch.
- The inspected WebView class used one `WebViewClient` and one `WebChromeClient` per factory-created view. It has `postVisualStateCallback`, `onCreateWindow`, `onCloseWindow` and `setSupportMultipleWindows(true)` paths. Popup requests already entered the tab model through the same factory.
- The decompiled manifest confirms the `PrivateBrowserActivity` was already isolated into process `:private` and both activities used `adjustResize`.
- The decompiled search showed delayed handlers only for bounded private-session cleanup deadlines (8 seconds in the controller and 15 seconds in private startup). No delayed keyboard resize timer was present.

JADX completed with errors (exit code 3; 241 reported errors), so reconstructed Java is treated as a call-path aid. Kotlin metadata, bytecode/smali and the maintained Kotlin source are used to resolve ambiguous reconstructed expressions.
## 3. Engine, navigation and page lifetime

- `BrowserController` owns tab records, profile records, the WebView map, navigation requests, permissions, downloads, persistence and script dispatch. Personal and named profiles use one Android `DownloadManager` queue; Private Mode uses a separate in-memory queue and private-cache files that are deleted on session exit or next private startup.
- Each active/persisted tab maps to a long-lived WebView instance. `bindWebViewHost()` reuses existing WebViews and changes visibility/focus; it should not create a new document on tab selection.
- Initial URL delivery is separated from WebView construction and occurs through `onWebViewAttached()` and `loadUrlWhenAttached()`.
- `onPageFinished()` records metadata, dispatches only user-enabled/user-authored scripts for matching sites and requests Chromium visual-state completion for previews.
- Built-in code search at this source baseline found no page-level keyboard/visualViewport JavaScript injection. The only `evaluateJavascript()` path is the user-script manager. Delayed Handler callbacks in the controller/activity are bounded private-session cleanup timeouts, not keyboard timers.

## 4. Profiles, storage and private browsing

- Personal uses the default WebView store.
- Private browsing download records and files are session-only: they are fetched using the private process's WebView cookie jar, stored under `cache/mila-private-downloads`, never enqueued in the Personal `DownloadManager` queue, and cleared on private exit/startup.
- Secondary profiles are allowed only when the installed WebView advertises `MULTI_PROFILE`; Mila does not silently fall back to shared cookies/storage.
- Private browsing runs in the separate `:private` process and requires comprehensive WebView data deletion support before starting.
- Capability-dependent features are disabled/fail-closed when the installed WebView provider does not support the required AndroidX WebKit API.

## 5. Pop-ups and navigation targets

- Every popup tab uses the same `BrowserTab` model, `obtainWebView()` factory, profile store selection, persistent WebView host and tab-switch lifecycle as ordinary tabs.
- `WebChromeClient.onCreateWindow()` routes new windows into a tab in the opener's profile. User-gesture links can open a tab while unsolicited script-created popups remain governed by the pop-up setting.
- `onCloseWindow()` closes the mapped popup tab through the normal tab cleanup path.

## 6. UI and layout system

- Compose owns the browser shell, address toolbar, native New Tab page, profile sheet and settings/tool surfaces.
- One stable AndroidView/FrameLayout hosts all current WebViews, avoiding a separate WebView host for popup tabs.
- Profiles, Profile Tools, site info, permissions, find, close-tab confirmation and choice sheets use one `ModalBottomSheet` host and one `SharedSheetContent` dispatcher.
- Back is owned by `BrowserController.handleBack()` for sheet and screen transitions. Address editing keeps one narrowly scoped local handler only to dismiss its active keyboard/editor; duplicate Profile Tools and Profile Editor handlers were removed.
- Dismissing the Tools grid returns to Profiles, matching the central Back action. Dismissing Profiles closes the overlay. The emulator acceptance script opens Tools, swipes it down, verifies Profiles remains visible, and reopens Tools.
- Activity window configuration owns edge-to-edge and `adjustResize`. The root always handles system bars; it applies an IME resize only for WebView providers older than M139. M139+ providers receive the native IME inset and adjust only their visual viewport, not the app's root/layout viewport.
- The shared policy applies to normal and popup tabs because they all use the same WebView factory and browser host. Avoid adding a second Compose IME resize, page JavaScript viewport shim or keyboard timer on top of Chromium's native handling.

## 7. Settings ownership and customization

- Settings contains search-provider selection, privacy/security, website behavior and About information.
- Customizations contains appearance, dynamic palettes, accent strength, toolbar controls and browser-layout preferences.
- The shared tools sheet routes to each destination independently; Profiles remain in the Profiles bottom sheet rather than a Settings category.
- Current-page bookmarking is exposed from the same tools sheet and writes to the active non-private profile's bookmark store.

## 8. Scope and remaining architecture debt

The audit did not replace functioning tabs, profile stores, permission flows or popup routing. The codebase still has large coordinator/UI files (`BrowserController.kt` and `MilaBrowseUi.kt`). A later modularization should extract cohesive services (tab/session lifecycle, profile storage, navigation/popup routing, site permission, download handling, persisted state and shared overlay UI) behind stable interfaces, with regression coverage before moving each responsibility. Splitting those files wholesale in the same fix would introduce broad lifecycle risk without being necessary to remove the keyboard-resize conflict.

## 9. APK decompilation evidence

The v0.46.0 signed release APK is checked by SHA-256 before analysis. CI uses Apktool to decode its manifest/resources/smali and JADX to reconstruct Java-like source from every DEX file, then searches for IME, viewport, delayed callbacks, JavaScript injection, WebView and popup hooks. A second CI job independently assembles the PR's v0.47.0 unsigned release candidate, validates package/version and ZIP integrity, then decodes its manifest/resources/all DEX files and uploads the complete smali/JADX evidence with a candidate-specific symbol report. Decompiled Java is not original Kotlin source; conclusions are checked against the maintained Gradle/Kotlin source tree.

## 10. Regression acceptance

The Android emulator test opens a real in-page contenteditable composer, verifies it remains visible while the Android keyboard is open, types into it, dismisses the IME, verifies the viewport returns to its original size, then keeps the same page foregrounded for five minutes. On M139+ providers the test explicitly confirms that the layout viewport remains full-height while the visual viewport shrinks to expose content above the IME. On earlier providers it verifies the single-resize compatibility path. A later viewport jump or failure to reach the five-minute stable marker fails the test. The suite also verifies live tab documents remain alive while inactive, two-column profile tabs, separate Settings/Customizations, palette and toolbar preference persistence including full reset, bookmarking, user scripts, popup-to-tab routing, and the Profiles → Tools → swipe-dismiss → Profiles transition.
