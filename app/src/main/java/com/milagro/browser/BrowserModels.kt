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
    val thumbnailPath: String? = null,
    // Incremented only when a dead renderer must be replaced. This gives Compose
    // a stable, explicit lifecycle key without rebuilding the WebView on every state update.
    val rendererGeneration: Int = 0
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
    NONE, SITE_INFO, GOOGLE_SIGN_IN, SITE_PERMISSION, PROFILE_EDITOR, FIND_IN_PAGE, CLOSE_TAB
}

data class MilaPalette(
    val name: String,
    val color: Long
)

val milaPalettes = listOf(
    MilaPalette("Ocean", 0xFF4285F4L),
    MilaPalette("Sage", 0xFF34A853L),
    MilaPalette("Rose", 0xFFEA4335L),
    MilaPalette("Amber", 0xFFFBBC05L),
    MilaPalette("Lavender", 0xFF7C75D8L),
    MilaPalette("Slate", 0xFF64748BL),
    MilaPalette("Mint", 0xFF10B981L),
    MilaPalette("Coral", 0xFFF97316L),
    MilaPalette("Teal", 0xFF0891B2L),
    MilaPalette("Plum", 0xFFA855F7L),
    MilaPalette("Sky", 0xFF0EA5E9L),
    MilaPalette("Forest", 0xFF16834AL),
    MilaPalette("Cranberry", 0xFFBE3455L),
    MilaPalette("Citrus", 0xFF9AAB24L),
    MilaPalette("Indigo", 0xFF4F46E5L),
    MilaPalette("Orchid", 0xFFBE5AA5L),
    MilaPalette("Copper", 0xFFB86A3CL),
    MilaPalette("Ice", 0xFF4AA6BCL),
    MilaPalette("Midnight", 0xFF334155L),
    MilaPalette("Peach", 0xFFE58C72L)
)
