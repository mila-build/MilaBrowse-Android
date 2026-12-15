package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class WebViewImeInsetsTest {
    @Test
    fun providersBeforeM139UseNativeFocusScrollRatherThanPageResize() {
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode("91.0.4472.114")
        )
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode("133.0.6943.137")
        )
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode("138.0.7204.0")
        )
    }

    @Test
    fun m139AndNewerUseWebViewsNativeVisualViewportWithoutLayoutResize() {
        assertEquals(
            WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT,
            resolveWebViewImeInsetsMode("139.0.7258.0")
        )
        assertEquals(
            WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT,
            resolveWebViewImeInsetsMode("144.0.7559.0")
        )
        assertEquals(
            WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT,
            resolveWebViewImeInsetsMode("150.0.0.0")
        )
    }

    @Test
    fun unknownProviderVersionsUseNativeFocusScrollToKeepFocusedInputsReachable() {
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode(null)
        )
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode("")
        )
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode("unknown")
        )
        assertEquals(
            WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL,
            resolveWebViewImeInsetsMode("WebView/140.0")
        )
    }
}
