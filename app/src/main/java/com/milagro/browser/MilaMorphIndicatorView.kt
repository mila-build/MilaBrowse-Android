package com.milagro.browser

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Arrowhead reveals only as the M-to-arrow morph approaches completion. */
internal fun milaPullRefreshArrowHeadProgress(progress: Float): Float =
    ((progress.coerceIn(0f, 1f) - 0.72f) / 0.28f).coerceIn(0f, 1f)

/** Mila's M-to-refresh-arrow morph, drawn above Chromium's WebView surface. */
internal class MilaMorphIndicatorView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val morphPath = Path()
    private var accentColor = Color.rgb(66, 133, 244)
    private var surfaceColor = Color.WHITE
    private var pullProgress = 0f
    private var refreshing = false
    private var reducedMotionEnabled = false
    private var refreshStartedAt = 0L
    private var releaseReady = false
    private var idleAnimator: ValueAnimator? = null
    private val mShape = floatArrayOf(
        -1f, 0.72f, -1f, -0.78f,
        -0.28f, 0.18f, 0f, -0.36f,
        0.28f, 0.18f, 1f, -0.78f,
        1f, 0.72f
    )

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        isClickable = false
    }

    private fun updateAccessibilityLabel(label: String?) {
        val current = contentDescription?.toString()
        if (current != label) contentDescription = label
        val importance = if (label == null) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO
        } else {
            View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        if (importantForAccessibility != importance) importantForAccessibility = importance
    }

    fun setAccentColor(color: Int) { if (accentColor != color) { accentColor = color; invalidate() } }
    fun setSurfaceColor(color: Int) { if (surfaceColor != color) { surfaceColor = color; invalidate() } }

    fun setReducedMotionEnabled(enabled: Boolean) {
        if (reducedMotionEnabled == enabled) return
        reducedMotionEnabled = enabled
        if (enabled && pullProgress > 0f) {
            pullProgress = 1f
            alpha = 1f
            translationY = dp(40f)
            scaleX = 1f
            scaleY = 1f
            updateAccessibilityLabel(if (refreshing) "Refreshing page"
                else if (releaseReady) "Release to refresh" else "Pull to refresh")
        }
        invalidate()
    }

    fun setPullProgress(displayFraction: Float) {
        if (refreshing) return
        idleAnimator?.cancel()
        idleAnimator = null
        pullProgress = if (reducedMotionEnabled && displayFraction > 0.001f) {
            1f
        } else {
            milaPullRefreshMorphFraction(displayFraction)
        }
        releaseReady = displayFraction >= 1f
        updateAccessibilityLabel(
            if (pullProgress <= 0.001f) null
            else if (releaseReady) "Release to refresh" else "Pull to refresh"
        )
        alpha = (pullProgress * 3.2f).coerceIn(0f, 1f)
        translationY = if (reducedMotionEnabled) dp(40f)
            else dp(5f) + dp(35f) * pullProgress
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
            releaseReady = true
            updateAccessibilityLabel("Refreshing page")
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
        if (reducedMotionEnabled) {
            idleAnimator?.cancel()
            idleAnimator = null
            pullProgress = 0f
            releaseReady = false
            updateAccessibilityLabel(null)
            alpha = 0f
            translationY = dp(5f)
            scaleX = 0.78f
            scaleY = 0.78f
            invalidate()
            return
        }
        idleAnimator?.cancel()
        val startProgress = pullProgress
        val animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animation ->
                val fraction = animation.animatedValue as Float
                pullProgress = startProgress * fraction
                alpha = (pullProgress * 3.2f).coerceIn(0f, 1f)
                translationY = dp(5f) + dp(35f) * pullProgress
                val scale = 0.78f + 0.22f * pullProgress
                scaleX = scale
                scaleY = scale
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (idleAnimator === animation) {
                        alpha = 0f
                        releaseReady = false
                        updateAccessibilityLabel(null)
                        idleAnimator = null
                    }
                }
            })
        }
        idleAnimator = animator
        animator.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val progress = if (refreshing) 1f else pullProgress
        if (progress <= 0.001f) return
        val save = canvas.save()
        canvas.translate(width / 2f, height / 2f)
        val rotation = if (refreshing && !reducedMotionEnabled) {
            ((SystemClock.uptimeMillis() - refreshStartedAt) / 7f) % 360f
        } else {
            0f
        }
        canvas.rotate(rotation)
        backgroundPaint.color = surfaceColor
        backgroundPaint.alpha = 238
        canvas.drawCircle(0f, 0f, dp(22f), backgroundPaint)
        strokePaint.color = accentColor
        strokePaint.alpha = 255
        morphPath.reset()
        val radius = dp(14f)
        val sampleCount = 32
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
        val arrowHeadProgress = milaPullRefreshArrowHeadProgress(progress)
        if (arrowHeadProgress > 0.001f) {
            strokePaint.alpha = (255f * arrowHeadProgress).toInt().coerceIn(0, 255)
            val endAngle = Math.toRadians(424.0)
            val endX = cos(endAngle).toFloat() * radius * 0.88f
            val endY = sin(endAngle).toFloat() * radius * 0.88f
            val tangentX = -sin(endAngle).toFloat()
            val tangentY = cos(endAngle).toFloat()
            val arrowLength = dp(5.2f) * arrowHeadProgress
            val backX = endX - tangentX * arrowLength
            val backY = endY - tangentY * arrowLength
            val sideX = -tangentY * arrowLength * 0.72f
            val sideY = tangentX * arrowLength * 0.72f
            canvas.drawLine(endX, endY, backX + sideX, backY + sideY, strokePaint)
            canvas.drawLine(endX, endY, backX - sideX, backY - sideY, strokePaint)
        }
        strokePaint.alpha = 255
        canvas.restoreToCount(save)
        if (refreshing && !reducedMotionEnabled) postInvalidateOnAnimation()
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
        return (x1 + (x2 - x1) * local) to (y1 + (y2 - y1) * local)
    }

    private fun dp(value: Float): Float = value * density
}
