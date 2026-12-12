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
    fun scriptsStayProfileScopedUnlessExplicitlyGlobal() {
        val scripts = listOf(
            MilaUserScript("s1", "personal", "Personal", "https://personal.example/*", "1"),
            MilaUserScript("s2", "work", "Work", "https://work.example/*", "2"),
            MilaUserScript("s3", "global", "Global", "https://example.test/*", "3")
        )

        assertEquals(
            listOf("s1", "s3"),
            scriptsForProfile(scripts, "personal").map { it.id }
        )
        assertEquals(
            listOf("s2", "s3"),
            scriptsForProfile(scripts, "work").map { it.id }
        )
    }
}
