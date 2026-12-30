package com.milagro.browser

import org.junit.Assert.assertEquals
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


}
