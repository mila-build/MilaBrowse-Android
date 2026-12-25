package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleOAuthProfilePreferenceTest {
    @Test
    fun googleSignInStaysInItsMilaProfileByDefault() {
        val profile = BrowserProfile(
            id = "profile-a",
            name = "Work",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_a"
        )

        assertFalse(profile.openGoogleSignInExternally)
        assertFalse(shouldOpenGoogleSignInExternally(profile))
        assertFalse(shouldOpenGoogleSignInExternally(null))
    }

    @Test
    fun externalGoogleSignInIsEnabledOnlyForTheOptedInProfile() {
        val profileA = BrowserProfile(
            id = "profile-a",
            name = "Work",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_a",
            openGoogleSignInExternally = true
        )
        val profileB = BrowserProfile(
            id = "profile-b",
            name = "Personal",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_b"
        )

        assertTrue(shouldOpenGoogleSignInExternally(profileA))
        assertFalse(shouldOpenGoogleSignInExternally(profileB))
    }
}
