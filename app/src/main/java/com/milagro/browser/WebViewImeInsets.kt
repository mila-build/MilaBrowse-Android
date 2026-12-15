package com.milagro.browser

/**
 * Starting in WebView M139, the provider consumes native IME insets by shrinking
 * only the page's visual viewport while keeping its layout viewport unchanged.
 *
 * Older providers cannot communicate keyboard occlusion to page content. Android
 * must pan the window (without resizing the WebView/layout viewport) to keep the
 * focused HTML editor visible above the floating keyboard.
 */
internal enum class WebViewImeInsetsMode {
    /** Legacy providers: use native IME occlusion to scroll focused page content; never resize. */
    LEGACY_IME_FOCUS_SCROLL,

    /** M139+: WebView consumes IME insets and adjusts its visual viewport only. */
    NATIVE_VISUAL_VIEWPORT
}

internal const val WEBVIEW_IME_VISUAL_VIEWPORT_MILESTONE = 139

/**
 * Select the installed provider's viewport capability. Unknown versions use
 * native focused-control scrolling rather than resize or an unhelpful no-adjustment fallback.
 */
internal fun resolveWebViewImeInsetsMode(versionName: String?): WebViewImeInsetsMode {
    val majorVersion = versionName
        ?.trim()
        ?.substringBefore('.')
        ?.toIntOrNull()
        ?: return WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL

    return if (majorVersion >= WEBVIEW_IME_VISUAL_VIEWPORT_MILESTONE) {
        WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT
    } else {
        WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL
    }
}
