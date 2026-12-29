package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaPullRefreshDragStateTest {
    @Test
    fun expressiveThresholdUsesEightyDpAcrossDensities() {
        assertEquals(80f, milaPullRefreshThresholdPx(1f), 0f)
        assertEquals(220f, milaPullRefreshThresholdPx(2.75f), 0f)
    }

    @Test
    fun pullUsesHalfTheFingerDistanceAfterTouchSlop() {
        val drag = MilaPullRefreshDragState(8f, 80f, 240f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 88f))
        assertEquals(40f, drag.pullDistancePx, 0.001f)
        assertEquals(0.5f, drag.displayFraction, 0.001f)
        assertFalse(drag.release())
    }

    @Test
    fun refreshTriggersAtTheAdjustedThreshold() {
        val drag = MilaPullRefreshDragState(8f, 80f, 240f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 168f))
        assertEquals(80f, drag.pullDistancePx, 0.001f)
        assertTrue(drag.release())
    }

    @Test
    fun overshootUsesBoundedNonlinearTension() {
        assertEquals(1f, milaPullRefreshDisplayFraction(80f, 80f), 0.001f)
        assertEquals(1.4375f, milaPullRefreshDisplayFraction(120f, 80f), 0.001f)
        assertEquals(2f, milaPullRefreshDisplayFraction(240f, 80f), 0.001f)
        assertEquals(2f, milaPullRefreshDisplayFraction(400f, 80f), 0.001f)
    }

    @Test
    fun indicatorOffsetTracksPullDistance() {
        assertEquals(-64f, milaPullRefreshIndicatorOffsetPx(0f, 80f, 64f), 0f)
        assertEquals(16f, milaPullRefreshIndicatorOffsetPx(1f, 80f, 64f), 0f)
        assertEquals(96f, milaPullRefreshIndicatorOffsetPx(2f, 80f, 64f), 0f)
    }

    @Test
    fun MShapeMorphProgressIsClampedToTheRefreshArrow() {
        assertEquals(0f, milaPullRefreshMorphFraction(0f), 0f)
        assertEquals(0.5f, milaPullRefreshMorphFraction(0.5f), 0f)
        assertEquals(1f, milaPullRefreshMorphFraction(1f), 0f)
        assertEquals(1f, milaPullRefreshMorphFraction(1.8f), 0f)
    }

    @Test
    fun overscrollRotationIsBoundedAfterTheMHasMorphed() {
        assertEquals(0f, milaPullRefreshOvershootRotationDegrees(0.9f), 0f)
        assertEquals(0f, milaPullRefreshOvershootRotationDegrees(1f), 0f)
        assertEquals(45f, milaPullRefreshOvershootRotationDegrees(1.5f), 0f)
        assertEquals(90f, milaPullRefreshOvershootRotationDegrees(2f), 0f)
        assertEquals(90f, milaPullRefreshOvershootRotationDegrees(3f), 0f)
    }

    @Test
    fun belowThresholdReleaseDoesNotRefresh() {
        val drag = MilaPullRefreshDragState(8f, 80f, 240f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 167f))
        assertFalse(drag.release())
    }

    @Test
    fun reversingPullBeforeReleaseCancelsRefresh() {
        val drag = MilaPullRefreshDragState(8f, 80f, 240f)
        drag.begin(12f, 10f, true)
        assertTrue(drag.shouldIntercept(14f, 190f))
        assertTrue(drag.isDragging)
        // Return to the original touch-slop boundary; no adjusted pull remains.
        drag.update(18f)
        assertEquals(0f, drag.pullDistancePx, 0f)
        assertFalse(drag.release())
    }

    @Test
    fun refreshGateRejectsDisabledAndConcurrentRefresh() {
        assertFalse(shouldStartMilaPullRefresh(false, false))
        assertFalse(shouldStartMilaPullRefresh(true, true))
        assertTrue(shouldStartMilaPullRefresh(true, false))
    }

    @Test
    fun horizontalAndUpwardGesturesRemainWebViewGestures() {
        assertFalse(shouldInterceptMilaPullRefresh(true, false, false, 70f, 20f, 8f))
        assertFalse(shouldInterceptMilaPullRefresh(true, false, false, 0f, -40f, 8f))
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
        val drag = MilaPullRefreshDragState(8f, 80f, 240f)
        drag.begin(0f, 0f, false)
        assertFalse(drag.shouldIntercept(0f, 200f))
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
