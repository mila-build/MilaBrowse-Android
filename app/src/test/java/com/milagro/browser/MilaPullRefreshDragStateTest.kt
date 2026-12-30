package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MilaPullRefreshDragStateTest {
    @Test
    fun expressiveIndicatorStateTracksPullOvershootAndReturnsToIdle() {
        val state = MilaPullRefreshIndicatorState(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        assertEquals(0f, state.distanceFraction, 0f)

        state.updateDistanceFraction(0.5f)
        assertEquals(0.5f, state.distanceFraction, 0f)

        state.updateDistanceFraction(1.15f)
        assertEquals(1.15f, state.distanceFraction, 0f)

        state.updateDistanceFraction(0f)
        assertEquals(0f, state.distanceFraction, 0f)
        assertFalse(state.isAnimating)

        state.updateDistanceFraction(0.7f)
        state.updateDistanceFraction(0.3f)
        assertEquals(0.3f, state.distanceFraction, 0f)
        assertFalse(state.isAnimating)
    }

    @Test
    fun reducedMotionSnapsPullIndicatorSettleWithoutStartingAnAnimation() {
        val state = MilaPullRefreshIndicatorState(
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        state.setReducedMotionEnabled(true)
        state.updateDistanceFraction(0.75f)
        state.animateToHiddenAsync()
        assertEquals(0f, state.distanceFraction, 0f)
        assertFalse(state.isAnimating)
    }

    @Test
    fun ordinaryToolbarReloadDoesNotActivateThePullIndicator() {
        assertEquals(0f, milaPullRefreshIndicatorSyncFraction(true, false), 0f)
        assertEquals(1f, milaPullRefreshIndicatorSyncFraction(true, true), 0f)
        assertEquals(0f, milaPullRefreshIndicatorSyncFraction(false, true), 0f)
    }

    @Test
    fun expressiveMorphUsesFortyDpShapeInsideFiftyDpOverlay() {
        assertEquals(40f, MILA_PULL_REFRESH_INDICATOR_SIZE_DP, 0f)
        assertEquals(50f, MILA_PULL_REFRESH_OVERLAY_HEIGHT_DP, 0f)
        assertEquals(-40f, milaPullRefreshIndicatorOffsetDp(0f), 0f)
        assertEquals(-15f, milaPullRefreshIndicatorOffsetDp(0.5f), 0f)
        assertEquals(10f, milaPullRefreshIndicatorOffsetDp(1f), 0f)
        assertEquals(10f, milaPullRefreshIndicatorOffsetDp(1.15f), 0f)
    }

    @Test
    fun expressiveContainedMorphTracksThePullAndUsesTheMaterialThresholdOffset() {
        assertEquals(0f, milaPullRefreshMorphFraction(0f), 0f)
        assertEquals(0.5f, milaPullRefreshMorphFraction(0.5f), 0f)
        assertEquals(1f, milaPullRefreshMorphFraction(1.15f), 0f)
        assertEquals(-40f, milaPullRefreshIndicatorOffsetDp(0f), 0f)
        assertEquals(-15f, milaPullRefreshIndicatorOffsetDp(0.5f), 0f)
        assertEquals(10f, milaPullRefreshIndicatorOffsetDp(1f), 0f)
        assertEquals(10f, milaPullRefreshIndicatorOffsetDp(1.15f), 0f)
    }

    @Test
    fun expressiveRefreshThresholdMatchesMaterialThreeAcrossDensities() {
        assertEquals(80f, milaPullRefreshThresholdPx(1f), 0f)
        assertEquals(220f, milaPullRefreshThresholdPx(2.75f), 0f)
    }

    @Test
    fun pullProgressTracksFingerDistanceDirectly() {
        val drag = MilaPullRefreshDragState(8f, 80f, 92f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 40f))
        assertEquals(40f, drag.pullDistancePx, 0.001f)
        assertEquals(0.5f, drag.displayFraction, 0.001f)
        assertFalse(drag.release())
    }

    @Test
    fun refreshTriggersAtMaterialThreeEightyDpPullDistance() {
        val drag = MilaPullRefreshDragState(8f, 80f, 92f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 80f))
        assertEquals(80f, drag.pullDistancePx, 0.001f)
        assertTrue(drag.release())
    }

    @Test
    fun expressiveMorphStopsAtTheCompletedShapeWithOnlySmallPullOvertravel() {
        assertEquals(1f, milaPullRefreshDisplayFraction(80f, 80f), 0.001f)
        assertEquals(1.15f, milaPullRefreshDisplayFraction(92f, 80f), 0.001f)
        assertEquals(1.15f, milaPullRefreshDisplayFraction(240f, 80f), 0.001f)
        assertEquals(1f, milaPullRefreshMorphFraction(1f), 0f)
        assertEquals(1f, milaPullRefreshMorphFraction(1.15f), 0f)
    }

    @Test
    fun belowThresholdReleaseDoesNotRefresh() {
        val drag = MilaPullRefreshDragState(8f, 80f, 92f)
        drag.begin(0f, 0f, true)
        assertTrue(drag.shouldIntercept(0f, 79f))
        assertFalse(drag.release())
    }

    @Test
    fun reversingToTheTouchStartCancelsRefresh() {
        val drag = MilaPullRefreshDragState(8f, 80f, 92f)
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
    fun WebViewDisallowInterceptCannotBlockTheAsynchronousPageBoundaryProbe() {
        // The parent remains eligible until ACTION_MOVE can read the JS report.
        assertTrue(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = true, refreshing = false
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = false, enabled = true, refreshing = false
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = false, refreshing = false
            )
        )
        assertFalse(
            shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = true, enabled = true, refreshing = true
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
        val drag = MilaPullRefreshDragState(8f, 80f, 92f)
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
