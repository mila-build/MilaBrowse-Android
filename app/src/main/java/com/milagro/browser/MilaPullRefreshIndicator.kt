package com.milagro.browser

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Synchronous state bridge from the Android WebView touch recognizer to Mila's
 * M-to-refresh-arrow morph.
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
        val coerced = value.coerceAtLeast(0f)
        if (!animating.value && coerced == distance.floatValue) return
        cancelOngoingAnimation()
        distance.floatValue = coerced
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

/**
 * Mila's M-to-refresh-arrow morph, composed above the WebView surface.
 * The M shape bends into a circular reload arrow as the finger passes the
 * threshold; the arrow head appears near release and the ring spins while the
 * page reloads. Progress is read only in the graphics/draw phases, so each
 * MotionEvent invalidates the indicator layer and never recomposes the page.
 */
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

internal const val MILA_PULL_REFRESH_OVERLAY_HEIGHT_DP = 104f
internal const val MILA_PULL_REFRESH_INDICATOR_SIZE_DP = 52f
internal fun milaPullRefreshIndicatorOffsetDp(progress: Float): Float =
    10f + 38f * progress.coerceIn(0f, 1f)

/**
 * Radius of the rotating Play-style morph contour at [angle]. Shape 0 is a
 * circle, 1 a squircle (rounded square) and 2 a four-point star. Every shape
 * stays inside the same circle so only the outline bends, never the footprint.
 */
private fun milaPullRefreshShapeRadius(shape: Int, angle: Double): Float = when (shape % 3) {
    1 -> {
        val c = kotlin.math.abs(cos(angle))
        val s = kotlin.math.abs(sin(angle))
        ((c * c * c * c + s * s * s * s).pow(-0.25) / 1.1892071).toFloat()
    }
    2 -> {
        val lobe = kotlin.math.abs(cos(angle * 2.0)).toFloat()
        0.72f + 0.28f * lobe * lobe
    }
    else -> 1f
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
    val density = LocalDensity.current.density
    val rotation = remember { Animatable(0f) }
    val shapePhase = remember { Animatable(0f) }
    LaunchedEffect(isRefreshing, reducedMotionEnabled) {
        rotation.snapTo(0f)
        shapePhase.snapTo(0f)
        if (isRefreshing && !reducedMotionEnabled) {
            launch {
                while (isActive) {
                    rotation.animateTo(
                        targetValue = 360f,
                        animationSpec = tween(durationMillis = 750, easing = LinearEasing)
                    )
                    rotation.snapTo(0f)
                }
            }
            while (isActive) {
                shapePhase.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
                )
                shapePhase.animateTo(
                    targetValue = 2f,
                    animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
                )
                shapePhase.animateTo(
                    targetValue = 3f,
                    animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing)
                )
                shapePhase.snapTo(0f)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MILA_PULL_REFRESH_OVERLAY_HEIGHT_DP.dp)
            .clipToBounds()
            .semantics(mergeDescendants = true) {
                // Drag progress is draw-only. Reading it here invalidates the
                // accessibility tree on every touch frame.
                contentDescription = if (isRefreshing) "Refreshing page" else "Pull to refresh"
                stateDescription = if (isRefreshing) "Refreshing page" else "Pull to refresh"
            }
    ) {
        val indicatorModifier = Modifier
            .align(Alignment.TopCenter)
            .size(MILA_PULL_REFRESH_INDICATOR_SIZE_DP.dp)
            .graphicsLayer {
                val progress = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.15f)
                val morph = progress.coerceIn(0f, 1f)
                translationY = milaPullRefreshIndicatorOffsetDp(progress) * density
                alpha = if (isRefreshing) 1f else (progress * 4f).coerceIn(0f, 1f)
                scaleX = 0.72f + 0.28f * morph
                scaleY = scaleX
            }
        Canvas(indicatorModifier) {
            val progress = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.15f)
            val morph = progress.coerceIn(0f, 1f)
            if (!isRefreshing && progress <= 0.001f) return@Canvas

            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = 15.dp.toPx()
            val strokeWidth = 3.4.dp.toPx()

            // No backing plate: the morph outline floats directly over the page.
            if (isRefreshing) {
                val phase = shapePhase.value.coerceIn(0f, 3f)
                val shapeA = phase.toInt().coerceIn(0, 2)
                val shapeB = (shapeA + 1).coerceAtMost(3)
                val blend = phase - shapeA
                val smooth = blend * blend * (3f - 2f * blend)
                rotate(rotation.value, pivot = center) {
                    val path = Path()
                    val sampleCount = 72
                    for (index in 0..sampleCount) {
                        val theta = (index / sampleCount.toFloat()) * (Math.PI * 2.0)
                        val from = milaPullRefreshShapeRadius(shapeA, theta)
                        val to = milaPullRefreshShapeRadius(shapeB, theta)
                        val r = radius * (from + (to - from) * smooth)
                        val point = Offset(
                            center.x + cos(theta).toFloat() * r,
                            center.y + sin(theta).toFloat() * r
                        )
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    path.close()
                    drawPath(
                        path = path,
                        color = accent,
                        style = Stroke(
                            width = strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
                return@Canvas
            }

            rotate(rotation.value, pivot = center) {
                val path = Path()
                val sampleCount = 32
                for (index in 0..sampleCount) {
                    val fraction = index / sampleCount.toFloat()
                    val from = milaPullRefreshPointOnM(fraction)
                    val angle = Math.toRadians(132.0 + fraction.toDouble() * 292.0)
                    val targetX = cos(angle).toFloat() * 0.88f
                    val targetY = sin(angle).toFloat() * 0.88f
                    val x = (from.first + (targetX - from.first) * morph) * radius
                    val y = (from.second + (targetY - from.second) * morph) * radius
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

                val arrowProgress = milaPullRefreshArrowHeadProgress(morph)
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
