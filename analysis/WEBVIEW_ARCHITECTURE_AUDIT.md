# Mila Browse architecture and WebView keyboard audit

Date: 2026-12-13  
Audited source baseline: `5e3648e1f9690abb1bb0836f4e36baf349e722ea`  
Packaged APK examined: `v0.46.0`, package `com.milagro.browser`

## 1. Verified keyboard ownership defect

The browser root applied `WindowInsets.safeDrawing` around the entire browser composition, including the persistent AndroidView/FrameLayout that hosts every live WebView. AndroidX defines `safeDrawing` as the union of system bars, display cutout and IME insets. That means the root layout was being shortened by the keyboard even when the focused editor belonged to a website.

WebView providers from M139 onward can also resize the page visual viewport from IME insets. Applying the same inset in the Compose root and letting the WebView independently apply it creates competing resize ownership. The compatibility-safe fix keeps one native `safeDrawing` resize at the shared browser root (so older providers still receive a physically shortened WebView) and removes the redundant nested `imePadding()`. In `obtainWebView()`, each WebView receives a copied `WindowInsetsCompat` with the IME, system-bar and display-cutout dimensions zeroed because the native parent already handled those dimensions. This follows Android's documented zeroing approach: old providers use the resized view bounds, while newer providers cannot apply the same IME offset again. The Activity retains `adjustResize`; no page script, JavaScript viewport shim, resize timer or keyboard polling loop is added.

## 2. Engine, navigation and page lifetime

- `BrowserController` owns tab records, profile records, the WebView map, navigation requests, permissions, downloads, persistence and script dispatch. Personal and named profiles use one Android `DownloadManager` queue; Private Mode uses a separate in-memory queue and private-cache files that are deleted on session exit or next private startup.
- Each active/persisted tab maps to a long-lived WebView instance. `bindWebViewHost()` reuses existing WebViews and changes visibility/focus; it should not create a new document on tab selection.
- Initial URL delivery is separated from WebView construction and occurs through `onWebViewAttached()` and `loadUrlWhenAttached()`.
- `onPageFinished()` records metadata, dispatches only user-enabled/user-authored scripts for matching sites and requests Chromium visual-state completion for previews.
- Built-in code search at this source baseline found no page-level keyboard/visualViewport JavaScript injection. The only `evaluateJavascript()` path is the user-script manager. Delayed Handler callbacks in the controller/activity are bounded private-session cleanup timeouts, not keyboard timers.

## 3. Profiles, storage and private browsing

- Personal uses the default WebView store.
- Private browsing download records and files are session-only: they are fetched using the private process's WebView cookie jar, stored under `cache/mila-private-downloads`, never enqueued in the Personal `DownloadManager` queue, and cleared on private exit/startup.
- Secondary profiles are allowed only when the installed WebView advertises `MULTI_PROFILE`; Mila does not silently fall back to shared cookies/storage.
- Private browsing runs in the separate `:private` process and requires comprehensive WebView data deletion support before starting.
- Capability-dependent features are disabled/fail-closed when the installed WebView provider does not support the required AndroidX WebKit API.

## 4. Pop-ups and navigation targets

- Every popup tab uses the same `BrowserTab` model, `obtainWebView()` factory, profile store selection, persistent WebView host and tab-switch lifecycle as ordinary tabs.
- `WebChromeClient.onCreateWindow()` routes new windows into a tab in the opener's profile. User-gesture links can open a tab while unsolicited script-created popups remain governed by the pop-up setting.
- `onCloseWindow()` closes the mapped popup tab through the normal tab cleanup path.

## 5. UI and layout system

- Compose owns the browser shell, address toolbar, native New Tab page, profile sheet and settings/tool surfaces.
- One stable AndroidView/FrameLayout hosts all current WebViews, avoiding a separate WebView host for popup tabs.
- Activity window configuration owns edge-to-edge and `adjustResize`; the Compose root owns one native safe-area/IME resize; `obtainWebView()` removes those already-handled insets before they reach each Chromium surface.
- The identified defect was allowing the IME to be applied both to the Compose host and independently by WebView. The new inset boundary makes the parent the single owner and applies the same listener to normal tabs and popup tabs through the common WebView factory.

## 6. Settings ownership and customization

- Settings contains search-provider selection, privacy/security, website behavior and About information.
- Customizations contains appearance, dynamic palettes, accent strength, toolbar controls and browser-layout preferences.
- The shared tools sheet routes to each destination independently; Profiles remain in the Profiles bottom sheet rather than a Settings category.
- Current-page bookmarking is exposed from the same tools sheet and writes to the active non-private profile's bookmark store.

## 7. Scope and remaining architecture debt

The audit did not replace functioning tabs, profile stores, permission flows or popup routing. The codebase still has large coordinator/UI files (`BrowserController.kt` and `MilaBrowseUi.kt`). A later modularization should extract cohesive services (tab/session lifecycle, profile storage, navigation/popup routing, site permission, download handling, persisted state and shared overlay UI) behind stable interfaces, with regression coverage before moving each responsibility. Splitting those files wholesale in the same fix would introduce broad lifecycle risk without being necessary to remove the keyboard-resize conflict.

## 8. APK decompilation evidence

The v0.46.0 release APK is checked by SHA-256 before analysis. The accompanying CI forensic workflow uses Apktool to decode the manifest/resources/smali and JADX to reconstruct Java-like source from every DEX file, then searches for IME, viewport, delayed callbacks, JavaScript injection, WebView and popup hooks. Decompiled Java is not original Kotlin source; conclusions are checked against the maintained Gradle/Kotlin source tree.

## 9. Regression acceptance

The Android emulator test opens a real in-page contenteditable composer, verifies it is visible while the Android keyboard is open, types into it, dismisses the IME, verifies the viewport returns to its original size, then keeps the same page foregrounded for five minutes. A later viewport jump or failure to reach the five-minute stable marker fails the test. The same test suite continues checking page rendering, tabs, profiles, user scripts, pop-ups and navigation on API 29 and API 35.
