package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

// Profile cap regression: Personal is slot 1 and 49 additional slots are the hard maximum.
class ProfileBrowsingPreferencesTest {
    @Test
    fun browsingPreferenceKeysAreNamespacedByProfile() {
        assertEquals("searchEngine:personal", profileScopedPreferenceKey("searchEngine", "personal"))
        assertEquals("searchEngine:work", profileScopedPreferenceKey("searchEngine", "work"))
        assertNotEquals(
            profileScopedPreferenceKey("imagesEnabled", "personal"),
            profileScopedPreferenceKey("imagesEnabled", "work")
        )
        listOf(
            "toolbarHomeButtonVisible",
            "toolbarSearchEngineControlVisible",
            "toolbarTabCounterVisible",
            "toolbarMoreToolsVisible"
        ).forEach { preference ->
            assertNotEquals(
                profileScopedPreferenceKey(preference, "personal"),
                profileScopedPreferenceKey(preference, "work")
            )
        }
    }

    @Test
    fun atLeastOneToolbarEntryPointRemainsAvailableForProfilesAndSettings() {
        assertEquals(true, toolbarSettingsAccessAvailable(tabCounterVisible = true, moreToolsVisible = false))
        assertEquals(true, toolbarSettingsAccessAvailable(tabCounterVisible = false, moreToolsVisible = true))
        assertEquals(true, toolbarSettingsAccessAvailable(tabCounterVisible = true, moreToolsVisible = true))
        assertEquals(false, toolbarSettingsAccessAvailable(tabCounterVisible = false, moreToolsVisible = false))
    }

    @Test
    fun newProfilesStartWithIndependentBrowserDefaults() {
        assertEquals(
            ProfileBrowsingPreferences(),
            ProfileBrowsingPreferences(
                searchEngine = "Google",
                javaScriptEnabled = true,
                thirdPartyCookiesEnabled = true,
                popupsEnabled = true,
                imagesEnabled = true,
                pageTextSize = 100
            )
        )
    }

    @Test
    fun unsupportedSearchEngineValuesFallBackSafely() {
        assertEquals("Google", normalizeBrowserSearchEngine("unknown"))
        assertEquals("DuckDuckGo", normalizeBrowserSearchEngine("DuckDuckGo"))
        assertEquals("Yahoo", normalizeBrowserSearchEngine("Yahoo"))
    }

    @Test
    fun rapidRepeatedNewTabTapsAreSuppressedButLaterTapsAreAccepted() {
        assertEquals(true, isDuplicateNewTabAction(1_000L, 1_200L))
        assertEquals(false, isDuplicateNewTabAction(1_000L, 1_500L))
        assertEquals(false, isDuplicateNewTabAction(0L, 100L))
        assertEquals(false, isDuplicateNewTabAction(2_000L, 1_900L))
    }

    @Test
    fun newTabDebounceIsScopedToTheOwningProfile() {
        val lastActions = mapOf("personal" to 1_000L)
        assertEquals(false, shouldAcceptNewTabAction(lastActions, "personal", 1_200L))
        assertEquals(true, shouldAcceptNewTabAction(lastActions, "work", 1_200L))
        assertEquals(true, shouldAcceptNewTabAction(lastActions, "personal", 1_500L))
    }

    @Test
    fun pageTextZoomIsBoundedForProfilePreferences() {
        assertEquals(80, normalizePageTextSize(0))
        assertEquals(100, normalizePageTextSize(100))
        assertEquals(150, normalizePageTextSize(250))
    }

    @Test
    fun profileLimitIsPersonalPlusFortyNineAdditionalProfiles() {
        assertEquals(50, MAX_BROWSER_PROFILES)
        assertEquals(49, MAX_ADDITIONAL_BROWSER_PROFILES)
        assertEquals(false, canCreateProfile(0))
        assertEquals(true, canCreateProfile(1))
        assertEquals(true, canCreateProfile(49))
        assertEquals(false, canCreateProfile(50))
        assertEquals(false, canCreateProfile(51))
    }

    @Test
    fun restoredProfileListAlwaysKeepsPersonalAndNeverExceedsFifty() {
        val stored = (1..55).map { index ->
            BrowserProfile(
                id = "profile-$index",
                name = "Profile $index",
                accent = index,
                webProfileName = "mila_profile_$index"
            )
        }
        val normalized = normalizeBrowserProfiles(stored)
        assertEquals(50, normalized.size)
        assertEquals("personal", normalized.first().id)
        assertEquals(true, normalized.first().isDefault)
        assertEquals(49, normalized.count { it.id != "personal" })
        assertEquals(50, normalizeBrowserProfiles(normalized).size)
    }

    @Test
    fun duplicateProfileIdsAreRemovedBeforeApplyingTheFiftyProfileLimit() {
        val personal = BrowserProfile(
            id = "personal",
            name = "Personal",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_personal",
            isDefault = true
        )
        val duplicate = personal.copy(name = "Duplicate Personal")
        val normalized = normalizeBrowserProfiles(listOf(personal, duplicate))
        assertEquals(1, normalized.size)
        assertEquals("Personal", normalized.first().name)
    }

    @Test
    fun secondaryProfilesAreBlockedWhenTheProviderCannotIsolateWebViewStorage() {
        val personal = BrowserProfile(
            id = "personal",
            name = "Personal",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_personal",
            isDefault = true
        )
        val work = BrowserProfile(
            id = "work",
            name = "Work",
            accent = 0xFF7C75D8.toInt(),
            webProfileName = "mila_profile_work"
        )

        assertEquals(true, canOpenIsolatedProfile(personal, multiProfileAvailable = false))
        assertEquals(false, canOpenIsolatedProfile(work, multiProfileAvailable = false))
        assertEquals(true, canOpenIsolatedProfile(work, multiProfileAvailable = true))
    }

    @Test
    fun browsingAndAppearancePreferencesRemainSeparateAcrossProfiles() {
        val profileOwnedSettings = listOf(
            "searchEngine",
            "websiteJavaScriptEnabled",
            "thirdPartyCookiesEnabled",
            "popupsEnabled",
            "imagesEnabled",
            "pageTextSize",
            "toolbarDensity",
            "toolbarHeightDp",
            "toolbarCornerRadiusDp",
            "tabPreviewHeightDp",
            "tabPreviewWidthDp",
            "toolbarGradientIndex",
            "accentStrength"
        )

        profileOwnedSettings.forEach { setting ->
            assertNotEquals(
                profileScopedPreferenceKey(setting, "personal"),
                profileScopedPreferenceKey(setting, "work")
            )
        }
    }
}
