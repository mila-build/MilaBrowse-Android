package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolbarEntryPointTest {
    @Test
    fun atLeastOneToolbarEntryPointIsRestored() {
        assertEquals(true to true, normalizeToolbarEntryPoints(false, false))
    }

    @Test
    fun intentionalSingleEntryPointPreferencesArePreserved() {
        assertEquals(true to false, normalizeToolbarEntryPoints(true, false))
        assertEquals(false to true, normalizeToolbarEntryPoints(false, true))
    }

    @Test
    fun bothToolbarEntryPointsCanRemainVisible() {
        assertEquals(true to true, normalizeToolbarEntryPoints(true, true))
    }
}
