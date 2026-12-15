package com.milagro.browser

/**
 * Controls cold-start WebView creation without discarding any live tab renderer.
 *
 * A persisted inactive tab can remain a lightweight BrowserTab until selected.
 * An already-created tab keeps its WebView while inactive, preserving live DOM,
 * form, scroll and JavaScript state across ordinary tab switches.
 */
internal fun shouldCreateWebViewForTab(
    hasExistingView: Boolean,
    isSelected: Boolean
): Boolean = hasExistingView || isSelected

/**
 * A background, non-private tab can recover its last navigation stack after
 * Android reclaims its invisible renderer. An active or private tab must not
 * silently replay a potentially stale or cross-session navigation snapshot.
 */
internal fun shouldRestoreTabAfterBackgroundRendererLoss(
    isSelectedTab: Boolean,
    hasSavedNavigationState: Boolean,
    privateMode: Boolean
): Boolean = !isSelectedTab && hasSavedNavigationState && !privateMode
