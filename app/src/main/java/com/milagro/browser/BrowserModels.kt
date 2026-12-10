package com.milagro.browser

data class BrowserProfile(
    val id: String,
    val name: String,
    val accent: Int,
    val webProfileName: String,
    val isDefault: Boolean = false
)

data class BrowserTab(
    val id: String,
    val profileId: String,
    val webProfileName: String,
    val url: String = "about:blank",
    val title: String = "New tab",
    val isPrivate: Boolean = false,
    val loading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorMessage: String? = null,
    val thumbnailPath: String? = null
)

data class MilaBookmark(
    val id: String,
    val profileId: String,
    val title: String,
    val url: String
)

data class MilaHistoryItem(
    val id: String,
    val profileId: String,
    val title: String,
    val url: String,
    val visitedAt: Long
)

data class MilaUserScript(
    val id: String,
    val profileId: String,
    val name: String,
    val matchPattern: String,
    val source: String,
    val enabled: Boolean = true,
    val allowPrivate: Boolean = false
)

data class MilaDownload(
    val id: Long,
    val title: String,
    val url: String,
    val status: String
)

enum class MilaScreen {
    BROWSER, TABS, PROFILES, SETTINGS, CUSTOMIZATIONS, SCRIPTS, BOOKMARKS, HISTORY, DOWNLOADS
}

enum class MilaSheet {
    NONE, TOOLS, SITE_INFO, GOOGLE_SIGN_IN, PROFILE_EDITOR, FIND_IN_PAGE, CLOSE_TAB
}

data class MilaPalette(
    val name: String,
    val color: Long
)

val milaPalettes = listOf(
    MilaPalette("Ocean", 0xFF4285F4),
    MilaPalette("Sage", 0xFF34A853),
    MilaPalette("Rose", 0xFFEA4335),
    MilaPalette("Amber", 0xFFFBBC05),
    MilaPalette("Lavender", 0xFF7C75D8),
    MilaPalette("Slate", 0xFF64748B),
    MilaPalette("Mint", 0xFF10B981),
    MilaPalette("Coral", 0xFFF97316),
    MilaPalette("Teal", 0xFF0891B2),
    MilaPalette("Plum", 0xFFA855F7)
)
