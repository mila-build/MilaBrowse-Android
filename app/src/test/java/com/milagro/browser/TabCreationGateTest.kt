package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabCreationGateTest {
    @Test
    fun rejectsDuplicateBlankTabRequestWithinTapWindow() {
        val gate = TabCreationGate(400L)
        assertTrue(gate.accept("personal", "about:blank", false, 1_000L))
        assertFalse(gate.accept("personal", "about:blank", false, 1_120L))
        assertTrue(gate.accept("personal", "about:blank", false, 1_401L))
    }

    @Test
    fun keepsDifferentProfilesAndDestinationsIndependent() {
        val gate = TabCreationGate(400L)
        assertTrue(gate.accept("personal", "about:blank", false, 2_000L))
        assertTrue(gate.accept("work", "about:blank", false, 2_010L))
        assertTrue(gate.accept("personal", "https://example.com", false, 2_020L))
    }

    @Test
    fun privateRequestsUseTheirOwnNamespace() {
        val gate = TabCreationGate(400L)
        assertTrue(gate.accept("personal", "about:blank", false, 3_000L))
        assertTrue(gate.accept("private", "about:blank", true, 3_010L))
        assertFalse(gate.accept("private", "about:blank", true, 3_100L))
    }

    @Test
    fun closingATabCanResetTheGuard() {
        val gate = TabCreationGate(400L)
        assertTrue(gate.accept("personal", "about:blank", false, 4_000L))
        assertFalse(gate.accept("personal", "about:blank", false, 4_100L))
        gate.reset()
        assertTrue(gate.accept("personal", "about:blank", false, 4_101L))
    }
}
