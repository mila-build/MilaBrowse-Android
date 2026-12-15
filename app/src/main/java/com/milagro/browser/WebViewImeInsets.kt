package com.milagro.browser

/**
 * Android System WebView M139 introduced native IME insets that resize the
 * page's visual viewport without requiring the app to resize the WebView view.
 *
 * Older Chromium providers have no equivalent visual-viewport behavior. For
 * those providers Mila must resize the native WebView viewport exactly once.
 */
internal enum class WebViewImeInsetsMode {
    /** Legacy providers: the app lays out the WebView above the on-screen keyboard. */
    LEGACY_LAYOUT_RESIZE,

    /** M139+: WebView receives IME insets and resizes its visual viewport itself. */
    NATIVE_VISUAL_VIEWPORT
}

internal const val WEBVIEW_IME_VISUAL_VIEWPORT_MILESTONE = 139

/**
 * Resolve IME behavior from the installed WebView provider milestone.
 *
 * Unknown or unparsable provider versions deliberately use the conservative
 * legacy path rather than assuming native visual-viewport support.
 */
internal fun resolveWebViewImeInsetsMode(versionName: String?): WebViewImeInsetsMode {
    val majorVersion = versionName
        ?.trim()
        ?.substringBefore('.')
        ?.toIntOrNull()
        ?: return WebViewImeInsetsMode.LEGACY_LAYOUT_RESIZE

    return if (majorVersion >= WEBVIEW_IME_VISUAL_VIEWPORT_MILESTONE) {
        WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT
    } else {
        WebViewImeInsetsMode.LEGACY_LAYOUT_RESIZE
    }
}
