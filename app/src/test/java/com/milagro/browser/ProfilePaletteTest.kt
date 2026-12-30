package com.milagro.browser

import org.junit.Assert.assertEquals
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
    fun profilePaletteFillsEveryFiveSwatchRowWithUniqueColors() {
        assertEquals(30, milaPalettes.size)
        assertEquals(0, milaPalettes.size % 5)
        assertEquals(milaPalettes.size, milaPalettes.map { it.name }.toSet().size)
        assertEquals(milaPalettes.size, milaPalettes.map { it.color }.toSet().size)
    }

}
