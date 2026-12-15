package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

// Final acceptance snapshot includes independent duplicate-tab debounce state for each profile.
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
}
