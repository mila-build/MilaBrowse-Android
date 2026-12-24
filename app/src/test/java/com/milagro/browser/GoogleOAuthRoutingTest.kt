package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleOAuthRoutingTest {
    @Test
    fun googleSearchAndAccountPagesUseTheActiveWebViewProfile() {
        assertTrue(isHttpOrHttpsUrl("https://accounts.google.com/"))
        assertTrue(isHttpOrHttpsUrl("https://accounts.google.com/o/oauth2/v2/auth?client_id=test"))
        assertTrue(isHttpOrHttpsUrl("https://www.google.com/search?q=mila"))
        assertTrue(isHttpOrHttpsUrl("https://google.com/"))
        assertTrue(isHttpOrHttpsUrl("http://accounts.google.com/"))
    }

    @Test
    fun allStandardHttpAndHttpsHostsFollowTheSameNavigationPolicy() {
        assertTrue(isHttpOrHttpsUrl("https://example.com/path"))
        assertTrue(isHttpOrHttpsUrl("http://127.0.0.1:8080/test"))
        assertTrue(isHttpOrHttpsUrl("HTTPS://accounts.google.com/signin"))
    }

    @Test
    fun externalProtocolsAndMalformedUrlsAreNotWebViewPages() {
        assertFalse(isHttpOrHttpsUrl("mailto:help@example.com"))
        assertFalse(isHttpOrHttpsUrl("tel:+123456789"))
        assertFalse(isHttpOrHttpsUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(isHttpOrHttpsUrl("not a URL"))
        assertFalse(isHttpOrHttpsUrl("https:///missing-host"))
    }

    @Test
    fun googleOAuthAccountPagesAreRoutedOutOfEmbeddedWebView() {
        assertTrue(isGoogleOAuthUrl("https://accounts.google.com/"))
        assertTrue(isGoogleOAuthUrl("https://accounts.google.com/o/oauth2/v2/auth?client_id=test"))
        assertTrue(isGoogleOAuthUrl("https://accounts.google.com/signin/v2/identifier"))
        assertTrue(isGoogleOAuthUrl("http://accounts.google.com/ServiceLogin"))
    }

    @Test
    fun normalGooglePagesAndLookalikeHostsStayInMilaWebView() {
        assertFalse(isGoogleOAuthUrl("https://www.google.com/search?q=mila"))
        assertFalse(isGoogleOAuthUrl("https://google.com/"))
        assertFalse(isGoogleOAuthUrl("https://accounts.google.com.attacker.example/"))
        assertFalse(isGoogleOAuthUrl("https://notaccounts.google.com/"))
        assertFalse(isGoogleOAuthUrl("mailto:accounts.google.com"))
    }
}
