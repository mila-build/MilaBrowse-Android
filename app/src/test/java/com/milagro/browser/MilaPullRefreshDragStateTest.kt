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
    fun enabledIdlePageCanStartRefresh() {
        assertTrue(shouldStartMilaPullRefresh(enabled = true, refreshing = false))
    }

    @Test
    fun refreshGestureOnlyInterceptsDownwardPullAtPageTop() {
        assertTrue(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 2f,
                distanceY = 40f,
                touchSlop = 8f
            )
        )
    }

    @Test
    fun scrollingPageNeverHandsItsGestureToRefresh() {
        assertFalse(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = true,
                distanceX = 0f,
                distanceY = 80f,
                touchSlop = 8f
            )
        )
    }

    @Test
    fun horizontalAndUpwardGesturesRemainWebViewGestures() {
        assertFalse(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 70f,
                distanceY = 20f,
                touchSlop = 8f
            )
        )
        assertFalse(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 0f,
                distanceY = -40f,
                touchSlop = 8f
            )
        )
    }

    @Test
    fun disabledWhileReloadingRemainsBlocked() {
        assertFalse(shouldStartMilaPullRefresh(enabled = false, refreshing = true))
    }
}
