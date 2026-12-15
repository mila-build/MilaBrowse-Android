package com.milagro.browser

/**
 * Starting in WebView M139, the provider consumes native IME insets by shrinking
 * only the page's visual viewport while keeping its layout viewport unchanged.
 *
 * Older providers cannot communicate the keyboard occlusion to page content.
 * Keep their WebView bounds full-size and let the IME overlay the page instead
 * of resizing the AndroidView and changing the page's layout viewport.
 */
internal enum class WebViewImeInsetsMode {
    /** Legacy providers: the IME overlays the page; do not shrink the WebView view. */
    LEGACY_OVERLAY,

    /** M139+: WebView resizes only its visual viewport from native IME insets. */
    NATIVE_VISUAL_VIEWPORT
}

internal const val WEBVIEW_IME_VISUAL_VIEWPORT_MILESTONE = 139

/**
 * Resolve IME behavior from the installed WebView provider milestone.
 *
 * Unknown or unparsable provider versions deliberately choose the non-resizing
 * overlay path. Assuming native viewport-inset support would recreate the
 * content jump on an older WebView.
 */
internal fun resolveWebViewImeInsetsMode(versionName: String?): WebViewImeInsetsMode {
    val majorVersion = versionName
        ?.trim()
        ?.substringBefore('.')
        ?.toIntOrNull()
        ?: return WebViewImeInsetsMode.LEGACY_OVERLAY

    return if (majorVersion >= WEBVIEW_IME_VISUAL_VIEWPORT_MILESTONE) {
        WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT
    } else {
        WebViewImeInsetsMode.LEGACY_OVERLAY
    }
}
