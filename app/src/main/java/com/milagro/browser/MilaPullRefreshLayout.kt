package com.milagro.browser

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Color
import android.os.SystemClock
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Native pull-to-refresh host for the browser page.
 *
 * SwipeRefreshLayout owns touch interception and nested scrolling; the callback
 * delegates scroll-boundary checks to the currently selected WebView. The small
 * custom mark morphs from Mila's angular M into a circular refresh arrow while
 * pulling, then rotates while Chromium reloads.
 */
class MilaPullRefreshLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : SwipeRefreshLayout(context, attrs) {

    val contentHost = FrameLayout(context)
    private val morphIndicator = MilaMorphIndicatorView(context)
    private var canChildScrollUp: (() -> Boolean)? = null
    private var refreshAction: (() -> Unit)? = null
    private var initialY = 0f
    private var trackingPull = false
    private val triggerDistance = dp(104f)

    init {
        setColorSchemeColors(Color.TRANSPARENT)
        setProgressBackgroundColorSchemeColor(Color.TRANSPARENT)
        setDistanceToTriggerSync(triggerDistance)
        setProgressViewOffset(false, -dp(48f), dp(42f))
        addView(
            contentHost,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        contentHost.addView(
            morphIndicator,
            FrameLayout.LayoutParams(dp(50f), dp(50f), Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        )
        morphIndicator.alpha = 0f
        setOnChildScrollUpCallback { _, _ ->
            canChildScrollUp?.invoke() ?: contentHost.canScrollVertically(-1)
        }
        setOnRefreshListener {
            morphIndicator.setRefreshing(true)
            refreshAction?.invoke()
        }
    }

    fun setCanChildScrollUp(check: () -> Boolean) {
        canChildScrollUp = check
    }

    fun setRefreshAction(action: () -> Unit) {
        refreshAction = action
    }

    fun bringMorphIndicatorToFront() {
        morphIndicator.bringToFront()
    }

    fun updateRefreshState(enabled: Boolean, refreshing: Boolean, accentColor: Int, surfaceColor: Int) {
        morphIndicator.setAccentColor(accentColor)
        morphIndicator.setSurfaceColor(surfaceColor)
        isEnabled = enabled
        if (!enabled && isRefreshing) isRefreshing = false
        if (isRefreshing != refreshing) isRefreshing = refreshing
        morphIndicator.setRefreshing(refreshing)
        if (!enabled && !refreshing) morphIndicator.setPullProgress(0f)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        trackPull(event)
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        trackPull(event)
        return super.onTouchEvent(event)
    }

    private fun trackPull(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                initialY = event.y
                trackingPull = true
                if (!isRefreshing) morphIndicator.setPullProgress(0f)
            }
            MotionEvent.ACTION_MOVE -> {
                if (!trackingPull || isRefreshing) return
                val atTop = canChildScrollUp?.invoke() != true
                val distance = event.y - initialY
                if (atTop && distance > 0f) {
                    morphIndicator.setPullProgress((distance / triggerDistance).coerceIn(0f, 1.15f))
                } else {
                    morphIndicator.setPullProgress(0f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                trackingPull = false
                if (!isRefreshing) morphIndicator.animateToIdle()
            }
        }
    }

    private fun dp(value: Float): Int =
        (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)
}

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
        color = Color.WHITE
    }
    private val morphPath = Path()
    private var accentColor = Color.rgb(66, 133, 244)
    private var surfaceColor = Color.WHITE
    private var pullProgress = 0f
    private var refreshing = false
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
        val start = pullProgress
        idleAnimator = ValueAnimator.ofFloat(start, 0f).apply {
            duration = 180L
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
        val rotation = if (refreshing) {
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
        if (refreshing) postInvalidateOnAnimation()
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
