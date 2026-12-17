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
    fun adjustableToolbarAndAddressPillDimensionsAreClamped() {
        assertEquals(48, normalizeToolbarHeightDp(20))
        assertEquals(64, normalizeToolbarHeightDp(64))
        assertEquals(80, normalizeToolbarHeightDp(120))
        assertEquals(36, normalizeAddressPillHeightDp(12))
        assertEquals(48, normalizeAddressPillHeightDp(48))
        assertEquals(56, normalizeAddressPillHeightDp(90))
    }

    @Test
    fun adjustableTabCardAndImageDimensionsStayWithinTheCard() {
        assertEquals(140, normalizeTabCardHeightDp(80))
        assertEquals(220, normalizeTabCardHeightDp(220))
        assertEquals(260, normalizeTabCardHeightDp(400))
        assertEquals(92, normalizeTabPreviewImageHeightDp(200, 140))
        assertEquals(212, normalizeTabPreviewImageHeightDp(300, 260))
        assertEquals(72, normalizeTabPreviewImageHeightDp(20, 140))
    }

    @Test
    fun legacyTabPreviewPresetsProvideBackwardCompatibleDpDefaults() {
        assertEquals(154, defaultTabCardHeightDp("Compact"))
        assertEquals(180, defaultTabCardHeightDp("Comfortable"))
        assertEquals(204, defaultTabCardHeightDp("Spacious"))
        assertEquals(104, defaultTabPreviewImageHeightDp("Compact"))
        assertEquals(126, defaultTabPreviewImageHeightDp("Comfortable"))
        assertEquals(150, defaultTabPreviewImageHeightDp("Spacious"))
    }

    @Test
    fun toolbarPreferencesAreCopiedOntoTheOwningProfileForPrivateSessions() {
        val privateProfile = BrowserProfile(
            id = "private",
            name = "Private",
            accent = 0xFF7C75D8.toInt(),
            webProfileName = "private"
        )
        val updated = privateProfile.withToolbarPreferences(
            gradientIndex = 999,
            showBack = false,
            showPageIcon = false,
            showReload = false
        )

        assertEquals(milaGradients.lastIndex, updated.toolbarGradientIndex)
        assertEquals(false, updated.toolbarShowBack)
        assertEquals(false, updated.toolbarShowPageIcon)
        assertEquals(false, updated.toolbarShowReload)
        // The original transient profile stays unchanged; the controller replaces
        // only its in-memory active profile and does not persist the private list.
        assertEquals(-1, privateProfile.toolbarGradientIndex)
        assertEquals(null, privateProfile.toolbarShowBack)
        assertEquals(null, privateProfile.toolbarShowPageIcon)
        assertEquals(null, privateProfile.toolbarShowReload)
    }

    @Test
    fun paletteColorSelectionIsClampedAndMatchesTheDisplayedSwatch() {
        assertEquals(milaPalettes.first().color.toInt(), paletteColorAt(-1))
        assertEquals(milaPalettes[4].color.toInt(), paletteColorAt(4))
        assertEquals(milaPalettes.last().color.toInt(), paletteColorAt(999))
    }
}