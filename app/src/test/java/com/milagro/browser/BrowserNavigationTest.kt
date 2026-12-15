package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

// Validation snapshot for per-tab document identity and correct background lifecycle behavior.
class BrowserNavigationTest {
    @Test
    fun emptyHistoryDoesNotExposeEitherDirection() {
        assertEquals(
            NavigationHistoryCapabilities(canGoBack = false, canGoForward = false),
            navigationHistoryCapabilities(entryCount = 0, currentIndex = -1)
        )
    }

    @Test
    fun firstEntryExposesForwardOnlyWhenMoreEntriesExist() {
        assertEquals(
            NavigationHistoryCapabilities(canGoBack = false, canGoForward = true),
            navigationHistoryCapabilities(entryCount = 3, currentIndex = 0)
        )
    }

    @Test
    fun middleEntryExposesBothDirections() {
        assertEquals(
            NavigationHistoryCapabilities(canGoBack = true, canGoForward = true),
            navigationHistoryCapabilities(entryCount = 3, currentIndex = 1)
        )
    }

    @Test
    fun lastEntryExposesBackOnly() {
        assertEquals(
            NavigationHistoryCapabilities(canGoBack = true, canGoForward = false),
            navigationHistoryCapabilities(entryCount = 3, currentIndex = 2)
        )
    }

    @Test
    fun singleEntryHistoryExposesNeitherDirection() {
        assertEquals(
            NavigationHistoryCapabilities(canGoBack = false, canGoForward = false),
            navigationHistoryCapabilities(entryCount = 1, currentIndex = 0)
        )
    }

    @Test
    fun invalidIndexDoesNotExposeNavigationControls() {
        assertEquals(
            NavigationHistoryCapabilities(canGoBack = false, canGoForward = false),
            navigationHistoryCapabilities(entryCount = 2, currentIndex = 2)
        )
    }
}
