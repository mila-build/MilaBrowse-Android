package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserViewportInsetsTest {
    @Test
    fun legacyWebViewProvidersUseTheNativeImeFallback() {
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport("74.0.3729.185"))
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport("124.0.6367.219"))
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport(null))
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport(""))
    }

    @Test
    fun m139AndNewerWebViewProvidersOwnThePageImeViewport() {
        assertTrue(BrowserViewportInsets.supportsNativeImeViewport("139.0.7258.12"))
        assertTrue(BrowserViewportInsets.supportsNativeImeViewport("144.0.7559.20"))
        assertTrue(BrowserViewportInsets.supportsNativeImeViewport("200.1.2.3"))
    }

    @Test
    fun malformedProviderVersionsFailSafelyToTheNativeFallback() {
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport("M139"))
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport("beta"))
        assertFalse(BrowserViewportInsets.supportsNativeImeViewport("139"))
    }
}
