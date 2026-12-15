package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSettingsTest {
    @Test
    fun pageTextSizeIsClampedToSupportedBounds() {
        assertEquals(80, normalizePageTextSize(10))
        assertEquals(80, normalizePageTextSize(80))
        assertEquals(100, normalizePageTextSize(100))
        assertEquals(150, normalizePageTextSize(150))
        assertEquals(150, normalizePageTextSize(240))
    }

    @Test
    fun popupWindowsFollowTheUserSettingEvenForScriptCreatedWindows() {
        assertEquals(true, shouldAllowPopupWindows(true))
        assertEquals(false, shouldAllowPopupWindows(false))
    }

    @Test
    fun clickedTargetBlankLinksOpenEvenWhenAutomaticPopupsAreDisabled() {
        assertTrue(shouldOpenWindowInNewTab(popupsEnabled = false, isUserGesture = true))
    }

    @Test
    fun scriptCreatedWindowsStillRespectTheAutomaticPopupSetting() {
        assertTrue(shouldOpenWindowInNewTab(popupsEnabled = true, isUserGesture = false))
        assertFalse(shouldOpenWindowInNewTab(popupsEnabled = false, isUserGesture = false))
    }

    @Test
    fun settingsAndCustomizationsRemainDistinctAppOwnedDestinations() {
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
    fun systemBackIsInterceptedOnlyWhenTheBrowserHasAnAppOwnedDestination() {
        assertFalse(
            shouldInterceptBrowserBack(
                MilaSheet.NONE, MilaScreen.BROWSER, scriptEditorOpen = false,
                privateMode = false, pageCanGoBack = false
            )
        )
        assertTrue(
            shouldInterceptBrowserBack(
                MilaSheet.NONE, MilaScreen.BROWSER, scriptEditorOpen = false,
                privateMode = false, pageCanGoBack = true
            )
        )
        assertTrue(
            shouldInterceptBrowserBack(
                MilaSheet.PROFILES, MilaScreen.BROWSER, scriptEditorOpen = false,
                privateMode = false, pageCanGoBack = false
            )
        )
        assertTrue(
            shouldInterceptBrowserBack(
                MilaSheet.NONE, MilaScreen.SETTINGS, scriptEditorOpen = false,
                privateMode = false, pageCanGoBack = false
            )
        )
        assertTrue(
            shouldInterceptBrowserBack(
                MilaSheet.NONE, MilaScreen.BROWSER, scriptEditorOpen = false,
                privateMode = true, pageCanGoBack = false
            )
        )
    }

    @Test
    fun pendingChooserAndPermissionCallbacksBelongOnlyToTheirOriginatingTab() {
        assertTrue(isCallbackOwnedByTab("tab-a", "tab-a"))
        assertFalse(isCallbackOwnedByTab("tab-a", "tab-b"))
        assertFalse(isCallbackOwnedByTab(null, "tab-a"))
    }

    @Test
    fun lateRuntimePermissionResultsCannotResolveAReplacedRequest() {
        assertTrue(isCurrentPermissionRequestResult(7420, 7420))
        assertFalse(isCurrentPermissionRequestResult(7421, 7420))
        assertFalse(isCurrentPermissionRequestResult(null, 7420))
    }

    @Test
    fun paletteColorSelectionIsClampedAndMatchesTheDisplayedSwatch() {
        assertEquals(milaPalettes.first().color.toInt(), paletteColorAt(-1))
        assertEquals(milaPalettes[4].color.toInt(), paletteColorAt(4))
        assertEquals(milaPalettes.last().color.toInt(), paletteColorAt(999))
    }
}