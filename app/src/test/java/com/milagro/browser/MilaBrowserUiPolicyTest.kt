package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaBrowserUiPolicyTest {
    @Test
    fun interfaceDensityIsNormalizedToOneOfThreeSharedModes() {
        assertEquals("Compact", normalizeInterfaceDensity(null))
        assertEquals("Compact", normalizeInterfaceDensity("legacy"))
        assertEquals("Compact", normalizeInterfaceDensity("Compact"))
        assertEquals("Comfortable", normalizeInterfaceDensity("Comfortable"))
        assertEquals("Spacious", normalizeInterfaceDensity("Spacious"))
    }

    @Test
    fun tabManagerRefreshesMissingOrStalePreviewsBeforeOpening() {
        assertTrue(
            shouldRefreshTabPreviewBeforeOpening(
                privateMode = false,
                previewsEnabled = true,
                hasPage = true,
                previewIsFresh = false
            )
        )
        assertFalse(
            shouldRefreshTabPreviewBeforeOpening(
                privateMode = false,
                previewsEnabled = true,
                hasPage = true,
                previewIsFresh = true
            )
        )
        assertFalse(
            shouldRefreshTabPreviewBeforeOpening(
                privateMode = true,
                previewsEnabled = true,
                hasPage = true,
                previewIsFresh = false
            )
        )
        assertFalse(
            shouldRefreshTabPreviewBeforeOpening(
                privateMode = false,
                previewsEnabled = false,
                hasPage = true,
                previewIsFresh = false
            )
        )
        assertFalse(
            shouldRefreshTabPreviewBeforeOpening(
                privateMode = false,
                previewsEnabled = true,
                hasPage = false,
                previewIsFresh = false
            )
        )
    }

}
