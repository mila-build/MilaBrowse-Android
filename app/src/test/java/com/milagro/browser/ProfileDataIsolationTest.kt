package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileDataIsolationTest {
    @Test
    fun downloadsAreVisibleOnlyInTheirOwningProfile() {
        val items = listOf(
            MilaDownload(1L, "personal.pdf", "https://example.com/personal.pdf", "Complete", "personal"),
            MilaDownload(2L, "work.pdf", "https://example.com/work.pdf", "Complete", "work")
        )

        assertEquals(listOf(1L), downloadsForProfile(items, "personal").map { it.id })
        assertEquals(listOf(2L), downloadsForProfile(items, "work").map { it.id })
        assertTrue(downloadsForProfile(items, "missing").isEmpty())
    }

    @Test
    fun sitePermissionDecisionsAreIsolatedByProfileAndPermission() {
        val items = listOf(
            MilaSitePermission("p1", "personal", "https://meet.example", "Camera", true, 10L),
            MilaSitePermission("p2", "work", "https://meet.example", "Camera", false, 20L),
            MilaSitePermission("p3", "work", "https://meet.example", "Microphone", true, 30L)
        )

        assertEquals(true, sitePermissionDecisionForProfile(items, "personal", "https://meet.example", "Camera"))
        assertEquals(false, sitePermissionDecisionForProfile(items, "work", "https://meet.example", "Camera"))
        assertEquals(true, sitePermissionDecisionForProfile(items, "work", "https://meet.example", "Microphone"))
        assertNull(sitePermissionDecisionForProfile(items, "personal", "https://meet.example", "Microphone"))
        assertEquals(listOf("p2", "p3"), sitePermissionsForProfile(items, "work").map { it.id })
    }
}
