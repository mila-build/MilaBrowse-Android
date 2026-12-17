package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewImeViewportTest {
    @Test
    fun m139AndNewerProvidersHandleImeInsetsNatively() {
        assertTrue(supportsNativeWebViewImeVisualViewport("139.0.7258.0"))
        assertTrue(supportsNativeWebViewImeVisualViewport("144.0.7559.0"))
    }

    @Test
    fun providersBeforeM139UseTheCompatibilityResizePath() {
        assertFalse(supportsNativeWebViewImeVisualViewport("138.0.7204.0"))
        assertFalse(supportsNativeWebViewImeVisualViewport("120.0.6099.0"))
    }

    @Test
    fun unknownProviderVersionsFailBackSafely() {
        assertFalse(supportsNativeWebViewImeVisualViewport(null))
        assertFalse(supportsNativeWebViewImeVisualViewport("unknown"))
        assertFalse(supportsNativeWebViewImeVisualViewport(""))
    }
}
