package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaPullRefreshDragStateTest {
    @Test
    fun refreshArrowHeadAppearsOnlyNearTheCompletedMToArrowMorph() {
        assertEquals(0f, milaPullRefreshArrowHeadProgress(0f), 0f)
        assertEquals(0f, milaPullRefreshArrowHeadProgress(0.72f), 0f)
        assertEquals(0.5f, milaPullRefreshArrowHeadProgress(0.86f), 0.01f)
        assertEquals(1f, milaPullRefreshArrowHeadProgress(1f), 0f)
        assertEquals(1f, milaPullRefreshArrowHeadProgress(1.15f), 0f)
    }

    @Test
    fun originalRefreshThresholdIsOneHundredFourDpAcrossDensities() {
        assertEquals(104f, milaPullRefreshThresholdPx(1f), 0f)
        assertEquals(286f, milaPullRefreshThresholdPx(2.75f), 0f)
    }

    @Test
    fun pullProgressTracksFingerDistanceDirectly() {
        val drag = MilaPullRefreshDragState(8f, 104f, 119.6f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 52f))
        assertEquals(52f, drag.pullDistancePx, 0.001f)
        assertEquals(0.5f, drag.displayFraction, 0.001f)
        assertFalse(drag.release())
    }

    @Test
    fun refreshTriggersAtTheOriginalOneHundredFourDpPullDistance() {
        val drag = MilaPullRefreshDragState(8f, 104f, 119.6f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 104f))
        assertEquals(104f, drag.pullDistancePx, 0.001f)
        assertTrue(drag.release())
    }

    @Test
    fun originalMorphStopsAtTheCompletedArrowWithOnlySmallPullOvertravel() {
        assertEquals(1f, milaPullRefreshDisplayFraction(104f, 104f), 0.001f)
        assertEquals(1.15f, milaPullRefreshDisplayFraction(119.6f, 104f), 0.001f)
        assertEquals(1.15f, milaPullRefreshDisplayFraction(240f, 104f), 0.001f)
        assertEquals(1f, milaPullRefreshMorphFraction(1f), 0f)
        assertEquals(1f, milaPullRefreshMorphFraction(1.15f), 0f)
    }

    @Test
    fun belowThresholdReleaseDoesNotRefresh() {
        val drag = MilaPullRefreshDragState(8f, 104f, 119.6f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 103f))
        assertFalse(drag.release())
    }

    @Test
    fun reversingToTheTouchStartCancelsRefresh() {
        val drag = MilaPullRefreshDragState(8f, 104f, 119.6f)
        drag.begin(12f, 10f, true)
        assertTrue(drag.shouldIntercept(14f, 120f))
        assertTrue(drag.isDragging)
        drag.update(10f)
        assertEquals(0f, drag.pullDistancePx, 0f)
        assertFalse(drag.release())
    }

    @Test
    fun refreshRequiresClearVerticalDominanceNotADiagonalSwipe() {
        assertTrue(shouldInterceptMilaPullRefresh(true, false, false, 20f, 50f, 8f))
        assertFalse(shouldInterceptMilaPullRefresh(true, false, false, 30f, 50f, 8f))
        assertFalse(shouldInterceptMilaPullRefresh(true, false, false, 50f, 50f, 8f))
        assertFalse(shouldInterceptMilaPullRefresh(true, false, false, 70f, 20f, 8f))
        assertFalse(shouldInterceptMilaPullRefresh(true, false, false, 0f, -40f, 8f))
    }

    @Test
    fun WebViewDisallowInterceptIsIgnoredOnlyForTopEdgeRefreshEligibleGestures() {
        assertTrue(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = true,
                refreshing = false, pullEligibleAtTouchStart = true
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = true,
                refreshing = false, pullEligibleAtTouchStart = false
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = false, enabled = true,
                refreshing = false, pullEligibleAtTouchStart = true
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = false,
                refreshing = false, pullEligibleAtTouchStart = true
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = true,
                refreshing = true, pullEligibleAtTouchStart = true
            )
        )
    }

    @Test
    fun scrollingPageNeverHandsGestureToRefresh() {
        assertFalse(shouldInterceptMilaPullRefresh(true, false, true, 0f, 120f, 8f))
    }

    @Test
    fun verticalTopEdgeGestureCanStartRefresh() {
        assertTrue(shouldInterceptMilaPullRefresh(true, false, false, 4f, 30f, 8f))
    }

    @Test
    fun gestureCannotStartWhileChildCanScrollUp() {
        val drag = MilaPullRefreshDragState(8f, 104f, 119.6f)
        drag.begin(0f, 0f, false)
        assertFalse(drag.shouldIntercept(0f, 200f))
    }

    @Test
    fun refreshGateRejectsDisabledAndConcurrentRefresh() {
        assertFalse(shouldStartMilaPullRefresh(false, false))
        assertFalse(shouldStartMilaPullRefresh(true, true))
        assertTrue(shouldStartMilaPullRefresh(true, false))
    }

    @Test
    fun browserPageVisibilityIsIndependentOfWebViewHostLifetime() {
        assertTrue(shouldKeepBrowserWebViewAttached(true, false))
        assertFalse(shouldKeepBrowserWebViewAttached(false, false))
        assertFalse(shouldKeepBrowserWebViewAttached(true, true))
    }

    @Test
    fun modalSheetDisablesRefreshWithoutHidingBrowserPage() {
        val visible = shouldKeepBrowserWebViewAttached(true, false)
        assertTrue(visible)
        assertFalse(shouldEnableBrowserPullRefresh(true, visible, true))
    }

    @Test
    fun refreshRequiresVisibleBrowserAndNoModalSheet() {
        assertTrue(shouldEnableBrowserPullRefresh(true, true, false))
        assertFalse(shouldEnableBrowserPullRefresh(false, true, false))
        assertFalse(shouldEnableBrowserPullRefresh(true, false, false))
    }
}
