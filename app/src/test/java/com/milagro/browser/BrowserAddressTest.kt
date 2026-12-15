package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserAddressTest {
    @Test
    fun preservesExplicitSupportedSchemesAndTrimsOuterWhitespace() {
        assertEquals("http://example.com/page", normalizeBrowserInput("  http://example.com/page  ", "Google"))
        assertEquals("HTTPS://example.com", normalizeBrowserInput("HTTPS://example.com", "Google"))
        assertEquals("about:blank", normalizeBrowserInput("about:blank", "Google"))
        assertEquals("mailto:hello@example.com", normalizeBrowserInput("mailto:hello@example.com", "Google"))
        assertEquals("tel:+2348000000000", normalizeBrowserInput("tel:+2348000000000", "Google"))
    }

    @Test
    fun addsASchemeForDomainsAndDomainPorts() {
        assertEquals("https://www.example.com", normalizeBrowserInput("www.example.com", "Google"))
        assertEquals("https://example.com:8443/path", normalizeBrowserInput("example.com:8443/path", "Google"))
    }

    @Test
    fun keepsLocalhostAndIpv4DestinationsReachableOverHttp() {
        assertEquals("http://localhost", normalizeBrowserInput("localhost", "Google"))
        assertEquals("http://localhost:8080/path", normalizeBrowserInput("localhost:8080/path", "Google"))
        assertEquals("http://127.0.0.1:3000", normalizeBrowserInput("127.0.0.1:3000", "Google"))
        assertEquals("http://192.168.1.1", normalizeBrowserInput("192.168.1.1", "Google"))
    }

    @Test
    fun keepsSingleWordAndMultiWordQueriesOnTheConfiguredSearchEngine() {
        assertEquals(
            "https://www.google.com/search?q=weather+forecast",
            normalizeBrowserInput("  weather forecast  ", "Google")
        )
        assertEquals(
            "https://www.bing.com/search?q=weather",
            normalizeBrowserInput("weather", "Bing")
        )
        assertEquals(
            "https://duckduckgo.com/?q=browser+design",
            normalizeBrowserInput("browser design", "DuckDuckGo")
        )
        assertEquals(
            "https://search.brave.com/search?q=privacy",
            normalizeBrowserInput("privacy", "Brave")
        )
        assertEquals(
            "https://search.yahoo.com/search?p=mila+browser",
            normalizeBrowserInput("mila browser", "Yahoo")
        )
    }

    @Test
    fun blankInputDoesNotBecomeAnAccidentalSearch() {
        assertEquals("", normalizeBrowserInput("  ", "Google"))
    }
}
