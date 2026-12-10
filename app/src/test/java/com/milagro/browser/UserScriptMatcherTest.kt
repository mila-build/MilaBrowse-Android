package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserScriptMatcherTest {
    @Test
    fun matchesExplicitHostAndWildcardScheme() {
        assertTrue(UserScriptMatcher.matches("*://example.com/*", "https://example.com/"))
        assertTrue(UserScriptMatcher.matches("*://example.com/*", "http://example.com/search"))
    }

    @Test
    fun matchesSubdomainsWithoutMatchingLookalikeDomains() {
        assertTrue(UserScriptMatcher.matches("https://*.example.com/app/*", "https://www.example.com/app/home"))
        assertTrue(UserScriptMatcher.matches("https://*.example.com/app/*", "https://example.com/app/home"))
        assertFalse(UserScriptMatcher.matches("https://*.example.com/app/*", "https://notexample.com/app/home"))
    }

    @Test
    fun enforcesSchemeAndPath() {
        assertFalse(UserScriptMatcher.matches("https://example.com/docs/*", "http://example.com/docs/start"))
        assertFalse(UserScriptMatcher.matches("https://example.com/docs/*", "https://example.com/account"))
        assertTrue(UserScriptMatcher.matches("https://example.com/docs/*", "https://example.com/docs/start?from=browser"))
    }

    @Test
    fun onlyAllowsHttpAndHttpsTargets() {
        assertTrue(UserScriptMatcher.matches("<all_urls>", "https://example.com/"))
        assertFalse(UserScriptMatcher.matches("<all_urls>", "file:///sdcard/page.html"))
        assertFalse(UserScriptMatcher.matches("*://example.com/*", "javascript:alert(1)"))
    }

    @Test
    fun rejectsInvalidOrEmptyPatterns() {
        assertFalse(UserScriptMatcher.isValidPattern(""))
        assertFalse(UserScriptMatcher.isValidPattern("file:///*"))
        assertFalse(UserScriptMatcher.isValidPattern("https://"))
        assertFalse(UserScriptMatcher.isValidPattern("https://example.com:99999/*"))
        assertTrue(UserScriptMatcher.isValidPattern("https://example.com/*"))
    }
}
