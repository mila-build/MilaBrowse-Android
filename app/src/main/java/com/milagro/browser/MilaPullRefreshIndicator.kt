package com.milagro.browser

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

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
) : PullToRefreshState {
    private val distance = mutableFloatStateOf(0f)
    private val animating = mutableStateOf(false)
    private var animationJob: Job? = null
    private var animationGeneration = 0L
    private var animationTarget: Float? = null
    private var reducedMotionEnabled = false

    override val distanceFraction: Float
        get() = distance.floatValue

    override val isAnimating: Boolean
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

    override suspend fun animateToThreshold() {
        val generation = cancelOngoingAnimation()
        animateDistanceTo(target = 1f, generation = generation)
    }

    override suspend fun animateToHidden() {
        val generation = cancelOngoingAnimation()
        animateDistanceTo(target = 0f, generation = generation)
    }

    override suspend fun snapTo(targetValue: Float) {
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

/** Uses Material 3 Expressive's seven-shape morph during pull and refresh. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MilaPullRefreshMorphIndicator(
    state: MilaPullRefreshIndicatorState,
    isRefreshing: Boolean,
    accent: Color,
    surface: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MilaTokens.Space.dp104)
            .semantics(mergeDescendants = true) {
                contentDescription = if (isRefreshing) "Refreshing page" else "Pull to refresh"
            }
    ) {
        PullToRefreshDefaults.LoadingIndicator(
            state = state,
            isRefreshing = isRefreshing,
            modifier = Modifier.align(Alignment.TopCenter),
            containerColor = surface.copy(alpha = 0.94f),
            color = accent,
            elevation = MilaTokens.Space.dp3,
            maxDistance = MilaTokens.Space.dp104
        )
    }
}
