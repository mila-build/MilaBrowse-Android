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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Synchronous state bridge from the Android WebView touch recognizer to Mila's
 * refresh morph.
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

    /** Called directly from the WebView gesture callback. */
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
 * Pull gesture morph. The M bends into a circle as the finger passes the
 * threshold, then the loading phase cycles through seven Play Store style
 * shapes. Only the glyph is drawn: no backing plate or card overlay.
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
internal const val MILA_PULL_REFRESH_LOADING_SHAPES = 7
internal fun milaPullRefreshIndicatorOffsetDp(progress: Float): Float =
    10f + 38f * progress.coerceIn(0f, 1f)

/**
 * One clean loading shape per phase: circle, block, triangle, star, pentagon,
 * hexagon and octagon. Shapes are drawn as real geometry, not blended rings.
 */
internal fun milaLoadingShapePath(shape: Int, center: Offset, radius: Float): Path {
    val path = Path()
    fun addPolygon(sides: Int, startAngleDeg: Double) {
        for (i in 0 until sides) {
            val a = Math.toRadians(startAngleDeg + i * 360.0 / sides)
            val x = center.x + cos(a).toFloat() * radius
            val y = center.y + sin(a).toFloat() * radius
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
    when (((shape % MILA_PULL_REFRESH_LOADING_SHAPES) + MILA_PULL_REFRESH_LOADING_SHAPES) % MILA_PULL_REFRESH_LOADING_SHAPES) {
        0 -> {
            val steps = 72
            for (i in 0 until steps) {
                val a = Math.toRadians(i * 360.0 / steps)
                val x = center.x + cos(a).toFloat() * radius
                val y = center.y + sin(a).toFloat() * radius
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        1 -> addPolygon(4, -90.0) // Block / square
        2 -> addPolygon(3, -90.0) // Triangle pointing up
        3 -> {
            // Five-point star with sharp tips.
            val points = 10
            for (i in 0 until points) {
                val a = Math.toRadians(-90.0 + i * 360.0 / points)
                val r = if (i % 2 == 0) radius else radius * 0.46f
                val x = center.x + cos(a).toFloat() * r
                val y = center.y + sin(a).toFloat() * r
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        4 -> addPolygon(5, -90.0) // Pentagon pointing up
        5 -> addPolygon(6, -90.0) // Hexagon
        else -> addPolygon(8, -67.5) // Octagon
    }
    return path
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
        if (isRefreshing) {
            if (reducedMotionEnabled) {
                shapePhase.snapTo(2.35f)
                return@LaunchedEffect
            }
            launch {
                while (isActive) {
                    rotation.animateTo(
                        targetValue = 360f,
                        animationSpec = tween(durationMillis = 1100, easing = LinearEasing)
                    )
                    rotation.snapTo(0f)
                }
            }
            while (isActive) {
                shapePhase.animateTo(
                    targetValue = MILA_PULL_REFRESH_LOADING_SHAPES.toFloat(),
                    animationSpec = tween(durationMillis = 2800, easing = LinearEasing)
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
            val radius = 17.dp.toPx()
            val strokeWidth = 3.6.dp.toPx()

            if (isRefreshing) {
                // Exact shape geometry: circle, block, triangle, star, pentagon,
                // hexagon and octagon. No shape bending between phases.
                val shapeIndex = shapePhase.value.toInt().coerceIn(0, MILA_PULL_REFRESH_LOADING_SHAPES - 1)
                val path = milaLoadingShapePath(shapeIndex, center, radius)
                rotate(rotation.value, pivot = center) {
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
