package com.milagro.browser

import kotlin.math.roundToInt
import java.util.UUID

internal const val DEFAULT_ACTION_LABEL_MODE = "Icons only"
internal const val DEFAULT_TAB_GROUP_OMNIBOX_ENABLED = true
internal const val DEFAULT_PAGE_LOADING_STYLE = "Pill gradient"
internal const val DEFAULT_HAPTIC_FEEDBACK_ENABLED = true
internal const val DEFAULT_PROFILE_SWITCH_SOUND_ENABLED = true
// Loading fill is gradient-only. Keep the single option so old profile records
// and callers still have one canonical value after migration.
internal val pageLoadingStyleOptions = listOf("Pill gradient")

internal fun normalizePageLoadingStyle(value: String?): String = DEFAULT_PAGE_LOADING_STYLE

internal fun shouldShowMilaFeedback(message: String, hasAction: Boolean = false): Boolean {
    if (hasAction) return true
    val value = message.trim().lowercase()
    if (value.isBlank()) return false
    return listOf(
        "opened in new tab",
        "opened in background tab",
        "profile created",
        "profile updated",
        " deleted",
        "couldn't",
        "could not",
        "can't",
        "cannot",
        "failed",
        "error",
        "unavailable",
        "unsupported",
        "blocked",
        "cleared",
        "stopped",
        "permission",
        "renderer stopped",
        "sign in again",
        "update android system webview",
        "no app can open",
        "default browser"
    ).any { marker -> value.contains(marker) }
}

internal fun shouldDismissAddressEditorOnGesture(maximumMovePx: Float, touchSlopPx: Float): Boolean =
    maximumMovePx.isFinite() && touchSlopPx.isFinite() &&
        maximumMovePx >= 0f && touchSlopPx >= 0f && maximumMovePx <= touchSlopPx

/** A floating page-item menu opens on the side with more usable page space. */
internal fun shouldOpenMilaContextMenuAbove(
    availableAbovePx: Int,
    availableBelowPx: Int
): Boolean = availableAbovePx > availableBelowPx

internal fun shouldUseCustomWebContextMenuForTarget(
    hitTestType: Int,
    hasLink: Boolean,
    hasImage: Boolean,
    hasVideo: Boolean,
    isEditableTarget: Boolean = false
): Boolean = !isEditableTarget && (
    shouldUseCustomWebContextMenu(hitTestType) ||
        (hitTestType == 0 && (hasLink || hasImage || hasVideo))
    )

internal fun normalizeInterfaceDensity(value: String?): String =
    value?.takeIf { it in setOf("Compact", "Comfortable", "Spacious") } ?: "Compact"

internal fun normalizeActionLabelMode(value: String?): String =
    value?.takeIf { it in setOf("Icons only", "Small labels") } ?: DEFAULT_ACTION_LABEL_MODE

/** Hide browser navigation chrome while the address editor is active. */
internal fun shouldShowAddressToolbarNavigationActions(
    showNavigationActions: Boolean,
    editingAddress: Boolean
): Boolean = showNavigationActions && !editingAddress

/** Toggle one expanded Settings section; selecting it twice collapses the section. */
internal fun toggleSettingsCategory(current: String?, selected: String): String? =
    if (current == selected) null else selected

data class BrowserProfile(
    val id: String,
    val name: String,
    val accent: Int,
    val webProfileName: String,
    val isDefault: Boolean = false,
    // Empty/-1 inherits application defaults for profiles created by older versions.
    val tabPreviewSize: String = "",
    val toolbarDensity: String = "",
    val toolbarGradientIndex: Int = -1,
    val toolbarShowBack: Boolean? = null,
    val toolbarShowPageIcon: Boolean? = null,
    val toolbarShowReload: Boolean? = null,
    val toolbarShowHome: Boolean? = null,
    val toolbarShowTabs: Boolean? = null,
    val iconKey: String = "person",
    val desktopSite: Boolean = false,
    val iconOrbEnabled: Boolean = true,
    val groupIconKey: String = "folder",
    /** Omnibox progress treatment selected for this profile. */
    val omniboxLoadingStyle: String = "",
)

/**
 * Find legacy WebView stores that were assigned to more than one profile.
 * Every profile using one of these namespaces must migrate to fresh storage;
 * the old shared namespace is queued for deletion after the profiles are saved.
 */
internal fun duplicateProfileWebStoreNames(profiles: List<BrowserProfile>): Set<String> =
    profiles.asSequence()
        .map { it.webProfileName.trim() }
        .filter { it.startsWith("mila_profile_") }
        .groupingBy { it }
        .eachCount()
        .filterValues { it > 1 }
        .keys

/**
 * Enforce one named WebView store per profile. A duplicate legacy store is never
 * retained by any profile because it may already contain another profile's
 * cookies. Every owner moves to a fresh unique namespace instead.
 */
internal fun normalizeProfileWebStoreNames(profiles: List<BrowserProfile>): List<BrowserProfile> {
    val originalNames = profiles.map { it.webProfileName.trim() }
    val duplicateNames = duplicateProfileWebStoreNames(profiles)
    // Reserve every old valid name, including duplicated ones, so a generated
    // recovery name cannot accidentally point back to a legacy shared cookie jar.
    val reservedNames = originalNames.filter { it.startsWith("mila_profile_") }.toMutableSet()
    val usedNames = mutableSetOf<String>()

    return profiles.mapIndexed { index, profile ->
        val storedName = originalNames[index]
        val usableStoredName = storedName.startsWith("mila_profile_") &&
            storedName !in duplicateNames &&
            storedName !in usedNames
        val resolvedName = if (usableStoredName) {
            storedName
        } else {
            val baseName = "mila_profile_${profile.id}_isolated"
            var candidate = baseName
            var suffix = 1
            while (candidate in reservedNames || candidate in usedNames) {
                candidate = "${baseName}_${index}_${suffix++}"
            }
            candidate
        }
        usedNames.add(resolvedName)
        if (resolvedName == profile.webProfileName) profile
        else profile.copy(webProfileName = resolvedName)
    }
}

/** Apply toolbar presentation preferences to the owning profile. */
internal fun BrowserProfile.withToolbarPreferences(
    gradientIndex: Int? = null,
    showBack: Boolean? = null,
    showPageIcon: Boolean? = null,
    showReload: Boolean? = null,
    showHome: Boolean? = null,
    showTabs: Boolean? = null
): BrowserProfile = copy(
    toolbarGradientIndex = gradientIndex?.coerceIn(0, milaGradients.lastIndex)
        ?: toolbarGradientIndex,
    toolbarShowBack = showBack ?: toolbarShowBack,
    toolbarShowPageIcon = showPageIcon ?: toolbarShowPageIcon,
    toolbarShowReload = showReload ?: toolbarShowReload,
    toolbarShowHome = showHome ?: toolbarShowHome,
    toolbarShowTabs = showTabs ?: toolbarShowTabs
)

/**
 * The Personal profile can use WebView's default store as a single-profile fallback.
 * Every secondary profile requires the provider's multi-profile feature.
 */
internal fun canAccessProfileStorage(profile: BrowserProfile?, multiProfileAvailable: Boolean): Boolean =
    profile != null && (multiProfileAvailable || profile.id == "personal" || profile.isDefault)

internal fun canOpenIsolatedProfile(profile: BrowserProfile, multiProfileAvailable: Boolean): Boolean =
    canAccessProfileStorage(profile, multiProfileAvailable)

/** Editing Personal changes only its local profile metadata and needs no second WebView store. */
internal fun canEditProfile(profile: BrowserProfile?, multiProfileAvailable: Boolean): Boolean =
    profile != null && (multiProfileAvailable || profile.id == "personal" || profile.isDefault)

/**
 * Cache owners mirror WebView storage isolation: one default cache without
 * MULTI_PROFILE, or one cache per distinct named WebView profile when supported.
 * A null owner means the process-local default WebView store.
 */
internal fun webProfileCacheOwnersToClear(
    profiles: List<BrowserProfile>,
    multiProfileAvailable: Boolean
): List<BrowserProfile?> = if (multiProfileAvailable) {
    profiles.distinctBy { it.webProfileName }.ifEmpty { listOf(null) }
} else {
    listOf(null)
}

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

/** Small, profile-scoped content sets shown below the New Tab search field. */
internal fun newTabSavedPages(
    items: List<MilaBookmark>,
    profileId: String,
    limit: Int = 3
): List<MilaBookmark> = items.asSequence()
    .filter { it.profileId == profileId }
    .take(limit.coerceAtLeast(0))
    .toList()

internal fun newTabRecentPages(
    items: List<MilaHistoryItem>,
    profileId: String,
    limit: Int = 3
): List<MilaHistoryItem> = items.asSequence()
    .filter { it.profileId == profileId }
    .sortedByDescending { it.visitedAt }
    .take(limit.coerceAtLeast(0))
    .toList()

/** Search the already profile-scoped history snapshot by page title or URL. */
internal fun filterHistoryItems(items: List<MilaHistoryItem>, query: String): List<MilaHistoryItem> {
    val normalized = query.trim()
    if (normalized.isEmpty()) return items
    return items.filter { item ->
        item.title.contains(normalized, ignoreCase = true) ||
            item.url.contains(normalized, ignoreCase = true)
    }
}

/** Remove one visit only from the profile that owns it. */
internal fun withoutHistoryEntryForProfile(
    items: List<MilaHistoryItem>,
    entryId: String,
    profileId: String
): List<MilaHistoryItem> = items.filterNot { it.id == entryId && it.profileId == profileId }

/** Clear one profile's visits without disturbing any other profile's history. */
internal fun withoutHistoryForProfile(
    items: List<MilaHistoryItem>,
    profileId: String
): List<MilaHistoryItem> = items.filterNot { it.profileId == profileId }

internal fun scriptsForProfile(items: List<MilaUserScript>, profileId: String): List<MilaUserScript> =
    items.filter { it.profileId == profileId }

internal fun downloadsForProfile(items: List<MilaDownload>, profileId: String): List<MilaDownload> =
    items.filter { it.profileId == profileId }

internal fun sitePermissionsForProfile(
    items: List<MilaSitePermission>,
    profileId: String
): List<MilaSitePermission> = items.filter { it.profileId == profileId }

internal fun sitePermissionDecisionForProfile(
    items: List<MilaSitePermission>,
    profileId: String,
    origin: String,
    permission: String
): Boolean? = items.firstOrNull {
    it.profileId == profileId && it.origin == origin && it.permission == permission
}?.allowed

internal fun downloadFileNameFromDisposition(disposition: String?, fallbackName: String?): String? =
    com.milagro.browser.download.downloadFileNameFromDisposition(disposition, fallbackName)

internal fun safeDownloadFileName(rawName: String?): String =
    com.milagro.browser.download.safeDownloadFileName(rawName)

internal fun resolveDownloadFileName(url: String?, disposition: String?, mimeType: String?): String =
    com.milagro.browser.download.resolveDownloadFileName(url, disposition, mimeType)

private val downloadMimeByExtension = mapOf(
    "apk" to "application/vnd.android.package-archive",
    "xapk" to "application/vnd.android.package-archive",
    "apks" to "application/vnd.android.package-archive",
    "pdf" to "application/pdf",
    "zip" to "application/zip",
    "gz" to "application/gzip",
    "7z" to "application/x-7z-compressed",
    "rar" to "application/vnd.rar",
    "tar" to "application/x-tar",
    "bz2" to "application/x-bzip2",
    "iso" to "application/x-iso9660-image",
    "epub" to "application/epub+zip",
    "doc" to "application/msword",
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "xls" to "application/vnd.ms-excel",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "ppt" to "application/vnd.ms-powerpoint",
    "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "json" to "application/json",
    "xml" to "application/xml",
    "js" to "text/javascript",
    "html" to "text/html",
    "htm" to "text/html",
    "txt" to "text/plain",
    "md" to "text/markdown",
    "csv" to "text/csv",
    "css" to "text/css",
    "sql" to "application/sql",
    "ics" to "text/calendar",
    "wasm" to "application/wasm",
    "png" to "image/png",
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "gif" to "image/gif",
    "webp" to "image/webp",
    "svg" to "image/svg+xml",
    "avif" to "image/avif",
    "bmp" to "image/bmp",
    "heic" to "image/heic",
    "heif" to "image/heic",
    "mp3" to "audio/mpeg",
    "wav" to "audio/wav",
    "ogg" to "audio/ogg",
    "oga" to "audio/ogg",
    "opus" to "audio/ogg",
    "m4a" to "audio/mp4",
    "aac" to "audio/aac",
    "flac" to "audio/flac",
    "amr" to "audio/amr",
    "mid" to "audio/midi",
    "midi" to "audio/midi",
    "wma" to "audio/x-ms-wma",
    "mp4" to "video/mp4",
    "m4v" to "video/mp4",
    "webm" to "video/webm",
    "mkv" to "video/x-matroska",
    "mov" to "video/quicktime",
    "3gp" to "video/3gpp",
    "3g2" to "video/3gpp2",
    "avi" to "video/x-msvideo",
    "mpg" to "video/mpeg",
    "mpeg" to "video/mpeg",
    "ts" to "video/mp2t",
    "flv" to "video/x-flv",
    "wmv" to "video/x-ms-wmv",
    "ttf" to "font/ttf",
    "otf" to "font/otf",
    "woff" to "font/woff",
    "woff2" to "font/woff2",
    "torrent" to "application/x-bittorrent"
)

private val genericDownloadMimeTypes = setOf(
    "", "application/octet-stream", "binary/octet-stream", "application/x-download",
    "application/download", "application/force-download", "application/unknown",
    "application/zip-compressed", "*/*", "application/*", "multipart/x-mixed-replace"
)

internal fun downloadMimeTypeFromExtension(fileName: String): String? {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return downloadMimeByExtension[extension]
}

internal fun isGenericDownloadMimeType(value: String?): Boolean =
    value.orEmpty().substringBefore(';').trim().lowercase() in genericDownloadMimeTypes

private fun ByteArray.matchesAscii(start: Int, text: String): Boolean {
    if (start < 0 || start + text.length > size) return false
    for (index in text.indices) {
        if ((this[start + index].toInt() and 0xFF) != text[index].code) return false
    }
    return true
}

private fun ByteArray.unsigned(index: Int): Int =
    if (index in indices) this[index].toInt() and 0xFF else -1

/** Detect common binary formats from their file signature when the name has no usable extension. */
internal fun sniffDownloadMimeType(header: ByteArray?, fileName: String = ""): String? {
    if (header == null || header.isEmpty()) return null
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when {
        header.matchesAscii(0, "%PDF-") -> "application/pdf"
        header.matchesAscii(0, "PK\u0003\u0004") || header.matchesAscii(0, "PK\u0005\u0006") -> "application/zip"
        header.matchesAscii(0, "Rar!") -> "application/vnd.rar"
        header.matchesAscii(0, "7z\u00BC\u00AF\u0027\u001C") -> "application/x-7z-compressed"
        header.unsigned(0) == 0x1F && header.unsigned(1) == 0x8B -> "application/gzip"
        header.matchesAscii(0, "BZh") -> "application/x-bzip2"
        header.unsigned(0) == 0x89 && header.matchesAscii(1, "PNG\r\n\u001A\n") -> "image/png"
        header.unsigned(0) == 0xFF && header.unsigned(1) == 0xD8 && header.unsigned(2) == 0xFF -> "image/jpeg"
        header.matchesAscii(0, "GIF87a") || header.matchesAscii(0, "GIF89a") -> "image/gif"
        header.matchesAscii(0, "BM") && extension in setOf("bmp", "dib") -> "image/bmp"
        header.matchesAscii(0, "fLaC") -> "audio/flac"
        header.matchesAscii(0, "OggS") -> if (extension in setOf("ogv", "video")) "video/ogg" else "audio/ogg"
        header.matchesAscii(0, "ID3") ||
            (header.unsigned(0) == 0xFF && (header.unsigned(1) and 0xE0) == 0xE0) -> "audio/mpeg"
        header.matchesAscii(0, "RIFF") && header.matchesAscii(8, "WEBP") -> "image/webp"
        header.matchesAscii(0, "RIFF") && header.matchesAscii(8, "WAVE") -> "audio/wav"
        header.matchesAscii(0, "RIFF") && header.matchesAscii(8, "AVI ") -> "video/x-msvideo"
        header.unsigned(0) == 0x1A && header.unsigned(1) == 0x45 &&
            header.unsigned(2) == 0xDF && header.unsigned(3) == 0xA3 ->
            if (extension == "webm") "video/webm" else "video/x-matroska"
        header.matchesAscii(4, "ftyp") -> {
            val brand = if (header.size >= 12) String(header, 8, 4, Charsets.ISO_8859_1) else ""
            when {
                brand == "M4A " || brand == "M4B " -> "audio/mp4"
                brand == "qt  " -> "video/quicktime"
                brand in setOf("heic", "heix", "hevc", "mif1", "msf1") -> "image/heic"
                brand in setOf("avif", "avis") -> "image/avif"
                brand.startsWith("3gp") || brand.startsWith("3g2") -> "video/3gpp"
                else -> "video/mp4"
            }
        }
        else -> null
    }
}

/** Pick a concrete MIME type for opening a finished download from its name, header and declared type. */
internal fun resolveDownloadOpenMimeType(
    fileName: String,
    declaredMimeType: String?,
    headerBytes: ByteArray? = null
): String {
    downloadMimeTypeFromExtension(fileName)?.let { return it }
    val declared = declaredMimeType.orEmpty().substringBefore(';').trim().lowercase()
    val concreteDeclared = declared.takeIf {
        it.contains('/') && !it.endsWith("/*") && !isGenericDownloadMimeType(it)
    }
    val sniffed = sniffDownloadMimeType(headerBytes, fileName)
    if (sniffed != null && (concreteDeclared == null || sniffed != "application/zip")) return sniffed
    return concreteDeclared ?: sniffed ?: "*/*"
}

internal fun normalizeStoredScriptProfile(profileId: String, privateMode: Boolean, defaultProfileId: String): String =
    if (!privateMode && profileId == "global") defaultProfileId else profileId


/** Map the concise Settings label to the established internal split-toolbar value. */
internal fun normalizeToolbarPosition(value: String): String = when (value) {
    "Bottom" -> "Bottom"
    "Split", "Split floating" -> "Split floating"
    else -> "Top"
}

/**
 * Return a thumbnail canvas that preserves the source WebView viewport aspect ratio.
 * Capturing the full viewport avoids a fixed-height bitmap clipping different devices.
 */
internal fun tabPreviewBitmapDimensions(
    viewWidth: Int,
    viewHeight: Int,
    targetWidth: Int = 360
): Pair<Int, Int> {
    val width = targetWidth.coerceAtLeast(1)
    val sourceWidth = viewWidth.coerceAtLeast(1)
    val sourceHeight = viewHeight.coerceAtLeast(1)
    val height = (width.toDouble() * sourceHeight / sourceWidth)
        .roundToInt()
        .coerceAtLeast(1)
    return width to height
}

/**
 * Wide thumbnail-first cards show the page capture beside tab metadata. Narrow
 * two-column cards stack the preview and metadata so 48dp actions never get
 * squeezed into a narrow horizontal row.
 */
private const val TAB_GRID_CARD_VERTICAL_PADDING_DP = 8

internal fun tabGridCardHeightDp(previewSize: String): Int = when (previewSize) {
    "Spacious" -> 132
    "Comfortable" -> 120
    else -> 108
}

internal fun tabGridCompactCardHeightDp(previewSize: String): Int = when (previewSize) {
    "Spacious" -> 204
    "Comfortable" -> 196
    else -> 188
}

internal fun tabGridPreviewHeightDp(previewSize: String): Int =
    (tabGridCardHeightDp(previewSize) - TAB_GRID_CARD_VERTICAL_PADDING_DP).coerceAtLeast(1)

/** True only for the tab that may receive browser input and accessibility focus. */
internal fun isSelectedWebView(tabId: String, selectedTabId: String): Boolean =
    tabId.isNotBlank() && tabId == selectedTabId

internal fun shouldDetachInactiveWebViewFromHost(tabId: String, selectedTabId: String): Boolean =
    tabId.isNotBlank() && tabId != selectedTabId

internal fun shouldMaterializeWebViewForTab(
    hasExistingView: Boolean,
    isPopup: Boolean,
    url: String
): Boolean = hasExistingView || isPopup ||
    (url.isNotBlank() && !url.equals("about:blank", ignoreCase = true))

internal const val DEFAULT_TRACKER_BLOCKING_ENABLED = true
internal const val DEFAULT_DO_NOT_TRACK_ENABLED = true

internal fun doNotTrackRequestHeaders(enabled: Boolean, rawUrl: String? = null): Map<String, String> =
    if (enabled && (rawUrl.isNullOrBlank() || !isGoogleOAuthUrl(rawUrl))) {
        mapOf("DNT" to "1")
    } else {
        emptyMap()
    }

internal fun isDefaultBrowserPackage(resolvedPackageName: String?, appPackageName: String): Boolean =
    appPackageName.isNotBlank() && resolvedPackageName == appPackageName

internal const val DO_NOT_TRACK_DOCUMENT_START_SCRIPT = """
    (() => {
        const host = (location.hostname || "").toLowerCase().replace(/\.$/, "");
        if (host === "accounts.google.com") return;
        const descriptor = { configurable: true, enumerable: true, get: () => "1" };
        try {
            if (window.Navigator) {
                Object.defineProperty(Navigator.prototype, "doNotTrack", descriptor);
                Object.defineProperty(Navigator.prototype, "msDoNotTrack", descriptor);
            }
        } catch (_) {}
        try { Object.defineProperty(window, "doNotTrack", descriptor); } catch (_) {}
    })();
"""

internal const val DO_NOT_TRACK_DISABLED_SCRIPT = """
    (() => {
        const descriptor = { configurable: true, enumerable: true, get: () => null };
        try {
            if (window.Navigator) {
                Object.defineProperty(Navigator.prototype, "doNotTrack", descriptor);
                Object.defineProperty(Navigator.prototype, "msDoNotTrack", descriptor);
            }
        } catch (_) {}
        try { Object.defineProperty(window, "doNotTrack", descriptor); } catch (_) {}
    })();
"""
internal const val DEFAULT_EXTERNAL_APP_LINK_MODE = "Ask every time"
internal val externalAppLinkModeOptions = listOf(
    "Allow supported apps",
    "Ask every time",
    "Block app links"
)

internal fun normalizeExternalAppLinkMode(value: String?): String =
    value?.takeIf { it in externalAppLinkModeOptions } ?: DEFAULT_EXTERNAL_APP_LINK_MODE

internal fun shouldAskBeforeOpeningExternalApp(mode: String): Boolean =
    normalizeExternalAppLinkMode(mode) == "Ask every time"

internal fun shouldBlockExternalAppLinks(mode: String): Boolean =
    normalizeExternalAppLinkMode(mode) == "Block app links"

internal fun isExternalAppLinkScheme(schemeValue: String?): Boolean {
    val scheme = schemeValue?.lowercase()?.trim().orEmpty()
    return scheme.isNotBlank() && scheme !in setOf(
        "http", "https", "about", "javascript", "data", "blob", "file", "content",
        "android-app", "chrome", "chrome-extension", "devtools", "ws", "wss"
    )
}

private val KNOWN_TRACKER_HOST_SUFFIXES = setOf(
    "google-analytics.com",
    "googletagmanager.com",
    "doubleclick.net",
    "googlesyndication.com",
    "googleadservices.com",
    "adservice.google.com",
    "adnxs.com",
    "amazon-adsystem.com",
    "criteo.com",
    "criteo.net",
    "taboola.com",
    "outbrain.com",
    "connect.facebook.net",
    "analytics.tiktok.com",
    "clarity.ms",
    "bat.bing.com",
    "hotjar.com",
    "segment.io",
    "segment.com",
    "mixpanel.com",
    "amplitude.com",
    "scorecardresearch.com",
    "quantserve.com",
    "adsrvr.org",
    "rubiconproject.com",
    "pubmatic.com",
    "openx.net"
)

/** Match a known tracker domain or its subdomains, never a lookalike suffix. */
internal fun isKnownTrackerHost(hostValue: String?): Boolean {
    val host = hostValue?.lowercase()?.trim()?.trimEnd('.') ?: return false
    return host.isNotBlank() && KNOWN_TRACKER_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }
}

/** Verify that WebView is attached to the actual expected profile store, not just a profile label. */
internal fun webProfileAssignmentMatches(expectedStoreName: String, actualStoreName: String?): Boolean =
    expectedStoreName.isNotBlank() && expectedStoreName == actualStoreName

/**
 * The process-global cookie jar is only safe for Private Mode's isolated process,
 * or Personal on providers that do not implement WebView MULTI_PROFILE at all.
 * A failed named-profile lookup must never silently borrow the default jar.
 */
internal fun mayUseProcessDefaultStore(
    privateMode: Boolean,
    multiProfileAvailable: Boolean,
    isDefaultProfile: Boolean
): Boolean = privateMode || (!multiProfileAvailable && isDefaultProfile)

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
    val isPopup: Boolean = false,
    val isPinned: Boolean = false,
    val groupName: String? = null,
    val groupIconKey: String? = null,
    val desktopSite: Boolean = false,
    /** Private app-file snapshot of WebView back/forward history for recently closed tabs. */
    val webViewStatePath: String? = null,
    /** Tab that spawned this tab through explicit target=_blank or popup navigation. */
    val openerTabId: String? = null
)

/**
 * Update the tab-visit stack when a user manually selects a different tab.
 * Remove the newly selected tab (it cannot be its own Back destination) and any
 * duplicate of the outgoing tab, then push the outgoing tab to the top.
 */
internal fun updateTabVisitHistoryForSelection(
    history: List<String>,
    currentTabId: String,
    selectedTabId: String,
    maxEntries: Int = 100
): List<String> {
    if (currentTabId == selectedTabId) return history.takeLast(maxEntries.coerceAtLeast(0))
    val updated = history.filterNot { it == currentTabId || it == selectedTabId }.toMutableList()
    if (currentTabId.isNotBlank()) updated.add(currentTabId)
    return updated.takeLast(maxEntries.coerceAtLeast(0))
}

/** Resolve a previous tab after the active WebView page history has been exhausted. */

/**
 * Take only the newest visit entry belonging to the active profile/session.
 * Entries for other profiles remain in place so switching profiles does not
 * silently erase their independent Back order.
 */
internal fun popMostRecentEligibleTabVisit(
    history: List<String>,
    eligibleTabIds: Set<String>
): Pair<String?, List<String>> {
    val index = history.indexOfLast { it in eligibleTabIds }
    if (index < 0) return null to history
    return history[index] to history.filterIndexed { itemIndex, _ -> itemIndex != index }
}

internal fun resolveBackTabId(
    tabs: List<BrowserTab>,
    currentTabId: String,
    profileId: String,
    isPrivate: Boolean,
    openerTabId: String?,
    visitHistory: List<String>
): String? {
    val eligibleIds = tabs.asSequence()
        .filter { it.id != currentTabId && it.profileId == profileId && it.isPrivate == isPrivate }
        .map { it.id }
        .toSet()
    return openerTabId?.takeIf { it in eligibleIds }
        ?: visitHistory.asReversed().firstOrNull { it in eligibleIds }
}


/**
 * Restore the last selected tab for a profile. The per-profile map is newer
 * than the legacy global activeTabId preference and must win when they differ.
 */
internal fun restoreActiveTabForProfile(
    tabs: List<BrowserTab>,
    profileId: String,
    profileActiveTabId: String?,
    legacyActiveTabId: String?
): BrowserTab? {
    fun findTab(id: String?): BrowserTab? =
        id?.takeIf { it.isNotBlank() }?.let { candidate ->
            tabs.firstOrNull { it.id == candidate && it.profileId == profileId && !it.isPrivate }
        }

    return findTab(profileActiveTabId)
        ?: findTab(legacyActiveTabId)
        ?: tabs.firstOrNull { it.profileId == profileId && !it.isPrivate }
}


data class MilaBookmark(
    val id: String,
    val profileId: String,
    val title: String,
    val url: String,
    val folder: String = "General"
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
    val allowPrivate: Boolean = false,
    /** Original userscript metadata block is retained verbatim when imported. */
    val metadataHeader: String = ""
)

typealias MilaDownload = com.milagro.browser.download.DownloadRecord

/** Bulk-close candidates are always constrained to the selected profile/session. */
internal fun tabIdsToCloseForBulkAction(
    tabs: List<BrowserTab>,
    profileId: String,
    privateMode: Boolean,
    keepIds: Set<String> = emptySet()
): List<String> = tabs.asSequence()
    .filter { it.profileId == profileId && it.isPrivate == privateMode && it.id !in keepIds }
    .map { it.id }
    .toList()

internal fun exportBookmarkHtml(items: List<MilaBookmark>): String = buildString {
    appendLine("<!DOCTYPE NETSCAPE-Bookmark-file-1>")
    appendLine("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">")
    appendLine("<TITLE>Mila Browse Bookmarks</TITLE>")
    appendLine("<H1>Mila Browse Bookmarks</H1>")
    appendLine("<DL><p>")
    items.groupBy { it.folder.ifBlank { "General" } }.forEach { (folderName, folderItems) ->
        val folder = folderName
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        appendLine("  <DT><H3>$folder</H3>")
        appendLine("  <DL><p>")
        folderItems.forEach { item ->
            val title = item.title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val url = item.url.replace("&", "&amp;").replace("\"", "&quot;")
            // The folder attribute keeps imports from earlier Mila versions lossless;
            // nested H3/DL structure remains standard Netscape bookmark HTML.
            appendLine("    <DT><A HREF=\"$url\" DATA-MILA-FOLDER=\"$folder\">$title</A>")
        }
        appendLine("  </DL><p>")
    }
    appendLine("</DL><p>")
}

internal fun parseBookmarkHtml(content: String, profileId: String): List<MilaBookmark> {
    if (content.length > 2_000_000) return emptyList()
    val href = Regex("""(?is)\bhref\s*=\s*["']([^"']+)["']""")
    val milaFolder = Regex("""(?is)data-mila-folder\s*=\s*["']([^"']*)["']""")
    val tokens = Regex("""(?is)</?DL\b[^>]*>|<H3\b[^>]*>.*?</H3>|<A\b[^>]*>.*?</A>""")

    fun decode(value: String): String = value
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace(Regex("(?is)<[^>]+>"), "")
        .trim()

    val folderStack = mutableListOf<String>()
    var pendingFolder: String? = null
    val result = mutableListOf<MilaBookmark>()
    tokens.findAll(content).forEach { tokenMatch ->
        val token = tokenMatch.value
        when {
            token.startsWith("<H3", ignoreCase = true) -> {
                val heading = Regex("""(?is)^<h3\b[^>]*>(.*?)</h3>$""")
                    .matchEntire(token)?.groupValues?.getOrNull(1).orEmpty()
                pendingFolder = decode(heading)
                    .take(80)
                    .takeIf { it.isNotBlank() }
            }
            token.startsWith("<DL", ignoreCase = true) -> {
                pendingFolder?.let(folderStack::add)
                pendingFolder = null
            }
            token.startsWith("</DL", ignoreCase = true) -> {
                if (folderStack.isNotEmpty()) folderStack.removeAt(folderStack.lastIndex)
                pendingFolder = null
            }
            token.startsWith("<A", ignoreCase = true) -> {
                val anchorParts = Regex("""(?is)^<a\b([^>]*)>(.*?)</a>$""").matchEntire(token)
                    ?: return@forEach
                val attributes = anchorParts.groupValues[1]
                val body = anchorParts.groupValues[2]
                val hrefValue = href.find(attributes)?.groupValues?.getOrNull(1)?.let(::decode)
                    ?: return@forEach
                val uri = runCatching { java.net.URI(hrefValue) }.getOrNull() ?: return@forEach
                if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrBlank()) {
                    return@forEach
                }
                val title = decode(body).ifBlank { uri.host }
                val explicitFolder = milaFolder.find(attributes)?.groupValues?.getOrNull(1)?.let(::decode)
                    ?.takeIf { it.isNotBlank() }
                val folderName = explicitFolder
                    ?: folderStack.joinToString(" / ").takeIf { it.isNotBlank() }
                    ?: "Imported"
                result.add(
                    MilaBookmark(
                        id = UUID.randomUUID().toString(),
                        profileId = profileId,
                        title = title.take(120),
                        url = uri.toASCIIString(),
                        folder = folderName.take(120)
                    )
                )
            }
        }
    }
    return result
}

/** Preserve source order while excluding duplicates already saved or repeated in the import file. */
internal fun uniqueBookmarksForImport(
    imported: List<MilaBookmark>,
    existing: List<MilaBookmark>
): List<MilaBookmark> {
    val seen = existing.mapTo(mutableSetOf()) { it.url }
    return imported.filter { seen.add(it.url) }
}

internal fun desktopSiteUserAgent(mobileUserAgent: String): String {
    val chromeToken = Regex("""Chrome/[0-9.]+""").find(mobileUserAgent)?.value
        ?: "Chrome/120.0.0.0"
    return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $chromeToken Safari/537.36"
}

internal fun contentRangeStart(contentRange: String?, expectedOffset: Long? = null): Long? {
    if (contentRange.isNullOrBlank()) return null
    val start = Regex("""(?i)^bytes\s+(\d+)-\d+/(?:\d+|\*)$""")
        .matchEntire(contentRange.trim())
        ?.groupValues?.getOrNull(1)
        ?.toLongOrNull()
        ?: return null
    if (expectedOffset != null && start != expectedOffset) return null
    return start
}

internal fun downloadProgressPercent(downloadedBytes: Long, totalBytes: Long): Int? {
    if (totalBytes <= 0L) return null
    return ((downloadedBytes.coerceAtLeast(0L).toDouble() / totalBytes.toDouble()) * 100.0)
        .toInt().coerceIn(0, 100)
}

/**
 * Select file URIs for one WebView file-chooser callback. A cancelled request,
 * a closed/replaced owner tab, or an empty picker result must return null; a
 * camera URI is accepted only when the caller has verified its output file.
 */
internal fun <T> resolveFileChooserUris(
    ownerTabAlive: Boolean,
    successful: Boolean,
    selectedUris: List<T>?,
    cameraUri: T?
): List<T>? {
    if (!ownerTabAlive || !successful) return null
    return selectedUris?.takeIf { it.isNotEmpty() } ?: cameraUri?.let(::listOf)
}

data class MilaSitePermission(
    val id: String,
    val profileId: String,
    val origin: String,
    val permission: String,
    val allowed: Boolean,
    val updatedAt: Long
)

data class MilaOfflinePage(
    val id: String,
    val profileId: String,
    val title: String,
    val url: String,
    val contentPath: String,
    val savedAt: Long
)

data class MilaOmniboxSuggestion(
    val title: String,
    val url: String,
    val source: String,
    val subtitle: String = ""
)

private fun suggestionHost(url: String): String =
    runCatching { java.net.URI(url).host }.getOrNull()
        ?.removePrefix("www.")
        ?.takeIf { it.isNotBlank() }
        ?: url.substringAfter("://", "").substringBefore('/').removePrefix("www.")

private fun suggestionTitle(title: String, url: String): String {
    val cleaned = title.trim()
    val host = suggestionHost(url)
    if (cleaned.isBlank() || cleaned == url || cleaned.equals(host, ignoreCase = true) ||
        cleaned.startsWith("http://", ignoreCase = true) ||
        cleaned.startsWith("https://", ignoreCase = true)
    ) {
        return host.ifBlank { "Web page" }
    }
    return cleaned
}

private fun suggestionKey(url: String): String =
    url.trim().substringBefore('#').trimEnd('/').lowercase()

internal fun localOmniboxSuggestions(
    query: String,
    history: List<MilaHistoryItem>,
    bookmarks: List<MilaBookmark>,
    tabs: List<BrowserTab>,
    downloads: List<MilaDownload> = emptyList(),
    limit: Int = 5
): List<MilaOmniboxSuggestion> {
    val needle = query.trim().lowercase()
    if (needle.length < 2 || limit <= 0) return emptyList()
    data class Candidate(val suggestion: MilaOmniboxSuggestion, val score: Int, val recency: Long)
    val candidates = mutableListOf<Candidate>()
    fun addCandidate(
        title: String,
        url: String,
        source: String,
        baseScore: Int,
        recency: Long
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || cleanUrl == "about:blank") return
        val displayTitle = suggestionTitle(title, cleanUrl)
        val host = suggestionHost(cleanUrl)
        val titleMatch = displayTitle.contains(needle, true)
        val urlMatch = cleanUrl.contains(needle, true)
        if (!titleMatch && !urlMatch) return
        val score = baseScore +
            (if (displayTitle.startsWith(needle, true)) 120 else 0) +
            (if (host.startsWith(needle, true)) 80 else 0) +
            (if (cleanUrl.startsWith(needle, true)) 50 else 0)
        candidates.add(Candidate(
            MilaOmniboxSuggestion(
                title = displayTitle,
                url = cleanUrl,
                source = source,
                subtitle = host.takeIf { it.isNotBlank() }?.let { "$source · $it" } ?: source
            ),
            score,
            recency
        ))
    }
    tabs.forEach { item ->
        addCandidate(item.title, item.url, "Open tab", 60, Long.MAX_VALUE)
    }
    bookmarks.forEach { item ->
        addCandidate(item.title, item.url, "Bookmark", 45, Long.MAX_VALUE)
    }
    history.take(500).forEachIndexed { index, item ->
        addCandidate(item.title, item.url, "History", 20, -index.toLong())
    }
    downloads.forEachIndexed { index, item ->
        addCandidate(item.title.ifBlank { item.url }, item.url, "Download", 30, -index.toLong())
    }
    val seen = mutableSetOf<String>()
    return candidates.sortedWith(compareByDescending<Candidate> { it.score }.thenByDescending { it.recency })
        .filter { seen.add(suggestionKey(it.suggestion.url)) }
        .take(limit)
        .map { it.suggestion }
}

data class MilaReaderDocument(
    val title: String,
    val url: String,
    val text: String
)

enum class MilaScreen {
    BROWSER, TABS, SETTINGS, SCRIPTS, BOOKMARKS, HISTORY, DOWNLOADS, SITE_PERMISSIONS, READER, READING_LIST
}

data class MilaPageContextMenu(
    val tabId: String,
    val contextId: String = UUID.randomUUID().toString(),
    val linkUrl: String? = null,
    val imageUrl: String? = null,
    val videoUrl: String? = null,
    val linkLabel: String? = null,
    val selectedText: String? = null,
    val anchorX: Int = 0,
    val anchorY: Int = 0
) {
    val hasLink: Boolean get() = !linkUrl.isNullOrBlank()
    val hasImage: Boolean get() = !imageUrl.isNullOrBlank()
    val hasVideo: Boolean get() = !videoUrl.isNullOrBlank()
}

enum class MilaSheet {
    NONE, PROFILES, PROFILE_TOOLS, TABS_TOOLS, BROWSER_MENU, SITE_INFO, SITE_PERMISSION,
    PROFILE_EDITOR, FIND_IN_PAGE, CLOSE_TAB, PAGE_CONTEXT_MENU
}

/**
 * Profiles owns its nested Tools panel, so exiting that panel returns to Profiles.
 * The toolbar's three-dot menu is independent and closes straight to the browser.
 */
internal fun toolsExitDestination(sheet: MilaSheet): MilaSheet = when (sheet) {
    MilaSheet.PROFILE_TOOLS -> MilaSheet.PROFILES
    MilaSheet.TABS_TOOLS, MilaSheet.BROWSER_MENU -> MilaSheet.NONE
    else -> MilaSheet.NONE
}

/** System Back on the site-permission sheet denies the pending request. */
internal fun sitePermissionDeniesOnSystemBack(sheet: MilaSheet): Boolean =
    sheet == MilaSheet.SITE_PERMISSION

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

    return milaSearchUrl(searchEngine, value)
}

internal fun milaSearchUrl(searchEngine: String, query: String): String {
    val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
    val searchBase = when (searchEngine) {
        "Bing" -> "https://www.bing.com/search?q="
        "DuckDuckGo" -> "https://duckduckgo.com/?q="
        "Brave" -> "https://search.brave.com/search?q="
        "Yahoo" -> "https://search.yahoo.com/search?p="
        "Yandex" -> "https://yandex.com/search/?text="
        "Startpage" -> "https://www.startpage.com/sp/search?query="
        else -> "https://www.google.com/search?q="
    }
    return searchBase + encodedQuery
}

/** Autocomplete endpoint that returns the first entry plus an array of suggestions. */
internal fun milaSuggestUrl(searchEngine: String, query: String): String {
    val encoded = java.net.URLEncoder.encode(query, "UTF-8")
    return when (searchEngine) {
        "Bing" -> "https://api.bing.com/osjson.aspx?query=$encoded"
        "DuckDuckGo" -> "https://duckduckgo.com/ac/?type=list&q=$encoded"
        "Brave" -> "https://search.brave.com/api/suggest?q=$encoded"
        "Yahoo" -> "https://search.yahoo.com/sugg/os?command=$encoded&output=json"
        "Yandex" -> "https://suggest.yandex.com/suggest-ff.cgi?part=$encoded"
        else -> "https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded"
    }
}

/** Parse search-engine autocomplete JSON and keep plain suggestion strings only. */
internal fun parseMilaSuggestions(body: String, limit: Int = 6): List<String> {
    if (body.isBlank() || limit <= 0) return emptyList()
    val result = mutableListOf<String>()
    runCatching {
        val root = org.json.JSONTokener(body).nextValue() as? org.json.JSONArray ?: return@runCatching
        val items = root.optJSONArray(1) ?: return@runCatching
        for (index in 0 until items.length()) {
            val text = when (val value = items.opt(index)) {
                is String -> value
                is org.json.JSONObject -> value.optString("phrase").ifBlank { value.optString("value") }
                else -> ""
            }.trim()
            if (text.isNotBlank() && result.none { it.equals(text, ignoreCase = true) }) {
                result.add(text)
                if (result.size >= limit) break
            }
        }
    }
    return result
}

internal fun paletteColorAt(index: Int): Int =
    milaPalettes[index.coerceIn(0, milaPalettes.lastIndex)].color.toInt()

data class MilaPalette(
    val name: String,
    val color: Long,
    val endColor: Long? = null
)

data class MilaGradientPalette(val name: String, val startColor: Long, val endColor: Long)

internal class TabCreationGate(private val duplicateWindowMs: Long = 400L) {
    private var lastRequestKey: String? = null
    private var lastAcceptedAtMs: Long = Long.MIN_VALUE

    @Synchronized
    fun accept(profileId: String, url: String, isPrivate: Boolean, nowMs: Long): Boolean {
        val key = (if (isPrivate) "private" else profileId) + "|" + url
        val withinDuplicateWindow = nowMs >= lastAcceptedAtMs &&
            nowMs - lastAcceptedAtMs <= duplicateWindowMs
        if (key == lastRequestKey && withinDuplicateWindow) return false
        lastRequestKey = key
        lastAcceptedAtMs = nowMs
        return true
    }

    @Synchronized
    fun reset() {
        lastRequestKey = null
        lastAcceptedAtMs = Long.MIN_VALUE
    }
}

val milaGradients = listOf(
    // Canonical light/dark neutral gradients replace the old brand and ember fills.
    MilaGradientPalette("Soft white", 0xFFF5F8FCL, 0xFFB6C2D1L),
    MilaGradientPalette("Ocean", 0xFF52A3C1L, 0xFF7BD7C0L),
    MilaGradientPalette("Sunset", 0xFFF49780L, 0xFFFFCA7EL),
    MilaGradientPalette("Aurora", 0xFF6898FFL, 0xFFB98EEDL),
    MilaGradientPalette("Forest", 0xFF599786L, 0xFFA3CA7BL),
    MilaGradientPalette("Berry", 0xFFB07CC6L, 0xFFEF7BB3L),
    MilaGradientPalette("Citrus", 0xFFCCD867L, 0xFFFFAE7BL),
    MilaGradientPalette("Midnight", 0xFF65697EL, 0xFF778CA6L),
    MilaGradientPalette("Glacier", 0xFF6183E4L, 0xFF95EFFBL),
    MilaGradientPalette("Black", 0xFF383838L, 0xFF69696FL),
    MilaGradientPalette("Cotton Candy", 0xFFAE8DF9L, 0xFFF4C4FDL),
    MilaGradientPalette("Desert", 0xFFD47A55L, 0xFFF0CA52L),
    MilaGradientPalette("Peacock", 0xFF579F9AL, 0xFF9294F5L),
    MilaGradientPalette("Graphite", 0xFF737A85L, 0xFFBABFC7L)
)

internal val accentStrengthOptions = listOf("Subtle", "Soft", "Medium", "Strong")
internal val milaThemeModeOptions = listOf("System", "Light", "Dark", "AMOLED")

/** Keep stored theme values stable while adding the pitch-black AMOLED option. */
internal fun normalizeMilaThemeMode(value: String?, fallback: String = "Light"): String =
    value?.takeIf { it in milaThemeModeOptions } ?: fallback.takeIf { it in milaThemeModeOptions } ?: "Light"

/**
 * Use Android's theme on a fresh install, but preserve an existing legacy dark-mode
 * preference when upgrading before the new themeMode preference has been written.
 */
internal fun initialMilaThemeMode(storedThemeMode: String?, legacyDarkMode: Boolean?): String {
    val fallback = legacyDarkMode?.let { if (it) "Dark" else "Light" } ?: "System"
    return normalizeMilaThemeMode(storedThemeMode, fallback)
}

/** Resolve explicit or Android-system theme selection for browser surfaces. */
internal fun resolveMilaDarkMode(themeMode: String, systemIsDark: Boolean): Boolean = when (themeMode) {
    "Dark", "AMOLED" -> true
    "Light" -> false
    else -> systemIsDark
}

private fun normalizeSettingsSearchText(value: String): String =
    value.lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")

/** Search across a Settings category name and its actual setting labels/keywords. */
internal fun settingsCategoryMatches(query: String, title: String, keywords: List<String>): Boolean {
    val normalizedQuery = normalizeSettingsSearchText(query)
    if (normalizedQuery.isBlank()) return true
    val tokens = normalizedQuery.split(' ')
    val searchableText = normalizeSettingsSearchText(title + " " + keywords.joinToString(" "))
    return tokens.all { token -> searchableText.contains(token) }
}

/**
 * Prefer exact multi-word setting names over broader token-only matches.
 * For example, "Page cache" belongs to Performance even though Privacy also
 * offers a separate "Cookies, cache & site data" clearing action.
 */
internal fun matchingSettingsCategories(
    query: String,
    groups: List<Pair<String, List<String>>>
): List<String> {
    val normalizedQuery = normalizeSettingsSearchText(query)
    if (normalizedQuery.isBlank()) return groups.map { it.first }

    val exactPhraseMatches = groups.filter { (title, keywords) ->
        normalizeSettingsSearchText(title + " " + keywords.joinToString(" "))
            .contains(normalizedQuery)
    }.map { it.first }

    return exactPhraseMatches.ifEmpty {
        groups.filter { (title, keywords) ->
            settingsCategoryMatches(normalizedQuery, title, keywords)
        }.map { it.first }
    }
}

internal fun accentStrengthSoftening(value: String): Float = when (value) {
    "Subtle" -> 0.40f
    "Soft" -> 0.25f
    "Medium" -> 0.12f
    else -> 0f
}

/** Applies the selected accent strength to a stored ARGB color without mutating the stored color. */
internal fun accentColorForStrength(color: Int, strength: String): Int {
    val blend = accentStrengthSoftening(strength).coerceIn(0f, 0.50f)
    if (blend == 0f) return color

    val alpha = (color ushr 24) and 0xFF
    fun soften(channel: Int): Int =
        (channel + (255 - channel) * blend).roundToInt().coerceIn(0, 255)

    val red = soften((color ushr 16) and 0xFF)
    val green = soften((color ushr 8) and 0xFF)
    val blue = soften(color and 0xFF)
    return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
}

/** Blend legacy vivid profile colors toward white so every profile uses a soft accent. */
internal fun milaSoftProfileAccent(color: Int, strength: String): Int {
    val resolved = accentColorForStrength(color, strength)
    if (milaPalettes.any { it.color.toInt() == color }) return resolved
    val blend = 0.22f
    val alpha = (resolved ushr 24) and 0xFF
    fun soften(channel: Int): Int =
        (channel + (255 - channel) * blend).roundToInt().coerceIn(0, 255)
    val red = soften((resolved ushr 16) and 0xFF)
    val green = soften((resolved ushr 8) and 0xFF)
    val blue = soften(resolved and 0xFF)
    return (alpha shl 24) or (red shl 16) or (green shl 8) or blue
}

/** Live scale factors for the shared app icon and corner system. */
internal fun milaIconScaleForMode(mode: String): Float = when (mode) {
    "Standard" -> 1f
    "Large" -> 1.12f
    else -> 0.88f
}

internal fun milaCornerScaleForStyle(style: String): Float = when (style) {
    "Soft" -> 1.25f
    "Square" -> 0f
    else -> 1f
}
internal fun normalizePageTextSize(value: Int): Int = value.coerceIn(80, 150)

val milaPalettes = listOf(
    MilaPalette("Ocean", 0xFF86B1F8L),
    MilaPalette("Sage", 0xFF7DC791L),
    MilaPalette("Rose", 0xFFF2877EL),
    MilaPalette("Amber", 0xFFFCD45FL),
    MilaPalette("Lavender", 0xFFABA7E6L),
    MilaPalette("Slate", 0xFF9CA6B5L),
    MilaPalette("Mint", 0xFF66D2AEL),
    MilaPalette("Coral", 0xFFFBA56AL),
    MilaPalette("Teal", 0xFF61B9CEL),
    MilaPalette("Plum", 0xFFC792FAL),
    MilaPalette("Sky", 0xFF65C5F1L),
    MilaPalette("Forest", 0xFF6AB08BL),
    MilaPalette("Cranberry", 0xFFD57D92L),
    MilaPalette("Citrus", 0xFFBEC973L),
    MilaPalette("Indigo", 0xFF8E89EEL),
    MilaPalette("Orchid", 0xFFD595C5L),
    MilaPalette("Copper", 0xFFD2A082L),
    MilaPalette("Ice", 0xFF8BC6D4L),
    MilaPalette("Midnight", 0xFF7C8592L),
    MilaPalette("Peach", 0xFFEEB5A5L),
    MilaPalette("Berry", 0xFFBA7CF2L),
    MilaPalette("Sunrise", 0xFFEAA28CL),
    MilaPalette("Lagoon", 0xFF65A7A2L),
    MilaPalette("Graphite", 0xFF89929FL),
    MilaPalette("Lilac", 0xFFBFB4FCL),
    MilaPalette("Ruby", 0xFFD56782L),
    MilaPalette("Lime", 0xFF9CC464L),
    MilaPalette("Azure", 0xFF739BF2L),
    MilaPalette("Moss", 0xFFA0AD81L),
    MilaPalette("Soft white", 0xFFD7E0EBL, 0xFFAFBFD2L)
)


/**
 * Resolves an accent color from a profile to the palette index displayed in Settings → Appearance.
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
 * Identify the Google account endpoint for browser privacy/filter exceptions.
 * This is detection only: navigation remains in the selected Mila WebView profile.
 */
internal fun isGoogleOAuthUrl(rawUrl: String): Boolean {
    val uri = runCatching { java.net.URI(rawUrl) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase() ?: return false
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    return scheme in setOf("http", "https") && host == "accounts.google.com"
}

/** Keep Google account and identity endpoints from being broken by downloaded ad filters. */
internal fun shouldBypassGoogleOAuthResourceBlocking(
    rawRequestUrl: String,
    rawDocumentUrl: String?
): Boolean {
    if (isGoogleOAuthUrl(rawRequestUrl) || isGoogleOAuthUrl(rawDocumentUrl.orEmpty())) return true
    val uri = runCatching { java.net.URI(rawRequestUrl) }.getOrNull() ?: return false
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    val path = uri.rawPath.orEmpty()
    return when (host) {
        "oauth2.googleapis.com" -> path.startsWith("/")
        "www.googleapis.com" -> path.startsWith("/oauth2/")
        "www.gstatic.com" -> path.startsWith("/identity/gsi/")
        "apis.google.com" -> path.startsWith("/js/")
        else -> false
    }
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


/**
 * Reorder one profile without allowing the permanent Personal/default profile
 * to be moved away from the first position.
 */
internal fun reorderProfiles(
    items: List<BrowserProfile>,
    draggedId: String,
    targetId: String
): List<BrowserProfile> {
    if (draggedId == targetId) return items
    val fromIndex = items.indexOfFirst { it.id == draggedId }
    val targetIndex = items.indexOfFirst { it.id == targetId }
    if (fromIndex < 0 || targetIndex < 0) return items
    val dragged = items[fromIndex]
    if (dragged.isDefault || dragged.id == "personal") return items

    val result = items.toMutableList()
    result.removeAt(fromIndex)
    val currentTargetIndex = result.indexOfFirst { it.id == targetId }
    if (currentTargetIndex < 0) return items
    val target = result[currentTargetIndex]
    val insertionIndex = if (target.isDefault || target.id == "personal") {
        (result.indexOfFirst { it.isDefault || it.id == "personal" } + 1).coerceAtLeast(0)
    } else if (fromIndex < targetIndex) {
        currentTargetIndex + 1
    } else {
        currentTargetIndex
    }
    result.add(insertionIndex.coerceIn(0, result.size), dragged)
    return result
}

/** Reorder tabs only inside the selected profile; other profiles retain their relative order. */
internal fun reorderTabsWithinProfile(
    items: List<BrowserTab>,
    profileId: String,
    draggedId: String,
    targetId: String
): List<BrowserTab> {
    if (draggedId == targetId) return items
    val fromIndex = items.indexOfFirst { it.id == draggedId && it.profileId == profileId }
    val targetIndex = items.indexOfFirst { it.id == targetId && it.profileId == profileId }
    if (fromIndex < 0 || targetIndex < 0) return items

    val dragged = items[fromIndex]
    val result = items.toMutableList()
    result.removeAt(fromIndex)
    val currentTargetIndex = result.indexOfFirst { it.id == targetId && it.profileId == profileId }
    if (currentTargetIndex < 0) return items
    val insertionIndex = if (fromIndex < targetIndex) currentTargetIndex + 1 else currentTargetIndex
    result.add(insertionIndex.coerceIn(0, result.size), dragged)
    return result
}

/** Reorder complete tab groups while preserving the relative slots of other profiles. */
internal fun reorderTabGroupWithinProfile(
    items: List<BrowserTab>,
    profileId: String,
    draggedGroup: String,
    targetGroup: String
): List<BrowserTab> {
    if (draggedGroup == targetGroup) return items
    val profileItems = items.filter { it.profileId == profileId }
    val groupOrder = profileItems.mapNotNull { it.groupName }.distinct()
    val fromGroupIndex = groupOrder.indexOf(draggedGroup)
    val targetGroupIndex = groupOrder.indexOf(targetGroup)
    if (fromGroupIndex < 0 || targetGroupIndex < 0) return items

    val moving = profileItems.filter { it.groupName == draggedGroup }
    val remaining = profileItems.filterNot { it.groupName == draggedGroup }.toMutableList()
    val targetFirst = remaining.indexOfFirst { it.groupName == targetGroup }
    if (targetFirst < 0) return items
    val insertionIndex = if (fromGroupIndex < targetGroupIndex) {
        remaining.indexOfLast { it.groupName == targetGroup } + 1
    } else {
        targetFirst
    }
    remaining.addAll(insertionIndex.coerceIn(0, remaining.size), moving)

    var profileIndex = 0
    return items.map { item ->
        if (item.profileId == profileId) remaining[profileIndex++] else item
    }
}

internal fun isSupportedUserScriptFileName(fileName: String): Boolean {
    val name = fileName.trim().lowercase()
    // A userscript is JavaScript source, but users commonly save text source
    // with editor-specific or generic text extensions. The picker MIME filter
    // and NUL-byte check in the import flow provide the second safety gate.
    val textExtensions = setOf(
        ".js", ".mjs", ".cjs", ".user.js", ".javascript", ".txt", ".text",
        ".ts", ".tsx", ".jsx", ".json", ".html", ".htm", ".css", ".xml",
        ".svg", ".md", ".markdown", ".csv", ".yaml", ".yml", ".toml",
        ".ini", ".conf", ".cfg", ".properties", ".sh", ".py", ".php",
        ".rb", ".go", ".rs", ".java", ".kt"
    )
    return textExtensions.any(name::endsWith)
}

internal fun isTextMimeType(mimeType: String?): Boolean {
    val mime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    return mime.startsWith("text/") ||
        mime in setOf(
            "application/javascript",
            "application/x-javascript",
            "application/json",
            "application/ld+json",
            "application/xml",
            "application/xhtml+xml",
            "application/yaml",
            "application/x-yaml",
            "application/toml"
        ) ||
        mime.endsWith("+json") ||
        mime.endsWith("+xml")
}

internal data class UserScriptImportMetadata(
    val name: String?,
    val matchPattern: String?,
    val header: String
)

/** Read the standard userscript header while preserving it verbatim for later edits/exports. */
internal fun parseUserScriptImportMetadata(content: String, fileName: String): UserScriptImportMetadata {
    val start = content.indexOf("// ==UserScript==")
    val endMarker = "// ==/UserScript=="
    val end = if (start >= 0) content.indexOf(endMarker, start) else -1
    val header = if (start >= 0 && end >= start) content.substring(start, end + endMarker.length) else ""
    fun directive(name: String): String? = Regex(
        "(?m)^\\s*//\\s*@${Regex.escape(name)}\\s+(.+?)\\s*$",
        RegexOption.IGNORE_CASE
    ).find(header)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }

    val fallbackName = fileName.substringAfterLast('/').substringBeforeLast('.')
        .ifBlank { "Imported script" }
    return UserScriptImportMetadata(
        name = directive("name") ?: fallbackName,
        matchPattern = directive("match") ?: directive("include"),
        header = header
    )
}

internal fun orderPinnedTabsFirst(tabs: List<BrowserTab>, profileId: String): List<BrowserTab> {
    val otherProfiles = tabs.filterNot { it.profileId == profileId }
    val owned = tabs.filter { it.profileId == profileId }
    val orderedOwned = owned.filter { it.isPinned } + owned.filterNot { it.isPinned }
    // Keep the relative order of every other profile untouched, then order only
    // this profile's tabs with its pinned tabs at the front.
    return otherProfiles + orderedOwned
}

internal fun filterBrowserTabs(
    tabs: List<BrowserTab>,
    query: String,
    groupName: String? = null
): List<BrowserTab> {
    val normalizedQuery = query.trim()
    return tabs.filter { tab ->
        val matchesQuery = normalizedQuery.isBlank() ||
            tab.title.contains(normalizedQuery, ignoreCase = true) ||
            tab.url.contains(normalizedQuery, ignoreCase = true)
        val matchesGroup = groupName == null || tab.groupName == groupName
        matchesQuery && matchesGroup
    }
}

internal fun normalizeTabGroupName(value: String?): String? =
    value?.trim()?.replace(Regex("\\s+"), " ")?.take(32)?.takeIf { it.isNotBlank() }


/** Keep user-initiated downloads alive unless Android reports an explicit user stop. */
internal fun shouldRescheduleUserInitiatedDownloadJob(
    stopReason: Int,
    explicitUserStopReason: Int
): Boolean = stopReason != explicitUserStopReason


// Text and form-field long-press remains owned by WebView's native selector.
// Android exposes image and anchor hit types, but no dedicated video hit type.
// Unknown, email, phone, map and editable-field targets must retain WebView's
// native long-press behavior instead of being guessed as custom page-menu targets.
internal fun shouldUseCustomWebContextMenu(hitTestType: Int): Boolean =
    hitTestType == 5 || hitTestType == 7 || hitTestType == 8

/** WebView's blockNetworkImage only applies while automatic image loading is enabled. */
internal fun shouldBlockNetworkImages(
    imagesEnabled: Boolean,
    dataSaverEnabled: Boolean
): Boolean = imagesEnabled && dataSaverEnabled


/** The profile and tab-group pickers share a stable 25-glyph catalog for five complete rows. */
internal val profileIconKeys = listOf(
    "person",
    "work",
    "school",
    "shopping",
    "travel",
    "media",
    "code",
    "secure",
    "games",
    "reading",
    "fitness",
    "food",
    "pets",
    "photos",
    "business",
    "science",
    "world",
    "favorite",
    "car",
    "home",
    "folder",
    "bookmark",
    "tabs",
    "web",
    "download"
)

internal fun downloadDisplayName(storedFileName: String, suppliedDisplayName: String? = null): String =
    com.milagro.browser.download.downloadDisplayName(storedFileName, suppliedDisplayName)

internal data class MilaErrorPageCopy(
    val title: String,
    val message: String,
    val code: String
)

private fun milaWebViewErrorCodeFromDescription(description: String?): String? {
    if (description == null) return null
    val index = description.indexOf("net::")
    if (index < 0) return null
    val rest = description.substring(index + "net::".length)
    val end = rest.indexOf(':')
    val code = if (end > 0) rest.substring(0, end) else rest
    return if (code.startsWith("ERR_")) "net::$code" else null
}

internal fun milaWebViewErrorCodeName(description: String?, errorCode: Int?): String {
    val fromDescription = milaWebViewErrorCodeFromDescription(description)
    if (fromDescription != null) return fromDescription
    val mapped = when (errorCode) {
        android.webkit.WebViewClient.ERROR_HOST_LOOKUP -> "net::ERR_NAME_NOT_RESOLVED"
        android.webkit.WebViewClient.ERROR_CONNECT -> "net::ERR_CONNECTION_REFUSED"
        android.webkit.WebViewClient.ERROR_TIMEOUT -> "net::ERR_TIMED_OUT"
        android.webkit.WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> "net::ERR_SSL_PROTOCOL_ERROR"
        android.webkit.WebViewClient.ERROR_FILE -> "net::ERR_FILE"
        android.webkit.WebViewClient.ERROR_FILE_NOT_FOUND -> "net::ERR_FILE_NOT_FOUND"
        android.webkit.WebViewClient.ERROR_BAD_URL -> "net::ERR_INVALID_URL"
        android.webkit.WebViewClient.ERROR_REDIRECT_LOOP -> "net::ERR_TOO_MANY_REDIRECTS"
        android.webkit.WebViewClient.ERROR_UNSUPPORTED_SCHEME -> "net::ERR_UNKNOWN_URL_SCHEME"
        else -> "net::ERR_UNKNOWN"
    }
    return mapped
}

internal fun milaErrorPageCopy(errorDescription: String?): MilaErrorPageCopy {
    val code = milaWebViewErrorCodeName(errorDescription, null)
    return when (code) {
        "net::ERR_INTERNET_DISCONNECTED" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "Check your connection and try again.",
                code = code
            )
        "net::ERR_NAME_NOT_RESOLVED" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "Check the address for typos, then try again.",
                code = code
            )
        "net::ERR_CONNECTION_REFUSED", "net::ERR_ADDRESS_UNREACHABLE" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "The site refused the connection. Check your connection and try again.",
                code = code
            )
        "net::ERR_TIMED_OUT" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "The site took too long to respond.",
                code = code
            )
        "net::ERR_ABORTED" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "The page load was aborted.",
                code = code
            )
        "net::ERR_BLOCKED_BY_RESPONSE" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "The site blocked the request.",
                code = code
            )
        "net::ERR_FILE_NOT_FOUND", "net::ERR_FILE" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "The requested file could not be found.",
                code = code
            )
        "net::ERR_INVALID_URL", "net::ERR_UNKNOWN_URL_SCHEME" ->
            MilaErrorPageCopy(
                title = "Webpage not available",
                message = "The address isn't valid.",
                code = code
            )
        else -> MilaErrorPageCopy(
            title = "Webpage not available",
            message = "This page couldn't be loaded.",
            code = code
        )
    }
}
