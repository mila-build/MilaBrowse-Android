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
internal class MilaPullRefreshIndicatorState : PullToRefreshState {
    private val distance = mutableFloatStateOf(0f)

    override val distanceFraction: Float
        get() = distance.floatValue

    override val isAnimating: Boolean
        get() = false

    fun updateDistanceFraction(value: Float) {
        distance.floatValue = value.coerceAtLeast(0f)
    }

    override suspend fun animateToThreshold() {
        updateDistanceFraction(1f)
    }

    override suspend fun animateToHidden() {
        updateDistanceFraction(0f)
    }

    override suspend fun snapTo(targetValue: Float) {
        updateDistanceFraction(targetValue)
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
