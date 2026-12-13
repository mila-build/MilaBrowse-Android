# Mila Browse v0.46.0 APK forensic review

Date: 2026-12-13

## Artifact identity and coverage

- Package: `com.milagro.browser`
- Version: `0.46.0`, versionCode `48`
- APK SHA-256: `a38beabc246831192f3cccef74854362e9ebf31533939ca67e1a6d75b35751c4`
- APK ZIP integrity: passed.
- All three DEX files extracted: `classes.dex`, `classes2.dex`, `classes3.dex`.
- Apktool 3.0.3 decoded the manifest, resources and smali successfully: 17,466 smali files.
- JADX 1.5.7 reconstructed 19,252 Java-like files from 17,263 classes.
- JADX exit code: `3` (241 class reconstruction errors). This is a non-clean decompiler result, not an APK integrity failure. The application package itself was reconstructed into 42 Java files, including the complete principal class surfaces for `BrowserController`, `MilaBrowseUiKt`, `BrowserModelsKt`, `BrowserActivity` and `PrivateBrowserActivity`. The original bytecode remains available in the decoded smali tree. Treat generated Compose/lambda output as reconstructed code, not original Kotlin.

## Confirmed package-level findings

### Keyboard / viewport

- No `visualViewport`, `innerHeight`, `setTimeout` or `setInterval` keyboard shim exists in the decompiled Mila application package.
- No app-owned two-to-five-minute delayed keyboard callback exists.
- The only two `postDelayed` calls in the app package are bounded private-session safety timeouts: 15 seconds for private startup and 8 seconds for private exit cleanup.
- The old Compose root applied `WindowInsets.safeDrawing` and an additional `imePadding()` modifier around the browser host. AndroidX defines `safeDrawing` as including the IME. The WebView also received the platform inset stream unchanged.
- The old release therefore had a split inset boundary: the native Compose parent resized the WebView container, but the WebView was not told that those inset dimensions had already been handled. This is the ownership gap fixed in v0.47.0 source: one root resize is retained for old WebView providers, and the common WebView factory zeros the already-handled IME/system-bar/cutout inset dimensions before dispatching them to Chromium.
- This strategy is cross-version: previous API 29/API 35 test devices used WebView M74/M124, both predating M139's IME visual-viewport handling. Removing the native root resize outright would regress those old providers.

### JavaScript / user scripts

- The sole application call to `WebView.evaluateJavascript()` is the user-script runner.
- It requires the user's script to be enabled, match the active profile and page pattern, and (in private browsing) be explicitly allowed in private mode.
- Google account authentication hosts are excluded from that user-script execution path.
- This means the release does not secretly inject a page keyboard handler. A user-enabled custom script can still alter a page by design; imported scripts are initially disabled and require explicit editing/enabling.

### Engine, navigation and renderer lifetime

- The app engine in this APK is Android System WebView/Chromium, not GeckoView or a custom browser engine.
- `BrowserController` owns tabs, profiles, WebView instances, navigation callbacks, persistence, permissions, downloads, history and script routing.
- Each tab keeps its own WebView instance in a shared map and the Compose UI binds those instances into one persistent host. Selecting a tab should rebind visibility/focus rather than call `loadUrl()`.
- `onPageFinished()` updates URL/title/loading/history/script state and uses `postVisualStateCallback()` before taking page previews; that is distinct from the IME lifecycle.
- `onRenderProcessGone()` removes the dead WebView and marks the tab for reload instead of leaving the dead renderer attached.

### Profiles / storage isolation

- Profile selection uses AndroidX WebKit `MULTI_PROFILE` capability checks.
- `WebViewCompat.setProfile()` is invoked before other WebView configuration/operations when the feature exists.
- Cookie settings use the `CookieManager` belonging to the selected WebView profile; code falls back to the default manager only for Personal/default storage.
- Unsupported named profiles fail closed rather than silently opening on the Personal cookie jar.
- Private browsing uses the separate Android process `:private` and a separate WebView data-directory suffix. Its startup and exit paths require the comprehensive browsing-data deletion API and fail closed when unavailable.

### Pop-ups / native UI

- Popup creation is handled by the common `WebChromeClient.onCreateWindow()` callback.
- A popup is represented as a normal `BrowserTab`, retains the opener's profile and is constructed through the same WebView factory and shared host.
- The WebView transport is fulfilled after the popup view attaches to the shared host; `onCloseWindow()` routes cleanup through the normal tab close path.
- The Compose UI has one shared `ModalBottomSheet` host and `SharedSheetContent` dispatcher for profiles, tools, permissions, site info, tab close, find and setting-choice sheets. Destructive profile deletion has a separate confirmation `AlertDialog`; that is a deliberate confirmation primitive, not another browser menu implementation.

## Architecture quality assessment

The code has shared runtime paths, but it is not yet a cleanly modular architecture. Two files concentrate too much responsibility: `BrowserController.kt` (about 2,020 source lines) and `MilaBrowseUi.kt` (about 1,774 source lines). A safe later extraction would separate:
1. tab/session lifecycle and navigation,
2. WebView construction/configuration and renderer recovery,
3. profile storage/cookie ownership,
4. popup and permission routing,
5. history/bookmarks/download/user-script services,
6. a common design-token/component layer and shared overlay host.

That modularization should follow the v0.47 regression tests, one service at a time. A wholesale rewrite while fixing a live keyboard bug would risk regressing the already-connected page, profile, popup and navigation paths.

## Evidence

The CI artifact `MilaBrowse-v0.46.0-apk-decompilation-audit` contains the verified APK inventory, Apktool output, all three extracted DEX files, the full JADX reconstructed source tree, JADX log, symbol-search report and forensic summary. The APK's original DEX and smali are retained alongside JADX output because decompilation is not a lossless source recovery.
