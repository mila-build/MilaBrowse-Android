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
    fun newMilaPalettesAndGradientPresetsAreAvailable() {
        assertTrue(milaPalettes.size >= 28)
        assertTrue(milaGradients.size >= 8)
        assertTrue(milaGradients.all { it.startColor != it.endColor })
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
        assertEquals(136, normalizeTabPreviewWidthDp(0))
        assertEquals(176, normalizeTabPreviewWidthDp(176))
        assertEquals(280, normalizeTabPreviewWidthDp(999))
    }

    @Test
    fun tabPreviewHeightIsClampedToUsableDpRange() {
        assertEquals(112, normalizeTabPreviewHeightDp(0))
        assertEquals(160, normalizeTabPreviewHeightDp(160))
        assertEquals(240, normalizeTabPreviewHeightDp(999))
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
