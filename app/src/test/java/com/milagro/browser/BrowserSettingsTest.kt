package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserSettingsTest {
    @Test
    fun exitingToolsReturnsToTheOriginOnlyWhenOpenedFromProfiles() {
        assertEquals(MilaSheet.PROFILES, toolsExitDestination(MilaSheet.PROFILE_TOOLS))
        assertEquals(MilaSheet.NONE, toolsExitDestination(MilaSheet.BROWSER_MENU))
        assertEquals(MilaSheet.NONE, toolsExitDestination(MilaSheet.PROFILES))
    }

    @Test
    fun tabPreviewCanvasPreservesTheActualViewportAspectRatio() {
        assertEquals(360 to 699, tabPreviewBitmapDimensions(412, 800))
        assertEquals(360 to 160, tabPreviewBitmapDimensions(1080, 480))
        assertEquals(360 to 360, tabPreviewBitmapDimensions(360, 360))
    }

    @Test
    fun tabPreviewCanvasNeverCreatesAnEmptyDimension() {
        assertEquals(360 to 1, tabPreviewBitmapDimensions(400, 1))
        assertEquals(1 to 1, tabPreviewBitmapDimensions(0, 0, targetWidth = 0))
    }

    @Test
    fun tabGridPreviewAndNewTabCardsShareStableDpDimensions() {
        assertEquals(188, tabGridCardHeightDp("Compact"))
        assertEquals(214, tabGridCardHeightDp("Comfortable"))
        assertEquals(240, tabGridCardHeightDp("Spacious"))
        assertEquals(144, tabGridPreviewHeightDp("Compact"))
        assertEquals(170, tabGridPreviewHeightDp("Comfortable"))
        assertEquals(196, tabGridPreviewHeightDp("Spacious"))

        listOf("Compact", "Comfortable", "Spacious", "unknown").forEach { size ->
            assertEquals(
                tabGridCardHeightDp(size),
                tabGridPreviewHeightDp(size) + 44
            )
        }
    }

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
    fun toolbarPreferencesCanUpdateATransientPrivateProfileWithoutMutatingTheOriginal() {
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
        assertEquals(-1, privateProfile.toolbarGradientIndex)
        assertEquals(null, privateProfile.toolbarShowBack)
        assertEquals(null, privateProfile.toolbarShowPageIcon)
        assertEquals(null, privateProfile.toolbarShowReload)
    }

    @Test
    fun expandedToolbarGradientsKeepExistingIndexesAndUniqueNames() {
        val names = milaGradients.map { it.name }
        assertTrue(names.containsAll(listOf("Mila", "Ocean", "Sunset", "Midnight", "Glacier", "Ember", "Cotton Candy", "Desert", "Peacock", "Graphite")))
        assertEquals(names.size, names.toSet().size)
        assertEquals("Mila", milaGradients[0].name)
        assertEquals("Ocean", milaGradients[1].name)
        assertEquals(14, milaGradients.size)
    }

    @Test
    fun accentStrengthLevelsAreOrderedAndHaveDistinctSoftening() {
        assertEquals(listOf("Subtle", "Soft", "Medium", "Strong"), accentStrengthOptions)
        assertEquals(0.32f, accentStrengthSoftening("Subtle"), 0f)
        assertEquals(0.22f, accentStrengthSoftening("Soft"), 0f)
        assertEquals(0.10f, accentStrengthSoftening("Medium"), 0f)
        assertEquals(0f, accentStrengthSoftening("Strong"), 0f)
        assertEquals(0f, accentStrengthSoftening("unknown"), 0f)
    }

    @Test
    fun paletteColorSelectionIsClampedAndMatchesTheDisplayedSwatch() {
        assertEquals(milaPalettes.first().color.toInt(), paletteColorAt(-1))
        assertEquals(milaPalettes[4].color.toInt(), paletteColorAt(4))
        assertEquals(milaPalettes.last().color.toInt(), paletteColorAt(999))
    }
}