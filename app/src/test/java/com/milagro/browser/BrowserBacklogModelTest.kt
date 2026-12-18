package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserBacklogModelTest {
    @Test
    fun profileReorderKeepsPersonalPinnedAndPersistsNamedOrder() {
        val profiles = listOf(
            BrowserProfile("personal", "Personal", 1, "personal", isDefault = true),
            BrowserProfile("work", "Work", 2, "work"),
            BrowserProfile("study", "Study", 3, "study")
        )

        val moved = reorderProfiles(profiles, draggedId = "study", targetId = "work")

        assertEquals(listOf("personal", "study", "work"), moved.map { it.id })
        assertEquals(profiles, reorderProfiles(moved, "missing", "work"))
    }

    @Test
    fun defaultProfileCannotBeDraggedBelowOtherProfiles() {
        val profiles = listOf(
            BrowserProfile("personal", "Personal", 1, "personal", isDefault = true),
            BrowserProfile("work", "Work", 2, "work")
        )

        assertEquals(profiles, reorderProfiles(profiles, "personal", "work"))
        assertEquals(
            listOf("personal", "work"),
            reorderProfiles(profiles, "work", "personal").map { it.id }
        )
    }

    @Test
    fun tabReorderStaysInsideOwningProfile() {
        val tabs = listOf(
            BrowserTab("a1", "a", "a"),
            BrowserTab("b1", "b", "b"),
            BrowserTab("a2", "a", "a"),
            BrowserTab("b2", "b", "b")
        )

        val moved = reorderTabsWithinProfile(tabs, "a", "a1", "a2")

        assertEquals(listOf("b1", "a2", "a1", "b2"), moved.map { it.id })
        assertEquals(tabs, reorderTabsWithinProfile(tabs, "a", "b1", "a2"))
    }

    @Test
    fun scriptImportAcceptsSupportedTextExtensionsButNotBinaryArchives() {
        listOf("custom.js", "module.mjs", "legacy.cjs", "script.user.js", "script.javascript", "script.txt")
            .forEach { assertTrue(isSupportedUserScriptFileName(it)) }
        assertFalse(isSupportedUserScriptFileName("script.zip"))
        assertFalse(isSupportedUserScriptFileName("photo.png"))
    }

    @Test
    fun userscriptHeaderIsPreservedAndMetadataIsReadWithoutASetupWizard() {
        val source = """
            // ==UserScript==
            // @name        Reader helper
            // @match       https://example.com/*
            // @grant       none
            // ==/UserScript==
            document.documentElement.dataset.mila = "ready";
        """.trimIndent()

        val parsed = parseUserScriptImportMetadata(source, "reader.txt")

        assertEquals("Reader helper", parsed.name)
        assertEquals("https://example.com/*", parsed.matchPattern)
        assertTrue(parsed.header.contains("@grant       none"))
        assertTrue(parsed.header.endsWith("// ==/UserScript=="))
    }

    @Test
    fun scriptWithoutHeaderGetsSafeDisabledImportDefaults() {
        val parsed = parseUserScriptImportMetadata("console.log('hello')", "hello.js")
        assertEquals("hello", parsed.name)
        assertEquals(null, parsed.matchPattern)
        assertEquals("", parsed.header)
    }
}
