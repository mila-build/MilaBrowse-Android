package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileScopedDataTest {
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
    fun downloadsOnlyAppearInTheirOwningProfile() {
        val downloads = listOf(
            MilaDownload(1L, "Personal file", "https://personal.example/file", "Queued", "personal"),
            MilaDownload(2L, "Work file", "https://work.example/file", "Queued", "work"),
            MilaDownload(3L, "Private file", "https://private.example/file", "Queued", "private")
        )

        assertEquals(listOf(1L), downloadsForProfile(downloads, "personal").map { it.id })
        assertEquals(listOf(2L), downloadsForProfile(downloads, "work").map { it.id })
        assertEquals(listOf(3L), downloadsForProfile(downloads, "private").map { it.id })
    }

    @Test
    fun profileDownloadDirectoriesCannotEscapeTheAppDownloadsRoot() {
        assertEquals("personal", profileDownloadDirectoryName("personal"))
        assertEquals("private", profileDownloadDirectoryName("private"))
        assertEquals("profile_bad_id", profileDownloadDirectoryName("profile/bad id"))
        assertEquals("profile", profileDownloadDirectoryName(".."))
        assertEquals("profile", profileDownloadDirectoryName("..."))
    }

    @Test
    fun downloadedFileNamesCannotInjectPathsOrControlCharacters() {
        assertEquals("report.pdf", safeDownloadFileName("../../report.pdf"))
        assertEquals("report.pdf", safeDownloadFileName(".."+92.toChar()+"private"+92.toChar()+"report.pdf"))
        assertEquals("download", safeDownloadFileName("../../"))
        assertEquals("name___bad.pdf", safeDownloadFileName("name\r\n_bad.pdf"))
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
