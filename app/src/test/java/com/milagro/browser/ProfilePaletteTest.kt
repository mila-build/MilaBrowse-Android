package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePaletteTest {
    @Test
    fun everySavedPaletteAccentResolvesToItsOwnIndex() {
        milaPalettes.forEachIndexed { index, palette ->
            assertEquals(index, paletteIndexForAccent(palette.color.toInt(), fallback = 0))
        }
    }

    @Test
    fun unknownLegacyAccentUsesTheGlobalPaletteAsFallback() {
        assertEquals(3, paletteIndexForAccent(0xFF123456.toInt(), fallback = 3))
    }

    @Test
    fun unknownLegacyAccentClampsFallbackToPaletteRange() {
        assertEquals(0, paletteIndexForAccent(0xFF123456.toInt(), fallback = -4))
        assertEquals(milaPalettes.lastIndex, paletteIndexForAccent(0xFF123456.toInt(), fallback = 100))
    }

    @Test
    fun expandedMilaPalettesAndGradientPresetsAreAvailable() {
        assertTrue(milaPalettes.size >= 43)
        assertTrue(milaGradients.size >= 24)
        assertTrue(milaGradients.all { it.startColor != it.endColor })
        assertEquals(milaPalettes.size, milaPalettes.map { it.name }.distinct().size)
        assertEquals(milaPalettes.size, milaPalettes.map { it.color }.distinct().size)
        assertEquals(milaGradients.size, milaGradients.map { it.name }.distinct().size)
    }

    @Test
    fun toolbarHeightAndCornerRadiusAreClampedToSafeDpRanges() {
        assertEquals(56, normalizeToolbarHeightDp(0))
        assertEquals(64, normalizeToolbarHeightDp(64))
        assertEquals(84, normalizeToolbarHeightDp(120))
        assertEquals(20, normalizeToolbarCornerRadiusDp(0))
        assertEquals(36, normalizeToolbarCornerRadiusDp(36))
        assertEquals(48, normalizeToolbarCornerRadiusDp(100))
    }

    @Test
    fun tabPreviewWidthIsClampedToUsableDpRange() {
        assertEquals(112, normalizeTabPreviewWidthDp(0))
        assertEquals(148, normalizeTabPreviewWidthDp(148))
        assertEquals(240, normalizeTabPreviewWidthDp(999))
    }

    @Test
    fun tabPreviewHeightIsClampedToUsableDpRange() {
        assertEquals(96, normalizeTabPreviewHeightDp(0))
        assertEquals(128, normalizeTabPreviewHeightDp(128))
        assertEquals(208, normalizeTabPreviewHeightDp(999))
    }

    @Test
    fun newAndMigratedProfilesUseCompactTabPreviewDefaults() {
        assertEquals(112, DEFAULT_TAB_PREVIEW_HEIGHT_DP)
        assertEquals(128, DEFAULT_TAB_PREVIEW_WIDTH_DP)
        assertEquals(DEFAULT_TAB_PREVIEW_HEIGHT_DP, resolveTabPreviewHeightDp(null))
        assertEquals(DEFAULT_TAB_PREVIEW_WIDTH_DP, resolveTabPreviewWidthDp(null))
        assertEquals(128, resolveTabPreviewHeightDp(128))
        assertEquals(DEFAULT_TAB_PREVIEW_WIDTH_DP, resolveTabPreviewWidthDp(148))
    }

    @Test
    fun explicitTabPreviewSizesSurviveCompactDefaultMigration() {
        assertEquals(160, resolveTabPreviewHeightDp(160))
        assertEquals(176, resolveTabPreviewWidthDp(176))
        assertEquals(96, resolveTabPreviewHeightDp(20))
        assertEquals(240, resolveTabPreviewWidthDp(999))
    }

    @Test
    fun firstRunTabPreviewCardsAreSmallerThanLegacyDefaults() {
        assertTrue(DEFAULT_TAB_PREVIEW_HEIGHT_DP < 128)
        assertTrue(DEFAULT_TAB_PREVIEW_WIDTH_DP < 148)
    }

    @Test
    fun tabCardsUsePageTitlesAndFallBackToHostNames() {
        val blank = BrowserTab("blank", "personal", "personal", "about:blank", "old title")
        val titled = BrowserTab("title", "personal", "personal", "https://example.com/", "Example Domain")
        val fallback = BrowserTab("fallback", "personal", "personal", "https://www.example.org/path", "https://www.example.org/path")

        assertEquals("New tab", tabDisplayTitle(blank))
        assertEquals("Example Domain", tabDisplayTitle(titled))
        assertEquals("example.org", tabDisplayTitle(fallback))
    }
}
