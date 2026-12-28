package com.milagro.browser

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Chrome selects vertical overscroll when |Y| > |X|. Its 1.73 angle weight
// is used to discriminate the competing horizontal-history gesture.
private const val MILA_PULL_REFRESH_VERTICAL_DOMINANCE = 1f
private const val CHROME_TOUCHSCREEN_OVERSCROLL_START_DP = 50f
private const val CHROME_TOUCHSCREEN_OVERSCROLL_COMPLETE_RATIO = 0.25f

internal fun shouldKeepBrowserWebViewAttached(
    isBrowserScreen: Boolean,
    isNewTab: Boolean
): Boolean = isBrowserScreen && !isNewTab

internal fun shouldEnableBrowserPullRefresh(
    swipeRefreshEnabled: Boolean,
    browserPageMounted: Boolean,
    hasModalSheet: Boolean
): Boolean = swipeRefreshEnabled && browserPageMounted && !hasModalSheet

internal fun chromePullRefreshStartThresholdPx(density: Float): Float =
    CHROME_TOUCHSCREEN_OVERSCROLL_START_DP * density.coerceAtLeast(0.1f)

internal fun chromePullRefreshCompletionDistancePx(
    displayWidthPx: Int,
    displayHeightPx: Int,
    startThresholdPx: Float
): Float = (
    max(displayWidthPx, displayHeightPx).coerceAtLeast(1) *
        CHROME_TOUCHSCREEN_OVERSCROLL_COMPLETE_RATIO - startThresholdPx
).coerceAtLeast(1f)

/**
 * Native edge-pull recognizer for the active WebView.
 *
 * It never changes the WebView's bounds or scroll position. Compose renders the
 * Material 3 Expressive contained loading indicator above this host; this class
 * only arbitrates the top-edge gesture and reports its normalized pull progress.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onRefresh: () -> Unit,
    private val onGestureStart: () -> Unit = {},
    private val onPullProgress: (Float) -> Unit = {}
) : FrameLayout(context) {

    val contentHost = FrameLayout(context)
    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val refreshStartThreshold = chromePullRefreshStartThresholdPx(density)
    private val triggerDistance = chromePullRefreshCompletionDistancePx(
        displayWidthPx = resources.displayMetrics.widthPixels,
        displayHeightPx = resources.displayMetrics.heightPixels,
        startThresholdPx = refreshStartThreshold
    )
    private val maximumPullDistance = triggerDistance * 1.25f
    private val gesture = MilaPullRefreshDragState(
        touchSlopPx = touchSlop,
        startThresholdPx = refreshStartThreshold,
        triggerDistancePx = triggerDistance,
        maximumDistancePx = maximumPullDistance,
        resistance = 1f
    )

    private var refreshing = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    init {
        clipChildren = false
        clipToPadding = false
        addView(
            contentHost,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun syncRefreshing(value: Boolean) {
        if (refreshing == value) return
        refreshing = value
        if (value) {
            gesture.cancel()
            activePointerId = MotionEvent.INVALID_POINTER_ID
            onPullProgress(1f)
        } else {
            onPullProgress(0f)
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return false
                onGestureStart()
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
                    onPullProgress(0f)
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
     * the page can scroll; at its top edge, keep the refresh recognizer eligible.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        // Re-check page scroll chaining as the gesture moves. Don't permanently
        // surrender the edge recognizer just because WebView disallows interception.
        if (isEnabled && !refreshing) return
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun emitPullProgress(distancePx: Float) {
        onPullProgress((distancePx / triggerDistance).coerceIn(0f, 1f))
    }

    private fun cancelPull() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        onPullProgress(0f)
    }

    override fun onDetachedFromWindow() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        if (!refreshing) onPullProgress(0f)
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
    private val startThresholdPx: Float = 0f,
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
            val intercepted = shouldInterceptMilaPullRefresh(
                enabled = true,
                refreshing = false,
                childCanScrollUp = false,
                distanceX = currentX - downX,
                distanceY = currentY - downY,
                touchSlop = touchSlopPx + startThresholdPx
            )
            if (!intercepted) return false
            isDragging = true
        }
        update(currentY)
        return true
    }

    fun update(currentY: Float) {
        if (!isDragging) return
        // Chromium holds the first 50 dp as its start threshold. The contained
        // Material 3 Expressive indicator tracks the remaining overscroll.
        val fingerDistance = max(0f, currentY - downY - touchSlopPx - startThresholdPx)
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
