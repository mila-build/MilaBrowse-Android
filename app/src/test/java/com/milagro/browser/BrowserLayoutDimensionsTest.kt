package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class BrowserLayoutDimensionsTest {
    @Test
    fun toolbarAndAddressPillDimensionsAreClampedToSafeRanges() {
        assertEquals(48, normalizeToolbarHeightDp(1))
        assertEquals(64, normalizeToolbarHeightDp(64))
        assertEquals(80, normalizeToolbarHeightDp(120))
        assertEquals(36, normalizeAddressPillHeightDp(20))
        assertEquals(48, normalizeAddressPillHeightDp(48))
        assertEquals(56, normalizeAddressPillHeightDp(80))
    }

    @Test
    fun tabCardAndImageDimensionsStayWithinTheirLayoutBounds() {
        assertEquals(140, normalizeTabCardHeightDp(100))
        assertEquals(220, normalizeTabCardHeightDp(220))
        assertEquals(260, normalizeTabCardHeightDp(300))
        assertEquals(72, normalizeTabPreviewImageHeightDp(20, 220))
        assertEquals(172, normalizeTabPreviewImageHeightDp(200, 220))
        assertEquals(92, normalizeTabPreviewImageHeightDp(200, 120))
    }

    @Test
    fun legacyPreviewPresetsKeepTheirExistingDpDimensions() {
        assertEquals(154, defaultTabCardHeightDp("Compact"))
        assertEquals(180, defaultTabCardHeightDp("Comfortable"))
        assertEquals(204, defaultTabCardHeightDp("Spacious"))
        assertEquals(104, defaultTabPreviewImageHeightDp("Compact"))
        assertEquals(126, defaultTabPreviewImageHeightDp("Comfortable"))
        assertEquals(150, defaultTabPreviewImageHeightDp("Spacious"))
    }
}
