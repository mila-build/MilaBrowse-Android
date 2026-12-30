package com.milagro.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * Synchronous state bridge from the Android WebView touch recognizer to the
 * official Material 3 Expressive pull-to-refresh indicator.
 *
 * Updating this state is a single snapshot write on the UI thread. It does not
 * enqueue a coroutine for every MotionEvent and the WebView viewport never moves.
 */
@Stable
internal class MilaPullRefreshIndicatorState(
    private val animationScope: CoroutineScope
) {
    private val distance = mutableFloatStateOf(0f)
    private val animating = mutableStateOf(false)
    private var animationJob: Job? = null
    private var animationGeneration = 0L
    private var animationTarget: Float? = null
    private var reducedMotionEnabled = false

    val distanceFraction: Float
        get() = distance.floatValue

    val isAnimating: Boolean
        get() = animating.value

    /**
     * Called directly from the WebView gesture callback. It remains one
     * synchronous snapshot write per MotionEvent and interrupts any settle
     * animation as soon as the user's finger takes control again.
     */
    fun updateDistanceFraction(value: Float) {
        cancelOngoingAnimation()
        distance.floatValue = value.coerceAtLeast(0f)
    }

    fun setReducedMotionEnabled(enabled: Boolean) {
        if (reducedMotionEnabled == enabled) return
        reducedMotionEnabled = enabled
        if (enabled) {
            val target = animationTarget
            cancelOngoingAnimation()
            if (target != null) distance.floatValue = target
        }
    }

    /** Animate a cancelled or completed pull out of the browser viewport. */
    fun animateToHiddenAsync() {
        startAnimation(target = 0f)
    }

    suspend fun animateToThreshold() {
        val generation = cancelOngoingAnimation()
        animateDistanceTo(target = 1f, generation = generation)
    }

    suspend fun animateToHidden() {
        val generation = cancelOngoingAnimation()
        animateDistanceTo(target = 0f, generation = generation)
    }

    suspend fun snapTo(targetValue: Float) {
        cancelOngoingAnimation()
        distance.floatValue = targetValue.coerceAtLeast(0f)
    }

    private fun startAnimation(target: Float) {
        val generation = cancelOngoingAnimation()
        if (reducedMotionEnabled) {
            distance.floatValue = target
            return
        }
        animationTarget = target
        animationJob = animationScope.launch {
            animateDistanceTo(target, generation)
        }
    }

    private fun cancelOngoingAnimation(): Long {
        animationGeneration += 1L
        animationJob?.cancel()
        animationJob = null
        animationTarget = null
        animating.value = false
        return animationGeneration
    }

    private suspend fun animateDistanceTo(target: Float, generation: Long) {
        val start = distance.floatValue
        if (reducedMotionEnabled || kotlin.math.abs(start - target) <= 0.001f) {
            if (generation == animationGeneration) {
                distance.floatValue = target
                animating.value = false
                animationJob = null
                animationTarget = null
            }
            return
        }

        if (generation == animationGeneration) {
            animationTarget = target
            animating.value = true
        }
        try {
            animate(
                initialValue = start,
                targetValue = target,
                animationSpec = tween(
                    durationMillis = MilaTokens.Motion.transition,
                    easing = FastOutSlowInEasing
                )
            ) { value, _ ->
                if (generation == animationGeneration) {
                    distance.floatValue = value
                }
            }
        } finally {
            // A newer touch or refresh can take over an in-flight animation.
            // The stale animation must never overwrite that newer state.
            if (generation == animationGeneration) {
                distance.floatValue = target
                animating.value = false
                animationJob = null
                animationTarget = null
            }
        }
    }
}

/** Mainline's Mila M-to-refresh-arrow morph, composed above the WebView surface. */
private val milaPullRefreshMShape = floatArrayOf(
    -1f, 0.72f, -1f, -0.78f,
    -0.28f, 0.18f, 0f, -0.36f,
    0.28f, 0.18f, 1f, -0.78f,
    1f, 0.72f
)

internal fun milaPullRefreshArrowHeadProgress(progress: Float): Float =
    ((progress.coerceIn(0f, 1f) - 0.72f) / 0.28f).coerceIn(0f, 1f)

private fun milaPullRefreshPointOnM(fraction: Float): Pair<Float, Float> {
    val segmentCount = milaPullRefreshMShape.size / 2 - 1
    val scaled = fraction.coerceIn(0f, 1f) * segmentCount
    val segment = minOf(segmentCount - 1, scaled.toInt())
    val local = scaled - segment
    val x1 = milaPullRefreshMShape[segment * 2]
    val y1 = milaPullRefreshMShape[segment * 2 + 1]
    val x2 = milaPullRefreshMShape[(segment + 1) * 2]
    val y2 = milaPullRefreshMShape[(segment + 1) * 2 + 1]
    return (x1 + (x2 - x1) * local) to (y1 + (y2 - y1) * local)
}

@Composable
internal fun MilaPullRefreshMorphIndicator(
    state: MilaPullRefreshIndicatorState,
    isRefreshing: Boolean,
    reducedMotionEnabled: Boolean,
    accent: Color,
    surface: Color,
    modifier: Modifier = Modifier
) {
    val rawProgress = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.15f)
    val morphProgress = rawProgress.coerceIn(0f, 1f)
    val visible = isRefreshing || rawProgress > 0.001f
    val opacity = if (isRefreshing) 1f else (rawProgress * 3.2f).coerceIn(0f, 1f)
    val indicatorScale = 0.78f + 0.22f * morphProgress
    val yOffset = 5.dp + 35.dp * morphProgress

    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isRefreshing, reducedMotionEnabled) {
        rotation.snapTo(0f)
        if (isRefreshing && !reducedMotionEnabled) {
            while (isActive) {
                rotation.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(durationMillis = 900, easing = LinearEasing)
                )
                rotation.snapTo(0f)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MilaTokens.Space.dp104)
            .semantics(mergeDescendants = true) {
                contentDescription = when {
                    isRefreshing -> "Refreshing page"
                    morphProgress >= 1f -> "Release to refresh"
                    else -> "Pull to refresh"
                }
                stateDescription = when {
                    isRefreshing -> "Refreshing page"
                    morphProgress >= 1f -> "Release to refresh"
                    else -> "Pull to refresh"
                }
            }
    ) {
        if (visible) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = yOffset)
                    .size(50.dp)
                    .alpha(opacity)
                    .scale(indicatorScale)
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = 14.dp.toPx()
                val strokeWidth = 2.6.dp.toPx()
                drawCircle(
                    color = surface.copy(alpha = 0.94f),
                    radius = 22.dp.toPx(),
                    center = center
                )
                rotate(rotation.value, pivot = center) {
                    val path = Path()
                    val sampleCount = 32
                    for (index in 0..sampleCount) {
                        val fraction = index / sampleCount.toFloat()
                        val from = milaPullRefreshPointOnM(fraction)
                        val angle = Math.toRadians(132.0 + fraction.toDouble() * 292.0)
                        val targetX = cos(angle).toFloat() * 0.88f
                        val targetY = sin(angle).toFloat() * 0.88f
                        val x = (from.first + (targetX - from.first) * morphProgress) * radius
                        val y = (from.second + (targetY - from.second) * morphProgress) * radius
                        val point = Offset(center.x + x, center.y + y)
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    drawPath(
                        path = path,
                        color = accent,
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val arrowProgress = milaPullRefreshArrowHeadProgress(morphProgress)
                    if (arrowProgress > 0.001f) {
                        val endAngle = Math.toRadians(424.0)
                        val endX = center.x + cos(endAngle).toFloat() * radius * 0.88f
                        val endY = center.y + sin(endAngle).toFloat() * radius * 0.88f
                        val tangentX = -sin(endAngle).toFloat()
                        val tangentY = cos(endAngle).toFloat()
                        val arrowLength = 5.2.dp.toPx() * arrowProgress
                        val backX = endX - tangentX * arrowLength
                        val backY = endY - tangentY * arrowLength
                        val sideX = -tangentY * arrowLength * 0.72f
                        val sideY = tangentX * arrowLength * 0.72f
                        val arrowColor = accent.copy(alpha = arrowProgress)
                        drawLine(
                            color = arrowColor,
                            start = Offset(endX, endY),
                            end = Offset(backX + sideX, backY + sideY),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = arrowColor,
                            start = Offset(endX, endY),
                            end = Offset(backX - sideX, backY - sideY),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}
