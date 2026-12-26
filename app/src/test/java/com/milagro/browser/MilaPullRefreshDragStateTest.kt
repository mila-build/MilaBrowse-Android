package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaPullRefreshDragStateTest {
    @Test
    fun disabledSettingNeverStartsRefresh() {
        assertFalse(shouldStartMilaPullRefresh(enabled = false, refreshing = false))
    }

    @Test
    fun anExistingPageReloadCannotBeStartedAgain() {
        assertFalse(shouldStartMilaPullRefresh(enabled = true, refreshing = true))
    }

    @Test
    fun enabledIdlePageCanStartNativeSwipeRefresh() {
        assertTrue(shouldStartMilaPullRefresh(enabled = true, refreshing = false))
    }

    @Test
    fun disabledWhileReloadingRemainsBlocked() {
        assertFalse(shouldStartMilaPullRefresh(enabled = false, refreshing = true))
    }
}
