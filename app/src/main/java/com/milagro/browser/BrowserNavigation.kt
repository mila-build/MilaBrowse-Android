package com.milagro.browser

import android.webkit.WebView

/**
 * A single decision point for app-owned Back behavior. Returning SYSTEM_BACK means
 * Compose must not consume the gesture, allowing Android's predictive animation
 * and the platform's normal Activity navigation to run.
 */
internal enum class BrowserBackAction {
    DENY_SITE_PERMISSION,
    CANCEL_CLOSE_TAB,
    RETURN_TO_PROFILES,
    CANCEL_PROFILE_EDITOR,
    DISMISS_SETTING_CHOICE,
    DISMISS_SHEET,
    CLOSE_SCRIPT_EDITOR,
    RETURN_TO_BROWSER,
    NAVIGATE_WEB_BACK,
    EXIT_PRIVATE_MODE,
    SYSTEM_BACK
}

internal fun resolveBrowserBackAction(
    sheet: MilaSheet,
    screen: MilaScreen,
    scriptEditorOpen: Boolean,
    privateMode: Boolean,
    pageCanGoBack: Boolean
): BrowserBackAction {
    when (sheet) {
        MilaSheet.SITE_PERMISSION -> return BrowserBackAction.DENY_SITE_PERMISSION
        MilaSheet.CLOSE_TAB -> return BrowserBackAction.CANCEL_CLOSE_TAB
        MilaSheet.PROFILE_TOOLS, MilaSheet.BROWSER_MENU ->
            return BrowserBackAction.RETURN_TO_PROFILES
        MilaSheet.PROFILE_EDITOR -> return BrowserBackAction.CANCEL_PROFILE_EDITOR
        MilaSheet.SETTING_CHOICE -> return BrowserBackAction.DISMISS_SETTING_CHOICE
        MilaSheet.NONE -> Unit
        else -> return BrowserBackAction.DISMISS_SHEET
    }

    if (screen == MilaScreen.SCRIPTS && scriptEditorOpen) {
        return BrowserBackAction.CLOSE_SCRIPT_EDITOR
    }
    if (screen != MilaScreen.BROWSER) return BrowserBackAction.RETURN_TO_BROWSER
    if (pageCanGoBack) return BrowserBackAction.NAVIGATE_WEB_BACK
    if (privateMode) return BrowserBackAction.EXIT_PRIVATE_MODE
    return BrowserBackAction.SYSTEM_BACK
}


/** The navigation list currently exposed by a live WebView. */
internal data class NavigationHistoryCapabilities(
    val canGoBack: Boolean,
    val canGoForward: Boolean
)

/**
 * Resolve controls from the current back/forward list, not a previously cached URL
 * or callback. Invalid/empty history indexes expose neither direction.
 */
internal fun navigationHistoryCapabilities(
    entryCount: Int,
    currentIndex: Int
): NavigationHistoryCapabilities {
    val validIndex = entryCount > 0 && currentIndex in 0 until entryCount
    if (!validIndex) return NavigationHistoryCapabilities(false, false)
    return NavigationHistoryCapabilities(
        canGoBack = currentIndex > 0,
        canGoForward = currentIndex < entryCount - 1
    )
}

internal data class BrowserNavigationSnapshot(
    val url: String?,
    val title: String?,
    val capabilities: NavigationHistoryCapabilities
) {
    val canGoBack: Boolean get() = capabilities.canGoBack
    val canGoForward: Boolean get() = capabilities.canGoForward
}

/**
 * Owns WebView Back/Forward operations and publishes a post-dispatch history
 * snapshot. WebView callbacks can arrive while Chromium is still updating its
 * back/forward list, so the snapshot is read on the view queue after the callback.
 */
internal class BrowserNavigationController(
    private val onSnapshot: (tabId: String, sourceView: WebView, snapshot: BrowserNavigationSnapshot) -> Unit
) {
    private fun readSnapshot(view: WebView): BrowserNavigationSnapshot? = runCatching {
        val history = view.copyBackForwardList()
        BrowserNavigationSnapshot(
            url = view.url,
            title = view.title,
            capabilities = navigationHistoryCapabilities(
                entryCount = history.size,
                currentIndex = history.currentIndex
            )
        )
    }.getOrNull()

    /** Defer reads when called from non-WebView lifecycle paths. */
    fun refresh(tabId: String, view: WebView) {
        view.post {
            val snapshot = readSnapshot(view) ?: return@post
            onSnapshot(tabId, view, snapshot)
        }
    }

    /**
     * WebViewClient history callbacks are delivered on the WebView thread after the
     * history list changes. Publish the current list immediately so menu controls
     * never lag the underlying BackForwardList.
     */
    fun refreshImmediately(tabId: String, view: WebView) {
        val snapshot = readSnapshot(view) ?: return
        onSnapshot(tabId, view, snapshot)
    }

    fun goBack(tabId: String, view: WebView): Boolean {
        if (!view.canGoBack()) return false
        view.goBack()
        refresh(tabId, view)
        return true
    }

    fun goForward(tabId: String, view: WebView): Boolean {
        if (!view.canGoForward()) return false
        view.goForward()
        refresh(tabId, view)
        return true
    }
}
