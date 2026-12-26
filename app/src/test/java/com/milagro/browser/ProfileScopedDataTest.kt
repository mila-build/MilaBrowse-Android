package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileScopedDataTest {
    @Test
    fun profileActiveTabMapWinsOverStaleLegacyActiveTabId() {
        val tabs = listOf(
            BrowserTab("new", "personal", "mila_profile_personal", "https://new.example"),
            BrowserTab("old", "personal", "mila_profile_personal", "https://old.example"),
            BrowserTab("work", "work", "mila_profile_work", "https://work.example"),
            BrowserTab("private", "personal", "private", "https://private.example", isPrivate = true)
        )

        assertEquals(
            "new",
            restoreActiveTabForProfile(tabs, "personal", "new", "old")?.id
        )
        assertEquals(
            "old",
            restoreActiveTabForProfile(tabs, "personal", null, "old")?.id
        )
        assertEquals(
            "new",
            restoreActiveTabForProfile(tabs, "personal", "missing", "private")?.id
        )
        assertEquals(
            "work",
            restoreActiveTabForProfile(tabs, "work", null, "old")?.id
        )
        assertEquals(
            null,
            restoreActiveTabForProfile(tabs, "missing", null, null)
        )
    }

    @Test
    fun bookmarksAndHistoryOnlyReturnRecordsForTheActiveProfile() {
        val bookmarks = listOf(
            MilaBookmark("p1", "personal", "Personal page", "https://personal.example"),
            MilaBookmark("p2", "work", "Work page", "https://work.example")
        )
        val history = listOf(
            MilaHistoryItem("h1", "personal", "Personal page", "https://personal.example", 1L),
            MilaHistoryItem("h2", "work", "Work page", "https://work.example", 2L)
        )

        assertEquals(listOf("p1"), bookmarksForProfile(bookmarks, "personal").map { it.id })
        assertEquals(listOf("p2"), bookmarksForProfile(bookmarks, "work").map { it.id })
        assertEquals(listOf("h1"), historyForProfile(history, "personal").map { it.id })
        assertEquals(listOf("h2"), historyForProfile(history, "work").map { it.id })
    }

    @Test
    fun downloadsAreVisibleOnlyInsideTheirOwningProfile() {
        val systemQueue = listOf(
            MilaDownload(1L, "Personal file", "https://personal.example/file", "Queued", "personal"),
            MilaDownload(2L, "Work file", "https://work.example/file", "Complete", "work"),
            MilaDownload(3L, "Private file", "https://private.example/file", "Downloading", "private")
        )

        assertEquals(listOf(1L), downloadsForProfile(systemQueue, "personal").map { it.id })
        assertEquals(listOf(2L), downloadsForProfile(systemQueue, "work").map { it.id })
        assertEquals(listOf(3L), downloadsForProfile(systemQueue, "private").map { it.id })
        assertEquals(emptyList<Long>(), downloadsForProfile(systemQueue, "missing").map { it.id })
    }

    @Test
    fun downloadedFileNamesCannotInjectPathsOrControlCharacters() {
        assertEquals("report.pdf", safeDownloadFileName("../../report.pdf"))
        assertEquals("report.pdf", safeDownloadFileName(".."+92.toChar()+"private"+92.toChar()+"report.pdf"))
        assertEquals("download", safeDownloadFileName("../../"))
        assertEquals("name___bad.pdf", safeDownloadFileName("name\r\n_bad.pdf"))
    }

    @Test
    fun historyRemovalAndClearOnlyAffectTheSelectedProfile() {
        val history = listOf(
            MilaHistoryItem("h1", "personal", "Personal one", "https://one.example", 1L),
            MilaHistoryItem("h2", "work", "Work page", "https://work.example", 2L),
            MilaHistoryItem("h3", "personal", "Personal two", "https://two.example", 3L)
        )

        val withoutOneVisit = withoutHistoryEntryForProfile(history, "h1", "personal")
        assertEquals(listOf("h2", "h3"), withoutOneVisit.map { it.id })
        assertEquals(listOf("h1", "h3"), withoutHistoryForProfile(history, "work").map { it.id })
        assertEquals(listOf("h2"), withoutHistoryForProfile(history, "personal").map { it.id })
        assertEquals(listOf("h1", "h2", "h3"), history.map { it.id })
    }

    @Test
    fun historySearchMatchesTitlesAndUrlsCaseInsensitively() {
        val history = listOf(
            MilaHistoryItem("h1", "personal", "Android Documentation", "https://developer.android.com", 1L),
            MilaHistoryItem("h2", "personal", "Compose guide", "https://example.test/compose", 2L),
            MilaHistoryItem("h3", "personal", "Shopping", "https://shop.example.test", 3L)
        )

        assertEquals(listOf("h1"), filterHistoryItems(history, "ANDROID").map { it.id })
        assertEquals(listOf("h2"), filterHistoryItems(history, "EXAMPLE.TEST/COMPOSE").map { it.id })
        assertEquals(listOf("h1", "h2", "h3"), filterHistoryItems(history, "  ").map { it.id })
        assertEquals(emptyList<MilaHistoryItem>(), filterHistoryItems(history, "missing").map { it })
    }

    @Test
    fun scriptsStayProfileScopedUnlessExplicitlyGlobal() {
        val scripts = listOf(
            MilaUserScript("s1", "personal", "Personal", "https://personal.example/*", "1"),
            MilaUserScript("s2", "work", "Work", "https://work.example/*", "2"),
            MilaUserScript("s3", "global", "Legacy global", "https://example.test/*", "3")
        )

        assertEquals(listOf("s1"), scriptsForProfile(scripts, "personal").map { it.id })
        assertEquals(listOf("s2"), scriptsForProfile(scripts, "work").map { it.id })
        assertEquals("personal", normalizeStoredScriptProfile("global", false, "personal"))
        assertEquals("work", normalizeStoredScriptProfile("global", false, "work"))
        assertEquals("global", normalizeStoredScriptProfile("global", true, "personal"))
    }
}
