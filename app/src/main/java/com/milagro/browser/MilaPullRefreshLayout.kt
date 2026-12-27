package com.milagro.browser

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Native edge-refresh container for the active WebView.
 *
 * SwipeRefreshLayout owns the pull gesture, resistance, release threshold and
 * indeterminate spinner. The scroll-up callback queries the selected WebView
 * when the gesture is evaluated, so page scrolling always wins until the
 * renderer reaches its top edge. Refresh feedback never translates or resizes
 * the WebView viewport.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val onRefresh: () -> Unit
) : SwipeRefreshLayout(context) {

    val contentHost = FrameLayout(context)

    init {
        clipToPadding = true
        addView(
            contentHost,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        setDistanceToTriggerSync((72f * resources.displayMetrics.density).roundToInt())
        setProgressViewEndTarget(false, (64f * resources.displayMetrics.density).roundToInt())
        setOnChildScrollUpCallback { _, _ ->
            !isEnabled || runCatching { canChildScrollUp() }.getOrDefault(true)
        }
        setOnRefreshListener {
            if (isEnabled) onRefresh() else isRefreshing = false
        }
    }

    /** Keep the native spinner within Mila's active semantic palette. */
    fun setMilaColors(indicatorColor: Int, trackColor: Int) {
        setColorSchemeColors(indicatorColor)
        setProgressBackgroundColorSchemeColor(trackColor)
    }

    /** Synchronize swipe feedback with WebView's real reload callbacks. */
    fun syncRefreshing(value: Boolean) {
        if (isRefreshing != value) setRefreshing(value)
    }
}

/** Shared guards remain pure so gesture policy can be tested independently. */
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
    distanceY > abs(distanceX) * 1.2f
