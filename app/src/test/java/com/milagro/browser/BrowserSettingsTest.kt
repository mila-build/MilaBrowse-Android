package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserSettingsTest {
    @Test
    fun pageTextSizeIsClampedToSupportedBounds() {
        assertEquals(80, normalizePageTextSize(10))
        assertEquals(80, normalizePageTextSize(80))
        assertEquals(100, normalizePageTextSize(100))
        assertEquals(150, normalizePageTextSize(150))
        assertEquals(150, normalizePageTextSize(240))
    }

    @Test
    fun tabReattachmentRestoresOnlyWhenThereIsNoLiveDocument() {
        assertEquals(true, shouldRestoreSavedTabUrl("https://example.com", null))
        assertEquals(true, shouldRestoreSavedTabUrl("https://example.com", "about:blank"))
        assertEquals(false, shouldRestoreSavedTabUrl("https://example.com", "https://example.com"))
        assertEquals(false, shouldRestoreSavedTabUrl("https://example.com", "https://example.org/redirected"))
        assertEquals(false, shouldRestoreSavedTabUrl("about:blank", null))
        assertEquals(false, shouldRestoreSavedTabUrl(null, null))
    }
}