package com.milagro.browser

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * A minimal pull-to-refresh host for WebView.
 *
 * The child viewport never translates: this container intercepts only a
 * downward vertical drag that starts at the top edge of the current page.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onPullProgress: (Float) -> Unit,
    private val onRefresh: () -> Unit
) : FrameLayout(context) {

    val contentHost = FrameLayout(context)

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    // A shorter, predictable pull distance feels like native browser refresh
    // without translating or resizing the WebView viewport.
    private val triggerDistance = 64f * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var eligibleAtDown = false
    private var dragging = false
    private var refreshing = false
    private var progress = 0f

    init {
        clipChildren = true
        clipToPadding = true
        addView(
            contentHost,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) resetGesture()
            return false
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                eligibleAtDown = !runCatching { canChildScrollUp() }.getOrDefault(true)
                dragging = false
            }

            MotionEvent.ACTION_MOVE -> {
                if (!eligibleAtDown) return false
                val distanceX = event.x - downX
                val distanceY = event.y - downY
                if (
                    shouldInterceptMilaPullRefresh(
                        enabled = isEnabled,
                        refreshing = refreshing,
                        childCanScrollUp = !eligibleAtDown,
                        distanceX = distanceX,
                        distanceY = distanceY,
                        touchSlop = touchSlop
                    )
                ) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    updateProgress(distanceY)
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!dragging) resetGesture()
            }
        }
        return dragging
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!dragging) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> updateProgress(event.y - downY)
            MotionEvent.ACTION_UP -> {
                val shouldRefresh = progress >= 1f &&
                    shouldStartMilaPullRefresh(enabled = isEnabled, refreshing = refreshing)
                resetGesture()
                if (shouldRefresh) {
                    refreshing = true
                    onRefresh()
                }
            }
            MotionEvent.ACTION_CANCEL -> resetGesture()
        }
        return true
    }

    private fun updateProgress(distanceY: Float) {
        val next = (distanceY / triggerDistance).coerceIn(0f, 1f)
        // Keep drag feedback responsive without forcing a Compose remeasure for
        // every tiny pointer movement.
        if (abs(next - progress) >= 0.06f || next == 0f || next == 1f) {
            progress = next
            onPullProgress(next)
        }
    }

    private fun resetGesture() {
        val wasDragging = dragging
        val hadProgress = progress > 0f
        dragging = false
        eligibleAtDown = false
        progress = 0f
        if (wasDragging || hadProgress) onPullProgress(0f)
        parent?.requestDisallowInterceptTouchEvent(false)
    }

    /** Synchronize the overlay state with WebView's load lifecycle. */
    fun syncRefreshing(value: Boolean) {
        refreshing = value
        if (value) resetGesture()
        else if (!dragging) {
            val hadProgress = progress > 0f
            progress = 0f
            if (hadProgress) onPullProgress(0f)
        }
    }
}

/** Shared guards for the gesture and refresh action. */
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
    distanceY > abs(distanceX) * 1.2f
