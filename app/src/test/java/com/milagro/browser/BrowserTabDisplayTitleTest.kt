package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

// Final acceptance snapshot: stale persisted WebView images never replace the branded blank-tab preview.
class BrowserTabDisplayTitleTest {
    private fun tab(url: String, title: String) = BrowserTab(
        id = "tab",
        profileId = "personal",
        webProfileName = "personal",
        url = url,
        title = title
    )

    @Test
    fun blankTabsNeverRenderPersistedWebViewThumbnails() {
        assertEquals(false, shouldUseStoredTabThumbnail("about:blank", showPreviews = true))
        assertEquals(true, shouldUseStoredTabThumbnail("https://example.com", showPreviews = true))
        assertEquals(false, shouldUseStoredTabThumbnail("https://example.com", showPreviews = false))
    }

    @Test
    fun blankTabUsesMilaNewTabTitle() {
        assertEquals("New tab", tab("about:blank", "New tab").let(::tabDisplayTitle))
    }

    @Test
    fun pageTitleIsPreferredOverUrl() {
        assertEquals(
            "Mila Browse — Private and fast",
            tab("https://www.example.com/article?id=42", "Mila Browse — Private and fast")
                .let(::tabDisplayTitle)
        )
    }

    @Test
    fun missingOrUrlShapedTitleFallsBackToHostname() {
        assertEquals("example.com", tab("https://www.example.com/path", "").let(::tabDisplayTitle))
        assertEquals("example.com", tab("https://www.example.com/path", "https://www.example.com/path").let(::tabDisplayTitle))
    }

    @Test
    fun malformedAddressFallsBackWithoutCrashing() {
        assertEquals("not a valid address", tab("not a valid address", "").let(::tabDisplayTitle))
    }
}
