package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewMaterializationTest {
    @Test
    fun selectedBlankStartPageDoesNotCreateAHiddenRenderer() {
        assertFalse(shouldMaterializeWebViewForTab(true, false, false, "about:blank"))
    }

    @Test
    fun unopenedBackgroundPageWaitsUntilSelected() {
        assertFalse(shouldMaterializeWebViewForTab(false, false, false, "https://example.com/"))
    }

    @Test
    fun selectedNavigablePageCreatesItsWebView() {
        assertTrue(shouldMaterializeWebViewForTab(true, false, false, "https://example.com/"))
    }

    @Test
    fun popupMaterializesEvenWhenBlankAndBackgrounded() {
        assertTrue(shouldMaterializeWebViewForTab(false, false, true, "about:blank"))
    }

    @Test
    fun existingBackgroundWebViewStaysAliveAcrossTabSwitches() {
        assertTrue(shouldMaterializeWebViewForTab(false, true, false, "https://example.com/"))
    }
}
