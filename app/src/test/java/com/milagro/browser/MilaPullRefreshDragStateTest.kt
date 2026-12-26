package com.milagro.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilaPullRefreshDragStateTest {
    private fun state() = MilaPullRefreshDragState(
        touchSlopPx = 10f,
        triggerDistancePx = 50f,
        maximumDistancePx = 90f,
        resistance = 0.5f
    )

    @Test
    fun doesNotInterceptUntilDownwardVerticalSlopIsPassed() {
        val gesture = state()
        gesture.begin(downX = 100f, downY = 100f, canPull = true)

        assertFalse(gesture.shouldIntercept(currentX = 100f, currentY = 109f))
        assertFalse(gesture.isDragging)

        assertTrue(gesture.shouldIntercept(currentX = 104f, currentY = 112f))
        assertTrue(gesture.isDragging)
        assertEquals(1f, gesture.pullDistancePx, 0.001f)
    }

    @Test
    fun horizontalSwipeDoesNotStartRefreshGesture() {
        val gesture = state()
        gesture.begin(downX = 10f, downY = 20f, canPull = true)

        assertFalse(gesture.shouldIntercept(currentX = 40f, currentY = 35f))
        assertFalse(gesture.isDragging)
    }

    @Test
    fun pageThatCanStillScrollUpKeepsItsOwnGesture() {
        val gesture = state()
        gesture.begin(downX = 10f, downY = 20f, canPull = false)

        assertFalse(gesture.shouldIntercept(currentX = 10f, currentY = 180f))
        assertFalse(gesture.isDragging)
    }

    @Test
    fun reversingTheFingerBeforeReleaseReducesDistanceWithoutCancellingCapture() {
        val gesture = state()
        gesture.begin(downX = 50f, downY = 100f, canPull = true)

        assertTrue(gesture.shouldIntercept(currentX = 50f, currentY = 220f))
        assertEquals(55f, gesture.pullDistancePx, 0.001f)

        // The finger moves back toward its starting point without being lifted.
        assertTrue(gesture.shouldIntercept(currentX = 51f, currentY = 160f))
        assertTrue(gesture.isDragging)
        assertEquals(25f, gesture.pullDistancePx, 0.001f)

        // Release below the threshold must not refresh.
        assertFalse(gesture.release(currentY = 150f))
        assertFalse(gesture.isDragging)
        assertEquals(0f, gesture.pullDistancePx, 0.001f)
    }

    @Test
    fun onlyReleaseAtOrAboveThresholdStartsRefresh() {
        val gesture = state()
        gesture.begin(downX = 0f, downY = 0f, canPull = true)

        assertTrue(gesture.shouldIntercept(currentX = 0f, currentY = 110f))
        assertFalse(gesture.release(currentY = 105f))

        gesture.begin(downX = 0f, downY = 0f, canPull = true)
        assertTrue(gesture.shouldIntercept(currentX = 0f, currentY = 120f))
        assertTrue(gesture.release(currentY = 120f))
    }

    @Test
    fun pullDistanceIsBoundedAndCancelResetsTheGesture() {
        val gesture = state()
        gesture.begin(downX = 0f, downY = 0f, canPull = true)

        assertTrue(gesture.shouldIntercept(currentX = 0f, currentY = 1000f))
        assertEquals(90f, gesture.pullDistancePx, 0.001f)

        gesture.cancel()
        assertFalse(gesture.canPull)
        assertFalse(gesture.isDragging)
        assertEquals(0f, gesture.pullDistancePx, 0.001f)
    }
}