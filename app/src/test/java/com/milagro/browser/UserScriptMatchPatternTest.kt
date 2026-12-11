package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserScriptMatchPatternTest {
    @Test
    fun wildcardHostMatchesRootAndSubdomains() {
        assertTrue(matchesUserScriptPattern("*://*.example.com/*", "https://example.com/login"))
        assertTrue(matchesUserScriptPattern("*://*.example.com/*", "http://id.example.com/oauth/authorize"))
        assertFalse(matchesUserScriptPattern("*://*.example.com/*", "https://example.com.evil.test/login"))
    }

    @Test
    fun pathWildcardsAreAppliedToTheActualPath() {
        assertTrue(matchesUserScriptPattern("https://example.com/account/*", "https://example.com/account/profile"))
        assertFalse(matchesUserScriptPattern("https://example.com/account/*", "https://example.com/settings"))
        assertFalse(matchesUserScriptPattern("https://example.com/account", "https://example.com/account/settings"))
    }

    @Test
    fun schemesAreRespected() {
        assertTrue(matchesUserScriptPattern("https://example.com/*", "https://example.com/"))
        assertFalse(matchesUserScriptPattern("https://example.com/*", "http://example.com/"))
        assertTrue(matchesUserScriptPattern("*://example.com/*", "http://example.com/"))
    }

    @Test
    fun allUrlsStillExcludeNonWebSchemes() {
        assertTrue(matchesUserScriptPattern("<all_urls>", "https://example.org/"))
        assertFalse(matchesUserScriptPattern("<all_urls>", "file:///sdcard/private.html"))
        assertFalse(matchesUserScriptPattern("*://*/*", "about:blank"))
    }

    @Test
    fun malformedPatternsAndUrlsFailClosed() {
        assertFalse(matchesUserScriptPattern("", "https://example.com/"))
        assertFalse(matchesUserScriptPattern("://broken", "https://example.com/"))
        assertFalse(matchesUserScriptPattern("*://example.com/*", "not a URL"))
    }
}
