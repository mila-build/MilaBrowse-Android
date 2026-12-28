package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRefreshSelectionStateTest {
    @Test
    fun activeTabShowsOnlyItsOwnRefreshState() {
        val refreshingTabs = setOf("personal-tab", "work-tab")

        assertTrue(isPageRefreshActiveForTab("personal-tab", refreshingTabs))
        assertTrue(isPageRefreshActiveForTab("work-tab", refreshingTabs))
        assertFalse(isPageRefreshActiveForTab("another-tab", refreshingTabs))
    }

    @Test
    fun blankSelectionNeverShowsRefreshState() {
        assertFalse(isPageRefreshActiveForTab("", setOf("personal-tab")))
        assertFalse(isPageRefreshActiveForTab("   ", emptySet()))
    }
}
