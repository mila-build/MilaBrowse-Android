package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileDataIsolationTest {
    @Test
    fun everyProfileUsingALegacySharedStoreGetsFreshStorageInVisibleOrder() {
        val restored = listOf(
            BrowserProfile("work", "Work", 0xFF00A884.toInt(), "mila_profile_shared"),
            BrowserProfile("personal", "Personal", 0xFF4285F4.toInt(), "mila_profile_shared", true)
        )

        assertEquals(setOf("mila_profile_shared"), duplicateProfileWebStoreNames(restored))
        val normalized = normalizeProfileWebStoreNames(restored)

        // Neither profile may keep a jar that could already contain the other's cookies.
        assertEquals("mila_profile_work_isolated", normalized[0].webProfileName)
        assertEquals("mila_profile_personal_isolated", normalized[1].webProfileName)
        assertFalse(normalized.any { it.webProfileName == "mila_profile_shared" })
        assertEquals(listOf("work", "personal"), normalized.map { it.id })
        assertEquals(2, normalized.map { it.webProfileName }.distinct().size)
    }

    @Test
    fun generatedRecoveryNamesCannotCollideWithAUniqueExistingStore() {
        val restored = listOf(
            BrowserProfile("work", "Work", 0xFF00A884.toInt(), "mila_profile_shared"),
            BrowserProfile("personal", "Personal", 0xFF4285F4.toInt(), "mila_profile_shared", true),
            BrowserProfile("school", "School", 0xFF7856C5.toInt(), "mila_profile_work_isolated")
        )

        val normalized = normalizeProfileWebStoreNames(restored)

        assertEquals("mila_profile_work_isolated_0_1", normalized[0].webProfileName)
        assertEquals("mila_profile_personal_isolated", normalized[1].webProfileName)
        assertEquals("mila_profile_work_isolated", normalized[2].webProfileName)
        assertEquals(3, normalized.map { it.webProfileName }.distinct().size)
    }

    @Test
    fun restoredProfilesReceiveUniqueNamedWebViewStores() {
        val restored = listOf(
            BrowserProfile("personal", "Personal", 0xFF4285F4.toInt(), "mila_profile_personal", true),
            BrowserProfile("work", "Work", 0xFF00A884.toInt(), "mila_profile_shared"),
            BrowserProfile("school", "School", 0xFF7856C5.toInt(), "mila_profile_shared"),
            BrowserProfile("travel", "Travel", 0xFFDB8A26.toInt(), "")
        )

        val normalized = normalizeProfileWebStoreNames(restored)

        assertEquals(4, normalized.map { it.webProfileName }.distinct().size)
        assertEquals("mila_profile_personal", normalized[0].webProfileName)
        assertEquals("mila_profile_work_isolated", normalized[1].webProfileName)
        assertEquals("mila_profile_school_isolated", normalized[2].webProfileName)
        assertEquals("mila_profile_travel_isolated", normalized[3].webProfileName)
        assertFalse(normalized.any { it.webProfileName == "mila_profile_shared" })
    }

    @Test
    fun profileIconOrbPreferenceDefaultsOnAndCanBeDisabledIndependently() {
        val existing = BrowserProfile("work", "Work", 0xFF00A884.toInt(), "mila_profile_work")
        val plainIcon = existing.copy(iconOrbEnabled = false)

        assertTrue(existing.iconOrbEnabled)
        assertFalse(plainIcon.iconOrbEnabled)
        assertEquals(existing.webProfileName, plainIcon.webProfileName)
    }

    @Test
    fun downloadsAreVisibleOnlyInTheirOwningProfile() {
        val items = listOf(
            MilaDownload(1L, "personal.pdf", "https://example.com/personal.pdf", "Complete", "personal"),
            MilaDownload(2L, "work.pdf", "https://example.com/work.pdf", "Complete", "work")
        )

        assertEquals(listOf(1L), downloadsForProfile(items, "personal").map { it.id })
        assertEquals(listOf(2L), downloadsForProfile(items, "work").map { it.id })
        assertTrue(downloadsForProfile(items, "missing").isEmpty())
    }

    @Test
    fun sitePermissionDecisionsAreIsolatedByProfileAndPermission() {
        val items = listOf(
            MilaSitePermission("p1", "personal", "https://meet.example", "Camera", true, 10L),
            MilaSitePermission("p2", "work", "https://meet.example", "Camera", false, 20L),
            MilaSitePermission("p3", "work", "https://meet.example", "Microphone", true, 30L)
        )

        assertEquals(true, sitePermissionDecisionForProfile(items, "personal", "https://meet.example", "Camera"))
        assertEquals(false, sitePermissionDecisionForProfile(items, "work", "https://meet.example", "Camera"))
        assertEquals(true, sitePermissionDecisionForProfile(items, "work", "https://meet.example", "Microphone"))
        assertNull(sitePermissionDecisionForProfile(items, "personal", "https://meet.example", "Microphone"))
        assertEquals(listOf("p2", "p3"), sitePermissionsForProfile(items, "work").map { it.id })
    }

    @Test
    fun eachWebViewMustBeBoundToItsOwningNamedProfileStore() {
        assertTrue(webProfileAssignmentMatches("mila_profile_work", "mila_profile_work"))
        assertFalse(webProfileAssignmentMatches("mila_profile_work", "Default"))
        assertFalse(webProfileAssignmentMatches("mila_profile_work", "mila_profile_personal"))
        assertFalse(webProfileAssignmentMatches("mila_profile_work", null))
        assertFalse(webProfileAssignmentMatches("", "mila_profile_work"))
    }

    @Test
    fun processDefaultCookieStoreIsNeverUsedAsFallbackOnMultiProfileProviders() {
        assertFalse(mayUseProcessDefaultStore(false, true, true))
        assertFalse(mayUseProcessDefaultStore(false, true, false))
    }

    @Test
    fun unsupportedProviderAllowsOnlyPersonalToUseItsSingleDefaultStore() {
        assertTrue(mayUseProcessDefaultStore(false, false, true))
        assertFalse(mayUseProcessDefaultStore(false, false, false))
    }

    @Test
    fun privateProcessMayUseItsOwnIsolatedDefaultCookieStore() {
        assertTrue(mayUseProcessDefaultStore(true, false, true))
        assertTrue(mayUseProcessDefaultStore(true, true, false))
    }
}
