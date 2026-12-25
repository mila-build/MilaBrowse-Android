package com.milagro.browser

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Gesture-owning WebView refresh container.
 *
 * The indicator uses Material 3 Expressive's contained seven-shape morph instead
 * of a spinner or a hand-drawn bar. Before release it morphs with pull progress;
 * after release it runs the native indeterminate shape sequence.
 *
 * Once a downward drag is captured it remains captured until ACTION_UP/CANCEL.
 * Reversing the finger therefore moves the content and indicator back with the
 * hand instead of cancelling refresh before the finger is released.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    private val indicatorFollowFraction = 0.64f
    private val gesture = MilaPullRefreshDragState(
        touchSlopPx = touchSlop,
        triggerDistancePx = triggerDistance,
        maximumDistancePx = maximumPullDistance
    )

    private val pullProgressState = mutableFloatStateOf(0f)
    private val refreshingState = mutableStateOf(false)
    private val indicatorColorState = mutableIntStateOf(0xFF4285F4.toInt())
    private val containerColorState = mutableIntStateOf(0xFFF1F3F4.toInt())
    private val indicatorView: ComposeView

    private var refreshing = false
    private var displayedPullDistance = 0f
    private var settleAnimator: ValueAnimator? = null
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var multiTouchActive = false

    init {
        clipChildren = true
        clipToPadding = true
        addView(
            contentHost,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        indicatorView = ComposeView(context).apply {
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            contentDescription = "Material refresh progress"
            elevation = 8f * density
            setContent {
                val isRefreshing = refreshingState.value
                val pullProgress = pullProgressState.floatValue
                val scaleFraction = if (isRefreshing) {
                    1f
                } else {
                    LinearOutSlowInEasing.transform(pullProgress).coerceIn(0f, 1f)
                }
                val indicatorColor = Color(indicatorColorState.intValue)
                val containerColor = Color(containerColorState.intValue)
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        scaleX = scaleFraction
                        scaleY = scaleFraction
                    },
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator(
                        modifier = Modifier.size(48.dp),
                        containerColor = containerColor,
                        indicatorColor = indicatorColor
                    )
                }
            }
        }
        val indicatorSize = (56f * density).toInt()
        addView(
            indicatorView,
            LayoutParams(
                indicatorSize,
                indicatorSize,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            )
        )
        indicatorView.visibility = View.GONE
        indicatorView.translationY = 6f * density
    }

    fun setIndicatorColors(indicator: Int, track: Int) {
        if (indicatorColorState.intValue == indicator && containerColorState.intValue == track) return
        indicatorColorState.intValue = indicator
        containerColorState.intValue = track
    }

    /** Mirrors the WebView reload lifecycle, including reloads started by toolbar actions. */
    fun setRefreshing(value: Boolean) {
        if (refreshing == value) return
        refreshing = value
        refreshingState.value = value
        if (value) {
            settleAnimator?.cancel()
            settleAnimator = null
            gesture.cancel()
            activePointerId = MotionEvent.INVALID_POINTER_ID
            multiTouchActive = false
            displayedPullDistance = 0f
            pullProgressState.floatValue = 1f
            contentHost.translationY = 0f
            indicatorView.visibility = View.VISIBLE
            indicatorView.translationY = 6f * density
        } else {
            animatePullToRest()
        }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                multiTouchActive = false
                activePointerId = event.getPointerId(0)
                gesture.begin(
                    downX = event.x,
                    downY = event.y,
                    canPull = !runCatching { canChildScrollUp() }.getOrDefault(true)
                )
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (multiTouchActive) return false
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    gesture.cancel()
                    activePointerId = MotionEvent.INVALID_POINTER_ID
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

            MotionEvent.ACTION_POINTER_DOWN -> {
                multiTouchActive = true
                if (gesture.isDragging) {
                    cancelPull()
                    return true
                }
                gesture.cancel()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                return false
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    cancelPull()
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                gesture.cancel()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                multiTouchActive = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || refreshing) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (multiTouchActive) return true
                val pointerIndex = event.findPointerIndex(activePointerId)
                if (pointerIndex < 0) {
                    cancelPull()
                    return true
                }
                gesture.update(event.getY(pointerIndex))
                applyPullDistance(gesture.pullDistancePx)
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                multiTouchActive = true
                cancelPull()
                return true
            }

            MotionEvent.ACTION_UP -> {
                val pointerIndex = event.findPointerIndex(activePointerId)
                val shouldRefresh = if (!multiTouchActive && pointerIndex >= 0) {
                    gesture.release(event.getY(pointerIndex))
                } else {
                    gesture.cancel()
                    false
                }
                activePointerId = MotionEvent.INVALID_POINTER_ID
                multiTouchActive = false
                if (shouldRefresh && isEnabled && !refreshing) {
                    settleAnimator?.cancel()
                    settleAnimator = null
                    refreshing = true
                    refreshingState.value = true
                    pullProgressState.floatValue = 1f
                    contentHost.translationY = 0f
                    indicatorView.visibility = View.VISIBLE
                    indicatorView.translationY = 6f * density
                    onRefresh()
                } else {
                    animatePullToRest()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                multiTouchActive = false
                cancelPull()
                return true
            }
        }
        return gesture.isDragging
    }

    /**
     * WebView can request that ancestors not intercept a gesture. At page top
     * we keep observing one-finger vertical movement; pinch gestures are never
     * taken over by the refresh container.
     */
    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && gesture.canPull && !multiTouchActive) return
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    private fun applyPullDistance(distance: Float) {
        displayedPullDistance = distance.coerceAtLeast(0f)
        contentHost.translationY = displayedPullDistance * contentFollowFraction
        pullProgressState.floatValue = (displayedPullDistance / triggerDistance).coerceIn(0f, 1f)
        indicatorView.translationY = 6f * density + displayedPullDistance * indicatorFollowFraction
        indicatorView.visibility = if (displayedPullDistance > 0.5f) View.VISIBLE else View.GONE
    }

    private fun cancelPull() {
        gesture.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        multiTouchActive = true
        animatePullToRest()
    }

    private fun animatePullToRest() {
        settleAnimator?.cancel()
        val from = max(0f, displayedPullDistance)
        if (from <= 0.5f) {
            gesture.cancel()
            displayedPullDistance = 0f
            pullProgressState.floatValue = 0f
            contentHost.translationY = 0f
            indicatorView.translationY = 6f * density
            if (!refreshing) indicatorView.visibility = View.GONE
            return
        }
        gesture.cancel()
        settleAnimator = ValueAnimator.ofFloat(from, 0f).apply {
            duration = 170L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator ->
                val value = animator.animatedValue as Float
                displayedPullDistance = value
                pullProgressState.floatValue = (value / triggerDistance).coerceIn(0f, 1f)
                contentHost.translationY = value * contentFollowFraction
                indicatorView.translationY = 6f * density + value * indicatorFollowFraction
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!refreshing && displayedPullDistance <= 0.5f) {
                        indicatorView.visibility = View.GONE
                    }
                }
            })
            start()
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
 * Testable pull state. Reversing finger direction only changes distance; it
 * never drops capture. Only the original pointer's release may commit refresh.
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
