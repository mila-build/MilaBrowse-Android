package com.milagro.browser

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val MILA_PULL_REFRESH_VERTICAL_DOMINANCE = 1.73f

/**
 * Edge-pull host for the active WebView.
 *
 * Only the indicator follows the finger. contentHost keeps the same bounds and
 * position throughout the gesture, so the WebView viewport and browser chrome
 * do not resize or translate. Pull distance drives the Material 3 Expressive
 * seven-shape morph indicator in the Compose layer.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onPullProgress: (Float) -> Unit,
    private val onPullFinished: () -> Unit,
    private val onRefresh: () -> Unit
) : FrameLayout(context) {

    val contentHost = FrameLayout(context)

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    // Match a normal browser pull distance. The gesture state applies resistance
    // after touch slop, so 64 dp here needs about 86 dp of finger travel, not 120 dp.
    private val triggerDistance = 64f * density
    private val maximumPullDistance = 128f * density
    private val gesture = MilaPullRefreshDragState(
        touchSlopPx = touchSlop,
        triggerDistancePx = triggerDistance,
        maximumDistancePx = maximumPullDistance,
        resistance = 0.82f
    )

    private var refreshing = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    init {
        clipChildren = true
        clipToPadding = true
        addView(
            contentHost,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )
    }

    fun syncRefreshing(value: Boolean) {
        refreshing = value
        if (value) {
            gesture.cancel()
            activePointerId = MotionEvent.INVALID_POINTER_ID
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                gesture.begin(
                    downX = event.x,
                    downY = event.y,
                    canPull = !runCatching { canChildScrollUp() }.getOrDefault(true)
                )
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    gesture.cancel()
                    return false
                }
                if (!gesture.isDragging) {
                    gesture.updateCanPull(
                        canPull = !runCatching { canChildScrollUp() }.getOrDefault(true)
                    )
                }
                val intercept = gesture.shouldIntercept(
                    currentX = event.getX(pointerIndex),
                    currentY = event.getY(pointerIndex)
                )
                if (intercept) emitPullProgress(gesture.pullDistancePx)
                return intercept
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) cancelPull()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!gesture.isDragging) {
                    gesture.cancel()
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                }
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    cancelPull()
                    return true
                }
                gesture.update(event.getY(pointerIndex))
                emitPullProgress(gesture.pullDistancePx)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) cancelPull()
                return true
            }

            MotionEvent.ACTION_UP -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                val shouldRefresh = if (pointerIndex >= 0) {
                    gesture.update(event.getY(pointerIndex))
                    emitPullProgress(gesture.pullDistancePx)
                    gesture.release(event.getY(pointerIndex))
                } else {
                    gesture.cancel()
                    false
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (shouldRefresh && isEnabled && !refreshing) {
                    refreshing = true
                    onPullProgress(1f)
                    onRefresh()
                } else {
                    onPullFinished()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPull()
                return true
            }
        }
        return gesture.isDragging
    }

    /**
     * WebView asks ancestors not to intercept at touch-down. Respect that while
     * the page can scroll; at the top edge keep the refresh recognizer eligible.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && gesture.canPull) return
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun emitPullProgress(distancePx: Float) {
        onPullProgress((distancePx / triggerDistance).coerceAtLeast(0f))
    }

    private fun cancelPull() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        onPullFinished()
    }

    override fun onDetachedFromWindow() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        super.onDetachedFromWindow()
    }
}

/** Shared gesture policy remains unit-testable without an Android View. */
internal fun shouldStartMilaPullRefresh(enabled: Boolean, refreshing: Boolean): Boolean =
    enabled && !refreshing

internal fun shouldInterceptMilaPullRefresh(
    enabled: Boolean,
    refreshing: Boolean,
    childCanScrollUp: Boolean,
    distanceX: Float,
    distanceY: Float,
    touchSlop: Float
): Boolean = enabled &&
    !refreshing &&
    !childCanScrollUp &&
    distanceY > touchSlop &&
    distanceY > abs(distanceX) * MILA_PULL_REFRESH_VERTICAL_DOMINANCE

/**
 * Single-pointer downward drag state. It remains captured after the pull
 * threshold is crossed so reversing the finger can cancel refresh naturally.
 */
internal class MilaPullRefreshDragState(
    private val touchSlopPx: Float,
    private val triggerDistancePx: Float,
    private val maximumDistancePx: Float,
    private val resistance: Float = 0.72f
) {
    private var downX = 0f
    private var downY = 0f

    var canPull: Boolean = false
        private set
    var isDragging: Boolean = false
        private set
    var pullDistancePx: Float = 0f
        private set

    fun begin(downX: Float, downY: Float, canPull: Boolean) {
        this.downX = downX
        this.downY = downY
        this.canPull = canPull
        isDragging = false
        pullDistancePx = 0f
    }

    fun updateCanPull(canPull: Boolean) {
        if (!isDragging) this.canPull = canPull
    }

    fun shouldIntercept(currentX: Float, currentY: Float): Boolean {
        if (!canPull) return false
        if (!isDragging) {
            val dx = currentX - downX
            val dy = currentY - downY
            if (dy <= touchSlopPx || dy <= abs(dx) * MILA_PULL_REFRESH_VERTICAL_DOMINANCE) return false
            isDragging = true
        }
        update(currentY)
        return true
    }

    fun update(currentY: Float) {
        if (!isDragging) return
        val fingerDistance = max(0f, currentY - downY - touchSlopPx)
        pullDistancePx = min(maximumDistancePx, fingerDistance * resistance)
    }

    fun release(currentY: Float): Boolean {
        if (!isDragging) {
            cancel()
            return false
        }
        update(currentY)
        val shouldRefresh = pullDistancePx >= triggerDistancePx
        cancel()
        return shouldRefresh
    }

    fun cancel() {
        canPull = false
        isDragging = false
        pullDistancePx = 0f
    }
}
