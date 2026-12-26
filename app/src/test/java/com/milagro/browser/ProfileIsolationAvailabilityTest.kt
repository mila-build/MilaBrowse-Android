package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileIsolationAvailabilityTest {
    private val personal = BrowserProfile(
        id = "personal",
        name = "Personal",
        accent = 0xFF4285F4.toInt(),
        webProfileName = "mila_profile_personal",
        isDefault = true
    )
    private val secondary = BrowserProfile(
        id = "work",
        name = "Work",
        accent = 0xFF34A853.toInt(),
        webProfileName = "mila_profile_work"
    )

    @Test
    fun personalCanUseTheDefaultWebViewStoreWhenMultiProfileIsUnavailable() {
        assertTrue(canOpenIsolatedProfile(personal, multiProfileAvailable = false))
    }

    @Test
    fun secondaryProfilesRequireWebViewMultiProfileSupport() {
        assertFalse(canOpenIsolatedProfile(secondary, multiProfileAvailable = false))
        assertTrue(canOpenIsolatedProfile(secondary, multiProfileAvailable = true))
    }

    @Test
    fun personalProfileCanStillBeEditedWhenMultiProfileWebViewIsUnavailable() {
        assertTrue(canEditProfile(personal, multiProfileAvailable = false))
    }

    @Test
    fun secondaryProfileEditingStillRequiresMultiProfileWebView() {
        assertFalse(canEditProfile(secondary, multiProfileAvailable = false))
        assertTrue(canEditProfile(secondary, multiProfileAvailable = true))
        assertFalse(canEditProfile(null, multiProfileAvailable = false))
    }

    @Test
    fun siteDataCannotFallBackToPersonalStorageForAnUnavailableSecondaryProfile() {
        assertFalse(canAccessProfileStorage(secondary, multiProfileAvailable = false))
        assertTrue(canAccessProfileStorage(personal, multiProfileAvailable = false))
    }

    @Test
    fun siteDataUsesTheSelectedNamedProfileWhenMultiProfileIsAvailable() {
        assertTrue(canAccessProfileStorage(secondary, multiProfileAvailable = true))
        assertFalse(canAccessProfileStorage(null, multiProfileAvailable = true))
    }

    @Test
    fun cacheClearUsesOneDefaultStoreWithoutMultiProfileSupport() {
        assertEquals(listOf(null), webProfileCacheOwnersToClear(
            profiles = listOf(personal, secondary),
            multiProfileAvailable = false
        ))
    }

    @Test
    fun cacheClearUsesOneOwnerForEachDistinctNamedProfileStore() {
        val duplicateStore = secondary.copy(id = "work-copy", webProfileName = secondary.webProfileName)
        assertEquals(
            listOf(personal, secondary),
            webProfileCacheOwnersToClear(
                profiles = listOf(personal, secondary, duplicateStore),
                multiProfileAvailable = true
            )
        )
    }

    @Test
    fun cacheClearFallsBackToDefaultStoreWhenNoProfilesAreLoaded() {
        assertEquals(listOf(null), webProfileCacheOwnersToClear(
            profiles = emptyList(),
            multiProfileAvailable = true
        ))
    }

    @Test
    fun defaultPersonalProfileCannotBeDeleted() {
        assertFalse(canDeleteProfile(personal, profileCount = 2))
    }

    @Test
    fun secondaryProfileCanOnlyBeDeletedWhenAnotherProfileRemains() {
        assertTrue(canDeleteProfile(secondary, profileCount = 2))
        assertFalse(canDeleteProfile(secondary, profileCount = 1))
    }

    @Test
    fun legacyDefaultProfileRemainsAvailableEvenWhenNamedProfilesAreUnsupported() {
        val legacyDefault = personal.copy(id = "legacy-personal")
        assertTrue(canOpenIsolatedProfile(legacyDefault, multiProfileAvailable = false))
    }
}
