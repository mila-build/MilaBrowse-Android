package com.milagro.browser

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import androidx.compose.ui.graphics.toArgb
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Chrome selects vertical overscroll when |Y| > |X|. Its 1.73 angle weight
// is used to discriminate the competing horizontal-history gesture.
private const val MILA_PULL_REFRESH_VERTICAL_DOMINANCE = 1f
private const val CHROME_TOUCHSCREEN_OVERSCROLL_START_DP = 50f
private const val CHROME_TOUCHSCREEN_OVERSCROLL_COMPLETE_RATIO = 0.25f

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
 * Native edge-pull host for the active WebView.
 *
 * The WebView keeps its original viewport. A lightweight native overlay morphs
 * Mila's M mark into a circular refresh arrow as the finger moves, then rotates
 * while the active document reloads. The gesture only captures downward pulls
 * at the top edge, leaving page scrolling and horizontal gestures to Chromium.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onRefresh: () -> Unit,
    private val onGestureStart: () -> Unit = {}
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
    private val morphIndicator = MilaMorphIndicatorView(context)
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
        morphIndicator.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        morphIndicator.isClickable = false
        morphIndicator.isFocusable = false
        addView(
            morphIndicator,
            LayoutParams(dp(50f), dp(50f), Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        )
        morphIndicator.visibility = View.INVISIBLE
    }

    fun setIndicatorColors(accentColor: Int, surfaceColor: Int) {
        morphIndicator.setAccentColor(accentColor)
        morphIndicator.setSurfaceColor(surfaceColor)
    }

    fun setReducedMotionEnabled(enabled: Boolean) {
        morphIndicator.setReducedMotionEnabled(enabled)
    }

    fun setIndicatorVisible(visible: Boolean) {
        morphIndicator.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        if (!visible && !refreshing) morphIndicator.animateToIdle()
    }

    fun syncRefreshing(value: Boolean) {
        if (refreshing == value) return
        refreshing = value
        if (value) {
            gesture.cancel()
            activePointerId = MotionEvent.INVALID_POINTER_ID
        }
        morphIndicator.setRefreshing(value)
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
                    morphIndicator.setRefreshing(true)
                    onRefresh()
                } else {
                    morphIndicator.animateToIdle()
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
        morphIndicator.setPullProgress((distancePx / triggerDistance).coerceAtLeast(0f))
    }

    private fun cancelPull() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        morphIndicator.animateToIdle()
    }

    override fun onDetachedFromWindow() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        morphIndicator.setRefreshing(false)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Float): Int =
        (value * density).toInt().coerceAtLeast(1)
}

/** Mila's original M-to-refresh-arrow morph, rendered without Compose/WebView layout work. */
private class MilaMorphIndicatorView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = MilaTokens.Colors.lightSurface.toArgb()
    }
    private val morphPath = Path()
    private var accentColor = MilaTokens.Colors.defaultAccent.toArgb()
    private var surfaceColor = MilaTokens.Colors.lightSurface.toArgb()
    private var pullProgress = 0f
    private var refreshing = false
    private var reducedMotion = false
    private var refreshStartedAt = 0L
    private var idleAnimator: ValueAnimator? = null

    private val mShape = floatArrayOf(
        -1f, 0.72f, -1f, -0.78f,
        -0.28f, 0.18f, 0f, -0.36f,
        0.28f, 0.18f, 1f, -0.78f,
        1f, 0.72f
    )

    fun setAccentColor(color: Int) {
        if (accentColor == color) return
        accentColor = color
        invalidate()
    }

    fun setSurfaceColor(color: Int) {
        if (surfaceColor == color) return
        surfaceColor = color
        invalidate()
    }

    fun setReducedMotionEnabled(enabled: Boolean) {
        reducedMotion = enabled
        if (enabled) {
            idleAnimator?.cancel()
            idleAnimator = null
        }
        invalidate()
    }

    fun setPullProgress(progress: Float) {
        idleAnimator?.cancel()
        idleAnimator = null
        refreshing = false
        pullProgress = progress.coerceIn(0f, 1f)
        alpha = (pullProgress * 3.2f).coerceIn(0f, 1f)
        translationY = dp(5f) + dp(35f) * pullProgress
        val scale = 0.78f + 0.22f * pullProgress
        scaleX = scale
        scaleY = scale
        invalidate()
    }

    fun setRefreshing(value: Boolean) {
        if (refreshing == value) return
        idleAnimator?.cancel()
        idleAnimator = null
        refreshing = value
        if (value) {
            pullProgress = 1f
            refreshStartedAt = SystemClock.uptimeMillis()
            alpha = 1f
            translationY = dp(40f)
            scaleX = 1f
            scaleY = 1f
            invalidate()
        } else {
            animateToIdle()
        }
    }

    fun animateToIdle() {
        if (refreshing) return
        idleAnimator?.cancel()
        if (reducedMotion) {
            pullProgress = 0f
            alpha = 0f
            translationY = dp(5f)
            scaleX = 0.78f
            scaleY = 0.78f
            invalidate()
            return
        }
        val start = pullProgress
        idleAnimator = ValueAnimator.ofFloat(start, 0f).apply {
            duration = MilaTokens.Motion.transition.toLong()
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                pullProgress = value
                alpha = (value * 3.2f).coerceIn(0f, 1f)
                translationY = dp(5f) + dp(35f) * value
                val scale = 0.78f + 0.22f * value
                scaleX = scale
                scaleY = scale
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val progress = if (refreshing) 1f else pullProgress
        if (progress <= 0.001f) return

        val save = canvas.save()
        canvas.translate(width / 2f, height / 2f)
        val rotation = if (refreshing && !reducedMotion) {
            ((SystemClock.uptimeMillis() - refreshStartedAt) / 7f) % 360f
        } else {
            0f
        }
        canvas.rotate(rotation)

        backgroundPaint.alpha = 238
        backgroundPaint.color = surfaceColor
        canvas.drawCircle(0f, 0f, dp(22f), backgroundPaint)

        strokePaint.color = accentColor
        strokePaint.alpha = 255
        morphPath.reset()
        val sampleCount = 32
        val radius = dp(14f)
        for (index in 0..sampleCount) {
            val fraction = index / sampleCount.toFloat()
            val from = pointOnM(fraction)
            val angle = Math.toRadians(132.0 + fraction.toDouble() * 292.0)
            val targetX = cos(angle).toFloat() * 0.88f
            val targetY = sin(angle).toFloat() * 0.88f
            val x = (from.first + (targetX - from.first) * progress) * radius
            val y = (from.second + (targetY - from.second) * progress) * radius
            if (index == 0) morphPath.moveTo(x, y) else morphPath.lineTo(x, y)
        }
        canvas.drawPath(morphPath, strokePaint)

        val endAngle = Math.toRadians(424.0)
        val endX = cos(endAngle).toFloat() * radius * 0.88f
        val endY = sin(endAngle).toFloat() * radius * 0.88f
        val tangentX = -sin(endAngle).toFloat()
        val tangentY = cos(endAngle).toFloat()
        val arrowLength = dp(5.2f)
        val wingAngle = 0.72f
        val backX = endX - tangentX * arrowLength
        val backY = endY - tangentY * arrowLength
        val sideX = -tangentY * arrowLength * wingAngle
        val sideY = tangentX * arrowLength * wingAngle
        canvas.drawLine(endX, endY, backX + sideX, backY + sideY, strokePaint)
        canvas.drawLine(endX, endY, backX - sideX, backY - sideY, strokePaint)

        canvas.restoreToCount(save)
        if (refreshing && !reducedMotion) postInvalidateOnAnimation()
    }

    private fun pointOnM(fraction: Float): Pair<Float, Float> {
        val segmentCount = mShape.size / 2 - 1
        val scaled = fraction.coerceIn(0f, 1f) * segmentCount
        val segment = min(segmentCount - 1, scaled.toInt())
        val local = scaled - segment
        val x1 = mShape[segment * 2]
        val y1 = mShape[segment * 2 + 1]
        val x2 = mShape[(segment + 1) * 2]
        val y2 = mShape[(segment + 1) * 2 + 1]
        return Pair(x1 + (x2 - x1) * local, y1 + (y2 - y1) * local)
    }

    private fun dp(value: Float): Float = value * density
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
        // Chromium holds the first 50 dp as its start threshold. The visible
        // M-to-arrow morph then tracks only the remaining unconsumed overscroll.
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
