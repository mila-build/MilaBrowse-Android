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
    fun diagonalGesturesRemainWithTheWebViewUnlessClearlyVertical() {
        assertFalse(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 40f,
                distanceY = 50f,
                touchSlop = 8f
            )
        )
        assertTrue(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 40f,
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
    fun dragRemainsCapturedAfterCrossingThresholdAndCanReverseToCancel() {
        val drag = MilaPullRefreshDragState(
            touchSlopPx = 8f,
            triggerDistancePx = 60f,
            maximumDistancePx = 120f
        )
        drag.begin(downX = 12f, downY = 10f, canPull = true)
        assertTrue(drag.shouldIntercept(currentX = 14f, currentY = 110f))
        assertTrue(drag.isDragging)
        drag.update(currentY = 35f)
        assertTrue(drag.pullDistancePx < 60f)
        assertFalse(drag.release(currentY = 35f))
    }

    @Test
    fun pullCannotBeginWhilePageCanScrollUp() {
        val drag = MilaPullRefreshDragState(
            touchSlopPx = 8f,
            triggerDistancePx = 60f,
            maximumDistancePx = 120f
        )
        drag.begin(downX = 0f, downY = 0f, canPull = false)
        assertFalse(drag.shouldIntercept(currentX = 0f, currentY = 100f))
    }

    @Test
    fun normalPullDistanceReachesRefreshThresholdWithoutOverstretch() {
        val drag = MilaPullRefreshDragState(
            touchSlopPx = 8f,
            triggerDistancePx = 64f,
            maximumDistancePx = 128f,
            resistance = 0.82f
        )
        drag.begin(downX = 0f, downY = 0f, canPull = true)
        assertTrue(drag.shouldIntercept(currentX = 0f, currentY = 90f))
        assertTrue(drag.release(currentY = 90f))
    }

    @Test
    fun pullBelowNormalRefreshThresholdDoesNotReload() {
        val drag = MilaPullRefreshDragState(
            touchSlopPx = 8f,
            triggerDistancePx = 64f,
            maximumDistancePx = 128f,
            resistance = 0.82f
        )
        drag.begin(downX = 0f, downY = 0f, canPull = true)
        assertTrue(drag.shouldIntercept(currentX = 0f, currentY = 80f))
        assertFalse(drag.release(currentY = 80f))
    }

    @Test
    fun disabledWhileReloadingRemainsBlocked() {
        assertFalse(shouldStartMilaPullRefresh(enabled = false, refreshing = true))
    }
}
