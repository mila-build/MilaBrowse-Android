package com.milagro.browser

/** Arrowhead fades in during the final part of Mila's M-to-refresh-arrow morph. */
internal fun milaPullRefreshArrowHeadProgress(progress: Float): Float =
    ((progress.coerceIn(0f, 1f) - 0.72f) / 0.28f).coerceIn(0f, 1f)
