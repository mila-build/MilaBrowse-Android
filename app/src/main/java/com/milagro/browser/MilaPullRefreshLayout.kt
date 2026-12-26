package com.milagro.browser

import android.content.Context
import android.widget.FrameLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import kotlin.math.roundToInt

/**
 * Native nested-scroll refresh container for the active WebView.
 *
 * SwipeRefreshLayout owns touch arbitration and its indicator animation. The
 * WebView remains stationary during the gesture; there is no manual pointer
 * capture or translation of the page viewport. The child-scroll callback asks
 * the live WebView whether it can still scroll toward the top.
 */
internal class MilaPullRefreshLayout(
    context: Context,
    private val canChildScrollUp: () -> Boolean,
    private val isPageAlreadyRefreshing: () -> Boolean,
    private val onRefresh: () -> Unit
) : SwipeRefreshLayout(context) {

    val contentHost = FrameLayout(context)

    private val density = resources.displayMetrics.density
    private var indicatorColor = 0xFF356FCA.toInt()
    private var indicatorTrackColor = 0xFFF1F4F2.toInt()

    init {
        addView(
            contentHost,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        setSize(SwipeRefreshLayout.DEFAULT)
        setDistanceToTriggerSync((68f * density).roundToInt())
        setProgressViewOffset(
            false,
            (22f * density).roundToInt(),
            (82f * density).roundToInt()
        )
        setOnChildScrollUpCallback { _, _ ->
            runCatching { canChildScrollUp() }.getOrDefault(true)
        }
        setOnRefreshListener {
            if (shouldStartMilaPullRefresh(
                    enabled = isEnabled,
                    refreshing = runCatching { isPageAlreadyRefreshing() }.getOrDefault(true)
                )
            ) {
                onRefresh()
            } else {
                isRefreshing = false
            }
        }
        applyIndicatorColors()
    }

    /** Keep the native spinner in sync with WebView's actual reload lifecycle. */
    fun syncRefreshing(value: Boolean) {
        if (isRefreshing != value) isRefreshing = value
    }

    fun setIndicatorColors(indicator: Int, track: Int) {
        if (indicatorColor == indicator && indicatorTrackColor == track) return
        indicatorColor = indicator
        indicatorTrackColor = track
        applyIndicatorColors()
    }

    private fun applyIndicatorColors() {
        setColorSchemeColors(indicatorColor)
        setProgressBackgroundColorSchemeColor(indicatorTrackColor)
    }
}

/** Shared guard for swipe and programmatic refresh entry points. */
internal fun shouldStartMilaPullRefresh(enabled: Boolean, refreshing: Boolean): Boolean =
    enabled && !refreshing
