package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewMaterializationTest {
    @Test
    fun emptyNewTabsDoNotCreateHiddenRenderers() {
        assertFalse(shouldMaterializeWebViewForTab(false, false, "about:blank"))
    }

    @Test
    fun onlyTheSelectedTabIsAttachedToTheRendererHost() {
        assertTrue(shouldAttachWebViewToHost("active-tab", "active-tab"))
        assertFalse(shouldAttachWebViewToHost("background-tab", "active-tab"))
        assertFalse(shouldAttachWebViewToHost("", "active-tab"))
    }

    @Test
    fun openedPagesCanCreateTheirRendererWhenSelected() {
        assertTrue(shouldMaterializeWebViewForTab(false, false, "https://example.com/"))
        assertTrue(shouldMaterializeWebViewForTab(false, false, "https://work.example/dashboard"))
    }

    @Test
    fun retainedWebViewsCanBeReattachedWhenTheirTabIsSelected() {
        assertTrue(shouldMaterializeWebViewForTab(true, false, "https://example.com/"))
    }

    @Test
    fun popupMaterializesEvenWhenBlankAndBackgrounded() {
        assertTrue(shouldMaterializeWebViewForTab(false, true, "about:blank"))
    }

    @Test
    fun commonTrackerBlockingIsEnabledByDefault() {
        assertTrue(DEFAULT_TRACKER_BLOCKING_ENABLED)
    }

    @Test
    fun trackerHostMatchingBlocksExactDomainsAndSubdomainsOnly() {
        assertTrue(isKnownTrackerHost("google-analytics.com"))
        assertTrue(isKnownTrackerHost("www.google-analytics.com"))
        assertTrue(isKnownTrackerHost("pagead.googlesyndication.com"))
        assertTrue(isKnownTrackerHost("analytics.tiktok.com"))
        assertFalse(isKnownTrackerHost("notgoogle-analytics.com"))
        assertFalse(isKnownTrackerHost("google-analytics.com.attacker.example"))
        assertFalse(isKnownTrackerHost("cdn.example.com"))
        assertFalse(isKnownTrackerHost(null))
    }
}
