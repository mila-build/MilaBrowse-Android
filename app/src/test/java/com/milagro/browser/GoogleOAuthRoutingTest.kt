package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleOAuthRoutingTest {
    @Test
    fun googleAccountOriginRequiresExternalBrowser() {
        assertTrue(requiresExternalOAuthBrowser("https://accounts.google.com/"))
        assertTrue(requiresExternalOAuthBrowser("https://accounts.google.com/o/oauth2/v2/auth?client_id=test"))
        assertTrue(requiresExternalOAuthBrowser("https://ACCOUNTS.GOOGLE.COM/signin"))
    }

    @Test
    fun ordinaryGoogleSearchStaysInMila() {
        assertFalse(requiresExternalOAuthBrowser("https://www.google.com/search?q=mila"))
        assertFalse(requiresExternalOAuthBrowser("https://google.com/"))
    }

    @Test
    fun lookalikeAndNonHttpsHostsAreNotExternalized() {
        assertFalse(requiresExternalOAuthBrowser("https://accounts.google.com.evil.test/"))
        assertFalse(requiresExternalOAuthBrowser("https://evil.test/?next=accounts.google.com"))
        assertFalse(requiresExternalOAuthBrowser("http://accounts.google.com/"))
        assertFalse(requiresExternalOAuthBrowser("not a URL"))
    }
}
