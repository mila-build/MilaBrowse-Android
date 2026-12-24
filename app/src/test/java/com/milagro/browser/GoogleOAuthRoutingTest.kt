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

    @Test
    fun iframeSignInOpensTheOriginatingWebsiteInTheSupportedBrowser() {
        assertTrue(
            googleOAuthExternalBrowserTarget(
                "https://accounts.google.com/gsi/iframe/select",
                "https://example.com/login"
            ) == "https://example.com/login"
        )
        assertTrue(
            googleOAuthExternalBrowserTarget(
                "https://accounts.google.com/o/oauth2/v2/auth",
                "https://shop.example.com/account"
            ) == "https://shop.example.com/account"
        )
    }

    @Test
    fun directGoogleAccountNavigationOpensTheAccountUrl() {
        assertTrue(
            googleOAuthExternalBrowserTarget(
                "https://accounts.google.com/signin",
                "https://accounts.google.com/signin"
            ) == "https://accounts.google.com/signin"
        )
        assertTrue(
            googleOAuthExternalBrowserTarget(
                "https://accounts.google.com/signin",
                "about:blank"
            ) == "https://accounts.google.com/signin"
        )
        assertFalse(
            googleOAuthExternalBrowserTarget(
                "https://www.google.com/search?q=mila",
                "https://example.com/"
            ) != null
        )
    }

    @Test
    fun googleAccountRequestsDoNotReceiveDoNotTrackOverrides() {
        assertTrue(doNotTrackRequestHeaders(enabled = true).containsKey("DNT"))
        assertTrue(doNotTrackRequestHeaders(enabled = true, rawUrl = "https://example.com/").containsKey("DNT"))
        assertTrue(doNotTrackRequestHeaders(enabled = true, rawUrl = "https://accounts.google.com/signin").isEmpty())
        assertTrue(doNotTrackRequestHeaders(enabled = false, rawUrl = "https://example.com/").isEmpty())
    }

    @Test
    fun googleIdentityResourcesBypassOnlyTheRelevantAdFilterRules() {
        assertTrue(shouldBypassGoogleOAuthResourceBlocking(
            "https://accounts.google.com/gsi/iframe/select",
            "https://example.com/login"
        ))
        assertTrue(shouldBypassGoogleOAuthResourceBlocking(
            "https://www.gstatic.com/identity/gsi/client",
            "https://example.com/login"
        ))
        assertTrue(shouldBypassGoogleOAuthResourceBlocking(
            "https://oauth2.googleapis.com/token",
            "https://accounts.google.com/"
        ))
        assertFalse(shouldBypassGoogleOAuthResourceBlocking(
            "https://www.gstatic.com/firebasejs/10.0.0/firebase-app.js",
            "https://example.com/"
        ))
        assertFalse(shouldBypassGoogleOAuthResourceBlocking(
            "https://cdn.example.com/login.js",
            "https://example.com/"
        ))
    }
}
