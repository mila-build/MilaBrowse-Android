package com.milagro.browser

import android.app.DownloadManager
import android.app.role.RoleManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.provider.Settings
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Parcel
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.ValueCallback
import android.webkit.PermissionRequest
import android.webkit.GeolocationPermissions
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.content.FileProvider
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import android.util.Log
import androidx.activity.ComponentActivity
import com.milagro.browser.browser.PrivateBrowserActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val WEB_VIEW_STATES_KEY = "mila_webview_states"
private const val MAX_WEBVIEW_STATE_PER_TAB_BYTES = 32 * 1024
private const val MAX_SAVED_WEBVIEW_STATE_BYTES = 384 * 1024
private const val MAX_SAVED_WEBVIEW_TABS = 12
private const val MAX_PRIVATE_DOWNLOAD_CONCURRENCY = 3
private const val DOWNLOAD_NOTIFICATION_REQUEST = 7203
private data class PendingBrowserUndo(
    val message: String,
    val undo: () -> Unit,
    val commit: () -> Unit
)

class BrowserController(
    val activity: ComponentActivity,
    val privateMode: Boolean = false,
    private val privateScriptsJson: String? = null,
    private val openFilePicker: (Intent) -> Unit = {}
) {
    @Suppress("DEPRECATION")
    private val prefs = activity.getSharedPreferences(
        "mila_browser_v1",
        Context.MODE_PRIVATE or Context.MODE_MULTI_PROCESS
    )
    // Regular profiles share Android DownloadManager. Private Mode never enqueues
    // into this system queue; it has an in-memory session queue and private cache.
    private val downloadManager: DownloadManager by lazy {
        activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    }
    private val webViews = LinkedHashMap<String, WebView>()
    private val pausedWebViewIds = mutableSetOf<String>()
    private val receivedPageFavicons = mutableMapOf<String, Bitmap>()
    var pageFaviconRevision by mutableIntStateOf(0)
        private set
    private val originalUserAgents = mutableMapOf<String, String>()
    private val doNotTrackScriptHandlers = mutableMapOf<String, ScriptHandler>()
    // Most-recent-first tab visit history; newest visited tab is stored last.
    private val tabVisitHistory = mutableListOf<String>()
    private val pendingRestoredWebViewStates = mutableMapOf<String, Bundle>()
    private val restoredWebViewTabIds = mutableSetOf<String>()
    // Remember the selected tab independently for every profile so switching away
    // and back restores the same live WebView instead of choosing or reloading a tab.
    private val activeTabIdsByProfile = mutableMapOf<String, String>()
    private var boundWebViewHost: android.widget.FrameLayout? = null
    private var lastBoundSelectedTabId = ""
    private var lastBoundSelectedWebViewTarget = ""
    private var lastBoundTabSignature: List<Pair<String, Int>> = emptyList()
    // One latest pending initial/navigation load per tab. Older attach callbacks
    // must not replay stale URLs or duplicate the same first navigation.
    private val pendingWebViewLoads = mutableMapOf<String, Pair<WebView, String>>()
    private val tabCreationGate = TabCreationGate()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val adBlockRepository = AdBlockFilterRepository(activity.applicationContext.filesDir)
    @Volatile private var adBlockRuleSet = AdBlockRuleSet.builtInOnly()
    // Serialize tab-preview persistence per tab. A newer visual-state callback replaces
    // the older pending capture instead of leaving orphaned files behind.
    private val previewCaptureJobs = mutableMapOf<String, Job>()
    private val previewCaptureVersions = mutableMapOf<String, Long>()
    private var activityResumed = true
    private var activityHasWindowFocus = false
    // Private downloads never enter Android DownloadManager or the normal profile queue.
    // They exist only in this :private process and in its app-private cache directory.
    // Each regular profile has an independent persistent Fetch namespace.
    private val profileDownloadEngines = mutableMapOf<String, ProfileDownloadEngine>()
    private val downloadProfileIds = mutableMapOf<Long, String>()
    private val privateDownloadFiles = mutableMapOf<Long, File>()
    private val privateDownloadMimeTypes = mutableMapOf<Long, String>()
    private val privateDownloadJobs = mutableMapOf<Long, Job>()
    private val privateDownloadConnections = ConcurrentHashMap<Long, HttpURLConnection>()
    private val privateDownloadPauseRequests = ConcurrentHashMap.newKeySet<Long>()
    private val privateDownloadQueue = mutableListOf<Long>()
    private val privateDownloadUserAgents = mutableMapOf<Long, String?>()
    private val privateDownloadRequestedMimeTypes = mutableMapOf<Long, String?>()
    private var nextPrivateDownloadId = -1L

    val profiles = mutableStateListOf<BrowserProfile>()
    val tabs = mutableStateListOf<BrowserTab>()
    val recentlyClosedTabs = mutableStateListOf<BrowserTab>()
    val bookmarks = mutableStateListOf<MilaBookmark>()
    var bookmarkFoldersRevision by mutableIntStateOf(0)
    val history = mutableStateListOf<MilaHistoryItem>()
    val scripts = mutableStateListOf<MilaUserScript>()
    val downloads = mutableStateListOf<MilaDownload>()
    val sitePermissions = mutableStateListOf<MilaSitePermission>()

    var activeTabId by mutableStateOf("")
        private set
    var activeProfileId by mutableStateOf("personal")
        private set
    var screen by mutableStateOf(MilaScreen.BROWSER)
    var sheet by mutableStateOf(MilaSheet.NONE)
    var searchEngine by mutableStateOf("Google")
    var addressSuggestionsEnabled by mutableStateOf(true)
    var darkMode by mutableStateOf(false)
    var themeMode by mutableStateOf("System")
    var dynamicPalette by mutableStateOf(false)
    var showTabPreviews by mutableStateOf(true)
    var showHomeQuickLinks by mutableStateOf(true)
    var showHomeSavedPages by mutableStateOf(true)
    var showHomeRecentPages by mutableStateOf(true)
    var newTabDensity by mutableStateOf("Comfortable")
    var interfaceDensity by mutableStateOf("Compact")
    var actionLabelMode by mutableStateOf(DEFAULT_ACTION_LABEL_MODE)
    var iconSizeMode by mutableStateOf("Small")
    var cornerStyle by mutableStateOf("Rounded")
    var confirmCloseTabs by mutableStateOf(true)
    var accentStrength by mutableStateOf("Strong")
    var paletteIndex by mutableStateOf(0)
    var toolbarDensity by mutableStateOf("Compact")
    var tabPreviewSize by mutableStateOf("Compact")
    var toolbarPosition by mutableStateOf("Top")
    var addressDisplayMode by mutableStateOf("Page title")
    var pageCacheEnabled by mutableStateOf(true)
    var dataSaverEnabled by mutableStateOf(false)
    var swipeToRefreshEnabled by mutableStateOf(true)
    var hapticFeedbackEnabled by mutableStateOf(DEFAULT_HAPTIC_FEEDBACK_ENABLED)
    var profileSwitchSoundEnabled by mutableStateOf(DEFAULT_PROFILE_SWITCH_SOUND_ENABLED)
    var showTabGroupInOmnibox by mutableStateOf(DEFAULT_TAB_GROUP_OMNIBOX_ENABLED)
    var pageLoadingStyle by mutableStateOf(DEFAULT_PAGE_LOADING_STYLE)
    var downloadConcurrency by mutableIntStateOf(5)
        private set
    var wifiOnlyDownloads by mutableStateOf(false)
        private set
    var pageRefreshActive by mutableStateOf(false)
        private set
    var toolbarGradientIndex by mutableStateOf(0)
    var toolbarShowBack by mutableStateOf(false)
    var toolbarShowPageIcon by mutableStateOf(false)
    var toolbarShowReload by mutableStateOf(false)
    var toolbarShowHome by mutableStateOf(true)
    var toolbarShowTabs by mutableStateOf(true)
    var websiteJavaScriptEnabled by mutableStateOf(true)
    var safeBrowsingEnabled by mutableStateOf(true)
    var thirdPartyCookiesEnabled by mutableStateOf(true)
    var popupsEnabled by mutableStateOf(true)
    var imagesEnabled by mutableStateOf(true)
    // General Settings and Profiles > More tools share these single persisted preferences.
    var contentBlockerEnabled by mutableStateOf(DEFAULT_TRACKER_BLOCKING_ENABLED)
    var doNotTrackEnabled by mutableStateOf(DEFAULT_DO_NOT_TRACK_ENABLED)
    var isDefaultBrowser by mutableStateOf(false)
        private set
    var adBlockFilterCount by mutableIntStateOf(AdBlockRuleSet.builtInOnly().ruleCount)
        private set
    var adBlockListsUpdatedAt by mutableStateOf(0L)
        private set
    var adBlockListsRefreshing by mutableStateOf(false)
        private set
    var adBlockListsError by mutableStateOf("")
        private set
    var externalAppLinkMode by mutableStateOf(DEFAULT_EXTERNAL_APP_LINK_MODE)
    var pendingExternalAppLink by mutableStateOf<String?>(null)
        private set
    private var pendingExternalAppLinkTabId: String? = null
    var reducedMotionEnabled by mutableStateOf(true)
    var reduceBlurEnabled by mutableStateOf(false)
    var readerTextScale by mutableIntStateOf(100)
    var readerLineSpacing by mutableIntStateOf(150)
    var readerTheme by mutableStateOf("Light")
    var pageTextSize by mutableStateOf(100)
    var toastText by mutableStateOf("")
        private set
    var toastActionLabel by mutableStateOf("")
        private set
    private var toastAction: (() -> Unit)? = null
    private val pendingUndoActions = mutableListOf<PendingBrowserUndo>()
    var undoMessage by mutableStateOf("")
        private set
    var undoVersion by mutableIntStateOf(0)
        private set
    val pendingUndoCount: Int get() = pendingUndoActions.size
    var profileIsolationAvailable by mutableStateOf(true)
        private set
    var findText by mutableStateOf("")
    var findMatchCount by mutableIntStateOf(0)
    var findActiveMatchIndex by mutableIntStateOf(0)
    var pageContextMenu by mutableStateOf<MilaPageContextMenu?>(null)
    var readerDocument by mutableStateOf<MilaReaderDocument?>(null)
    val offlinePages = mutableStateListOf<MilaOfflinePage>()
    private var offlinePagesLoaded = false
    var scriptEditorId by mutableStateOf<String?>(null)
    var isScriptEditorOpen by mutableStateOf(false)
    var pendingCloseTabId by mutableStateOf<String?>(null)
    private var closeTabReturnsToProfiles = false
    var scriptDraftName by mutableStateOf("")
    var scriptDraftMatch by mutableStateOf("*://*/*")
    var scriptDraftCode by mutableStateOf("")
    var scriptDraftEnabled by mutableStateOf(true)
    var scriptDraftAllowPrivate by mutableStateOf(false)
    var profileEditorId by mutableStateOf<String?>(null)
    private var profileEditorReturnsToProfiles = false
    var profileDraftName by mutableStateOf("")
    var profileDraftAccent by mutableStateOf(0)
    var profileDraftIconKey by mutableStateOf("person")
    var profileDraftIconOrbEnabled by mutableStateOf(true)
    var profileDraftGroupIconKey by mutableStateOf("folder")
    var profileDraftToolbarGradientIndex by mutableStateOf(0)
    var profileDraftOmniboxLoadingStyle by mutableStateOf(DEFAULT_PAGE_LOADING_STYLE)
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var fileChooserTabId: String? = null
    private var fullscreenVideoView: View? = null
    private var fullscreenVideoCallback: WebChromeClient.CustomViewCallback? = null
    private var fullscreenVideoTabId: String? = null
    private var originalDecorSystemUiVisibility = 0
    private var hadFullscreenWindowFlag = false
    var isFullscreenVideo by mutableStateOf(false)
        private set
    private var pendingCameraCaptureUri: Uri? = null
    private var pendingCameraCaptureFile: File? = null
    private var pendingPermissionRequest: PermissionRequest? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null
    private var pendingPermissionTabId: String? = null
    var pendingPermissionOrigin by mutableStateOf("")
        private set
    var pendingPermissionDescription by mutableStateOf("")
        private set
    private var pendingPermissionResources: Array<String> = emptyArray()
    private var pendingRuntimePermissions: Array<String> = emptyArray()
    private var pendingRuntimePermissionRequestCode: Int? = null
    private var nextRuntimePermissionRequestCode = WEB_PERMISSION_REQUEST
    var webSurfaceColor: Int = 0xFFF8FAF8.toInt()
        private set

    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    val activeProfile: BrowserProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId }

    // Settings owns the app-wide Mila palette. A profile's saved accent is a
    // separate value and must never change the global palette selection.
    val activePaletteIndex: Int
        get() = paletteIndex.coerceIn(0, milaPalettes.lastIndex)

    val activeToolbarDensity: String
        get() = activeProfile?.toolbarDensity?.takeIf { it.isNotBlank() } ?: toolbarDensity
    // Tab-card dimensions are a single browser-wide preference, not per-profile.
    // This keeps every tab card aligned when profiles are switched.
    val activeTabPreviewSize: String
        get() = tabPreviewSize
    val activeToolbarGradientIndex: Int
        get() = (activeProfile?.toolbarGradientIndex?.takeIf { it >= 0 } ?: toolbarGradientIndex)
            .coerceIn(0, milaGradients.lastIndex)
    val activeOmniboxLoadingStyle: String
        get() = activeProfile?.omniboxLoadingStyle?.takeIf { it in pageLoadingStyleOptions }
            ?: normalizePageLoadingStyle(pageLoadingStyle)
    val activeToolbarShowBack: Boolean get() = activeProfile?.toolbarShowBack ?: toolbarShowBack
    val activeToolbarShowPageIcon: Boolean get() = activeProfile?.toolbarShowPageIcon ?: toolbarShowPageIcon
    val activeToolbarShowReload: Boolean get() = activeProfile?.toolbarShowReload ?: toolbarShowReload
    val activeToolbarShowHome: Boolean get() = activeProfile?.toolbarShowHome ?: toolbarShowHome
    val activeToolbarShowTabs: Boolean get() = activeProfile?.toolbarShowTabs ?: toolbarShowTabs

    /**
     * Consume system Back only while Mila has an in-app destination to handle.
     * At the normal browser root, leave Back to Android so predictive system
     * animations (including back-to-home on API 36+) remain available.
     */
    val shouldInterceptSystemBack: Boolean
        get() = sheet != MilaSheet.NONE ||
            screen != MilaScreen.BROWSER ||
            isScriptEditorOpen ||
            privateMode ||
            isFullscreenVideo ||
            canNavigateBack

    /** True when browser Back can traverse the page history or return to a prior tab. */
    val canNavigateBack: Boolean
        get() = activeTab?.let { it.canGoBack || webViews[it.id]?.canGoBack() == true } == true ||
            hasPreviousTabForBack()

    val currentWebView: WebView?
        get() = activeTab?.let { webViews[it.id] }

    fun pageFaviconForTab(tabId: String): Bitmap? =
        receivedPageFavicons[tabId]?.takeUnless { it.isRecycled }

    init {
        profileIsolationAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        if (privateMode) {
            // Presentation preferences are shared with regular browsing; only website
            // data, history, tabs and scripts remain isolated in the private process.
            loadPreferences(includeNavigationState = false)
            profiles.add(BrowserProfile("private", "Private", 0xFF7C75D8.toInt(), "private"))
            activeProfileId = "private"
            // PrivateBrowserActivity runs in :private with a distinct WebView data directory.
            // Load only scripts explicitly allowed in private mode; never import personal history.
            loadScripts(privateScriptsJson ?: "[]")
            clearPrivateDownloadStorage()
            createTabInternal("private", "about:blank", true, "private")
        } else {
            loadPreferences()
            deletePendingProfileStores()
            loadProfiles()
            loadTabs()
            loadRecentlyClosedTabs()
            cleanupOrphanedTabPreviews()
            loadCollections()
            if (profiles.none { it.id == "personal" || it.isDefault }) {
                profiles.add(0, BrowserProfile("personal", "Personal", 0xFF4285F4.toInt(), "mila_profile_personal", true))
            }
            if (profileIsolationAvailable) {
                if (profiles.none { it.id == activeProfileId }) activeProfileId = profiles.first().id
                val restoredTab = restoreActiveTabForProfile(
                    tabs = tabs,
                    profileId = activeProfileId,
                    profileActiveTabId = activeTabIdsByProfile[activeProfileId],
                    legacyActiveTabId = activeTabId
                )
                if (restoredTab != null) {
                    activeTabId = restoredTab.id
                } else {
                    createTabInternal(activeProfileId, "about:blank", false, webNameFor(activeProfileId))
                }
            } else {
                // A WebView downgrade must never make Mila open a secondary profile
                // through the Personal cookie jar. Preserve its saved tabs, but restore
                // the app into Personal until isolated profiles become available again.
                val personal = profiles.first { it.id == "personal" || it.isDefault }
                activeProfileId = personal.id
                val personalTab = tabs.firstOrNull { it.profileId == personal.id && !it.isPrivate }
                if (personalTab != null) activeTabId = personalTab.id
                else {
                    createTabInternal(personal.id, "about:blank", false, personal.webProfileName)
                }
            }
            activeTab?.let { activeTabIdsByProfile[it.profileId] = it.id }
        }
        refreshDefaultBrowserStatus()
        loadAdBlockRules()
    }

    private fun loadAdBlockRules() {
        ioScope.launch {
            var loadError = ""
            val cached = try {
                adBlockRepository.loadCachedRules()
            } catch (exception: Exception) {
                // A damaged cache must not keep the browser from opening. The built-in
                // rules remain active while a later refresh repairs the saved lists.
                loadError = "Saved filter lists couldn't be loaded; built-in protection remains active."
                AdBlockRuleSet.builtInOnly()
            }
            val updatedAt = adBlockRepository.updatedAt
            withContext(Dispatchers.Main) {
                adBlockListsError = loadError
                adBlockRuleSet = cached
                adBlockFilterCount = cached.ruleCount
                adBlockListsUpdatedAt = updatedAt
                webViews.values.forEach { view -> applyAdBlockCosmetics(view, view.url) }
                if (!privateMode && contentBlockerEnabled && adBlockRepository.needsRefresh() &&
                    !adBlockListsRefreshing
                ) {
                    refreshAdBlockLists(silent = true)
                }
            }
        }
    }

    fun refreshAdBlockLists(silent: Boolean = false) {
        if (privateMode) {
            if (!silent) toastText = "Filter lists are updated from regular browsing"
            return
        }
        if (adBlockListsRefreshing) return
        adBlockListsRefreshing = true
        adBlockListsError = ""
        ioScope.launch {
            val result = runCatching { adBlockRepository.refresh() }
            withContext(Dispatchers.Main) {
                adBlockListsRefreshing = false
                result.onSuccess { updated ->
                    adBlockRuleSet = updated.rules
                    adBlockFilterCount = updated.rules.ruleCount
                    adBlockListsUpdatedAt = updated.updatedAt
                    adBlockListsError = ""
                    webViews.values.forEach { view ->
                        runCatching { view.clearCache(false) }
                        applyAdBlockCosmetics(view, view.url)
                    }
                    if (!silent) toastText = "Ad filters updated. Reload the page to apply them."
                }.onFailure { error ->
                    adBlockListsError = error.message?.take(180) ?: "Couldn't update ad filters"
                    if (!silent) toastText = "Ad filters couldn't update; saved filters remain active"
                }
            }
        }
    }

    /**
     * Accept bounded WebView history snapshots from Activity saved state before
     * the first AndroidView host is created. Private sessions intentionally skip
     * restoration because they always start after a full website-data cleanup.
     */
    fun restoreWebViewStates(savedInstanceState: Bundle?) {
        if (privateMode) return
        val restored = savedInstanceState?.getBundle(WEB_VIEW_STATES_KEY) ?: return
        pendingRestoredWebViewStates.clear()
        for (tab in tabs) {
            restored.getBundle(tab.id)?.let { pendingRestoredWebViewStates[tab.id] = it }
        }
        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.d("MilaBrowseWebView", "RESTORE_STATE_PENDING tabs=${pendingRestoredWebViewStates.size}")
        }
    }

    /**
     * Preserve each live tab's navigation list without allowing the combined
     * Activity transaction to approach Android's 1 MB saved-state limit.
     * The active tab is prioritized, followed by tabs in the active profile.
     * Tabs outside the budget still reopen at their persisted current URL.
     */
    fun saveWebViewStates(outState: Bundle) {
        if (privateMode) return
        val states = Bundle()
        var totalBytes = 0
        var savedTabs = 0
        val prioritized = tabs
            .filterNot { it.isPrivate }
            .sortedWith(compareBy<BrowserTab>({ it.id != activeTabId }, { it.profileId != activeProfileId }))
        for (tab in prioritized) {
            if (savedTabs >= MAX_SAVED_WEBVIEW_TABS || totalBytes >= MAX_SAVED_WEBVIEW_STATE_BYTES) break
            val view = webViews[tab.id] ?: continue
            val liveUrl = view.url?.takeIf { it.isNotBlank() }
            if (!liveUrl.isNullOrBlank()) {
                updateTab(tab.id) {
                    it.copy(
                        url = liveUrl,
                        title = view.title?.takeIf { title -> title.isNotBlank() } ?: it.title,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
            }
            val state = Bundle()
            try {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.SAVE_STATE)) {
                    WebViewCompat.saveState(view, state, MAX_WEBVIEW_STATE_PER_TAB_BYTES, true)
                } else {
                    view.saveState(state)
                }
                val parcel = Parcel.obtain()
                val stateBytes = try {
                    parcel.writeBundle(state)
                    parcel.dataSize()
                } finally {
                    parcel.recycle()
                }
                if (stateBytes in 1..MAX_WEBVIEW_STATE_PER_TAB_BYTES &&
                    totalBytes + stateBytes <= MAX_SAVED_WEBVIEW_STATE_BYTES
                ) {
                    states.putBundle(tab.id, state)
                    totalBytes += stateBytes
                    savedTabs += 1
                }
            } catch (error: Throwable) {
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.w("MilaBrowseWebView", "SAVE_STATE_SKIPPED tab=${tab.id} reason=${error.message}")
                }
            }
        }
        outState.putBundle(WEB_VIEW_STATES_KEY, states)
        persistTabs()
        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.d("MilaBrowseWebView", "ACTIVITY_STATE_SAVED tabs=$savedTabs bytes=$totalBytes")
        }
    }

    private fun pauseWebViewRenderer(tabId: String, view: WebView) {
        if (pausedWebViewIds.add(tabId)) runCatching { view.onPause() }
    }

    private fun resumeWebViewRenderer(tabId: String, view: WebView) {
        if (pausedWebViewIds.remove(tabId)) {
            runCatching {
                view.resumeTimers()
                view.onResume()
            }
        }
    }

    fun pauseActiveWebViewForOverlay() {
        webViews[activeTabId]?.let { pauseWebViewRenderer(activeTabId, it) }
    }

    fun onActivityResumed() {
        reloadSharedProtectionPreferences()
        refreshDefaultBrowserStatus()
        updateSystemThemeIfNeeded()
        activityResumed = true
        if (screen != MilaScreen.BROWSER) return
        val tabId = activeTabId
        val view = webViews[tabId] ?: return
        resumeWebViewRenderer(tabId, view)
        view.post {
            if (!activityResumed || webViews[tabId] !== view || activeTabId != tabId) return@post
            // Resume the same renderer/document after returning from another app.
            // Never reload here: history, scroll position and form state stay intact.
            view.requestLayout()
            view.invalidate()
            view.postInvalidateOnAnimation()
            view.postVisualStateCallback(
                android.os.SystemClock.uptimeMillis(),
                object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        if (!activityResumed || webViews[tabId] !== view || activeTabId != tabId) return
                        view.sendAccessibilityEvent(
                            android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                        )
                        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                            Log.d(
                                "MilaBrowseWebView",
                                "ACTIVITY_RETURN_VISUAL_STATE_READY tab=$tabId url=${view.url} size=${view.width}x${view.height}"
                            )
                        }
                    }
                }
            )
        }
    }

    fun onActivityPaused() {
        activityResumed = false
        // Pause only the selected renderer. Keep the WebView instance attached
        // so Android does not tear down its surface when the user returns.
        webViews[activeTabId]?.let { pauseWebViewRenderer(activeTabId, it) }
        cancelPendingPreviewCaptures()
        logPreviewLifecycle("ACTIVITY_PAUSED_TABS_RETAINED count=${webViews.size}")
    }

    fun onActivityWindowFocusChanged(hasFocus: Boolean) {
        activityHasWindowFocus = hasFocus
        if (!hasFocus) cancelPendingPreviewCaptures()
        logPreviewLifecycle(if (hasFocus) "WINDOW_FOCUSED" else "WINDOW_FOCUS_LOST")
    }

    private fun cancelPendingPreviewCaptures() {
        previewCaptureJobs.values.toList().forEach { it.cancel() }
        previewCaptureJobs.clear()
        previewCaptureVersions.keys.toList().forEach { tabId ->
            previewCaptureVersions[tabId] = (previewCaptureVersions[tabId] ?: 0L) + 1L
        }
    }

    private fun logPreviewLifecycle(event: String) {
        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0) return
        Log.d(
            "MilaBrowsePreview",
            "$event private=$privateMode resumed=$activityResumed trackedFocus=$activityHasWindowFocus actualFocus=${activity.hasWindowFocus()} pid=${android.os.Process.myPid()}"
        )
    }

    private fun cleanupOrphanedTabPreviews() {
        if (privateMode) return
        val folder = File(activity.filesDir, "tab-previews")
        val referenced = tabs.mapNotNull { it.thumbnailPath }.toSet()
        val orphaned = folder.listFiles()
            ?.filter { it.isFile && it.absolutePath !in referenced }
            .orEmpty()
        if (orphaned.isEmpty()) return
        // Take the candidate snapshot before WebViews are created, then delete only
        // files that were already orphaned at startup.
        ioScope.launch {
            orphaned.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    fun tabsForCurrentProfile(): List<BrowserTab> = tabsForProfile(activeProfileId)

    fun tabsForProfile(profileId: String): List<BrowserTab> =
        tabs.filter { it.profileId == profileId && it.isPrivate == privateMode }

    fun recentlyClosedForCurrentProfile(): List<BrowserTab> =
        if (privateMode) emptyList() else recentlyClosedTabs.filter { it.profileId == activeProfileId }

    fun togglePinTab(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        updateTab(tabId) { it.copy(isPinned = !it.isPinned) }
        val ordered = orderPinnedTabsFirst(tabs.toList(), tab.profileId)
        tabs.clear()
        tabs.addAll(ordered)
        persistTabs()
    }

    fun setTabGroup(tabIds: Collection<String>, name: String?, iconKey: String? = null) {
        if (privateMode) return
        val normalized = normalizeTabGroupName(name)
        val validIds = tabIds.toSet()
        if (validIds.isEmpty()) return
        val existingIcon = normalized?.let { groupIconFor(activeProfileId, it) }
        val resolvedIcon = if (normalized == null) null else {
            iconKey?.takeIf { it in profileIconKeys }
                ?: existingIcon
                ?: profiles.firstOrNull { it.id == activeProfileId }?.groupIconKey
                    ?.takeIf { it in profileIconKeys }
                ?: "folder"
        }
        tabs.indices.forEach { index ->
            val tab = tabs[index]
            if (tab.profileId == activeProfileId &&
                (tab.id in validIds || (normalized != null && tab.groupName == normalized))
            ) {
                tabs[index] = if (tab.id in validIds) {
                    tab.copy(groupName = normalized, groupIconKey = resolvedIcon)
                } else {
                    tab.copy(groupIconKey = resolvedIcon)
                }
            }
        }
        persistTabs()
        if (normalized != null) toastText = "Tabs added to $normalized"
    }

    fun deleteTabGroup(groupName: String) {
        if (privateMode || groupName.isBlank()) return
        val removed = tabs.mapIndexedNotNull { index, tab ->
            if (tab.profileId == activeProfileId && tab.groupName == groupName) index to tab else null
        }
        val removedRecentlyClosed = recentlyClosedTabs.mapIndexedNotNull { index, tab ->
            if (tab.profileId == activeProfileId && tab.groupName == groupName) index to tab else null
        }
        if (removed.isEmpty() && removedRecentlyClosed.isEmpty()) return

        tabs.indices.forEach { index ->
            val tab = tabs[index]
            if (tab.profileId == activeProfileId && tab.groupName == groupName) {
                tabs[index] = tab.copy(groupName = null, groupIconKey = null)
            }
        }
        recentlyClosedTabs.indices.forEach { index ->
            val tab = recentlyClosedTabs[index]
            if (tab.profileId == activeProfileId && tab.groupName == groupName) {
                recentlyClosedTabs[index] = tab.copy(groupName = null, groupIconKey = null)
            }
        }
        persistTabs()
        persistRecentlyClosedTabs()
        offerUndo("Tab group deleted", undo = {
            removed.forEach { (index, original) ->
                val currentIndex = tabs.indexOfFirst { it.id == original.id }
                if (currentIndex >= 0) tabs[currentIndex] = original
                else tabs.add(index.coerceIn(0, tabs.size), original)
            }
            removedRecentlyClosed.forEach { (index, original) ->
                val currentIndex = recentlyClosedTabs.indexOfFirst { it.id == original.id }
                if (currentIndex >= 0) recentlyClosedTabs[currentIndex] = original
                else recentlyClosedTabs.add(index.coerceIn(0, recentlyClosedTabs.size), original)
            }
            persistTabs()
            persistRecentlyClosedTabs()
        })
    }

    fun moveTabGroup(profileId: String, draggedGroup: String, targetGroup: String) {
        if (privateMode || profileId != activeProfileId || draggedGroup == targetGroup) return
        val reordered = reorderTabGroupWithinProfile(tabs.toList(), profileId, draggedGroup, targetGroup)
        if (reordered == tabs.toList()) return
        tabs.clear()
        tabs.addAll(reordered)
        persistTabs()
    }

    fun groupIconFor(profileId: String, groupName: String): String =
        tabs.firstOrNull { it.profileId == profileId && it.groupName == groupName }?.groupIconKey
            ?.takeIf { it in profileIconKeys }
            ?: profiles.firstOrNull { it.id == profileId }?.groupIconKey
                ?.takeIf { it in profileIconKeys }
            ?: "folder"

    fun updateTabGroupIcon(groupName: String, iconKey: String, profileId: String = activeProfileId) {
        if (privateMode || iconKey !in profileIconKeys) return
        var changed = false
        tabs.indices.forEach { index ->
            val tab = tabs[index]
            if (tab.profileId == profileId && tab.groupName == groupName) {
                tabs[index] = tab.copy(groupIconKey = iconKey)
                changed = true
            }
        }
        recentlyClosedTabs.indices.forEach { index ->
            val tab = recentlyClosedTabs[index]
            if (tab.profileId == profileId && tab.groupName == groupName) {
                recentlyClosedTabs[index] = tab.copy(groupIconKey = iconKey)
            }
        }
        if (changed) {
            persistTabs()
            persistRecentlyClosedTabs()
        }
    }

    fun switchToTabGroup(groupName: String) {
        if (privateMode) return
        val groupedTabs = tabs.filter {
            it.profileId == activeProfileId && !it.isPrivate && it.groupName == groupName
        }
        if (groupedTabs.isEmpty()) return
        val groupedIds = groupedTabs.mapTo(mutableSetOf()) { it.id }
        val target = groupedTabs.firstOrNull { it.id == activeTabId }
            ?: tabVisitHistory.asReversed().firstNotNullOfOrNull { id ->
                groupedTabs.firstOrNull { it.id == id }
            }
            ?: groupedTabs.first()
        if (target.id != activeTabId) selectTab(target.id)
    }

    fun closeTabs(tabIds: Collection<String>) {
        val ids = tabIds.toSet().filter { id ->
            tabs.any { it.id == id && it.profileId == activeProfileId && it.isPrivate == privateMode }
        }
        if (ids.isNotEmpty()) performImportantHapticFeedback()
        ids.forEach { closeTab(it, provideFeedback = false) }
    }

    fun closeOtherTabs(keepTabIds: Collection<String>) {
        val profileId = activeProfileId
        val keep = keepTabIds.toSet()
        val ids = tabIdsToCloseForBulkAction(tabs.toList(), profileId, privateMode, keep)
        closeTabs(ids)
        val surviving = tabs.firstOrNull { it.profileId == profileId && it.isPrivate == privateMode && it.id in keep }
        if (surviving != null && activeTabId != surviving.id) selectTab(surviving.id)
    }

    fun closeAllTabsInCurrentProfile() {
        if (privateMode) {
            val ids = tabIdsToCloseForBulkAction(tabs.toList(), activeProfileId, true)
            closeTabs(ids)
            return
        }
        val profileId = activeProfileId
        val ids = tabIdsToCloseForBulkAction(tabs.toList(), profileId, false)
        closeTabs(ids)
        val remaining = tabs.firstOrNull { it.profileId == profileId && !it.isPrivate }
        if (remaining != null) {
            if (activeProfileId != profileId || activeTabId != remaining.id) selectTab(remaining.id)
        } else {
            activeProfileId = profileId
            createTab(profileId = profileId)
        }
    }

    fun bookmarkTabs(tabIds: Collection<String>) {
        if (privateMode) return
        var added = 0
        tabIds.toSet().forEach { id ->
            val tab = tabs.firstOrNull { it.id == id && it.profileId == activeProfileId } ?: return@forEach
            if (tab.url == "about:blank" || bookmarks.any { it.profileId == tab.profileId && it.url == tab.url }) {
                return@forEach
            }
            bookmarks.add(0, MilaBookmark(UUID.randomUUID().toString(), tab.profileId, tab.title, tab.url, "General"))
            added++
        }
        if (added > 0) {
            persistBookmarks()
            toastText = "$added tabs bookmarked"
        }
    }

    fun shareTabs(tabIds: Collection<String>) {
        val selected = tabIds.toSet()
        val pages = tabs.filter { it.id in selected && it.profileId == activeProfileId && it.url.startsWith("http") }
        if (pages.isEmpty()) return
        runCatching {
            val text = pages.joinToString("\n") { "${it.title}\n${it.url}" }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Mila Browse tabs")
                putExtra(Intent.EXTRA_TEXT, text)
            }
            activity.startActivity(Intent.createChooser(intent, "Share tabs"))
        }.onFailure { toastText = "Couldn't share selected tabs" }
    }

    fun reopenRecentlyClosedTab(tabId: String) {
        if (privateMode) return
        val index = recentlyClosedTabs.indexOfFirst { it.id == tabId && it.profileId == activeProfileId }
        if (index < 0) return
        val closed = recentlyClosedTabs.removeAt(index)
        if (profiles.none { it.id == closed.profileId }) {
            persistRecentlyClosedTabs()
            return
        }
        createTabInternal(closed.profileId, closed.url, false, closed.webProfileName, closed.desktopSite)
        val newId = activeTabId
        closed.webViewStatePath?.let(::loadRecentlyClosedWebViewState)?.let { savedState ->
            pendingRestoredWebViewStates[newId] = savedState
        }
        deleteRecentlyClosedWebViewState(closed.webViewStatePath)
        updateTab(newId) { it.copy(
            title = closed.title,
            isPinned = closed.isPinned,
            groupName = closed.groupName,
            desktopSite = closed.desktopSite
        ) }
        persistRecentlyClosedTabs()
        persistTabs()
        screen = MilaScreen.BROWSER
        sheet = MilaSheet.NONE
    }

    fun clearRecentlyClosedForCurrentProfile() {
        if (privateMode) return
        val removed = recentlyClosedTabs.filter { it.profileId == activeProfileId }
        removed.forEach { deleteRecentlyClosedWebViewState(it.webViewStatePath) }
        recentlyClosedTabs.removeAll { it.profileId == activeProfileId }
        persistRecentlyClosedTabs()
    }

    fun bookmarksForCurrentProfile(): List<MilaBookmark> =
        if (privateMode) emptyList() else bookmarksForProfile(bookmarks, activeProfileId)

    fun historyForCurrentProfile(): List<MilaHistoryItem> =
        if (privateMode) emptyList() else historyForProfile(history, activeProfileId)

    fun removeHistoryEntry(id: String) {
        if (privateMode) return
        val index = history.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (index < 0) return
        val removed = history.removeAt(index)
        persistHistory()
        offerUndo("History item removed", undo = {
            if (profiles.any { it.id == removed.profileId } && history.none { it.id == removed.id }) {
                history.add(index.coerceIn(0, history.size), removed)
                persistHistory()
            }
        })
    }

    fun removeHistoryEntries(ids: Collection<String>) {
        if (privateMode) return
        val wanted = ids.toSet()
        if (wanted.isEmpty()) return
        val removed = history.mapIndexedNotNull { index, item ->
            if (item.profileId == activeProfileId && item.id in wanted) index to item else null
        }
        if (removed.isEmpty()) return

        val ownerProfileId = activeProfileId
        history.removeAll { it.profileId == ownerProfileId && it.id in wanted }
        persistHistory()
        offerUndo(
            if (removed.size == 1) "History item removed" else "${removed.size} history items removed",
            undo = {
                if (profiles.any { it.id == ownerProfileId }) {
                    removed.forEach { (index, item) ->
                        if (history.none { it.id == item.id }) {
                            history.add(index.coerceIn(0, history.size), item)
                        }
                    }
                    persistHistory()
                }
            }
        )
    }

    fun clearCurrentProfileHistory() {
        if (privateMode) return
        val removed = history.mapIndexedNotNull { index, item ->
            if (item.profileId == activeProfileId) index to item else null
        }
        if (removed.isEmpty()) return
        val removedProfileId = activeProfileId
        history.removeAll { it.profileId == removedProfileId }
        persistHistory()
        offerUndo("Profile history cleared", undo = {
            if (profiles.any { it.id == removedProfileId }) {
                removed.forEach { (index, item) ->
                    if (history.none { it.id == item.id }) {
                        history.add(index.coerceIn(0, history.size), item)
                    }
                }
                persistHistory()
            }
        })
    }

    /** Normal downloads are profile-owned; Private entries remain session-local. */
    fun downloadsForCurrentProfile(): List<MilaDownload> =
        downloadsForProfileId(activeProfileId)

    /** A separate Fetch namespace backs each regular profile's durable queue. */
    fun downloadsForProfileId(profileId: String): List<MilaDownload> =
        if (privateMode) downloads.toList() else downloadsForProfile(downloads, profileId)

    /** Materialize this profile's persisted Fetch queue before showing its tab in Downloads. */
    fun refreshDownloadsForProfile(profileId: String) {
        if (privateMode || profiles.none { it.id == profileId }) return
        profileDownloadEngine(profileId)?.refresh()
    }

    fun refreshDownloadProgress() {
        if (!privateMode) {
            refreshDownloadsFromSystem()
            profileDownloadEngines.values.forEach { it.refresh() }
        }
    }

    fun sitePermissionsForCurrentProfile(): List<MilaSitePermission> =
        if (privateMode) emptyList() else sitePermissionsForProfile(sitePermissions, activeProfileId)

    fun removeSitePermission(id: String) {
        if (privateMode) return
        val item = sitePermissions.firstOrNull {
            it.id == id && it.profileId == activeProfileId
        } ?: return
        // Revoke the WebView geolocation decision in the owning profile store.
        // The global singleton is safe only for the default Personal profile;
        // using it for a secondary profile could clear another profile's grant.
        val locationRevoked = if (item.permission == "Location") {
            runCatching {
                val owner = profiles.firstOrNull { it.id == item.profileId }
                    ?: throw IllegalStateException("The permission profile no longer exists")
                val permissions = if (profileIsolationAvailable) {
                    ProfileStore.getInstance().getProfile(owner.webProfileName)?.geolocationPermissions
                        ?: throw IllegalStateException("The profile geolocation store is unavailable")
                } else {
                    val isDefaultProfile = owner.id == "personal" || owner.isDefault
                    if (!mayUseProcessDefaultStore(
                            privateMode = false,
                            multiProfileAvailable = false,
                            isDefaultProfile = isDefaultProfile
                        )
                    ) {
                        throw IllegalStateException("Isolated profile geolocation is unavailable")
                    }
                    GeolocationPermissions.getInstance()
                }
                permissions.clear(item.origin)
            }.isSuccess
        } else false
        val permissionIndex = sitePermissions.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (permissionIndex >= 0) sitePermissions.removeAt(permissionIndex)
        persistSitePermissions()
        offerUndo("Site permission removed", undo = {
            if (profiles.any { it.id == item.profileId } && sitePermissions.none { it.id == item.id }) {
                if (item.permission == "Location") {
                    runCatching {
                        val owner = profiles.first { it.id == item.profileId }
                        val store = if (profileIsolationAvailable) {
                            ProfileStore.getInstance().getProfile(owner.webProfileName)?.geolocationPermissions
                                ?: throw IllegalStateException("Profile location store unavailable")
                        } else {
                            val isDefaultProfile = owner.id == "personal" || owner.isDefault
                            if (!mayUseProcessDefaultStore(
                                    privateMode = false,
                                    multiProfileAvailable = false,
                                    isDefaultProfile = isDefaultProfile
                                )
                            ) {
                                throw IllegalStateException(
                                    "The legacy WebView permission store is only available to Personal"
                                )
                            }
                            GeolocationPermissions.getInstance()
                        }
                        store.allow(item.origin)
                    }
                }
                sitePermissions.add(permissionIndex.coerceIn(0, sitePermissions.size), item)
                persistSitePermissions()
            }
        })
        toastText = when {
            item.permission == "Location" && locationRevoked ->
                "Location decision removed for this profile and origin"
            item.permission == "Location" ->
                "Saved Mila location decision removed; this WebView could not revoke its stored origin permission"
            else ->
                "Saved site decision removed; Android app permission remains in system Settings"
        }
    }

    fun openSitePermissions() {
        if (privateMode) {
            toastText = "Site permission history is not retained in Private Mode"
            return
        }
        sheet = MilaSheet.NONE
        screen = MilaScreen.SITE_PERMISSIONS
    }

    fun navigateToScreen(target: MilaScreen) {
        sheet = MilaSheet.NONE
        screen = target
        if (target == MilaScreen.DOWNLOADS && !privateMode) refreshDownloadsFromSystem()
    }

    fun openTabsManager() {
        // Capture the live page surface before the tab grid enters the window.
        screen = MilaScreen.BROWSER
        openProfiles()
    }

    /** Queue a manually entered URL in the selected profile's own Fetch namespace. */
    fun addManualDownload(profileId: String, input: String) {
        val url = input.trim().let { value ->
            if (value.contains("://")) value else "https://$value"
        }
        if (!isHttpOrHttpsUrl(url)) {
            toastText = "Enter a valid HTTP or HTTPS download link"
            return
        }
        if (privateMode) {
            val active = activeTab
            startPrivateDownload(url, active?.let { webViews[it.id]?.settings?.userAgentString }, null, null)
        } else {
            if (profiles.none { it.id == profileId }) {
                toastText = "The selected download profile is unavailable"
                return
            }
            enqueueProfileDownload(profileId, url, null, null, null, null)
        }
        sheet = MilaSheet.NONE
        screen = MilaScreen.DOWNLOADS
    }

    fun addCurrentPageToHomeScreen() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) {
            toastText = "Home screen shortcuts require Android 8 or newer"
            return
        }
        val tab = activeTab ?: return
        if (!isHttpOrHttpsUrl(tab.url)) {
            toastText = "Only web pages can be added to the Home screen"
            return
        }
        runCatching {
            val shortcutManager = activity.getSystemService(ShortcutManager::class.java)
                ?: throw IllegalStateException("Shortcuts are unavailable")
            if (!shortcutManager.isRequestPinShortcutSupported) {
                throw IllegalStateException("This launcher doesn't support pinned shortcuts")
            }
            val title = tab.title.ifBlank { Uri.parse(tab.url).host ?: "Mila page" }.trim()
            val launchIntent = Intent(activity, com.milagro.browser.browser.BrowserActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = Uri.parse(tab.url)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val shortcutIcon = receivedPageFavicons[tab.id]
                ?.takeUnless { it.isRecycled }
                ?.let { favicon -> runCatching { Icon.createWithBitmap(favicon.copy(Bitmap.Config.ARGB_8888, false)) }.getOrNull() }
                ?: Icon.createWithResource(activity, activity.applicationInfo.icon)
            val shortcut = ShortcutInfo.Builder(activity, "mila-page-" + UUID.randomUUID())
                .setShortLabel(title.take(25))
                .setLongLabel(title.take(80))
                .setIntent(launchIntent)
                .setIcon(shortcutIcon)
                .build()
            if (!shortcutManager.requestPinShortcut(shortcut, null)) {
                throw IllegalStateException("Launcher declined the shortcut")
            }
            toastText = "Home screen shortcut requested"
        }.onFailure { toastText = it.message ?: "Couldn't add this page to Home" }
    }

    fun openTranslation(languageCode: String = "en") {
        val tab = activeTab ?: return
        if (!isHttpOrHttpsUrl(tab.url)) return
        val safeLanguage = languageCode.takeIf { it.matches(Regex("[a-z]{2,3}")) } ?: "en"
        val translateUrl = "https://translate.google.com/translate?sl=auto&tl=$safeLanguage&u=" +
            java.net.URLEncoder.encode(tab.url, Charsets.UTF_8.name())
        createRelatedTab(tab.id, translateUrl, background = false)
    }

    fun localOmniboxSuggestions(query: String): List<MilaOmniboxSuggestion> =
        localOmniboxSuggestions(
            query = query,
            history = if (privateMode) emptyList() else historyForCurrentProfile(),
            bookmarks = if (privateMode) emptyList() else bookmarksForCurrentProfile(),
            tabs = tabsForCurrentProfile()
        )

    fun offlinePagesForCurrentProfile(): List<MilaOfflinePage> {
        if (!privateMode && !offlinePagesLoaded) loadOfflinePages()
        if (privateMode) return emptyList()
        return offlinePages.filter { it.profileId == activeProfileId }
    }

    fun saveCurrentPageOffline() {
        if (privateMode) {
            toastText = "Offline pages are not saved from Private Mode"
            return
        }
        val tab = activeTab ?: return
        val view = webViews[tab.id]
        if (view == null || !isHttpOrHttpsUrl(tab.url)) {
            toastText = "Open a web page before saving it offline"
            return
        }
        val extraction = """
            (function() {
              const clean = n => n ? (n.innerText || n.textContent || '') : '';
              const article = document.querySelector('article,[role="main"],main');
              const candidate = article && clean(article).trim().length > 400
                ? article : (document.body || document.documentElement);
              return JSON.stringify({
                title: document.title || '',
                text: clean(candidate).replace(/\\n{3,}/g, '\\n\\n').trim().slice(0, 300000)
              });
            })();
        """.trimIndent()
        view.evaluateJavascript(extraction) { encoded ->
            if (privateMode || activeTabId != tab.id || webViews[tab.id] !== view) return@evaluateJavascript
            runCatching {
                val jsonText = org.json.JSONTokener(encoded ?: "null").nextValue() as? String
                    ?: throw IllegalStateException("No page text returned")
                val json = JSONObject(jsonText)
                val content = json.optString("text").trim()
                if (content.isBlank()) throw IllegalStateException("No readable text found")
                val title = json.optString("title").takeIf { it.isNotBlank() } ?: tab.title
                val id = UUID.randomUUID().toString()
                val profileFolder = tab.profileId.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val directory = File(activity.filesDir, "offline_reading/$profileFolder")
                val output = File(directory, "$id.txt")
                ioScope.launch {
                    runCatching {
                        if (!directory.exists() && !directory.mkdirs()) {
                            throw IOException("Offline storage is unavailable")
                        }
                        output.writeText(content, Charsets.UTF_8)
                        withContext(Dispatchers.Main) {
                            offlinePages.add(0, MilaOfflinePage(
                                id = id,
                                profileId = tab.profileId,
                                title = title,
                                url = tab.url,
                                contentPath = output.absolutePath,
                                savedAt = System.currentTimeMillis()
                            ))
                            while (offlinePages.size > 100) {
                                val removed = offlinePages.removeAt(offlinePages.lastIndex)
                                File(removed.contentPath).delete()
                            }
                            persistOfflinePages()
                            toastText = "Article text saved offline; images and interactive content are not stored"
                        }
                    }.onFailure {
                        output.delete()
                        withContext(Dispatchers.Main) { toastText = "Couldn't save this page offline" }
                    }
                }
            }.onFailure { toastText = "This page has no readable text" }
        }
    }

    fun openOfflinePage(id: String) {
        if (privateMode) return
        val page = offlinePagesForCurrentProfile().firstOrNull { it.id == id } ?: return
        ioScope.launch {
            val content = runCatching { File(page.contentPath).readText(Charsets.UTF_8) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (content.isNullOrBlank()) {
                    toastText = "Offline page file is missing"
                    offlinePages.removeAll { it.id == id }
                    persistOfflinePages()
                    return@withContext
                }
                readerDocument = MilaReaderDocument(page.title, page.url, content)
                sheet = MilaSheet.NONE
                screen = MilaScreen.READER
            }
        }
    }

    fun renameOfflinePage(id: String, title: String) {
        if (privateMode) return
        val index = offlinePages.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (index < 0) return
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) {
            toastText = "Enter a title"
            return
        }
        offlinePages[index] = offlinePages[index].copy(title = cleanTitle)
        persistOfflinePages()
        toastText = "Saved article renamed"
    }

    fun shareOfflinePage(id: String) {
        if (privateMode) return
        val page = offlinePagesForCurrentProfile().firstOrNull { it.id == id } ?: return
        ioScope.launch {
            val content = runCatching { File(page.contentPath).readText(Charsets.UTF_8) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (content.isNullOrBlank()) {
                    toastText = "Offline article text is unavailable"
                    return@withContext
                }
                runCatching {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, page.title)
                        putExtra(Intent.EXTRA_TEXT, page.title + "\n" + page.url + "\n\n" + content)
                    }
                    activity.startActivity(Intent.createChooser(send, "Share offline article"))
                }.onFailure { toastText = "Couldn't share this saved article" }
            }
        }
    }

    fun removeOfflinePage(id: String) {
        if (privateMode) return
        val index = offlinePages.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (index < 0) return
        val page = offlinePages.removeAt(index)
        persistOfflinePages()
        offerUndo("Offline article removed", undo = {
            if (profiles.any { it.id == page.profileId } && offlinePages.none { it.id == page.id } &&
                File(page.contentPath).isFile
            ) {
                offlinePages.add(index.coerceIn(0, offlinePages.size), page)
                persistOfflinePages()
            }
        }, commit = {
            File(page.contentPath).delete()
        })
    }

    private fun persistOfflinePages() {
        if (privateMode) return
        val json = JSONArray()
        offlinePages.take(100).forEach { page ->
            json.put(JSONObject()
                .put("id", page.id)
                .put("profile", page.profileId)
                .put("title", page.title)
                .put("url", page.url)
                .put("path", page.contentPath)
                .put("savedAt", page.savedAt))
        }
        prefs.edit().putString("offlinePages", json.toString()).apply()
    }

    private fun loadOfflinePages() {
        offlinePages.clear()
        runCatching {
            val json = JSONArray(prefs.getString("offlinePages", "[]"))
            for (index in 0 until json.length().coerceAtMost(100)) {
                val item = json.getJSONObject(index)
                val profileId = item.optString("profile")
                val path = item.optString("path")
                if (profiles.none { it.id == profileId } || path.isBlank()) continue
                val file = File(path)
                if (!file.isFile || !file.canonicalPath.startsWith(activity.filesDir.canonicalPath)) continue
                val url = item.optString("url")
                if (!isHttpOrHttpsUrl(url)) continue
                offlinePages.add(MilaOfflinePage(
                    id = item.optString("id", UUID.randomUUID().toString()),
                    profileId = profileId,
                    title = item.optString("title", file.nameWithoutExtension),
                    url = url,
                    contentPath = file.absolutePath,
                    savedAt = item.optLong("savedAt", 0L)
                ))
            }
        }
        offlinePagesLoaded = true
    }

    fun shareCurrentPage() {
        val tab = activeTab ?: return
        val shareText = listOfNotNull(
            tab.title.takeIf { it.isNotBlank() },
            tab.url.takeIf { it.startsWith("http") }
        ).joinToString("\n")
        if (shareText.isBlank()) {
            toastText = "This page cannot be shared yet"
            return
        }
        runCatching {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, tab.title)
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            activity.startActivity(Intent.createChooser(send, "Share page"))
        }.onFailure { toastText = "Couldn't open Android sharing" }
    }

    fun saveCurrentPageAsPdf() {
        val tab = activeTab ?: return
        val view = webViews[tab.id]
        if (view == null) {
            toastText = "Open the page before saving it as PDF"
            return
        }
        runCatching {
            val printManager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
            val title = tab.title.ifBlank { "Mila Browse page" }.take(80)
            val adapter = view.createPrintDocumentAdapter(title)
            val attributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.NA_LETTER)
                .setResolution(PrintAttributes.Resolution("mila_pdf", "Mila Browse PDF", 300, 300))
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(title, adapter, attributes)
        }.onFailure { toastText = "Android couldn't start PDF printing" }
    }

    fun openReaderMode() {
        val tab = activeTab ?: return
        val view = webViews[tab.id]
        if (view == null) {
            toastText = "Open the page before using Reader Mode"
            return
        }
        val extraction = """
            (function() {
              const clean = node => node ? (node.innerText || node.textContent || '') : '';
              const stripNoise = node => {
                node.querySelectorAll(
                  'script,style,noscript,nav,header,footer,aside,iframe,form,button,input,select,textarea,[role="navigation"],[aria-hidden="true"]'
                ).forEach(element => element.remove());
                return clean(node).replace(/\n{3,}/g, '\n\n').trim();
              };
              if (document.querySelector('input[type="password"]')) {
                return JSON.stringify({ ok: false, title: document.title || '', text: '' });
              }
              const candidates = Array.from(
                document.querySelectorAll('article,[itemprop="articleBody"],[role="main"],main')
              );
              let bestText = '';
              for (const candidate of candidates) {
                const text = stripNoise(candidate.cloneNode(true));
                if (text.length > bestText.length) bestText = text;
              }
              if (bestText.length < 350) {
                if (document.forms.length > 0 || document.querySelector('input,select,textarea')) {
                  return JSON.stringify({ ok: false, title: document.title || '', text: '' });
                }
                const body = document.body || document.documentElement;
                bestText = body ? stripNoise(body.cloneNode(true)) : '';
              }
              return JSON.stringify({
                ok: bestText.length >= 250,
                title: document.title || '',
                text: bestText.slice(0, 200000)
              });
            })();
        """.trimIndent()
        view.evaluateJavascript(extraction) { encoded ->
            if (tabs.none { it.id == tab.id } || webViews[tab.id] !== view) return@evaluateJavascript
            runCatching {
                val jsonText = org.json.JSONTokener(encoded ?: "null").nextValue() as? String
                    ?: throw IllegalStateException("No reader text returned")
                val json = JSONObject(jsonText)
                val text = json.optString("text").trim()
                if (!json.optBoolean("ok", text.length >= 250) || text.isBlank()) {
                    throw IllegalStateException("This page is interactive or has no substantial article text")
                }
                readerDocument = MilaReaderDocument(
                    title = json.optString("title").takeIf { it.isNotBlank() } ?: tab.title,
                    url = tab.url,
                    text = text
                )
                sheet = MilaSheet.NONE
                screen = MilaScreen.READER
            }.onFailure {
                toastText = "Reader Mode isn't available for login, form or short-content pages"
            }
        }
    }

    fun openSiteInformation() {
        sheet = MilaSheet.SITE_INFO
    }

    fun openPrivateMode() {
        if (privateMode) return
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
            toastText = "Private mode needs Android 9 or newer for isolated WebView storage"
            return
        }
        activity.startActivity(
            Intent(activity, com.milagro.browser.browser.PrivateBrowserActivity::class.java)
                .putExtra("start_url", "about:blank")
                .putExtra("private_scripts", privateScriptsPayload())
        )
    }

    private var privateCacheClearedForSession = false
    private var privateExitStarted = false
    private var privateCleanupCompleted = false
    private val privateExitHandler = Handler(Looper.getMainLooper())
    private var privateExitTimeout: Runnable? = null

    fun exitPrivateMode() {
        if (!privateMode || privateExitStarted) return
        privateExitStarted = true
        clearPrivateDownloadStorage()
        downloads.clear()
        webViews.values.toList().forEach { view ->
            try {
                view.stopLoading()
                view.clearHistory()
                view.clearFormData()
                view.clearCache(true)
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                view.destroy()
            } catch (_: Throwable) { }
        }
        originalUserAgents.clear()
        webViews.clear()

        // A WebView provider callback must not be able to trap the user in Private Mode.
        // If the full cleanup callback stalls, finish the private Activity; the next
        // private launch repeats a complete cleanup before it creates any WebView.
        val timeout = Runnable {
            if (!privateCleanupCompleted) {
                privateExitTimeout = null
                toastText = "Private cleanup is taking too long. It will be retried before the next private session."
                activity.finish()
            }
        }
        privateExitTimeout = timeout
        privateExitHandler.postDelayed(timeout, 8_000)

        val finishAfterCleanup: () -> Unit = {
            privateExitHandler.post {
                if (!privateCleanupCompleted) {
                    privateCleanupCompleted = true
                    privateExitTimeout?.let(privateExitHandler::removeCallbacks)
                    privateExitTimeout = null
                    activity.finish()
                }
            }
        }

        try {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
                android.widget.Toast.makeText(
                    activity,
                    "Private data cleanup is unavailable in this Android System WebView. Update WebView before using Private Mode again.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                finishAfterCleanup()
                return
            }
            WebStorageCompat.deleteBrowsingData(WebStorage.getInstance()) {
                try {
                    clearPrivateLegacyAuthenticationData()
                } catch (_: Throwable) {
                    android.widget.Toast.makeText(
                        activity,
                        "Some private authentication data could not be cleared. Update Android System WebView before another private session.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                finishAfterCleanup()
            }
        } catch (_: Throwable) {
            // Do not substitute the legacy WebStorage APIs: they do not guarantee
            // removal of installed service workers. The next startup must verify the
            // comprehensive deletion API before creating another private WebView.
            android.widget.Toast.makeText(
                activity,
                "Private data cleanup could not be verified. Private Mode will remain unavailable until WebView can clear all site data.",
                android.widget.Toast.LENGTH_LONG
            ).show()
            finishAfterCleanup()
        }
    }

    private fun clearPrivateLegacyAuthenticationData() {
        val database = android.webkit.WebViewDatabase.getInstance(activity)
        database.clearHttpAuthUsernamePassword()
        database.clearFormData()
        database.clearUsernamePassword()
        GeolocationPermissions.getInstance().clearAll()
    }

    fun createTab(url: String = "about:blank", profileId: String = activeProfileId) {
        if (!privateMode) {
            val targetProfile = profiles.firstOrNull { it.id == profileId } ?: return
            if (!canOpenIsolatedProfile(targetProfile, profileIsolationAvailable)) {
                toastText = "This Android System WebView cannot open isolated profiles. Update WebView and try again."
                return
            }
        }
        if (!tabCreationGate.accept(profileId, url, privateMode, android.os.SystemClock.elapsedRealtime())) return
        createTabInternal(
            if (privateMode) "private" else profileId,
            url,
            privateMode,
            if (privateMode) "private" else webNameFor(profileId)
        )
        screen = MilaScreen.BROWSER
        if (!privateMode) persistTabs()
    }

    private fun rememberCurrentTabForBack() {
        val currentId = activeTabId
        if (currentId.isBlank() || tabs.none { it.id == currentId }) return
        tabVisitHistory.removeAll { it == currentId }
        tabVisitHistory.add(currentId)
        while (tabVisitHistory.size > MAX_TAB_VISIT_HISTORY) tabVisitHistory.removeAt(0)
    }

    private fun removeTabFromVisitHistory(tabId: String) {
        tabVisitHistory.removeAll { it == tabId }
    }

    private fun hasPreviousTabForBack(): Boolean {
        val current = activeTab ?: return false
        val eligibleIds = tabs.asSequence().filter {
            it.id != current.id && it.profileId == current.profileId && it.isPrivate == current.isPrivate
        }.map { it.id }.toSet()
        return current.openerTabId?.let { it in eligibleIds } == true ||
            tabVisitHistory.any { it in eligibleIds }
    }

    private fun takePreviousTabForBack(current: BrowserTab): BrowserTab? {
        val eligibleIds = tabs.asSequence().filter {
            it.id != current.id && it.profileId == current.profileId && it.isPrivate == current.isPrivate
        }.map { it.id }.toSet()
        val opener = current.openerTabId
        if (opener != null && opener in eligibleIds) {
            val historyIndex = tabVisitHistory.lastIndexOf(opener)
            if (historyIndex >= 0) tabVisitHistory.removeAt(historyIndex)
            return tabs.firstOrNull { it.id == opener }
        }
        val (candidateId, remainingHistory) =
            popMostRecentEligibleTabVisit(tabVisitHistory, eligibleIds)
        if (candidateId == null) return null
        tabVisitHistory.clear()
        tabVisitHistory.addAll(remainingHistory)
        return tabs.firstOrNull { it.id == candidateId }
    }

    private fun createTabInternal(profileId: String, url: String, isPrivate: Boolean, webName: String, desktopSite: Boolean = false) {
        rememberCurrentTabForBack()

        val tab = BrowserTab(
            id = UUID.randomUUID().toString(),
            profileId = profileId,
            webProfileName = webName,
            url = url,
            title = if (url == "about:blank") "New tab" else url,
            isPrivate = isPrivate,
            desktopSite = desktopSite
        )
        tabs.add(0, tab)
        activeTabId = tab.id
        activeTabIdsByProfile[profileId] = tab.id
    }

    fun selectTab(tabId: String, recordBackHistory: Boolean = true) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (recordBackHistory && tabId != activeTabId) {
            val updatedHistory = updateTabVisitHistoryForSelection(
                tabVisitHistory, activeTabId, tabId, MAX_TAB_VISIT_HISTORY
            )
            tabVisitHistory.clear()
            tabVisitHistory.addAll(updatedHistory)
        }
        // Save the visible viewport before changing selection. Background WebViews
        // stay attached and alive; the thumbnail is a lightweight last-screen snapshot.
        if (tabId != activeTabId && showTabPreviews && !privateMode) {
            val previousTab = tabs.firstOrNull { it.id == activeTabId }
            val previousView = webViews[activeTabId]
            if (previousTab != null && previousView != null) {
                capturePreview(previousView, previousTab)
            }
        }
        // Chromium can change the address without a full navigation callback
        // (for example history.replaceState(), hash routes and SPA routing).
        // Capture the live URL/title for the toolbar, but never reload the document.
        webViews[tabId]?.let { liveView ->
            val liveUrl = liveView.url
            // A just-created WebView is initially about:blank while its saved target
            // URL waits for attachment. Do not overwrite that pending navigation.
            if (!liveUrl.isNullOrBlank() && liveUrl != "about:blank") {
                val liveTitle = liveView.title?.takeIf { it.isNotBlank() } ?: tab.title
                if (liveUrl != tab.url || liveTitle != tab.title) {
                    updateTab(tabId) {
                        it.copy(
                            url = liveUrl,
                            title = liveTitle,
                            canGoBack = liveView.canGoBack(),
                            canGoForward = liveView.canGoForward()
                        )
                    }
                }
            }
        }
        activeTabIdsByProfile[activeProfileId] = activeTabId
        activeTabId = tab.id
        activeProfileId = tab.profileId
        activeTabIdsByProfile[tab.profileId] = tab.id
        screen = MilaScreen.BROWSER
        if (sheet == MilaSheet.PROFILES) sheet = MilaSheet.NONE
        if (!privateMode) persistTabs()
    }

    fun requestCloseTab(tabId: String) {
        closeTabReturnsToProfiles = sheet == MilaSheet.PROFILES
        if (confirmCloseTabs) {
            pendingCloseTabId = tabId
            sheet = MilaSheet.CLOSE_TAB
        } else {
            closeTab(tabId)
        }
    }

    fun confirmCloseTab() {
        val id = pendingCloseTabId
        pendingCloseTabId = null
        sheet = if (closeTabReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        closeTabReturnsToProfiles = false
        if (id != null) {
            closeTab(id)
            toastText = "Tab closed"
        }
    }

    fun cancelCloseTab() {
        pendingCloseTabId = null
        sheet = if (closeTabReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        closeTabReturnsToProfiles = false
    }

    fun closeTab(tabId: String, provideFeedback: Boolean = true) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (provideFeedback) performImportantHapticFeedback()
        if (pageContextMenu?.tabId == tabId) {
            pageContextMenu = null
            if (sheet == MilaSheet.PAGE_CONTEXT_MENU) sheet = MilaSheet.NONE
        }
        val wasActive = activeTabId == tabId
        val openerId = tab.openerTabId
        removeTabFromVisitHistory(tabId)
        tabs.indices.forEach { index ->
            if (tabs[index].openerTabId == tabId) tabs[index] = tabs[index].copy(openerTabId = null)
        }
        tabCreationGate.reset()
        previewCaptureVersions[tabId] = (previewCaptureVersions[tabId] ?: 0L) + 1L
        previewCaptureJobs.remove(tabId)?.cancel()
        val previousPreview = tab.thumbnailPath?.let(::File)
        if (!privateMode && tab.url != "about:blank") {
            val historyStatePath = saveRecentlyClosedWebViewState(tabId)
            recentlyClosedTabs.add(0, tab.copy(
                thumbnailPath = null,
                loading = false,
                canGoBack = false,
                canGoForward = false,
                webViewStatePath = historyStatePath
            ))
            while (recentlyClosedTabs.size > 20) {
                deleteRecentlyClosedWebViewState(recentlyClosedTabs.removeAt(recentlyClosedTabs.lastIndex).webViewStatePath)
            }
            persistRecentlyClosedTabs()
        }
        destroyWebView(tab.id, false)
        tabs.removeAll { it.id == tabId }
        if (activeTabIdsByProfile[tab.profileId] == tabId) activeTabIdsByProfile.remove(tab.profileId)
        previousPreview?.delete()
        if (privateMode) {
            if (tabs.isEmpty()) {
                exitPrivateMode()
                return
            }
            // Keep the active selection valid when the active private tab is closed.
            if (wasActive) {
                val nextId = resolveBackTabId(tabs.toList(), tabId, tab.profileId, true, openerId, tabVisitHistory)
                    ?: tabs.first().id
                removeTabFromVisitHistory(nextId)
                val next = tabs.first { it.id == nextId }
                activeTabId = next.id
                activeProfileId = next.profileId
                activeTabIdsByProfile[next.profileId] = next.id
            }
            return
        }
        if (wasActive) {
            val nextId = resolveBackTabId(tabs.toList(), tabId, tab.profileId, false, openerId, tabVisitHistory)
                ?: tabs.firstOrNull { it.profileId == tab.profileId && !it.isPrivate }?.id
            if (nextId != null) {
                removeTabFromVisitHistory(nextId)
                selectTab(nextId, recordBackHistory = false)
            } else {
                createTabInternal(tab.profileId, "about:blank", false, webNameFor(tab.profileId))
            }
        }
        persistTabs()
        prefs.edit().putString("activeTabId", activeTabId).apply()
        if (!privateMode) {
            val profileIdForUndo = tab.profileId
            offerUndo("Tab closed", undo = {
                if (profiles.any { it.id == profileIdForUndo }) {
                    if (activeProfileId != profileIdForUndo) switchProfile(profileIdForUndo)
                    val hasSnapshot = recentlyClosedTabs.any {
                        it.id == tabId && it.profileId == profileIdForUndo
                    }
                    if (hasSnapshot) {
                        reopenRecentlyClosedTab(tabId)
                    } else if (tab.url == "about:blank" && tabs.none { it.id == tabId }) {
                        createTabInternal(profileIdForUndo, "about:blank", false, tab.webProfileName, tab.desktopSite)
                    }
                }
            })
        }
    }

    fun moveProfile(draggedId: String, targetId: String) {
        if (privateMode || draggedId == targetId) return
        val reordered = reorderProfiles(profiles.toList(), draggedId, targetId)
        if (reordered == profiles.toList()) return
        profiles.clear()
        profiles.addAll(reordered)
        persistProfiles()
    }

    fun moveTabWithinProfile(profileId: String, draggedId: String, targetId: String) {
        if (draggedId == targetId) return
        val reordered = reorderTabsWithinProfile(tabs.toList(), profileId, draggedId, targetId)
        if (reordered == tabs.toList()) return
        tabs.clear()
        tabs.addAll(reordered)
        persistTabs()
    }

    /**
     * Creates a profile-scoped foreground/background child tab for explicit
     * new-tab actions, Translate and context-menu actions. Ordinary page links
     * stay in their current WebView; target-blank windows use onCreateWindow.
     */
    private fun createRelatedTab(openerTabId: String, url: String, background: Boolean): String? {
        val opener = tabs.firstOrNull { it.id == openerTabId } ?: return null
        if (!isHttpOrHttpsUrl(url)) return null
        if (!background && activeTabId == openerTabId) rememberCurrentTabForBack()
        val newId = UUID.randomUUID().toString()
        val tab = BrowserTab(
            id = newId,
            profileId = opener.profileId,
            webProfileName = opener.webProfileName,
            url = url,
            title = fallbackPageTitle(url),
            isPrivate = privateMode,
            isPopup = background,
            desktopSite = opener.desktopSite,
            openerTabId = openerTabId
        )
        tabs.add(0, tab)
        if (!background) {
            activeTabId = newId
            activeProfileId = opener.profileId
            activeTabIdsByProfile[opener.profileId] = newId
            screen = MilaScreen.BROWSER
        }
        if (!privateMode) persistTabs()
        notifyToast(
            if (background) "Opened in background tab" else "Opened in new tab",
            actionLabel = if (background) "Switch" else "Switch back"
        ) {
            val targetId = if (background) newId else openerTabId
            if (tabs.any { it.id == targetId }) selectTab(targetId)
        }
        return newId
    }

    fun dismissPageContextMenu() {
        pageContextMenu = null
        if (sheet == MilaSheet.PAGE_CONTEXT_MENU) sheet = MilaSheet.NONE
    }

    private fun contextMenuTarget(kind: String? = null): Pair<MilaPageContextMenu, String>? {
        val data = pageContextMenu ?: return null
        if (tabs.none { it.id == data.tabId }) return null
        val url = when (kind) {
            "Link" -> data.linkUrl
            "Video" -> data.videoUrl
            "Image" -> data.imageUrl
            else -> data.linkUrl ?: data.imageUrl ?: data.videoUrl
        }?.takeIf { it.isNotBlank() } ?: return null
        return data to url
    }

    fun openContextInCurrentTab(kind: String? = null) {
        val target = contextMenuTarget(kind) ?: return
        dismissPageContextMenu()
        selectTab(target.first.tabId)
        navigate(target.second)
    }

    fun openContextInNewTab(background: Boolean = false, kind: String? = null) {
        val target = contextMenuTarget(kind) ?: return
        dismissPageContextMenu()
        createRelatedTab(target.first.tabId, target.second, background)
    }

    fun openContextInPrivate(kind: String? = null) {
        val target = contextMenuTarget(kind) ?: return
        dismissPageContextMenu()
        try {
            activity.startActivity(
                Intent(activity, PrivateBrowserActivity::class.java)
                    .putExtra("start_url", target.second)
            )
        } catch (_: Throwable) {
            toastText = "Private tab couldn't be opened"
        }
    }

    fun copyContextTextOrLink(copyText: Boolean = false, kind: String? = null) {
        val target = contextMenuTarget(kind) ?: return
        val text = if (copyText) {
            target.first.selectedText?.takeIf { it.isNotBlank() }
                ?: target.first.linkLabel?.takeIf { it.isNotBlank() }
                ?: target.second
        } else target.second
        runCatching {
            val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(if (copyText) "Page text" else "Link", text))
            toastText = if (copyText) "Text copied" else "Link copied"
        }.onFailure { toastText = "Couldn't copy this item" }
        dismissPageContextMenu()
    }

    fun shareContextLink(kind: String? = null) {
        val target = contextMenuTarget(kind) ?: return
        dismissPageContextMenu()
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, target.second)
[showing lines 1-1910; pass offset to read more]