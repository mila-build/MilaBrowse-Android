package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserNavigationTest {
    @Test
    fun backCallbackIsDisabledAtTheNormalBrowserRootForSystemPredictiveBack() {
        assertEquals(
            BrowserBackAction.SYSTEM_BACK,
            resolveBrowserBackAction(
                sheet = MilaSheet.NONE,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
    }

    @Test
    fun backCallbackIsEnabledForBrowserOwnedHistoryAndSheets() {
        assertEquals(
            BrowserBackAction.NAVIGATE_WEB_BACK,
            resolveBrowserBackAction(
                sheet = MilaSheet.NONE,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = true
            )
        )
        assertEquals(
            BrowserBackAction.DISMISS_SHEET,
            resolveBrowserBackAction(
                sheet = MilaSheet.PROFILES,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
    }

    @Test
    fun settingsAndCustomizationScreensResolveBackToTheBrowser() {
        assertEquals(
            BrowserBackAction.RETURN_TO_BROWSER,
            resolveBrowserBackAction(
                sheet = MilaSheet.NONE,
                screen = MilaScreen.SETTINGS,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
        assertEquals(
            BrowserBackAction.RETURN_TO_BROWSER,
            resolveBrowserBackAction(
                sheet = MilaSheet.NONE,
                screen = MilaScreen.CUSTOMIZATIONS,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
    }

    @Test
    fun profileToolsBackReturnsToProfilesBeforeTheBrowserRoot() {
        assertEquals(
            BrowserBackAction.RETURN_TO_PROFILES,
            resolveBrowserBackAction(
                sheet = MilaSheet.PROFILE_TOOLS,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
        assertEquals(
            BrowserBackAction.DISMISS_SHEET,
            resolveBrowserBackAction(
                sheet = MilaSheet.PROFILES,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
    }

    @Test
    fun browserMenuBackReturnsToProfilesBeforeClosingTheSheet() {
        assertEquals(
            BrowserBackAction.RETURN_TO_PROFILES,
            resolveBrowserBackAction(
                sheet = MilaSheet.BROWSER_MENU,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
    }

    @Test
    fun browserRootAllowsThePlatformBackAction() {
        assertEquals(
            BrowserBackAction.SYSTEM_BACK,
            resolveBrowserBackAction(
                sheet = MilaSheet.NONE,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = false,
                pageCanGoBack = false
            )
        )
        assertEquals(
            BrowserBackAction.EXIT_PRIVATE_MODE,
            resolveBrowserBackAction(
                sheet = MilaSheet.NONE,
                screen = MilaScreen.BROWSER,
                scriptEditorOpen = false,
                privateMode = true,
                pageCanGoBack = false
            )
        )
    }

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
