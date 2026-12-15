package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTabLifecycleTest {
    @Test
    fun selectedTabCreatesItsWebViewOnColdStart() {
        assertTrue(shouldCreateWebViewForTab(hasExistingView = false, isSelected = true))
    }

    @Test
    fun inactivePersistedTabDoesNotCreateAWebViewBeforeSelection() {
        assertFalse(shouldCreateWebViewForTab(hasExistingView = false, isSelected = false))
    }

    @Test
    fun alreadyLiveInactiveTabKeepsItsWebViewAcrossTabSwitches() {
        assertTrue(shouldCreateWebViewForTab(hasExistingView = true, isSelected = false))
    }

    @Test
    fun onlyInactiveRegularTabsWithSavedStateRestoreAfterRendererLoss() {
        assertTrue(
            shouldRestoreTabAfterBackgroundRendererLoss(
                isSelectedTab = false,
                hasSavedNavigationState = true,
                privateMode = false
            )
        )
        assertFalse(
            shouldRestoreTabAfterBackgroundRendererLoss(
                isSelectedTab = true,
                hasSavedNavigationState = true,
                privateMode = false
            )
        )
        assertFalse(
            shouldRestoreTabAfterBackgroundRendererLoss(
                isSelectedTab = false,
                hasSavedNavigationState = false,
                privateMode = false
            )
        )
        assertFalse(
            shouldRestoreTabAfterBackgroundRendererLoss(
                isSelectedTab = false,
                hasSavedNavigationState = true,
                privateMode = true
            )
        )
    }
}
