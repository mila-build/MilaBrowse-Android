package com.milagro.browser

data class BrowserProfile(
    val id: String,
    val name: String,
    val accent: Int,
    val webProfileName: String,
    val isDefault: Boolean = false
)

/** Personal + at most 49 additional profiles = 50 total profiles. */
internal const val MAX_BROWSER_PROFILES = 50
internal const val MAX_ADDITIONAL_BROWSER_PROFILES = MAX_BROWSER_PROFILES - 1

/** The profile count includes the permanent Personal profile. */
internal fun canCreateProfile(profileCount: Int): Boolean =
    profileCount in 1 until MAX_BROWSER_PROFILES

/**
 * Repairs persisted profile lists before the UI is populated:
 * - keeps one permanent default profile at the front,
 * - removes duplicate IDs,
 * - preserves the existing Personal/default ID for tab references,
 * - caps active profiles at the product limit.
 */
internal fun normalizeBrowserProfiles(stored: List<BrowserProfile>): List<BrowserProfile> {
    val distinct = stored.filter { it.id.isNotBlank() }.distinctBy { it.id }
    val primary = distinct.firstOrNull { it.id == "personal" }
        ?: distinct.firstOrNull { it.isDefault }
        ?: BrowserProfile(
            id = "personal",
            name = "Personal",
            accent = 0xFF4285F4.toInt(),
            webProfileName = "mila_profile_personal",
            isDefault = true
        )
    val permanentProfile = primary.copy(isDefault = true)
    val additionalProfiles = distinct
        .filterNot { it.id == primary.id }
        .map { profile -> if (profile.isDefault) profile.copy(isDefault = false) else profile }
    return (listOf(permanentProfile) + additionalProfiles).take(MAX_BROWSER_PROFILES)
}

/** Website-behaviour preferences owned by one Mila profile, not the whole app. */
internal data class ProfileBrowsingPreferences(
    val searchEngine: String = "Google",
    val javaScriptEnabled: Boolean = true,
    val thirdPartyCookiesEnabled: Boolean = true,
    val popupsEnabled: Boolean = true,
    val imagesEnabled: Boolean = true,
    val pageTextSize: Int = 100
)

internal fun profileScopedPreferenceKey(key: String, profileId: String): String =
    "$key:$profileId"

internal fun normalizeBrowserSearchEngine(value: String): String = when (value) {
    "Google", "Bing", "DuckDuckGo", "Brave", "Yahoo" -> value
    else -> "Google"
}

/** Prevent accidental rapid duplicate taps without throttling programmatic tab opens. */
internal fun isDuplicateNewTabAction(
    lastRequestAtMs: Long,
    nowMs: Long,
    debounceWindowMs: Long = 450L
): Boolean = lastRequestAtMs > 0L &&
    nowMs >= lastRequestAtMs &&
    nowMs - lastRequestAtMs < debounceWindowMs

/** A quick tab action in one profile must not suppress an intentional action in another. */
internal fun shouldAcceptNewTabAction(
    lastRequestAtMsByProfile: Map<String, Long>,
    profileId: String,
    nowMs: Long,
    debounceWindowMs: Long = 450L
): Boolean = !isDuplicateNewTabAction(
    lastRequestAtMs = lastRequestAtMsByProfile[profileId] ?: 0L,
    nowMs = nowMs,
    debounceWindowMs = debounceWindowMs
)

/**
 * The Personal profile can use WebView's default store as a single-profile fallback.
 * Every secondary profile requires the provider's multi-profile feature.
 */
internal fun canAccessProfileStorage(profile: BrowserProfile?, multiProfileAvailable: Boolean): Boolean =
    profile != null && (multiProfileAvailable || profile.id == "personal" || profile.isDefault)

internal fun canOpenIsolatedProfile(profile: BrowserProfile, multiProfileAvailable: Boolean): Boolean =
    canAccessProfileStorage(profile, multiProfileAvailable)

internal fun canDeleteProfile(profile: BrowserProfile, profileCount: Int): Boolean =
    profileCount > 1 && profile.id != "personal" && !profile.isDefault

/** A pending WebView callback may only be completed by the tab that created it. */
internal fun isCallbackOwnedByTab(ownerTabId: String?, tabId: String): Boolean =
    ownerTabId != null && ownerTabId == tabId

/** Ignore late Android permission-dialog results after their owning request was replaced. */
internal fun isCurrentPermissionRequestResult(
    pendingRequestCode: Int?,
    resultRequestCode: Int
): Boolean = pendingRequestCode != null && pendingRequestCode == resultRequestCode

internal fun bookmarksForProfile(items: List<MilaBookmark>, profileId: String): List<MilaBookmark> =
    items.filter { it.profileId == profileId }

internal fun historyForProfile(items: List<MilaHistoryItem>, profileId: String): List<MilaHistoryItem> =
    items.filter { it.profileId == profileId }

internal fun scriptsForProfile(items: List<MilaUserScript>, profileId: String): List<MilaUserScript> =
    items.filter { it.profileId == profileId }

/** Regular profiles share the OS-managed Downloads queue; Private Mode has its own session queue. */
internal fun appWideDownloads(items: List<MilaDownload>): List<MilaDownload> = items.toList()

internal fun safeDownloadFileName(rawName: String?): String {
    val normalizedName = rawName.orEmpty().replace(92.toChar(), '/')
    val leafName = normalizedName.substringAfterLast('/')
    val safeName = leafName
        .replace(Regex("[^A-Za-z0-9._ -]"), "_")
        .trim()
        .trim('.')
        .take(180)
    return safeName.ifBlank { "download" }
}

internal fun normalizeStoredScriptProfile(profileId: String, privateMode: Boolean, defaultProfileId: String): String =
    if (!privateMode && profileId == "global") defaultProfileId else profileId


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
    val webViewGeneration: Int = 0,
    val isPopup: Boolean = false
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
    BROWSER, SETTINGS, CUSTOMIZATIONS, SCRIPTS, BOOKMARKS, HISTORY, DOWNLOADS
}

enum class MilaSheet {
    NONE, PROFILES, PROFILE_TOOLS, BROWSER_MENU, SITE_INFO, SITE_PERMISSION, PROFILE_EDITOR, FIND_IN_PAGE, CLOSE_TAB, SETTING_CHOICE
}

internal fun shouldAllowPopupWindows(popupsEnabled: Boolean): Boolean = popupsEnabled

/** User-clicked target=_blank links are tabs; only unsolicited windows obey the popup setting. */
internal fun shouldOpenWindowInNewTab(popupsEnabled: Boolean, isUserGesture: Boolean): Boolean =
    isUserGesture || popupsEnabled

/**
 * Resolve omnibox input as an explicit supported URI, a host address, or a search query.
 * Single-word searches stay searches, while localhost/IP targets and host:port URLs remain
 * directly reachable without forcing users to type a scheme.
 */
internal fun normalizeBrowserInput(input: String, searchEngine: String): String {
    val value = input.trim()
    if (value.isEmpty()) return ""

    val schemeMatch = Regex("^([A-Za-z][A-Za-z0-9+.-]*):").find(value)
    val scheme = schemeMatch?.groupValues?.get(1)?.lowercase()
    if (scheme in setOf("http", "https", "about", "mailto", "tel", "sms", "geo", "market", "intent")) {
        return value
    }

    val hasWhitespace = value.any(Char::isWhitespace)
    if (!hasWhitespace) {
        val candidate = runCatching { java.net.URI("https://$value") }.getOrNull()
        val host = candidate?.host?.lowercase()
        val hasPort = candidate?.port?.let { it in 1..65535 } == true
        val isLocalHost = host == "localhost" || host?.endsWith(".localhost") == true
        val isIpv4 = !host.isNullOrBlank() &&
            host.matches(Regex("^(?:[0-9]{1,3}\\.){3}[0-9]{1,3}$")) &&
            host.split('.').all { segment -> segment.toIntOrNull()?.let { it in 0..255 } == true }
        val isDomain = !host.isNullOrBlank() && host.contains('.')
        if (!host.isNullOrBlank() && (isDomain || hasPort || isLocalHost)) {
            val schemePrefix = if (isLocalHost || isIpv4) "http://" else "https://"
            return schemePrefix + value
        }
    }

    val encodedQuery = java.net.URLEncoder.encode(value, "UTF-8")
    val searchBase = when (searchEngine) {
        "Bing" -> "https://www.bing.com/search?q="
        "DuckDuckGo" -> "https://duckduckgo.com/?q="
        "Brave" -> "https://search.brave.com/search?q="
        "Yahoo" -> "https://search.yahoo.com/search?p="
        else -> "https://www.google.com/search?q="
    }
    return searchBase + encodedQuery
}

internal fun paletteColorAt(index: Int): Int =
    milaPalettes[index.coerceIn(0, milaPalettes.lastIndex)].color.toInt()

data class MilaPalette(
    val name: String,
    val color: Long
)

internal fun normalizePageTextSize(value: Int): Int = value.coerceIn(80, 150)

internal fun normalizeToolbarHeightDp(value: Int): Int = value.coerceIn(56, 84)

internal fun normalizeToolbarCornerRadiusDp(value: Int): Int = value.coerceIn(20, 48)

internal fun toolbarSettingsAccessAvailable(tabCounterVisible: Boolean, moreToolsVisible: Boolean): Boolean =
    tabCounterVisible || moreToolsVisible

// Smaller first-run tab cards; each regular profile persists its own selected dimensions.
internal const val DEFAULT_TAB_PREVIEW_HEIGHT_DP = 112
internal const val DEFAULT_TAB_PREVIEW_WIDTH_DP = 128

internal fun normalizeTabPreviewHeightDp(value: Int): Int = value.coerceIn(96, 208)
internal fun normalizeTabPreviewWidthDp(value: Int): Int = value.coerceIn(112, 240)

/**
 * The old height default was not persisted, so any saved height is an explicit user choice.
 * The old width default was auto-persisted on profile load and can be migrated safely.
 */
internal fun resolveTabPreviewHeightDp(savedValue: Int?): Int =
    normalizeTabPreviewHeightDp(savedValue ?: DEFAULT_TAB_PREVIEW_HEIGHT_DP)

internal fun resolveTabPreviewWidthDp(savedValue: Int?): Int =
    normalizeTabPreviewWidthDp(if (savedValue == null || savedValue == 148) DEFAULT_TAB_PREVIEW_WIDTH_DP else savedValue)

/** A new tab must always use its native branded preview, never a saved WebView bitmap. */
internal fun shouldUseStoredTabThumbnail(tabUrl: String, showPreviews: Boolean): Boolean =
    showPreviews && tabUrl != "about:blank"

internal fun tabDisplayTitle(tab: BrowserTab): String {
    if (tab.url == "about:blank") return "New tab"
    val pageTitle = tab.title.trim()
    if (pageTitle.isNotEmpty() && pageTitle != tab.url) return pageTitle
    return runCatching {
        java.net.URI(tab.url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: tab.url
}

data class MilaGradient(
    val name: String,
    val startColor: Long,
    val endColor: Long
)

val milaGradients = listOf(
    MilaGradient("Aurora", 0xFF4285F4L, 0xFF34A853L),
    MilaGradient("Sunset", 0xFFEA4335L, 0xFFFBBC05L),
    MilaGradient("Berry", 0xFF7C4DFFL, 0xFFEC407AL),
    MilaGradient("Ocean", 0xFF0891B2L, 0xFF2563EBL),
    MilaGradient("Mint", 0xFF10B981L, 0xFF84CC16L),
    MilaGradient("Peach", 0xFFF97316L, 0xFFF472B6L),
    MilaGradient("Lavender", 0xFF6366F1L, 0xFFA855F7L),
    MilaGradient("Ember", 0xFFB45309L, 0xFFEF4444L),
    MilaGradient("Glacier", 0xFF0EA5E9L, 0xFF67E8F9L),
    MilaGradient("Forest", 0xFF166534L, 0xFF65A30DL),
    MilaGradient("Blue Hour", 0xFF1E3A8AL, 0xFF60A5FAL),
    MilaGradient("Tropical", 0xFF06B6D4L, 0xFF22C55EL),
    MilaGradient("Rosewater", 0xFFF43F5EL, 0xFFFDA4AEL),
    MilaGradient("Royal", 0xFF4338CAL, 0xFF9333EAL),
    MilaGradient("Citrus", 0xFF84CC16L, 0xFFFACC15L),
    MilaGradient("Twilight", 0xFF312E81L, 0xFFBE185DL),
    MilaGradient("Cove", 0xFF0F766EL, 0xFF67E8F9L),
    MilaGradient("Cotton Candy", 0xFFC026D3L, 0xFFF9A8D4L),
    MilaGradient("Mojito", 0xFF15803DL, 0xFFBEF264L),
    MilaGradient("Autumn", 0xFF9A3412L, 0xFFF59E0BL),
    MilaGradient("Arctic Dawn", 0xFF1D4ED8L, 0xFFC4B5FDL),
    MilaGradient("Mauve Sky", 0xFF7E22CEL, 0xFFFDA4AEL),
    MilaGradient("Midnight Coast", 0xFF0F172AL, 0xFF0EA5E9L),
    MilaGradient("Golden Hour", 0xFFB45309L, 0xFFFDE68AL)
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
    MilaPalette("Peach", 0xFFE58C72L),
    MilaPalette("Azure", 0xFF2563EBL),
    MilaPalette("Ember", 0xFFDC5B35L),
    MilaPalette("Lagoon", 0xFF0F9D8AL),
    MilaPalette("Lilac", 0xFF9B8AFBL),
    MilaPalette("Graphite", 0xFF475569L),
    MilaPalette("Spring", 0xFF65A30DL),
    MilaPalette("Ruby", 0xFFBE123CL),
    MilaPalette("Pearl", 0xFF78909CL),
    MilaPalette("Cobalt", 0xFF1D4ED8L),
    MilaPalette("Seafoam", 0xFF2DD4BFL),
    MilaPalette("Guava", 0xFFF43F5EL),
    MilaPalette("Sand", 0xFFC08457L),
    MilaPalette("Violet", 0xFF7C3AEDL),
    MilaPalette("Pine", 0xFF047857L),
    MilaPalette("Saffron", 0xFFD97706L),
    MilaPalette("Frost", 0xFF38BDF8L),
    MilaPalette("Magenta", 0xFFD946EFL),
    MilaPalette("Mauve", 0xFF9D174DL),
    MilaPalette("Olive", 0xFF808000L),
    MilaPalette("Periwinkle", 0xFF818CF8L),
    MilaPalette("Terracotta", 0xFFB45309L),
    MilaPalette("Vermilion", 0xFFE11D48L),
    MilaPalette("Aqua", 0xFF06B6D4L)
)


/**
 * Resolves an accent color from a profile to the palette index displayed in Customizations.
 * Unknown legacy colors fall back to the persisted global palette selection.
 */
internal fun paletteIndexForAccent(accent: Int, fallback: Int = 0): Int {
    val index = milaPalettes.indexOfFirst { it.color.toInt() == accent }
    return if (index >= 0) index else fallback.coerceIn(0, milaPalettes.lastIndex)
}

/**
 * Evaluates the host, scheme and path portions of a WebExtension-style match pattern.
 * This is deliberately limited to HTTP(S) pages: scripts never run on app, file or
 * content URLs. A wildcard path matches subpaths; an exact path remains exact.
 */
internal fun matchesUserScriptPattern(matchPattern: String, rawUrl: String): Boolean {
    val uri = try {
        java.net.URI(rawUrl)
    } catch (_: Exception) {
        return false
    }
    val scheme = uri.scheme?.lowercase() ?: return false
    val host = uri.host?.lowercase() ?: return false
    if (scheme != "http" && scheme != "https") return false

    val pattern = matchPattern.trim()
    if (pattern.isBlank()) return false
    if (pattern == "<all_urls>" || pattern == "*://*/*") return true

    val separator = pattern.indexOf("://")
    val schemePattern = if (separator >= 0) pattern.substring(0, separator) else "*"
    val remainder = if (separator >= 0) pattern.substring(separator + 3) else pattern
    val pathStart = remainder.indexOf('/')
    val hostPattern = if (pathStart >= 0) remainder.substring(0, pathStart) else remainder
    val pathPattern = if (pathStart >= 0) remainder.substring(pathStart) else "/*"

    val schemeMatches = schemePattern == "*" || schemePattern.equals(scheme, ignoreCase = true)
    if (!schemeMatches || hostPattern.isBlank()) return false

    val normalizedHostPattern = hostPattern.lowercase()
    val hostMatches = when {
        normalizedHostPattern == "*" -> true
        normalizedHostPattern.startsWith("*.") -> {
            val base = normalizedHostPattern.removePrefix("*.")
            host == base || host.endsWith(".$base")
        }
        else -> host == normalizedHostPattern
    }
    if (!hostMatches) return false

    val path = uri.rawPath?.ifBlank { "/" } ?: "/"
    val regex = buildString {
        append('^')
        pathPattern.forEach { character ->
            if (character == '*') append(".*") else append(Regex.escape(character.toString()))
        }
        append(36.toChar())
    }
    return Regex(regex).matches(path)
}


/**
 * All HTTP/HTTPS destinations, including account sign-in pages, use the active
 * WebView profile. External applications are reserved for non-web URL schemes.
 */
internal fun isHttpOrHttpsUrl(rawUrl: String): Boolean {
    val uri = try {
        java.net.URI(rawUrl)
    } catch (_: Exception) {
        return false
    }
    val scheme = uri.scheme
    return !uri.rawAuthority.isNullOrBlank() &&
        (scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true))
}


/**
 * Validates the supported HTTP(S) userscript match-pattern grammar.
 * A pattern must identify a host; the broad all-sites pattern remains available
 * only when the user enters it explicitly.
 */
internal fun isValidUserScriptMatchPattern(rawPattern: String): Boolean {
    val pattern = rawPattern.trim()
    if (pattern.isBlank()) return false
    if (pattern == "<all_urls>" || pattern == "*://*/*") return true

    val separator = pattern.indexOf("://")
    if (separator <= 0) return false
    val schemePattern = pattern.substring(0, separator).lowercase()
    if (schemePattern !in setOf("*", "http", "https")) return false

    val remainder = pattern.substring(separator + 3)
    val pathStart = remainder.indexOf('/')
    val hostPattern = if (pathStart >= 0) remainder.substring(0, pathStart) else remainder
    if (hostPattern.isBlank() || hostPattern.any { it in ":@?#[]" }) return false

    val sampleHost = when {
        hostPattern == "*" -> "example.invalid"
        hostPattern.startsWith("*.") -> hostPattern.removePrefix("*.")
        else -> hostPattern
    }
    val sampleScheme = if (schemePattern == "*") "https" else schemePattern
    val pathPattern = if (pathStart >= 0) remainder.substring(pathStart) else "/*"
    val samplePath = pathPattern.replace("*", "mila-probe")
    return matchesUserScriptPattern(pattern, "$sampleScheme://$sampleHost$samplePath")
}
