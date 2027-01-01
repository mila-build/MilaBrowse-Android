package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class MilaErrorPageTest {
    @Test
    fun errorDescriptionIsNormalizedToANetErrorCode() {
        assertEquals(
            "net::ERR_INTERNET_DISCONNECTED",
            milaWebViewErrorCodeName("Couldn't load this page: net::ERR_INTERNET_DISCONNECTED", null)
        )
        assertEquals(
            "net::ERR_NAME_NOT_RESOLVED",
            milaWebViewErrorCodeName(null, android.webkit.WebViewClient.ERROR_HOST_LOOKUP)
        )
    }

    @Test
    fun offlineErrorPageHasFriendlyCopyAndTheRealCode() {
        val copy = milaErrorPageCopy("net::ERR_INTERNET_DISCONNECTED")
        assertEquals("Webpage not available", copy.title)
        assertEquals("Check your connection and try again.", copy.message)
        assertEquals("net::ERR_INTERNET_DISCONNECTED", copy.code)
    }

    @Test
    fun unknownErrorFallsBackToALegacyCopy() {
        val copy = milaErrorPageCopy("Page couldn't load")
        assertEquals("Webpage not available", copy.title)
        assertEquals("This page couldn't be loaded.", copy.message)
        assertEquals("net::ERR_UNKNOWN", copy.code)
    }
}
