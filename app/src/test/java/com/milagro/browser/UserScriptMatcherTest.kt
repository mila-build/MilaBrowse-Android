package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserScriptMatcherTest {
    @Test
    fun matchesExactHostAndAnyPath() {
        assertTrue(UserScriptMatcher.matches("*://example.com/*", "https://example.com/"))
        assertTrue(UserScriptMatcher.matches("*://example.com/*", "http://example.com/articles?id=2"))
        assertFalse(UserScriptMatcher.matches("*://example.com/*", "https://other.example.com/"))
    }

    @Test
    fun supportsWildcardSubdomainsAndRootHost() {
        assertTrue(UserScriptMatcher.matches("*://*.example.com/*", "https://example.com/"))
        assertTrue(UserScriptMatcher.matches("*://*.example.com/*", "https://news.example.com/story"))
        assertFalse(UserScriptMatcher.matches("*://*.example.com/*", "https://example.org/"))
    }

    @Test
    fun checksSchemeAndPathRatherThanOnlyHostname() {
        assertTrue(UserScriptMatcher.matches("https://example.com/private/*", "https://example.com/private/settings"))
        assertFalse(UserScriptMatcher.matches("https://example.com/private/*", "https://example.com/public/settings"))
        assertFalse(UserScriptMatcher.matches("https://example.com/*", "http://example.com/private/settings"))
    }

    @Test
    fun allUrlsNeverMatchesNonWebSchemes() {
        assertTrue(UserScriptMatcher.matches("<all_urls>", "https://example.com/"))
        assertFalse(UserScriptMatcher.matches("<all_urls>", "file:///sdcard/page.html"))
        assertFalse(UserScriptMatcher.matches("*://*/*", "javascript:alert(1)"))
    }

    @Test
    fun respectsExplicitPortAndQueryWildcard() {
        assertTrue(UserScriptMatcher.matches("https://example.com:8443/search?q=*", "https://example.com:8443/search?q=mila"))
        assertFalse(UserScriptMatcher.matches("https://example.com:8443/search?q=*", "https://example.com/search?q=mila"))
    }
}
