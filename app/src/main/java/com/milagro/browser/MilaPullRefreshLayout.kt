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

// Keep the native WebView gesture gate, but use the Material 3 pull threshold.
// A 1:1 drag mapping avoids the excessively long pull caused by halving finger travel.
private const val MILA_PULL_REFRESH_VERTICAL_DOMINANCE = 1.73f
internal const val MILA_PULL_REFRESH_THRESHOLD_DP = 80f
private const val MILA_PULL_REFRESH_DRAG_MULTIPLIER = 1f
private const val MILA_PULL_REFRESH_MAX_OVERSHOOT = 0.15f

internal fun shouldKeepBrowserWebViewAttached(isBrowserScreen: Boolean, isNewTab: Boolean): Boolean =
    isBrowserScreen && !isNewTab

internal fun shouldEnableBrowserPullRefresh(
    swipeRefreshEnabled: Boolean,
    browserPageMounted: Boolean,
    hasModalSheet: Boolean
): Boolean = swipeRefreshEnabled && browserPageMounted && !hasModalSheet

internal fun milaPullRefreshThresholdPx(density: Float): Float =
    MILA_PULL_REFRESH_THRESHOLD_DP * density.coerceAtLeast(0.1f)

internal fun milaPullRefreshDisplayFraction(adjustedDistancePx: Float, thresholdPx: Float): Float =
    (max(0f, adjustedDistancePx) / thresholdPx.coerceAtLeast(1f))
        .coerceAtMost(1f + MILA_PULL_REFRESH_MAX_OVERSHOOT)

internal fun milaPullRefreshMorphFraction(progress: Float): Float = progress.coerceIn(0f, 1f)

/** Ordinary toolbar reloads must not impersonate a user-initiated pull gesture. */
internal fun milaPullRefreshIndicatorSyncFraction(isRefreshing: Boolean, pullIndicatorOwned: Boolean): Float =
    if (isRefreshing && pullIndicatorOwned) 1f else 0f

/**
 * Native edge-pull recognizer for the active WebView. The page viewport never
 * moves; this host arbitrates top-edge touchscreen overscroll and forwards
 * normalized drag progress to the Compose Material 3 Expressive indicator.
 */
@android.annotation.SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onRefresh: () -> Boolean,
    private val onGestureStart: () -> Unit = {},
    private val onPullProgress: (Float) -> Unit = {},
    private val onPullSettle: () -> Unit = {}
) : FrameLayout(context) {
    val contentHost = FrameLayout(context)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val thresholdPx = milaPullRefreshThresholdPx(resources.displayMetrics.density)
    private val maximumAdjustedDistancePx = thresholdPx * (1f + MILA_PULL_REFRESH_MAX_OVERSHOOT)
    private val gesture = MilaPullRefreshDragState(touchSlop, thresholdPx, maximumAdjustedDistancePx)
    private var refreshing = false
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    init {
        clipChildren = false
        clipToPadding = false
        addView(contentHost, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /**
     * Any active navigation locks out a competing edge gesture, but only a
     * user-initiated pull may drive the visible Material 3 Expressive morph indicator.
     */
    fun syncRefreshing(value: Boolean, pullIndicatorOwned: Boolean = value) {
        if (refreshing == value) return
        refreshing = value
        if (value) {
            gesture.cancel()
            activePointerId = MotionEvent.INVALID_POINTER_ID
            onPullProgress(milaPullRefreshIndicatorSyncFraction(value, pullIndicatorOwned))
        } else {
            onPullSettle()
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return false
                onGestureStart()
                onPullProgress(0f)
                activePointerId = event.getPointerId(0)
                gesture.begin(event.x, event.y, !runCatching { canChildScrollUp() }.getOrDefault(true))
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    cancelPull()
                    return false
                }
                if (!gesture.isDragging) {
                    gesture.updateCanPull(!runCatching { canChildScrollUp() }.getOrDefault(true))
                }
                val intercept = gesture.shouldIntercept(event.getX(pointerIndex), event.getY(pointerIndex))
                if (intercept) onPullProgress(gesture.displayFraction)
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
                val index = event.findPointerIndex(activePointerId)
                if (index < 0) {
                    cancelPull()
                    return true
                }
                gesture.update(event.getY(index))
                onPullProgress(gesture.displayFraction)
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) cancelPull()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val index = event.findPointerIndex(activePointerId)
                val shouldRefresh = if (index >= 0) {
                    gesture.update(event.getY(index))
                    onPullProgress(gesture.displayFraction)
                    gesture.release()
                } else {
                    gesture.cancel()
                    onPullSettle()
                    false
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (shouldRefresh && isEnabled && !refreshing) {
                    refreshing = true
                    onPullProgress(1f)
                    val refreshAccepted = runCatching { onRefresh() }.getOrDefault(false)
                    if (!refreshAccepted) {
                        refreshing = false
                        onPullSettle()
                    }
                } else {
                    onPullSettle()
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
     * Keep parent interception eligible while this recognizer is enabled.
     * The JavaScript scroll-boundary report arrives after ACTION_DOWN, so the
     * top-edge decision cannot be made when WebView first asks us not to intercept.
     * onInterceptTouchEvent rechecks native scroll, the JS boundary and vertical
     * dominance on every MOVE; WebView keeps every gesture we do not accept.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (shouldIgnoreMilaPullRefreshDisallowIntercept(
                disallowIntercept = disallowIntercept,
                enabled = isEnabled,
                refreshing = refreshing
            )
        ) return
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun cancelPull() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        onPullSettle()
    }

    override fun onDetachedFromWindow() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        onPullProgress(0f)
        super.onDetachedFromWindow()
    }
}

internal fun shouldIgnoreMilaPullRefreshDisallowIntercept(
    disallowIntercept: Boolean,
    enabled: Boolean,
    refreshing: Boolean
): Boolean = disallowIntercept && enabled && !refreshing

internal fun shouldStartMilaPullRefresh(enabled: Boolean, refreshing: Boolean): Boolean =
    enabled && !refreshing

internal fun shouldInterceptMilaPullRefresh(
    enabled: Boolean,
    refreshing: Boolean,
    childCanScrollUp: Boolean,
    distanceX: Float,
    distanceY: Float,
    touchSlop: Float
): Boolean = enabled && !refreshing && !childCanScrollUp &&
    distanceY > touchSlop && distanceY > abs(distanceX) * MILA_PULL_REFRESH_VERTICAL_DOMINANCE

internal class MilaPullRefreshDragState(
    private val touchSlopPx: Float,
    private val thresholdPx: Float,
    private val maximumAdjustedPullDistancePx: Float,
    private val dragMultiplier: Float = MILA_PULL_REFRESH_DRAG_MULTIPLIER
) {
    private var downX = 0f
    private var downY = 0f
    private var adjustedDistancePx = 0f
    var canPull: Boolean = false
        private set
    var isDragging: Boolean = false
        private set
    val pullDistancePx: Float get() = adjustedDistancePx
    val displayFraction: Float get() = milaPullRefreshDisplayFraction(adjustedDistancePx, thresholdPx)

    fun begin(downX: Float, downY: Float, canPull: Boolean) {
        this.downX = downX
        this.downY = downY
        this.canPull = canPull
        isDragging = false
        adjustedDistancePx = 0f
    }

    fun updateCanPull(canPull: Boolean) {
        if (!isDragging) this.canPull = canPull
    }

    fun shouldIntercept(currentX: Float, currentY: Float): Boolean {
        if (!canPull) return false
        if (!isDragging) {
            val intercepted = shouldInterceptMilaPullRefresh(
                true, false, false, currentX - downX, currentY - downY, touchSlopPx
            )
            if (!intercepted) return false
            isDragging = true
        }
        update(currentY)
        return true
    }

    fun update(currentY: Float) {
        if (!isDragging) return
        // Original Mila morph maps finger travel directly to progress; touch
        // slop only decides when the browser takes gesture ownership from WebView.
        val fingerDistance = max(0f, currentY - downY)
        adjustedDistancePx = min(maximumAdjustedPullDistancePx, fingerDistance * dragMultiplier)
    }

    fun release(): Boolean {
        if (!isDragging) {
            cancel()
            return false
        }
        val shouldRefresh = adjustedDistancePx >= thresholdPx
        cancel()
        return shouldRefresh
    }

    fun cancel() {
        canPull = false
        isDragging = false
        adjustedDistancePx = 0f
    }
}
