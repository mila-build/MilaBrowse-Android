package com.milagro.browser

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
        MilaSheet.PROFILE_TOOLS -> return BrowserBackAction.RETURN_TO_PROFILES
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
