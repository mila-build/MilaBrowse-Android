package com.milagro.browser

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A WebView refresh container with a gesture-following, horizontal progress pill.
 *
 * The gesture remains captured after the pull threshold is crossed. Moving the
 * finger back upward reduces the pull distance; refresh is decided only on UP.
 * This avoids the early-cancel behaviour of a threshold-triggered nested-scroll
 * indicator and keeps the WebView's own vertical scrolling intact.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onRefresh: () -> Unit
) : FrameLayout(context) {

    val contentHost = FrameLayout(context)

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val triggerDistance = 68f * density
    private val maximumPullDistance = 112f * density
    private val contentFollowFraction = 0.56f
    private val gesture = MilaPullRefreshDragState(
        touchSlopPx = touchSlop,
        triggerDistancePx = triggerDistance,
        maximumDistancePx = maximumPullDistance
    )

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val trackRect = RectF()
    private val progressRect = RectF()

    private var refreshing = false
    private var displayedPullDistance = 0f
    private var indicatorColor: Int = 0xFF4285F4.toInt()
    private var trackColor: Int = 0x334285F4
    private var settleAnimator: ValueAnimator? = null
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    init {
        clipChildren = true
        clipToPadding = true
        setWillNotDraw(false)
        addView(
            contentHost,
            LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.MATCH_PARENT
            )
        )
    }

    fun setIndicatorColors(indicator: Int, track: Int) {
        if (indicatorColor == indicator && trackColor == track) return
        indicatorColor = indicator
        trackColor = track
        invalidate()
    }

    /** Mirrors the WebView reload lifecycle, including reloads started by toolbar actions. */
    fun setRefreshing(value: Boolean) {
        if (refreshing == value) return
        refreshing = value
        if (value) {
            settleAnimator?.cancel()
            settleAnimator = null
            gesture.cancel()
            displayedPullDistance = 0f
            contentHost.translationY = 0f
            invalidate()
        } else {
            animatePullToRest()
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
                val shouldIntercept = gesture.shouldIntercept(
                    currentX = event.getX(pointerIndex),
                    currentY = event.getY(pointerIndex)
                )
                if (shouldIntercept) {
                    settleAnimator?.cancel()
                    settleAnimator = null
                    applyPullDistance(gesture.pullDistancePx)
                }
                return shouldIntercept
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // WebView refresh is deliberately a single-finger gesture. A second
                // finger changing the pointer origin cancels the pull rather than
                // unexpectedly refreshing during pinch zoom.
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    gesture.cancel()
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                gesture.cancel()
                activePointerId = MotionEvent.INVALID_POINTER_ID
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
                applyPullDistance(gesture.pullDistancePx)
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    cancelPull()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                val shouldRefresh = if (pointerIndex >= 0) {
                    gesture.release(event.getY(pointerIndex))
                } else {
                    gesture.cancel()
                    false
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (shouldRefresh && isEnabled && !refreshing) {
                    settleAnimator?.cancel()
                    settleAnimator = null
                    refreshing = true
                    contentHost.translationY = 0f
                    invalidate()
                    onRefresh()
                } else {
                    animatePullToRest()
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
     * WebView can request that ancestors not intercept a gesture. At the top of
     * the page that request must not suppress a downward refresh pull; while the
     * page can still scroll upward, normal WebView gesture ownership is retained.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && gesture.canPull) return
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun applyPullDistance(distance: Float) {
        displayedPullDistance = distance.coerceAtLeast(0f)
        contentHost.translationY = displayedPullDistance * contentFollowFraction
        invalidate()
    }

    private fun cancelPull() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        animatePullToRest()
    }

    private fun animatePullToRest() {
        settleAnimator?.cancel()
        val from = max(0f, displayedPullDistance)
        if (from <= 0.5f) {
            gesture.cancel()
            displayedPullDistance = 0f
            contentHost.translationY = 0f
            invalidate()
            return
        }
        gesture.cancel()
        settleAnimator = ValueAnimator.ofFloat(from, 0f).apply {
            duration = 170L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                displayedPullDistance = value
                contentHost.translationY = value * contentFollowFraction
                invalidate()
            }
            start()
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        drawRefreshPill(canvas)
    }

    private fun drawRefreshPill(canvas: Canvas) {
        val pull = displayedPullDistance
        if (!refreshing && pull <= 0.5f) return

        val pillWidth = 72f * density
        val pillHeight = 4f * density
        val left = ((width - pillWidth) / 2f).coerceAtLeast(0f)
        val top = if (refreshing) {
            7f * density
        } else {
            7f * density + pull * 0.72f
        }
        val radius = pillHeight / 2f

        trackPaint.color = trackColor
        trackRect.set(left, top, left + pillWidth, top + pillHeight)
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint)

        progressPaint.color = indicatorColor
        if (refreshing) {
            val segmentWidth = pillWidth * 0.36f
            val cycle = 1050L
            val phase = (android.os.SystemClock.uptimeMillis() % cycle).toFloat() / cycle
            val segmentLeft = left - segmentWidth + (pillWidth + segmentWidth) * phase
            progressRect.set(segmentLeft, top, segmentLeft + segmentWidth, top + pillHeight)
            val save = canvas.save()
            canvas.clipRect(trackRect)
            canvas.drawRoundRect(progressRect, radius, radius, progressPaint)
            canvas.restoreToCount(save)
            postInvalidateOnAnimation()
        } else {
            val fraction = (pull / triggerDistance).coerceIn(0f, 1f)
            val fillWidth = pillWidth * fraction
            progressRect.set(left, top, left + fillWidth, top + pillHeight)
            canvas.drawRoundRect(progressRect, radius, radius, progressPaint)
        }
    }

    override fun onDetachedFromWindow() {
        settleAnimator?.cancel()
        settleAnimator = null
        gesture.cancel()
        super.onDetachedFromWindow()
    }
}

/**
 * Small, independently testable part of the pull gesture. In particular,
 * isDragging remains true after a pull reverses, until release/cancel.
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

    fun shouldIntercept(currentX: Float, currentY: Float): Boolean {
        if (!canPull) return false
        if (!isDragging) {
            val dx = currentX - downX
            val dy = currentY - downY
            if (dy <= touchSlopPx || dy <= abs(dx) * 1.15f) return false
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