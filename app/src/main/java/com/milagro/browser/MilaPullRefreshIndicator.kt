package com.milagro.browser

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/**
 * Synchronous state bridge from the Android WebView touch recognizer to Mila's
 * Material 3 Expressive contained loading morph.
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

/**
 * Material 3 Expressive contained morph used for the browser's pull-to-refresh.
 * Progress is read in the graphics/draw phases so each MotionEvent updates the
 * indicator without scheduling a coroutine or shifting the WebView viewport.
 */
internal const val MILA_PULL_REFRESH_OVERLAY_HEIGHT_DP = 50f
internal const val MILA_PULL_REFRESH_INDICATOR_SIZE_DP = 40f

internal fun milaPullRefreshIndicatorOffsetDp(progress: Float): Float =
    (MILA_PULL_REFRESH_OVERLAY_HEIGHT_DP * progress.coerceIn(0f, 1f)) -
        MILA_PULL_REFRESH_INDICATOR_SIZE_DP

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MilaTokens.Space.dp50)
            .clipToBounds()
            .semantics(mergeDescendants = true) {
                contentDescription = when {
                    isRefreshing -> "Refreshing page"
                    state.distanceFraction >= 1f -> "Release to refresh"
                    else -> "Pull to refresh"
                }
                stateDescription = when {
                    isRefreshing -> "Refreshing page"
                    state.distanceFraction >= 1f -> "Release to refresh"
                    else -> "Pull to refresh"
                }
            }
    ) {
        val indicatorModifier = Modifier
            .align(Alignment.TopCenter)
            .size(MilaTokens.Space.dp40)
            .graphicsLayer {
                val progress = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1.15f)
                translationY = milaPullRefreshIndicatorOffsetDp(progress) * density
                alpha = if (isRefreshing) 1f else (progress * 2.5f).coerceIn(0f, 1f)
            }

        if (isRefreshing && !reducedMotionEnabled) {
            ContainedLoadingIndicator(
                modifier = indicatorModifier,
                containerColor = surface.copy(alpha = 0.96f),
                indicatorColor = accent
            )
        } else {
            ContainedLoadingIndicator(
                progress = { state.distanceFraction },
                modifier = indicatorModifier.drawWithContent {
                    val progress = state.distanceFraction
                    if (progress > 1f) {
                        rotate(degrees = -(progress - 1f) * 180f) {
                            this@drawWithContent.drawContent()
                        }
                    } else if (progress > 0f) {
                        drawContent()
                    }
                },
                containerColor = surface.copy(alpha = 0.96f),
                indicatorColor = accent
            )
        }
    }
}
