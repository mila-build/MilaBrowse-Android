package com.milagro.browser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaPullRefreshDragStateTest {
    @Test
    fun chromeTouchscreenOverscrollStartsAtFiftyDp() {
        assertTrue(chromePullRefreshStartThresholdPx(1f) == 50f)
        assertTrue(chromePullRefreshStartThresholdPx(2.75f) == 137.5f)
    }

    @Test
    fun chromeRefreshCompletionUsesTwentyFivePercentOfDisplaySize() {
        assertTrue(
            chromePullRefreshCompletionDistancePx(
                displayWidthPx = 1080,
                displayHeightPx = 2400,
                startThresholdPx = 150f
            ) == 450f
        )
        assertTrue(
            chromePullRefreshCompletionDistancePx(
                displayWidthPx = 2400,
                displayHeightPx = 1080,
                startThresholdPx = 150f
            ) == 450f
        )
    }

    @Test
    fun refreshIndicatorStartsOnlyAfterChromeOverscrollStartThreshold() {
        val drag = MilaPullRefreshDragState(
            touchSlopPx = 8f,
            startThresholdPx = 50f,
            triggerDistancePx = 150f,
            maximumDistancePx = 180f,
            resistance = 1f
        )
        drag.begin(downX = 0f, downY = 0f, canPull = true)
        assertFalse(drag.shouldIntercept(currentX = 0f, currentY = 58f))
        assertTrue(drag.shouldIntercept(currentX = 0f, currentY = 59f))
        assertTrue(drag.pullDistancePx in 0.9f..1.1f)
        assertFalse(drag.release(currentY = 59f))
    }

    @Test
    fun chromeRefreshCompletesAtQuarterDisplayOverscroll() {
        val drag = MilaPullRefreshDragState(
            touchSlopPx = 8f,
            startThresholdPx = 50f,
            triggerDistancePx = 150f,
            maximumDistancePx = 180f,
            resistance = 1f
        )
        drag.begin(downX = 0f, downY = 0f, canPull = true)
        assertTrue(drag.shouldIntercept(currentX = 0f, currentY = 208f))
        assertTrue(drag.release(currentY = 208f))
    }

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
    fun chromeStartThresholdIsAppliedBeforeGestureOwnershipChanges() {
        assertFalse(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 0f,
                distanceY = 58f,
                touchSlop = 58f
            )
        )
        assertTrue(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 0f,
                distanceY = 59f,
                touchSlop = 58f
            )
        )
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
    fun chromeUsesVerticalOverscrollWhenVerticalMovementExceedsHorizontal() {
        assertTrue(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 40f,
                distanceY = 50f,
                touchSlop = 8f
            )
        )
        assertFalse(
            shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = 50f,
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

    @Test
    fun openingProfilesKeepsTheBrowserWebViewHostMounted() {
        assertTrue(
            shouldKeepBrowserWebViewAttached(
                isBrowserScreen = true,
                isNewTab = false
            )
        )
    }

    @Test
    fun leavingBrowserRouteOrShowingNewTabDoesNotKeepWebPageHostMounted() {
        assertFalse(
            shouldKeepBrowserWebViewAttached(
                isBrowserScreen = false,
                isNewTab = false
            )
        )
        assertFalse(
            shouldKeepBrowserWebViewAttached(
                isBrowserScreen = true,
                isNewTab = true
            )
        )
    }

    @Test
    fun modalSheetDisablesPullRefreshWithoutDetachingThePage() {
        val browserPageMounted = shouldKeepBrowserWebViewAttached(
            isBrowserScreen = true,
            isNewTab = false
        )
        assertTrue(browserPageMounted)
        assertFalse(
            shouldEnableBrowserPullRefresh(
                swipeRefreshEnabled = true,
                browserPageMounted = browserPageMounted,
                hasModalSheet = true
            )
        )
    }

    @Test
    fun pullRefreshIsEnabledOnlyForVisibleBrowserPageWithoutModalSheet() {
        assertTrue(
            shouldEnableBrowserPullRefresh(
                swipeRefreshEnabled = true,
                browserPageMounted = true,
                hasModalSheet = false
            )
        )
        assertFalse(
            shouldEnableBrowserPullRefresh(
                swipeRefreshEnabled = false,
                browserPageMounted = true,
                hasModalSheet = false
            )
        )
        assertFalse(
            shouldEnableBrowserPullRefresh(
                swipeRefreshEnabled = true,
                browserPageMounted = false,
                hasModalSheet = false
            )
        )
    }
}
