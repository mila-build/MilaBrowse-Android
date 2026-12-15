package com.milagro.browser

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.ValueCallback
import android.webkit.PermissionRequest
import android.webkit.GeolocationPermissions
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.content.FileProvider
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BrowserController(
    val activity: ComponentActivity,
    val privateMode: Boolean = false,
    private val privateScriptsJson: String? = null,
    private val openFilePicker: (Intent) -> Unit = {}
) {
    private val prefs = activity.getSharedPreferences("mila_browser_v1", Context.MODE_PRIVATE)
    private val webViewProviderVersionName = WebView.getCurrentWebViewPackage()?.versionName
    internal val webViewImeInsetsMode: WebViewImeInsetsMode =
        resolveWebViewImeInsetsMode(webViewProviderVersionName)
    // Regular profiles share Android DownloadManager. Private Mode never enqueues
    // into this system queue; it has an in-memory session queue and private cache.
    private val downloadManager: DownloadManager by lazy {
        activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    }
    private val webViews = LinkedHashMap<String, WebView>()
    private val tabNavigationStateStore = TabNavigationStateStore(
        File(activity.filesDir, "tab-navigation-state")
    )
    private val restoredNavigationStateTabIds = mutableSetOf<String>()
    // Remember the selected tab independently for every profile so switching away
    // and back restores the same live WebView instead of choosing or reloading a tab.
    private val activeTabIdsByProfile = mutableMapOf<String, String>()
    private var boundWebViewHost: android.widget.FrameLayout? = null
    private var lastBoundSelectedTabId = ""
    private var lastBoundTabSignature: List<Pair<String, Int>> = emptyList()
    // One latest pending initial/navigation load per tab. Older attach callbacks
    // must not replay stale URLs or duplicate the same first navigation.
    private val pendingWebViewLoads = mutableMapOf<String, Pair<WebView, String>>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // Serialize tab-preview persistence per tab. A newer visual-state callback replaces
    // the older pending capture instead of leaving orphaned files behind.
    private val previewCaptureJobs = mutableMapOf<String, Job>()
    private val previewCaptureVersions = mutableMapOf<String, Long>()
    private var activityResumed = true
    private var activityHasWindowFocus = false
    // Private downloads never enter Android DownloadManager or the normal profile queue.
    // They exist only in this :private process and in its app-private cache directory.
    private val privateDownloadFiles = mutableMapOf<Long, File>()
    private val privateDownloadMimeTypes = mutableMapOf<Long, String>()
    private val privateDownloadJobs = mutableMapOf<Long, Job>()
    private val privateDownloadConnections = ConcurrentHashMap<Long, HttpURLConnection>()
    private var nextPrivateDownloadId = -1L

    val profiles = mutableStateListOf<BrowserProfile>()
    val tabs = mutableStateListOf<BrowserTab>()

    /**
     * Compose-observable signal for WebView history, which lives outside the
     * snapshot system. A restored tab can have identical persisted metadata,
     * so updateTab() may correctly skip a write even though canGoBack changed.
     */
    var navigationStateRevision by mutableIntStateOf(0)
        private set

    private fun publishNavigationStateChange() {
        navigationStateRevision++
    }
    val bookmarks = mutableStateListOf<MilaBookmark>()
    val history = mutableStateListOf<MilaHistoryItem>()
    val scripts = mutableStateListOf<MilaUserScript>()
    val downloads = mutableStateListOf<MilaDownload>()

    var activeTabId by mutableStateOf("")
        private set
    var activeProfileId by mutableStateOf("personal")
        private set
    var screen by mutableStateOf(MilaScreen.BROWSER)
    private var customizationsReturnScreen = MilaScreen.BROWSER
    var sheet by mutableStateOf(MilaSheet.NONE)
    var settingChoiceTitle by mutableStateOf("")
    var settingChoiceCurrent by mutableStateOf("")
    val settingChoiceOptions = mutableStateListOf<String>()
    private var settingChoiceCallback: ((String) -> Unit)? = null
    var searchEngine by mutableStateOf("Google")
    var darkMode by mutableStateOf(false)
    var dynamicPalette by mutableStateOf(false)
    var showTabPreviews by mutableStateOf(true)
    var confirmCloseTabs by mutableStateOf(true)
    var accentStrength by mutableStateOf("Strong")
        private set
    var paletteIndex by mutableStateOf(0)
    var toolbarDensity by mutableStateOf("Compact")
        private set
    var toolbarHeightDp by mutableStateOf(64)
        private set
    var toolbarCornerRadiusDp by mutableStateOf(36)
        private set
    var tabPreviewHeightDp by mutableStateOf(DEFAULT_TAB_PREVIEW_HEIGHT_DP)
        private set
    var tabPreviewWidthDp by mutableStateOf(DEFAULT_TAB_PREVIEW_WIDTH_DP)
        private set
    var toolbarGradientIndex by mutableStateOf(-1)
        private set
    var showToolbarHomeButton by mutableStateOf(true)
        private set
    var showToolbarSearchEngineControl by mutableStateOf(true)
        private set
    var showToolbarTabCounter by mutableStateOf(true)
        private set
    var showToolbarMoreTools by mutableStateOf(true)
        private set
    private var legacyVisualSettingsProfileId = "personal"
    var websiteJavaScriptEnabled by mutableStateOf(true)
    var safeBrowsingEnabled by mutableStateOf(true)
    var thirdPartyCookiesEnabled by mutableStateOf(true)
    var popupsEnabled by mutableStateOf(true)
    var imagesEnabled by mutableStateOf(true)
    var pageTextSize by mutableStateOf(100)
    var toastText by mutableStateOf("")
        private set
    var profileIsolationAvailable by mutableStateOf(true)
        private set
    var findText by mutableStateOf("")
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
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var fileChooserTabId: String? = null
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

    val activePaletteIndex: Int
        get() = if (privateMode) paletteIndex.coerceIn(0, milaPalettes.lastIndex)
        else activeProfile?.let { paletteIndexForAccent(it.accent, paletteIndex) }
            ?: paletteIndex.coerceIn(0, milaPalettes.lastIndex)

    val currentWebView: WebView?
        get() = activeTab?.let { webViews[it.id] }

    /**
     * Legacy WebView providers do not shrink their visual viewport for the IME.
     * Feed the measured keyboard overlap into a focus-only scroll assist. The
     * WebView's Android bounds and CSS layout viewport remain unchanged.
     */
    internal fun updateLegacyImeOcclusion(imeOcclusionPx: Int) {
        if (webViewImeInsetsMode != WebViewImeInsetsMode.LEGACY_IME_FOCUS_SCROLL) return
        val view = currentWebView ?: return
        val script = WebViewImeFocusScroll.scriptFor(imeOcclusionPx)
        view.evaluateJavascript(script, null)
    }

    /** True only while the browser has an app-owned Back destination. */
    val shouldInterceptBack: Boolean
        get() = resolveBrowserBackAction(
            sheet = sheet,
            screen = screen,
            scriptEditorOpen = isScriptEditorOpen,
            privateMode = privateMode,
            pageCanGoBack = currentWebView?.canGoBack() == true
        ) != BrowserBackAction.SYSTEM_BACK

    private val navigationController by lazy {
        BrowserNavigationController { tabId, sourceView, snapshot ->
            if (webViews[tabId] !== sourceView || tabs.none { it.id == tabId }) {
                return@BrowserNavigationController
            }
            // WebView.BackForwardList is not Compose state. Publish even when
            // the BrowserTab data is unchanged so Back/Forward controls and the
            // Activity dispatcher observe history transitions after restoration.
            publishNavigationStateChange()
            updateTab(tabId) { tab ->
                tab.copy(
                    url = snapshot.url?.takeIf { it.isNotBlank() } ?: tab.url,
                    title = snapshot.title?.takeIf { it.isNotBlank() } ?: tab.title,
                    canGoBack = snapshot.canGoBack,
                    canGoForward = snapshot.canGoForward
                )
            }
        }
    }

    init {
        profileIsolationAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.d(
                "MilaBrowseIme",
                "WEBVIEW_IME_POLICY provider=${webViewProviderVersionName ?: "unknown"} mode=$webViewImeInsetsMode"
            )
        }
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
            // Private BrowserActivity has a session-only WebView set. It must
            // never sweep the persistent navigation snapshots owned by the
            // regular BrowserActivity when its own controller is constructed.
            if (!privateMode) {
                tabNavigationStateStore.deleteExcept(
                    tabs.filterNot { it.isPrivate }.map { it.id }.toSet()
                )
            }
            cleanupOrphanedTabPreviews()
            loadCollections()
            if (profiles.none { it.id == "personal" || it.isDefault }) {
                profiles.add(0, BrowserProfile("personal", "Personal", 0xFF4285F4.toInt(), "mila_profile_personal", true))
            }
            if (profileIsolationAvailable) {
                if (profiles.none { it.id == activeProfileId }) activeProfileId = profiles.first().id
                val restoredTab = tabs.firstOrNull {
                    it.id == activeTabId && it.profileId == activeProfileId && !it.isPrivate
                } ?: tabs.firstOrNull { it.profileId == activeProfileId && !it.isPrivate }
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
        loadProfileBrowsingPreferences(activeProfileId)
        loadProfileVisualSettings(activeProfileId)
    }

    fun onActivityResumed() {
        activityResumed = true
    }

    private fun saveAllTabNavigationStates() {
        if (privateMode) return
        webViews.toList().forEach { (tabId, view) ->
            saveTabNavigationState(tabId, view)
        }
    }

    private fun saveTabNavigationState(tabId: String, view: WebView) {
        if (privateMode || tabs.none { it.id == tabId && !it.isPrivate }) return
        val state = android.os.Bundle()
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAVE_STATE)) {
                WebViewCompat.saveState(
                    view,
                    state,
                    TabNavigationStateStore.DEFAULT_MAX_BYTES,
                    true
                )
            } else {
                if (view.saveState(state) == null) {
                    tabNavigationStateStore.delete(tabId)
                    return
                }
            }
            val saved = tabNavigationStateStore.save(tabId, state)
            val history = runCatching { view.copyBackForwardList() }.getOrNull()
            logNavigationState(
                "SAVE_STATE tab=$tabId saved=$saved entries=${history?.size ?: -1} " +
                    "current=${history?.currentIndex ?: -1} back=${view.canGoBack()} " +
                    "forward=${view.canGoForward()}"
            )
            if (!saved) {
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.w("MilaBrowseNavigation", "State not persisted for tab=$tabId; URL restore remains available.")
                }
            }
        } catch (error: Throwable) {
            tabNavigationStateStore.delete(tabId)
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.w("MilaBrowseNavigation", "State save failed for tab=$tabId; URL restore remains available.", error)
            }
        }
    }

    private fun restoreTabNavigationState(tabId: String, view: WebView): Boolean {
        if (privateMode) return false
        val state = tabNavigationStateStore.load(tabId) ?: run {
            logNavigationState("RESTORE_STATE tab=$tabId restored=false reason=no_saved_state")
            return false
        }
        return try {
            val restoredList = view.restoreState(state)
            val restored = restoredList != null && restoredList.currentItem != null
            if (!restored) {
                tabNavigationStateStore.delete(tabId)
            } else {
                restoredNavigationStateTabIds.add(tabId)
            }
            val history = restoredList ?: view.copyBackForwardList()
            logNavigationState(
                "RESTORE_STATE tab=$tabId restored=$restored entries=${history.size} " +
                    "current=${history.currentIndex} back=${view.canGoBack()} forward=${view.canGoForward()}"
            )
            restored
        } catch (error: Throwable) {
            tabNavigationStateStore.delete(tabId)
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.w("MilaBrowseNavigation", "State restore failed for tab=$tabId; URL restore remains available.", error)
            }
            false
        }
    }

    private fun logNavigationState(message: String) {
        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.d("MilaBrowseNavigation", message)
        }
    }

    fun onActivityPaused() {
        activityResumed = false
        // Pause can be temporary (dialogs, permission prompts or multi-window).
        // Keep it lightweight; persist WebView history once the Activity stops.
        cancelPendingPreviewCaptures()
        logPreviewLifecycle("ACTIVITY_PAUSED")
    }

    fun onActivityStopped() {
        // onStop runs after the Activity is no longer visible. Keep the bounded
        // per-tab WebView state out of Activity savedInstanceState/Binder.
        saveAllTabNavigationStates()
        logPreviewLifecycle("ACTIVITY_STOPPED")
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

    fun bookmarksForCurrentProfile(): List<MilaBookmark> =
        if (privateMode) emptyList() else bookmarksForProfile(bookmarks, activeProfileId)

    fun historyForCurrentProfile(): List<MilaHistoryItem> =
        if (privateMode) emptyList() else historyForProfile(history, activeProfileId)

    /** One app-wide Downloads queue. Private entries are kept in-memory only. */
    fun downloadsForApp(): List<MilaDownload> =
        if (privateMode) downloads.toList() else appWideDownloads(downloads)

    fun navigateToScreen(target: MilaScreen) {
        if (target == MilaScreen.CUSTOMIZATIONS) {
            customizationsReturnScreen = screen
        }
        screen = target
        if (target == MilaScreen.DOWNLOADS && !privateMode) refreshDownloadsFromSystem()
    }

    fun returnFromCustomizations() {
        screen = customizationsReturnScreen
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

    private val lastUserNewTabActionAtMsByProfile = mutableMapOf<String, Long>()

    fun createTabFromUserAction(profileId: String = activeProfileId) {
        val now = android.os.SystemClock.uptimeMillis()
        if (!shouldAcceptNewTabAction(lastUserNewTabActionAtMsByProfile, profileId, now)) return
        lastUserNewTabActionAtMsByProfile[profileId] = now
        createTab(profileId = profileId)
    }

    fun createTab(url: String = "about:blank", profileId: String = activeProfileId) {
        if (!privateMode) {
            val targetProfile = profiles.firstOrNull { it.id == profileId } ?: return
            if (!canOpenIsolatedProfile(targetProfile, profileIsolationAvailable)) {
                toastText = "This Android System WebView cannot open isolated profiles. Update WebView and try again."
                return
            }
        }
        val selectedProfileId = if (privateMode) "private" else profileId
        if (!privateMode && activeProfileId != selectedProfileId) {
            activeProfileId = selectedProfileId
            loadProfileBrowsingPreferences(selectedProfileId)
            loadProfileVisualSettings(selectedProfileId)
        }
        createTabInternal(
            selectedProfileId,
            url,
            privateMode,
            if (privateMode) "private" else webNameFor(profileId)
        )
        screen = MilaScreen.BROWSER
        if (!privateMode) persistTabs()
    }

    private fun createTabInternal(profileId: String, url: String, isPrivate: Boolean, webName: String) {
        // Creating a second tab makes the current WebView a background renderer.
        // Save its live history first so OS renderer reclamation is recoverable.
        if (activeTabId.isNotBlank()) snapshotTabBeforeLeaving(activeTabId)
        val tab = BrowserTab(
            id = UUID.randomUUID().toString(),
            profileId = profileId,
            webProfileName = webName,
            url = url,
            title = if (url == "about:blank") "New tab" else url,
            isPrivate = isPrivate
        )
        tabs.add(0, tab)
        activeTabId = tab.id
        activeTabIdsByProfile[profileId] = tab.id
    }

    /**
     * Flush the outgoing tab's current history before it becomes a background tab.
     * This gives the browser a recoverable navigation snapshot if Android later
     * reclaims that tab's Chromium renderer while the tab is invisible.
     */
    private fun snapshotTabBeforeLeaving(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        val view = webViews[tabId] ?: return
        val liveUrl = view.url?.takeIf { it.isNotBlank() }
        val liveTitle = view.title?.takeIf { it.isNotBlank() }
        if (liveUrl != null || liveTitle != null) {
            updateTab(tabId) {
                it.copy(
                    url = liveUrl ?: it.url,
                    title = liveTitle ?: it.title,
                    canGoBack = view.canGoBack(),
                    canGoForward = view.canGoForward()
                )
            }
        }
        saveTabNavigationState(tabId, view)
    }

    fun selectTab(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (activeTabId.isNotBlank() && activeTabId != tabId) {
            snapshotTabBeforeLeaving(activeTabId)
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
        // A tab selection may cross profiles. Apply that profile's appearance
        // before the screen recomposes so no frame displays the previous accent,
        // toolbar dimensions or tab-preview sizing.
        loadProfileBrowsingPreferences(tab.profileId)
        if (!privateMode) loadProfileVisualSettings(tab.profileId)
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
        if (id != null) closeTab(id)
    }

    fun cancelCloseTab() {
        pendingCloseTabId = null
        sheet = if (closeTabReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        closeTabReturnsToProfiles = false
    }

    fun closeTab(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        previewCaptureVersions[tabId] = (previewCaptureVersions[tabId] ?: 0L) + 1L
        previewCaptureJobs.remove(tabId)?.cancel()
        val previousPreview = tab.thumbnailPath?.let(::File)
        tabNavigationStateStore.delete(tab.id)
        restoredNavigationStateTabIds.remove(tab.id)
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
            if (activeTabId == tabId) {
                val next = tabs.first()
                activeTabId = next.id
                activeTabIdsByProfile[next.profileId] = next.id
            }
            return
        }
        if (tabs.isEmpty()) createTabInternal(activeProfileId, "about:blank", false, webNameFor(activeProfileId))
        if (activeTabId == tabId) {
            val next = tabs.firstOrNull { it.profileId == activeProfileId } ?: tabs.first()
            activeTabId = next.id
            activeProfileId = next.profileId
            activeTabIdsByProfile[next.profileId] = next.id
            loadProfileBrowsingPreferences(next.profileId)
            if (!privateMode) loadProfileVisualSettings(next.profileId)
        }
        persistTabs()
        prefs.edit().putString("activeTabId", activeTabId).apply()
    }

    fun switchProfile(profileId: String) {
        if (privateMode) return
        val targetProfile = profiles.firstOrNull { it.id == profileId } ?: return
        if (!canOpenIsolatedProfile(targetProfile, profileIsolationAvailable)) {
            toastText = "This Android System WebView cannot open isolated profiles. Update WebView and try again."
            return
        }
        if (activeTabId.isNotBlank()) snapshotTabBeforeLeaving(activeTabId)
        if (activeTabId.isNotBlank() && tabs.any { it.id == activeTabId && it.profileId == activeProfileId }) {
            activeTabIdsByProfile[activeProfileId] = activeTabId
        }
        activeProfileId = profileId
        loadProfileBrowsingPreferences(profileId)
        loadProfileVisualSettings(profileId)
        val rememberedId = activeTabIdsByProfile[profileId]
        val existing = tabs.firstOrNull { it.id == rememberedId && it.profileId == profileId }
            ?: tabs.firstOrNull { it.profileId == profileId }
        if (existing != null) {
            activeTabId = existing.id
            activeTabIdsByProfile[profileId] = existing.id
        } else {
            createTabInternal(profileId, "about:blank", false, webNameFor(profileId))
        }
        // The profile sheet stays open. The selected WebView changes in-place; its
        // document, form state, scroll position and renderer are not recreated.
        persistTabs()
        prefs.edit().putString("activeProfileId", profileId).putString("activeTabId", activeTabId).apply()
    }

    fun createProfile(name: String, accent: Int): Boolean {
        if (privateMode) return false
        if (!canCreateProfile(profiles.size)) {
            toastText = "Mila Browse supports 50 profiles total: Personal + 49 additional profiles"
            return false
        }
        if (!profileIsolationAvailable || !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            profileIsolationAvailable = false
            toastText = "Update Android System WebView to enable isolated profiles"
            return false
        }
        val id = UUID.randomUUID().toString()
        profiles.add(BrowserProfile(id, name.ifBlank { "Profile " + (profiles.size) }, accent, "mila_profile_" + id))
        persistProfiles()
        switchProfile(id)
        return true
    }

    fun openSettingChoice(
        title: String,
        current: String,
        options: List<String>,
        onSelect: (String) -> Unit
    ) {
        settingChoiceTitle = title
        settingChoiceCurrent = current
        settingChoiceOptions.clear()
        settingChoiceOptions.addAll(options)
        settingChoiceCallback = onSelect
        sheet = MilaSheet.SETTING_CHOICE
    }

    fun selectSettingChoice(value: String) {
        if (value in settingChoiceOptions) settingChoiceCallback?.invoke(value)
        settingChoiceCallback = null
        settingChoiceOptions.clear()
        settingChoiceCurrent = value
        sheet = MilaSheet.NONE
    }

    fun dismissSettingChoice() {
        settingChoiceCallback = null
        settingChoiceOptions.clear()
        sheet = MilaSheet.NONE
    }

    fun openProfileEditor(profile: BrowserProfile? = null) {
        if (privateMode || !profileIsolationAvailable) return
        if (profile == null && !canCreateProfile(profiles.size)) {
            toastText = "Mila Browse supports 50 profiles total: Personal + 49 additional profiles"
            return
        }
        profileEditorReturnsToProfiles = sheet == MilaSheet.PROFILES
        profileEditorId = profile?.id
        profileDraftName = profile?.name.orEmpty()
        profileDraftAccent = if (profile == null) activePaletteIndex else {
            paletteIndexForAccent(profile.accent, activePaletteIndex)
        }
        sheet = MilaSheet.PROFILE_EDITOR
    }

    fun saveProfileDraft() {
        val color = milaPalettes[profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
        val id = profileEditorId
        if (id == null) {
            // Keep the editor open if the final slot was consumed elsewhere or
            // provider capability changed while the editor was visible.
            if (!createProfile(profileDraftName, color)) return
        } else {
            updateProfile(id, profileDraftName, color)
        }
        profileEditorId = null
        sheet = if (profileEditorReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        profileEditorReturnsToProfiles = false
    }

    fun cancelProfileEditor() {
        profileEditorId = null
        sheet = if (profileEditorReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        profileEditorReturnsToProfiles = false
    }

    fun updateProfile(id: String, name: String, accent: Int) {
        val index = profiles.indexOfFirst { it.id == id }
        if (index < 0) return
        profiles[index] = profiles[index].copy(name = name.ifBlank { profiles[index].name }, accent = accent)
        persistProfiles()
    }

    fun deleteProfile(id: String) {
        if (privateMode) return
        val profile = profiles.firstOrNull { it.id == id } ?: return
        if (!canDeleteProfile(profile, profiles.size)) return
        tabs.filter { it.profileId == id }.forEach { tab ->
            previewCaptureVersions[tab.id] = (previewCaptureVersions[tab.id] ?: 0L) + 1L
            previewCaptureJobs.remove(tab.id)?.cancel()
            val preview = tab.thumbnailPath?.let(::File)
            tabNavigationStateStore.delete(tab.id)
            restoredNavigationStateTabIds.remove(tab.id)
            destroyWebView(tab.id, false)
            preview?.delete()
        }
        tabs.removeAll { it.profileId == id }
        activeTabIdsByProfile.remove(id)
        bookmarks.removeAll { it.profileId == id }
        history.removeAll { it.profileId == id }
        scripts.removeAll { it.profileId == id }
        profiles.removeAll { it.id == id }
        persistBookmarks()
        persistHistory()
        persistScripts()
        if (profileIsolationAvailable && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            try {
                ProfileStore.getInstance().deleteProfile(profile.webProfileName)
            } catch (_: Throwable) {
                // AndroidX WebKit refuses deletion while a Profile object is still loaded.
                queueProfileStoreDeletion(profile.webProfileName)
            }
        } else {
            // Preserve the deletion request until an installed WebView supports the
            // ProfileStore API. The data is not reused by Personal in the meantime.
            queueProfileStoreDeletion(profile.webProfileName)
        }
        prefs.edit()
            .remove("tabPreviewHeightDp:$id")
            .remove("tabPreviewWidthDp:$id")
            .remove("toolbarGradientIndex:$id")
            .remove("toolbarDensity:$id")
            .remove("toolbarHeightDp:$id")
            .remove("toolbarCornerRadiusDp:$id")
            .remove("accentStrength:$id")
            .remove(profileScopedPreferenceKey("toolbarHomeButtonVisible", id))
            .remove(profileScopedPreferenceKey("toolbarSearchEngineControlVisible", id))
            .remove(profileScopedPreferenceKey("toolbarTabCounterVisible", id))
            .remove(profileScopedPreferenceKey("toolbarMoreToolsVisible", id))
            .remove(profileScopedPreferenceKey("searchEngine", id))
            .remove(profileScopedPreferenceKey("websiteJavaScriptEnabled", id))
            .remove(profileScopedPreferenceKey("thirdPartyCookiesEnabled", id))
            .remove(profileScopedPreferenceKey("popupsEnabled", id))
            .remove(profileScopedPreferenceKey("imagesEnabled", id))
            .remove(profileScopedPreferenceKey("pageTextSize", id))
            .apply()
        if (activeProfileId == id) {
            activeProfileId = if (profileIsolationAvailable) {
                profiles.first().id
            } else {
                profiles.firstOrNull { it.id == "personal" || it.isDefault }?.id ?: profiles.first().id
            }
        }
        if (tabs.none { it.profileId == activeProfileId }) {
            createTabInternal(activeProfileId, "about:blank", false, webNameFor(activeProfileId))
        }
        activeTabId = tabs.first { it.profileId == activeProfileId }.id
        activeTabIdsByProfile[activeProfileId] = activeTabId
        loadProfileBrowsingPreferences(activeProfileId)
        loadProfileVisualSettings(activeProfileId)
        persistProfiles()
        persistTabs()
    }

    fun openIntentUrl(input: String) {
        val value = input.trim()
        if (value.isBlank()) return
        val current = activeTab
        if (current == null || current.url == "about:blank") {
            navigate(value)
        } else {
            createTab("about:blank", if (privateMode) "private" else activeProfileId)
            navigate(value)
        }
    }

    fun navigate(input: String) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val target = normalizeAddress(trimmed)
        val tab = activeTab ?: run {
            createTab()
            activeTab ?: return
        }
        updateTab(tab.id) {
            it.copy(
                url = target,
                title = if (target == "about:blank") "New tab" else target,
                loading = target != "about:blank",
                progress = 0,
                errorMessage = null
            )
        }
        screen = MilaScreen.BROWSER
        // Do not construct a WebView from the keyboard callback. If this tab already
        // owns a WebView, schedule the load against its attached UI surface. Otherwise
        // BrowserScreen's AndroidView factory will create it and onWebViewAttached()
        // will dispatch the URL stored on the tab.
        webViews[tab.id]?.let { view -> loadUrlWhenAttached(tab.id, view, target) }
    }

    fun goHome() {
        val tab = activeTab
        if (tab == null) {
            createTab("about:blank")
            return
        }
        if (tab.url != "about:blank") navigate("about:blank")
        else screen = MilaScreen.BROWSER
    }

    fun reload() {
        val tab = activeTab ?: return
        val view = webViews[tab.id]
        if (view != null) {
            view.reload()
        } else {
            updateTab(tab.id) {
                it.copy(
                    loading = true,
                    progress = 0,
                    errorMessage = null,
                    webViewGeneration = it.webViewGeneration + 1
                )
            }
            // The stable FrameLayout host observes the new generation and creates a
            // replacement renderer without replacing the host or any other live tab.
            screen = MilaScreen.BROWSER
        }
    }

    fun goBack(): Boolean {
        val tabId = activeTab?.id ?: return false
        val view = webViews[tabId] ?: return false
        return navigationController.goBack(tabId, view)
    }

    fun goForward(): Boolean {
        val tabId = activeTab?.id ?: return false
        val view = webViews[tabId] ?: return false
        return navigationController.goForward(tabId, view)
    }

    fun handleBack(): Boolean {
        return when (
            resolveBrowserBackAction(
                sheet = sheet,
                screen = screen,
                scriptEditorOpen = isScriptEditorOpen,
                privateMode = privateMode,
                pageCanGoBack = currentWebView?.canGoBack() == true
            )
        ) {
            BrowserBackAction.DENY_SITE_PERMISSION -> {
                denySitePermission()
                true
            }
            BrowserBackAction.CANCEL_CLOSE_TAB -> {
                cancelCloseTab()
                true
            }
            BrowserBackAction.RETURN_TO_PROFILES -> {
                sheet = MilaSheet.PROFILES
                true
            }
            BrowserBackAction.CANCEL_PROFILE_EDITOR -> {
                cancelProfileEditor()
                true
            }
            BrowserBackAction.DISMISS_SETTING_CHOICE -> {
                dismissSettingChoice()
                true
            }
            BrowserBackAction.DISMISS_SHEET -> {
                sheet = MilaSheet.NONE
                true
            }
            BrowserBackAction.CLOSE_SCRIPT_EDITOR -> {
                isScriptEditorOpen = false
                scriptEditorId = null
                true
            }
            BrowserBackAction.RETURN_TO_BROWSER -> {
                screen = if (screen == MilaScreen.CUSTOMIZATIONS) {
                    customizationsReturnScreen
                } else {
                    MilaScreen.BROWSER
                }
                true
            }
            BrowserBackAction.NAVIGATE_WEB_BACK -> goBack()
            BrowserBackAction.EXIT_PRIVATE_MODE -> {
                exitPrivateMode()
                true
            }
            BrowserBackAction.SYSTEM_BACK -> false
        }
    }

    /**
     * Called by BrowserScreen after AndroidView creates this tab's WebView.
     * WebView construction is deliberately separate from the search/keyboard
     * callback; the initial URL is delivered only once the view is attached.
     */
    fun onWebViewAttached(tabId: String, view: WebView) {
        val loadCurrentTab = {
            if (webViews[tabId] === view) {
                val currentTab = tabs.firstOrNull { it.id == tabId }
                if (restoredNavigationStateTabIds.remove(tabId)) {
                    // A successful restore already owns its complete history stack.
                    // Do not issue loadUrl() here: that would replace the restored
                    // navigation list and discard Back/Forward entries.
                    val restoredUrl = view.url?.takeIf { it.isNotBlank() }
                    if (!restoredUrl.isNullOrBlank() && currentTab != null) {
                        val restoredTitle = view.title?.takeIf { it.isNotBlank() } ?: currentTab.title
                        publishNavigationStateChange()
                        updateTab(tabId) {
                            it.copy(
                                url = restoredUrl,
                                title = restoredTitle,
                                canGoBack = view.canGoBack(),
                                canGoForward = view.canGoForward(),
                                loading = false,
                                progress = 100
                            )
                        }
                        navigationController.refresh(tabId, view)
                    }
                } else {
                    val target = currentTab?.url?.takeUnless { it == "about:blank" }
                    if (!target.isNullOrBlank() && view.url != target) {
                        loadUrlWhenAttached(tabId, view, target)
                    }
                }
            }
        }
        runWhenWebViewAttached(view, loadCurrentTab)
    }

    private fun loadUrlWhenAttached(tabId: String, view: WebView, url: String) {
        val requested = pendingWebViewLoads[tabId]
        if (requested?.first === view && requested.second == url) return

        val pending = view to url
        pendingWebViewLoads[tabId] = pending
        runWhenWebViewAttached(view) {
            // A newer navigation may have replaced this pending request while the
            // WebView was detached. Only the most recent URL is allowed to load.
            val latest = pendingWebViewLoads[tabId]
            if (latest?.first !== view || latest.second != url) return@runWhenWebViewAttached
            if (webViews[tabId] !== view || tabs.none { it.id == tabId }) {
                pendingWebViewLoads.remove(tabId)
                return@runWhenWebViewAttached
            }

            pendingWebViewLoads.remove(tabId)
            try {
                view.loadUrl(url)
            } catch (error: Throwable) {
                updateTab(tabId) {
                    it.copy(
                        loading = false,
                        progress = 0,
                        errorMessage = error.message ?: "This page could not be loaded"
                    )
                }
                toastText = error.message ?: "This page could not be loaded"
            }
        }
    }

    private fun runWhenWebViewAttached(view: WebView, action: () -> Unit) {
        if (view.isAttachedToWindow) {
            view.post { action() }
            return
        }
        val listener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(attached: View) {
                attached.removeOnAttachStateChangeListener(this)
                attached.post { action() }
            }

            override fun onViewDetachedFromWindow(detached: View) = Unit
        }
        view.addOnAttachStateChangeListener(listener)
        // Handle the narrow race where attachment occurred while the listener was added.
        if (view.isAttachedToWindow) {
            view.removeOnAttachStateChangeListener(listener)
            view.post { action() }
        }
    }

    /**
     * Keep previously opened WebViews attached during normal tab switching so live
     * DOM/form state can survive while Chromium retains the renderer. Inactive views
     * are INVISIBLE and waive renderer priority; navigation history is snapshotted
     * before handoff so an OS-reclaimed renderer can be restored when selected.
     */
    fun bindWebViewHost(
        host: android.widget.FrameLayout,
        selectedTabId: String,
        openTabs: List<BrowserTab>
    ) {
        val eligibleTabs = openTabs.filter { it.isPrivate == privateMode }
        val tabSignature = eligibleTabs.map { it.id to it.webViewGeneration }
        if (
            boundWebViewHost === host &&
            lastBoundSelectedTabId == selectedTabId &&
            lastBoundTabSignature == tabSignature
        ) return

        boundWebViewHost = host
        lastBoundSelectedTabId = selectedTabId
        lastBoundTabSignature = tabSignature

        eligibleTabs.forEach { tab ->
            val existing = webViews[tab.id]
            val selected = tab.id == selectedTabId

            // Cold restore is deliberately lazy: create only the selected tab's
            // WebView. Other persisted tabs keep their light BrowserTab metadata
            // and saved previews until first selection. Once a WebView exists,
            // retain it while inactive so normal tab switching preserves DOM,
            // scroll position, form contents and page JavaScript state.
            if (!shouldCreateWebViewForTab(hasExistingView = existing != null, isSelected = selected)) {
                return@forEach
            }

            val isNewWebView = existing == null
            val view = try {
                existing ?: obtainWebView(tab.id)
            } catch (error: Throwable) {
                updateTab(tab.id) {
                    it.copy(
                        loading = false,
                        progress = 0,
                        errorMessage = error.message ?: "This tab's isolated storage could not be opened"
                    )
                }
                return@forEach
            }
            if (view.parent !== host) {
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                host.addView(
                    view,
                    android.widget.FrameLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
            // Invisible (rather than merely alpha=0) lets Android treat inactive
            // WebViews as background renderers. The view stays attached so its DOM
            // remains live while the renderer is available.
            view.visibility = if (selected) View.VISIBLE else View.INVISIBLE
            view.alpha = 1f
            view.isFocusable = selected
            view.isFocusableInTouchMode = selected
            view.isClickable = selected
            view.importantForAccessibility = if (selected) {
                View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
            } else {
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            }
            if (selected) {
                view.bringToFront()
                view.requestLayout()
            } else {
                view.clearFocus()
            }
            // Only a newly constructed WebView needs its persisted URL delivered.
            // Existing views may have a newer URL from history.replaceState(), fragments,
            // client-side routing or redirects; reloading them here destroys live page state.
            if (isNewWebView) onWebViewAttached(tab.id, view)
        }
    }

    private fun isCurrentWebView(tabId: String, view: WebView): Boolean =
        webViews[tabId] === view && tabs.any { it.id == tabId }

    fun obtainWebView(tabId: String): WebView {
        webViews[tabId]?.let { return it }
        val tab = tabs.firstOrNull { it.id == tabId } ?: error("Tab no longer exists")
        val browserPreferences = profileBrowsingPreferencesFor(tab.profileId)
        var view = WebView(activity)
        if (privateMode && !privateCacheClearedForSession) {
            // The private process has its own data directory. Clear any cached
            // resources from a prior session before the first page can navigate.
            try {
                view.clearCache(true)
                privateCacheClearedForSession = true
            } catch (error: Throwable) {
                view.destroy()
                throw IllegalStateException("Private browsing could not clear its previous cache", error)
            }
        }
        if (!privateMode) {
            val supportsProfiles = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
            profileIsolationAvailable = supportsProfiles
            if (supportsProfiles) {
                try {
                    // Profile selection must be the first WebView operation.
                    WebViewCompat.setProfile(view, tab.webProfileName)
                } catch (error: Throwable) {
                    profileIsolationAvailable = false
                    view.destroy()
                    val isDefaultProfile = tab.profileId == "personal" ||
                        profiles.any { it.id == tab.profileId && it.isDefault }
                    if (!isDefaultProfile) {
                        throw IllegalStateException("The selected profile's isolated WebView store could not be opened", error)
                    }
                    // A failed named-profile selection must never reuse the destroyed view.
                    view = WebView(activity)
                }
            } else if (tab.profileId != "personal" &&
                profiles.none { it.id == tab.profileId && it.isDefault }
            ) {
                view.destroy()
                throw IllegalStateException("This Android System WebView does not support isolated profiles")
            }
        }
        // Chromium's WebView compositor can otherwise paint over sibling
        // Compose content in the same window while its surface is attached.
        // Give the WebView an explicit bounds outline so its surface stays clipped
        // to the measured AndroidView area and the Mila address toolbar remains visible.
        view.outlineProvider = android.view.ViewOutlineProvider.BOUNDS
        view.clipToOutline = true
        view.setBackgroundColor(webSurfaceColor)
        // Waive renderer priority only while this WebView is actually invisible.
        // A selected tab returns to normal bound priority; onRenderProcessGone
        // restores a background tab from its last saved navigation Bundle.
        view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
        view.settings.apply {
            javaScriptEnabled = browserPreferences.javaScriptEnabled
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = browserPreferences.imagesEnabled
            // User-gesture and script-created windows obey the owning profile's
            // popup policy; user-clicked target=_blank links remain browser tabs.
            javaScriptCanOpenWindowsAutomatically = browserPreferences.popupsEnabled
            // Keep multiple-window callbacks enabled so user-clicked target=_blank links
            // can be opened as tabs even when automatic/script popups are disabled.
            setSupportMultipleWindows(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = browserPreferences.pageTextSize
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = this@BrowserController.safeBrowsingEnabled
        }

        // CookieManager.getInstance() addresses only WebView's default profile.
        // Each named Mila profile owns a separate CookieManager and cookie jar.
        // Configure the manager belonging to this WebView, not the global default.
        val profileCookieManager = if (!privateMode && profileIsolationAvailable) {
            WebViewCompat.getProfile(view).getCookieManager()
        } else {
            CookieManager.getInstance()
        }
        profileCookieManager.setAcceptThirdPartyCookies(
            view,
            browserPreferences.thirdPartyCookiesEnabled
        )

        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!isCurrentWebView(tabId, view)) return true
                val uri = request.url
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (!request.isForMainFrame) return false
                // Keep all web pages in the active Mila WebView profile. This preserves
                // that profile's cookies and storage without spoofing browser identity.
                if (isHttpOrHttpsUrl(uri.toString())) return false
                if (scheme in setOf("mailto", "tel", "sms", "geo", "market")) {
                    try { activity.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    catch (_: ActivityNotFoundException) { toastText = "No app can open this link" }
                    return true
                }
                if (scheme == "intent") {
                    try { activity.startActivity(Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)) }
                    catch (_: Throwable) { toastText = "This link could not be opened" }
                    return true
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (!isCurrentWebView(tabId, view)) return
                val current = url ?: return
                updateTab(tabId) { it.copy(url = current, loading = true, progress = 5, errorMessage = null) }
                if (current == "about:blank") clearTabPreview(tabId)
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (!isCurrentWebView(tabId, view) || url.isBlank()) return
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d(
                        "MilaBrowseNavigation",
                        "VISITED_HISTORY tab=$tabId url=$url reload=$isReload back=${view.canGoBack()} forward=${view.canGoForward()}"
                    )
                }
                val currentTitle = view.title?.takeIf { it.isNotBlank() }
                // Single-page apps can change the current URL without loading a new
                // document. Keep the active tab, Back/Forward state and persisted URL
                // synchronized without calling loadUrl() or recreating the WebView.
                updateTab(tabId) {
                    it.copy(
                        url = url,
                        title = currentTitle ?: it.title
                    )
                }
                navigationController.refreshImmediately(tabId, view)
                if (url == "about:blank") {
                    clearTabPreview(tabId)
                } else {
                    // pushState/replaceState and fragment navigation do not finish a
                    // document load. Capture the rendered page frame after Chromium has
                    // presented the new route so this tab's thumbnail does not go stale.
                    requestPreviewCaptureAfterVisualState(tabId, view)
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (!isCurrentWebView(tabId, view)) return
                val current = url ?: view.url ?: return
                val title = view.title?.takeIf { it.isNotBlank() }
                    ?: if (current == "about:blank") "New tab" else current
                updateTab(tabId) {
                    it.copy(url = current, title = title, loading = false, progress = 100)
                }
                navigationController.refresh(tabId, view)
                if (!privateMode) recordHistory(current, title, tab.profileId)
                applyScripts(view, current, tab.profileId)

                // onPageFinished reports navigation completion, not necessarily that
                // Chromium has committed the corresponding pixels to the WebView surface.
                // Wait for the WebView visual state before snapshotting tabs and explicitly
                // request a fresh frame. This avoids storing/carrying a stale blank frame on
                // newer WebView providers where DOM accessibility can lead surface paint.
                val visualStateRequestId = android.os.SystemClock.uptimeMillis()
                if (current == "about:blank") {
                    clearTabPreview(tabId)
                } else {
                    view.postVisualStateCallback(
                        visualStateRequestId,
                        object : WebView.VisualStateCallback() {
                            override fun onComplete(requestId: Long) {
                                if (webViews[tabId] !== view) return
                                view.invalidate()
                                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                                    val provider = WebView.getCurrentWebViewPackage()
                                    Log.d(
                                        "MilaBrowseWebView",
                                        "VISUAL_STATE_READY api=${android.os.Build.VERSION.SDK_INT} provider=${provider?.packageName}/${provider?.versionName} profile=${tab.webProfileName} attached=${view.isAttachedToWindow} shown=${view.isShown} hardware=${view.isHardwareAccelerated} size=${view.width}x${view.height}"
                                    )
                                }
                                if (showTabPreviews && !privateMode && activityResumed) {
                                    val latest = tabs.firstOrNull { it.id == tabId }
                                    if (latest != null) capturePreview(view, latest)
                                }
                            }
                        }
                    )
                }
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    val provider = WebView.getCurrentWebViewPackage()
                    Log.d(
                        "MilaBrowseWebView",
                        "PAGE_FINISHED api=${android.os.Build.VERSION.SDK_INT} provider=${provider?.packageName}/${provider?.versionName} multiProfile=${profileIsolationAvailable} profile=${tab.webProfileName} attached=${view.isAttachedToWindow} shown=${view.isShown} hardware=${view.isHardwareAccelerated} size=${view.width}x${view.height} url=$current"
                    )
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (!isCurrentWebView(tabId, view)) return
                if (request.isForMainFrame) {
                    updateTab(tabId) { it.copy(loading = false, progress = 0, errorMessage = error.description?.toString() ?: "Page couldn't load") }
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                if (!isCurrentWebView(tabId, view)) {
                    runCatching { (view.parent as? android.view.ViewGroup)?.removeView(view) }
                    runCatching { view.destroy() }
                    return true
                }
                val restoreBackgroundTab = shouldRestoreTabAfterBackgroundRendererLoss(
                    isSelectedTab = activeTabId == tabId,
                    hasSavedNavigationState = tabNavigationStateStore.hasState(tabId),
                    privateMode = privateMode
                )
                cancelPendingCallbacksForTab(tabId)
                pendingWebViewLoads.remove(tabId)
                if (webViews[tabId] === view) webViews.remove(tabId)
                if (!restoreBackgroundTab) tabNavigationStateStore.delete(tabId)
                restoredNavigationStateTabIds.remove(tabId)
                try {
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view.destroy()
                } catch (_: Throwable) { }
                updateTab(tabId) {
                    it.copy(
                        loading = false,
                        progress = 0,
                        canGoBack = if (restoreBackgroundTab) it.canGoBack else false,
                        canGoForward = if (restoreBackgroundTab) it.canGoForward else false,
                        webViewGeneration = it.webViewGeneration + 1,
                        errorMessage = if (restoreBackgroundTab) null else
                            "The active page renderer stopped. Reload this tab to restore it."
                    )
                }
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d(
                        "MilaBrowseConsole",
                        "tab=$tabId level=${message.messageLevel()} line=${message.lineNumber()} source=${message.sourceId()} message=${message.message().take(500)}"
                    )
                }
                return true
            }

            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view == null || !isCurrentWebView(tabId, view)) return
                updateTab(tabId) { it.copy(progress = newProgress.coerceIn(0, 100), loading = newProgress < 100) }
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (view != null && isCurrentWebView(tabId, view) && !title.isNullOrBlank()) {
                    val previousTitle = tabs.firstOrNull { it.id == tabId }?.title
                    if (previousTitle != title) {
                        updateTab(tabId) { it.copy(title = title) }
                        requestPreviewCaptureAfterVisualState(tabId, view)
                    }
                }
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                if (!isCurrentWebView(tabId, view)) request.deny()
                else handleWebPermissionRequest(tabId, request)
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                // A cancelled request may belong to a renderer that has just been
                // replaced. Clear only the exact request object that owns the sheet;
                // do not require the old WebView to remain the current tab renderer.
                if (pendingPermissionTabId == tabId && pendingPermissionRequest === request) {
                    // Chromium has already cancelled this request. Clear the matching
                    // sheet without trying to grant/deny an expired WebView request.
                    clearPendingSitePermission()
                }
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                if (!isCurrentWebView(tabId, view)) callback.invoke(origin, false, false)
                else handleGeolocationPermissionRequest(tabId, origin, callback)
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                val opener = tabs.firstOrNull { webViews[it.id] === view } ?: return false
                val openerPopupPolicy = profileBrowsingPreferencesFor(opener.profileId).popupsEnabled
                if (!shouldOpenWindowInNewTab(openerPopupPolicy, isUserGesture)) return false
                snapshotTabBeforeLeaving(opener.id)
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d(
                        "MilaBrowseWindows",
                        "CREATE openerTab=${opener.id} openerUrl=${view.url} gesture=$isUserGesture dialog=$isDialog"
                    )
                }
                val popupTab = BrowserTab(
                    id = UUID.randomUUID().toString(),
                    profileId = opener.profileId,
                    webProfileName = opener.webProfileName,
                    isPrivate = privateMode,
                    isPopup = true
                )
                tabs.add(0, popupTab)
                activeTabId = popupTab.id
                activeProfileId = popupTab.profileId
                activeTabIdsByProfile[popupTab.profileId] = popupTab.id
                loadProfileBrowsingPreferences(popupTab.profileId)
                if (!privateMode) loadProfileVisualSettings(popupTab.profileId)
                screen = MilaScreen.BROWSER
                val popupView = try {
                    obtainWebView(popupTab.id)
                } catch (error: Throwable) {
                    tabs.removeAll { it.id == popupTab.id }
                    activeTabId = opener.id
                    activeProfileId = opener.profileId
                    activeTabIdsByProfile[opener.profileId] = opener.id
                    loadProfileBrowsingPreferences(opener.profileId)
                    if (!privateMode) loadProfileVisualSettings(opener.profileId)
                    toastText = error.message ?: "Could not open the sign-in window"
                    return false
                }
                val transport = resultMsg.obj as? WebView.WebViewTransport ?: run {
                    closeTab(popupTab.id)
                    return false
                }
                val attachListener = object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) {
                        v.removeOnAttachStateChangeListener(this)
                        transport.webView = popupView
                        resultMsg.sendToTarget()
                    }
                    override fun onViewDetachedFromWindow(v: View) = Unit
                }
                popupView.addOnAttachStateChangeListener(attachListener)
                if (popupView.isAttachedToWindow) {
                    popupView.removeOnAttachStateChangeListener(attachListener)
                    transport.webView = popupView
                    resultMsg.sendToTarget()
                }
                if (!privateMode) persistTabs()
                return true
            }

            override fun onCloseWindow(window: WebView) {
                val popupId = webViews.entries.firstOrNull { it.value === window }?.key ?: return
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d("MilaBrowseWindows", "CLOSE popupTab=$popupId url=${window.url}")
                }
                closeTab(popupId)
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams
            ): Boolean {
                if (!isCurrentWebView(tabId, webView)) {
                    filePathCallback.onReceiveValue(null)
                    return false
                }
                return showAndroidFilePicker(tabId, filePathCallback, fileChooserParams)
            }
        }
        view.setDownloadListener(DownloadListener { url, userAgent, disposition, mimeType, _ ->
            if (isCurrentWebView(tabId, view)) {
                startDownload(tabId, url, userAgent, disposition, mimeType)
            }
        })
        view.setFindListener { _, numberOfMatches, done ->
            if (isCurrentWebView(tabId, view) && done) toastText = "$numberOfMatches matches"
        }
        // Initial URL delivery is owned exclusively by onWebViewAttached().
        // Keeping navigation out of construction prevents duplicate loads and keeps
        // WebView creation separate from the keyboard/search event path.
        // Keep each live tab's WebView instance. Recreating it on tab switches
        // reloads the document and loses in-page state, scroll position and form state.
        webViews[tabId] = view
        if (!privateMode) restoreTabNavigationState(tabId, view)
        // The WebView instance and its BackForwardList are outside Compose state.
        // Invalidate even for an empty/new tab so the selected tab's navigation
        // affordances are always derived from the current WebView instance.
        publishNavigationStateChange()
        return view
    }

    fun setWebSurfaceColor(color: Int) {
        webSurfaceColor = color
        webViews.values.forEach { it.setBackgroundColor(color) }
    }

    fun destroyWebView(tabId: String, capturePreview: Boolean) {
        cancelPendingCallbacksForTab(tabId)
        pendingWebViewLoads.remove(tabId)
        restoredNavigationStateTabIds.remove(tabId)
        val view = webViews.remove(tabId) ?: return
        publishNavigationStateChange()
        val tab = tabs.firstOrNull { it.id == tabId }
        if (capturePreview && tab != null && showTabPreviews && !privateMode && activityResumed) {
            capturePreview(view, tab)
        }
        try {
            view.stopLoading()
            view.onPause()
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.destroy()
        } catch (_: Throwable) { }
    }

    /**
     * A new tab is represented by the native Mila Browse start page, not a saved
     * blank WebView frame. Invalidate any in-flight capture and remove the old
     * page thumbnail as soon as its navigation becomes about:blank.
     */
    private fun clearTabPreview(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        previewCaptureVersions[tabId] = (previewCaptureVersions[tabId] ?: 0L) + 1L
        previewCaptureJobs.remove(tabId)?.cancel()
        val previousPath = tab.thumbnailPath ?: return
        updateTab(tabId) { it.copy(thumbnailPath = null) }
        val previousFile = File(previousPath)
        ioScope.launch(Dispatchers.IO) { previousFile.delete() }
    }

    /**
     * Coalesces tab-preview requests and waits for Chromium's submitted visual
     * state before drawing. This also covers SPA history/title changes that do
     * not produce a new onPageFinished callback.
     */
    private fun requestPreviewCaptureAfterVisualState(tabId: String, view: WebView) {
        if (
            privateMode ||
            !showTabPreviews ||
            !activityResumed ||
            view.url == "about:blank" ||
            !isCurrentWebView(tabId, view)
        ) {
            if (view.url == "about:blank") clearTabPreview(tabId)
            return
        }

        val requestVersion = (previewCaptureVersions[tabId] ?: 0L) + 1L
        previewCaptureVersions[tabId] = requestVersion
        val requestId = (android.os.SystemClock.uptimeMillis() shl 16) xor requestVersion

        try {
            view.postVisualStateCallback(
                requestId,
                object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        if (
                            !isCurrentWebView(tabId, view) ||
                            previewCaptureVersions[tabId] != requestVersion ||
                            privateMode ||
                            !showTabPreviews ||
                            !activityResumed
                        ) return

                        view.invalidate()
                        val latest = tabs.firstOrNull { it.id == tabId } ?: return
                        capturePreview(view, latest)
                    }
                }
            )
        } catch (error: Throwable) {
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.w("MilaBrowsePreview", "Visual-state preview request failed for tab=$tabId", error)
            }
        }
    }

    private fun capturePreview(view: WebView, tab: BrowserTab) {
        // A new tab uses the native Mila Browse card. Guard here as well as in
        // WebView callbacks because teardown/profile-switch callers can request a
        // thumbnail directly while the underlying view is already about:blank.
        if (tab.url == "about:blank" || view.url == "about:blank") {
            clearTabPreview(tab.id)
            return
        }
        // Private pages and browser windows without actual system window focus must
        // never persist thumbnails into the shared app files directory. onPause alone
        // is not a sufficient boundary when Android keeps multiple activities resumed.
        if (
            privateMode ||
            !activityResumed ||
            !activityHasWindowFocus ||
            !activity.hasWindowFocus() ||
            !showTabPreviews
        ) {
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.d(
                    "MilaBrowsePreview",
                    "CAPTURE_BLOCKED tab=${tab.id} private=$privateMode resumed=$activityResumed trackedFocus=$activityHasWindowFocus actualFocus=${activity.hasWindowFocus()} pid=${android.os.Process.myPid()}"
                )
            }
            return
        }
        if (view.width <= 0 || view.height <= 0) return
        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            Log.d(
                "MilaBrowsePreview",
                "CAPTURE_START tab=${tab.id} private=$privateMode resumed=$activityResumed trackedFocus=$activityHasWindowFocus actualFocus=${activity.hasWindowFocus()} pid=${android.os.Process.myPid()}"
            )
        }

        val previewWidth = 360
        val previewHeight = (previewWidth / 1.35f).toInt()
        val scale = previewWidth.toFloat() / view.width.toFloat()
        val bitmap = try {
            Bitmap.createBitmap(previewWidth, previewHeight, Bitmap.Config.RGB_565).also { preview ->
                val canvas = Canvas(preview)
                canvas.scale(scale, scale)
                view.draw(canvas)
            }
        } catch (_: Throwable) {
            return
        }

        val token = (previewCaptureVersions[tab.id] ?: 0L) + 1L
        previewCaptureVersions[tab.id] = token
        previewCaptureJobs.remove(tab.id)?.cancel()

        val folder = File(activity.filesDir, "tab-previews")
        val filename = "${tab.id}-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(8)}.jpg"
        val temporaryFile = File(folder, "$filename.tmp")
        val previewFile = File(folder, filename)
        val job = ioScope.launch(start = CoroutineStart.LAZY) {
            try {
                if (!folder.exists() && !folder.mkdirs()) {
                    throw IOException("Could not create tab preview directory")
                }
                val encoded = FileOutputStream(temporaryFile).use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 74, output)
                }
                if (!encoded) {
                    temporaryFile.delete()
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    val currentTab = tabs.firstOrNull { it.id == tab.id }
                    if (
                        currentTab == null ||
                        privateMode ||
                        !activityResumed ||
                        !activityHasWindowFocus ||
                        !activity.hasWindowFocus() ||
                        !showTabPreviews ||
                        previewCaptureVersions[tab.id] != token
                    ) {
                        temporaryFile.delete()
                        return@withContext
                    }
                    if (!temporaryFile.renameTo(previewFile)) {
                        temporaryFile.delete()
                        return@withContext
                    }

                    // Read the old path at commit time. Capturing it before the IO
                    // write races with other visual-state callbacks and leaves orphaned
                    // files when two captures finish out of order.
                    val previousPreview = currentTab.thumbnailPath?.let(::File)
                    updateTab(tab.id) { it.copy(thumbnailPath = previewFile.absolutePath) }
                    if (previousPreview != null && previousPreview != previewFile) {
                        previousPreview.delete()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                temporaryFile.delete()
                previewFile.delete()
            } finally {
                temporaryFile.delete()
                bitmap.recycle()
            }
        }
        previewCaptureJobs[tab.id] = job
        job.start()
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index < 0) return
        val previous = tabs[index]
        val updated = transform(previous)
        if (updated == previous) return
        tabs[index] = updated
        // Progress/loading callbacks can fire many times per page. Only write durable
        // tab changes, not each animation frame of the loading indicator.
        val durableChange = previous.url != updated.url ||
            previous.title != updated.title ||
            previous.profileId != updated.profileId ||
            previous.thumbnailPath != updated.thumbnailPath
        if (!privateMode && durableChange) persistTabs()
    }

    fun addBookmark() {
        val tab = activeTab ?: return
        if (tab.url == "about:blank") return
        if (bookmarks.any { it.url == tab.url && it.profileId == tab.profileId }) return
        bookmarks.add(0, MilaBookmark(UUID.randomUUID().toString(), tab.profileId, tab.title, tab.url))
        persistBookmarks()
        toastText = "Saved"
    }

    fun removeBookmark(id: String) {
        bookmarks.removeAll { it.id == id }
        persistBookmarks()
    }

    fun openBookmark(bookmark: MilaBookmark) {
        if (privateMode) {
            navigate(bookmark.url)
        } else {
            if (bookmark.profileId != activeProfileId) switchProfile(bookmark.profileId)
            if (activeProfileId != bookmark.profileId) return
            createTab(bookmark.url, bookmark.profileId)
        }
        screen = MilaScreen.BROWSER
    }

    fun openHistory(item: MilaHistoryItem) {
        if (privateMode) return
        if (item.profileId != activeProfileId) switchProfile(item.profileId)
        if (activeProfileId != item.profileId) return
        createTab(item.url, item.profileId)
        if (activeTab?.url == item.url) screen = MilaScreen.BROWSER
    }

    fun addUserScript(
        name: String,
        match: String,
        source: String,
        enabled: Boolean = false,
        allowPrivate: Boolean = false
    ) {
        val scopedPattern = match.trim()
        val canEnable = isValidUserScriptMatchPattern(scopedPattern)
        scripts.add(MilaUserScript(
            UUID.randomUUID().toString(),
            if (privateMode) "private" else activeProfileId,
            name.ifBlank { "New script" },
            scopedPattern,
            source,
            enabled = enabled && canEnable,
            allowPrivate = allowPrivate
        ))
        persistScripts()
    }

    fun updateUserScript(item: MilaUserScript) {
        val safeItem = item.copy(
            matchPattern = item.matchPattern.trim(),
            enabled = item.enabled && isValidUserScriptMatchPattern(item.matchPattern)
        )
        val index = scripts.indexOfFirst { it.id == safeItem.id }
        if (index >= 0) scripts[index] = safeItem
        persistScripts()
    }

    fun deleteUserScript(id: String) {
        scripts.removeAll { it.id == id }
        persistScripts()
    }

    fun openScriptEditor(item: MilaUserScript?) {
        scriptEditorId = item?.id
        isScriptEditorOpen = true
        scriptDraftName = item?.name.orEmpty()
        scriptDraftMatch = item?.matchPattern.orEmpty()
        scriptDraftCode = item?.source.orEmpty()
        scriptDraftEnabled = item?.enabled ?: false
        scriptDraftAllowPrivate = item?.allowPrivate ?: false
        screen = MilaScreen.SCRIPTS
    }

    fun saveScriptDraft() {
        if (scriptDraftCode.isBlank()) {
            toastText = "Add JavaScript before saving"
            return
        }
        if (!isValidUserScriptMatchPattern(scriptDraftMatch)) {
            scriptDraftEnabled = false
            toastText = "Add a valid HTTP or HTTPS site match pattern before saving"
            return
        }
        val id = scriptEditorId
        if (id == null) {
            addUserScript(
                scriptDraftName, scriptDraftMatch, scriptDraftCode, scriptDraftEnabled, scriptDraftAllowPrivate
            )
        } else {
            val old = scripts.firstOrNull { it.id == id } ?: return
            updateUserScript(old.copy(
                name = scriptDraftName,
                matchPattern = scriptDraftMatch,
                source = scriptDraftCode,
                enabled = scriptDraftEnabled,
                allowPrivate = scriptDraftAllowPrivate
            ))
        }
        scriptEditorId = null
        isScriptEditorOpen = false
        screen = MilaScreen.SCRIPTS
        toastText = "Saved"
    }

    fun importScript(content: String, fileName: String) {
        if (content.length > 512_000) {
            toastText = "JavaScript file is larger than 512 KB"
            return
        }
        addUserScript(fileName.substringBeforeLast('.', fileName), "", content, enabled = false)
        toastText = "Imported disabled. Edit the script to choose the sites where it can run."
    }

    private fun applyScripts(view: WebView, url: String, profileId: String) {
        val host = Uri.parse(url).host?.lowercase().orEmpty()
        // Never inject user scripts into browser-owned or Google account authentication pages.
        if (host.isBlank() || host == "accounts.google.com" || host.endsWith(".accounts.google.com")) return
        scripts.filter {
            it.enabled &&
                it.profileId == profileId &&
                (!privateMode || it.allowPrivate) &&
                matchesUserScriptPattern(it.matchPattern, url)
        }.forEach {
            view.evaluateJavascript("(function(){try{\n" + it.source + "\n}catch(e){console.error('Mila user script:',e);}})();", null)
        }
    }

    private fun showAndroidFilePicker(
        tabId: String,
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean {
        cancelFileChooserForTab()
        fileChooserCallback = callback
        fileChooserTabId = tabId
        return try {
            openFilePicker(params.createIntent())
            true
        } catch (_: Throwable) {
            if (fileChooserCallback === callback) {
                fileChooserCallback = null
                fileChooserTabId = null
            }
            runCatching { callback.onReceiveValue(null) }
            toastText = "Android couldn't open the file picker"
            false
        }
    }

    fun onFilePickerResult(resultCode: Int, data: Intent?) {
        val callback = fileChooserCallback ?: return
        val ownerTabId = fileChooserTabId
        fileChooserCallback = null
        fileChooserTabId = null
        val ownerIsAlive = ownerTabId != null &&
            tabs.any { it.id == ownerTabId } &&
            webViews.containsKey(ownerTabId)
        val result = if (ownerIsAlive && resultCode == android.app.Activity.RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        } else null
        runCatching { callback.onReceiveValue(result) }
    }

    private fun cancelFileChooserForTab(tabId: String? = null) {
        val ownerTabId = fileChooserTabId ?: return
        if (tabId != null && !isCallbackOwnedByTab(ownerTabId, tabId)) return
        val callback = fileChooserCallback
        fileChooserCallback = null
        fileChooserTabId = null
        runCatching { callback?.onReceiveValue(null) }
    }

    private fun cancelPendingCallbacksForTab(tabId: String) {
        cancelFileChooserForTab(tabId)
        cancelPendingSitePermission(tabId = tabId)
    }

    private fun cancelPendingSitePermission(
        tabId: String? = null,
        expectedRequest: PermissionRequest? = null
    ) {
        val ownerTabId = pendingPermissionTabId
        if (tabId != null && !isCallbackOwnedByTab(ownerTabId, tabId)) return
        if (expectedRequest != null && pendingPermissionRequest !== expectedRequest) return
        val request = pendingPermissionRequest
        val geoCallback = pendingGeoCallback
        val geoOrigin = pendingGeoOrigin ?: pendingPermissionOrigin
        clearPendingSitePermission()
        runCatching { request?.deny() }
        runCatching { geoCallback?.invoke(geoOrigin, false, false) }
    }

    private fun handleWebPermissionRequest(tabId: String, request: PermissionRequest) {
        val requested = request.resources.filter {
            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
        }.toTypedArray()
        if (requested.isEmpty()) {
            runCatching { request.deny() }
            return
        }
        // Only one permission sheet can be visible. Resolve both callback types
        // before replacing the current request so neither site is left hanging.
        cancelPendingSitePermission()
        pendingPermissionTabId = tabId
        pendingPermissionRequest = request
        pendingPermissionOrigin = request.origin.toString()
        pendingPermissionResources = requested
        pendingRuntimePermissions = buildList {
            if (requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) add(android.Manifest.permission.CAMERA)
            if (requested.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) add(android.Manifest.permission.RECORD_AUDIO)
        }.toTypedArray()
        pendingPermissionDescription = when {
            requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE) &&
                requested.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE) -> "Camera and microphone"
            requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE) -> "Camera"
            else -> "Microphone"
        }
        sheet = MilaSheet.SITE_PERMISSION
    }

    private fun handleGeolocationPermissionRequest(
        tabId: String,
        origin: String,
        callback: GeolocationPermissions.Callback
    ) {
        cancelPendingSitePermission()
        pendingPermissionTabId = tabId
        pendingGeoCallback = callback
        pendingGeoOrigin = origin
        pendingPermissionOrigin = origin
        pendingPermissionResources = emptyArray()
        pendingRuntimePermissions = arrayOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        pendingPermissionDescription = "Location"
        sheet = MilaSheet.SITE_PERMISSION
    }

    private fun hasLivePermissionOwner(): Boolean {
        val ownerTabId = pendingPermissionTabId ?: return false
        return tabs.any { it.id == ownerTabId } && webViews.containsKey(ownerTabId)
    }

    fun approveSitePermission() {
        if (!hasLivePermissionOwner() || pendingRuntimePermissions.isEmpty()) {
            cancelPendingSitePermission()
            return
        }
        val missing = pendingRuntimePermissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            finishSitePermissionDecision(true)
        } else {
            // A tab can close while the Android permission dialog is visible. Give
            // each dialog a distinct token so a late result cannot resolve a newer
            // request from another tab.
            val requestCode = nextRuntimePermissionRequestCode
            nextRuntimePermissionRequestCode = if (requestCode >= 65534) {
                WEB_PERMISSION_REQUEST
            } else {
                requestCode + 1
            }
            pendingRuntimePermissionRequestCode = requestCode
            activity.requestPermissions(missing.toTypedArray(), requestCode)
        }
    }

    fun denySitePermission() {
        cancelPendingSitePermission()
    }

    fun onRuntimePermissionResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (!isCurrentPermissionRequestResult(pendingRuntimePermissionRequestCode, requestCode)) return
        pendingRuntimePermissionRequestCode = null
        if (!hasLivePermissionOwner()) {
            cancelPendingSitePermission()
            return
        }
        val grantMap = permissions.zip(grantResults.toList()).toMap()
        val granted = if (pendingPermissionDescription == "Location") {
            listOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ).any { permission ->
                androidx.core.content.ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED ||
                    grantMap[permission] == PackageManager.PERMISSION_GRANTED
            }
        } else {
            pendingRuntimePermissions.all { permission ->
                androidx.core.content.ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED ||
                    grantMap[permission] == PackageManager.PERMISSION_GRANTED
            }
        }
        finishSitePermissionDecision(granted)
    }

    private fun finishSitePermissionDecision(granted: Boolean) {
        val request = pendingPermissionRequest
        val resources = pendingPermissionResources
        val geoCallback = pendingGeoCallback
        val geoOrigin = pendingGeoOrigin ?: pendingPermissionOrigin
        clearPendingSitePermission()
        if (granted) {
            runCatching { request?.grant(resources) }
            runCatching { geoCallback?.invoke(geoOrigin, true, false) }
        } else {
            runCatching { request?.deny() }
            runCatching { geoCallback?.invoke(geoOrigin, false, false) }
        }
    }

    private fun clearPendingSitePermission() {
        pendingPermissionRequest = null
        pendingGeoCallback = null
        pendingGeoOrigin = null
        pendingPermissionTabId = null
        pendingRuntimePermissionRequestCode = null
        pendingPermissionOrigin = ""
        pendingPermissionDescription = ""
        pendingPermissionResources = emptyArray()
        pendingRuntimePermissions = emptyArray()
        if (sheet == MilaSheet.SITE_PERMISSION) sheet = MilaSheet.NONE
    }

    private companion object {
        const val WEB_PERMISSION_REQUEST = 7419
    }

    fun clearCurrentSiteData() {
        val tab = activeTab ?: return
        val parsed = Uri.parse(tab.url)
        val host = parsed.host?.takeIf { it.isNotBlank() } ?: return
        if (!privateMode && !canAccessProfileStorage(
                profiles.firstOrNull { it.id == tab.profileId },
                profileIsolationAvailable
            )
        ) {
            toastText = "This profile's isolated storage is unavailable; no other profile's data was changed."
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            toastText = "Full site-data clearing needs an updated Android System WebView"
            return
        }
        try {
            val storage = if (!privateMode && profileIsolationAvailable) {
                val view = webViews[tab.id]
                    ?: throw IllegalStateException("The active profile WebView is not available")
                WebViewCompat.getProfile(view).webStorage
            } else {
                // The personal fallback store or the isolated :private process store.
                WebStorage.getInstance()
            }
            // Pass the current URL so WebView removes the site (registrable domain),
            // including its cookies, cache and JavaScript storage, from this profile only.
            WebStorageCompat.deleteBrowsingDataForSite(storage, tab.url) {
                toastText = "Site data cleared"
            }
        } catch (_: Throwable) {
            toastText = "Site-data clearing isn't supported by this WebView"
        }
    }

    fun findOnPage(query: String) {
        findText = query
        currentWebView?.findAllAsync(query)
    }

    fun clearFind() {
        currentWebView?.clearMatches()
        findText = ""
    }

    private fun cookieManagerForTab(tabId: String): CookieManager? {
        if (privateMode) return CookieManager.getInstance()
        val tab = tabs.firstOrNull { it.id == tabId } ?: return null
        val view = webViews[tabId] ?: return null
        val isDefaultProfile = tab.profileId == "personal" ||
            profiles.any { it.id == tab.profileId && it.isDefault }
        if (!profileIsolationAvailable) {
            // Only the default Personal store may use WebView's global CookieManager.
            // A secondary profile is never allowed to borrow those credentials.
            return if (isDefaultProfile) CookieManager.getInstance() else null
        }
        return try {
            WebViewCompat.getProfile(view).getCookieManager()
        } catch (_: Throwable) {
            if (isDefaultProfile) CookieManager.getInstance() else null
        }
    }

    private fun startDownload(
        tabId: String,
        url: String,
        userAgent: String?,
        disposition: String?,
        mimeType: String?
    ) {
        if (privateMode) {
            startPrivateDownload(url, userAgent, mimeType)
            return
        }
        try {
            val name = safeDownloadFileName(Uri.parse(url).lastPathSegment)
            val storedFileName = UUID.randomUUID().toString() + "-" + name
            // Regular profiles use the one OS-managed queue and app-specific destination.
            // Private Mode returns above and never copies private cookies into this queue.
            if (activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) == null) {
                throw IllegalStateException("Download storage is unavailable")
            }
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent.orEmpty())
                .setTitle(name)
                .setDescription("Downloading with Mila Browse")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, storedFileName)
            val cookies = cookieManagerForTab(tabId)?.getCookie(url)
            if (!cookies.isNullOrBlank()) {
                request.addRequestHeader("Cookie", cookies)
            }
            val id = downloadManager.enqueue(request)
            refreshDownloadsFromSystem()
            if (downloads.none { it.id == id }) {
                downloads.add(0, MilaDownload(id, name, url, "Queued"))
            }
            screen = MilaScreen.DOWNLOADS
        } catch (_: Throwable) { toastText = "Download couldn't start" }
    }

    private fun privateDownloadDirectory(): File =
        File(activity.cacheDir, "mila-private-downloads")

    /** Removes session-only downloads and aborts any in-flight private transfer. */
    private fun clearPrivateDownloadStorage() {
        privateDownloadJobs.values.toList().forEach { it.cancel() }
        privateDownloadJobs.clear()
        privateDownloadConnections.values.toList().forEach { connection ->
            try { connection.disconnect() } catch (_: Throwable) { }
        }
        privateDownloadConnections.clear()
        privateDownloadFiles.clear()
        privateDownloadMimeTypes.clear()
        privateDownloadDirectory().deleteRecursively()
    }

    private fun startPrivateDownload(
        url: String,
        userAgent: String?,
        mimeType: String?
    ) {
        if (!isHttpOrHttpsUrl(url)) {
            toastText = "Private downloads support HTTP and HTTPS links only"
            return
        }
        val name = safeDownloadFileName(Uri.parse(url).lastPathSegment)
        val directory = privateDownloadDirectory()
        if (!directory.exists() && !directory.mkdirs()) {
            toastText = "Private download storage is unavailable"
            return
        }
        val id = nextPrivateDownloadId--
        val destination = File(directory, UUID.randomUUID().toString() + "-" + name)
        privateDownloadFiles[id] = destination
        downloads.add(0, MilaDownload(id, name, url, "Downloading"))
        screen = MilaScreen.DOWNLOADS

        privateDownloadJobs[id] = ioScope.launch {
            try {
                val resolvedMimeType = downloadPrivateFile(
                    id = id,
                    url = url,
                    userAgent = userAgent,
                    fallbackMimeType = mimeType,
                    destination = destination
                )
                withContext(Dispatchers.Main) {
                    privateDownloadJobs.remove(id)
                    val index = downloads.indexOfFirst { it.id == id }
                    if (index >= 0) {
                        privateDownloadMimeTypes[id] = resolvedMimeType
                        downloads[index] = downloads[index].copy(status = "Complete")
                    } else {
                        privateDownloadFiles.remove(id)?.delete()
                    }
                }
            } catch (cancelled: CancellationException) {
                destination.delete()
                throw cancelled
            } catch (_: Throwable) {
                destination.delete()
                withContext(Dispatchers.Main) {
                    privateDownloadJobs.remove(id)
                    privateDownloadMimeTypes.remove(id)
                    val index = downloads.indexOfFirst { it.id == id }
                    if (index >= 0) downloads[index] = downloads[index].copy(status = "Failed")
                    toastText = "Private download failed"
                }
            }
        }
    }

    /**
     * A private download is fetched inside the :private process, with that process's
     * WebView cookie jar. Redirects are followed manually so credentials are read
     * for each destination URL rather than forwarding a copied Cookie header.
     */
    private fun downloadPrivateFile(
        id: Long,
        url: String,
        userAgent: String?,
        fallbackMimeType: String?,
        destination: File
    ): String {
        var currentUrl = URL(url)
        for (redirectCount in 0..5) {
            val scheme = currentUrl.protocol.lowercase()
            if (scheme != "http" && scheme != "https") {
                throw IOException("Unsupported private download redirect")
            }
            val connection = currentUrl.openConnection() as? HttpURLConnection
                ?: throw IOException("Unsupported download connection")
            privateDownloadConnections[id] = connection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15_000
                connection.readTimeout = 60_000
                connection.setRequestProperty("Accept", "*/*")
                if (!userAgent.isNullOrBlank()) {
                    connection.setRequestProperty("User-Agent", userAgent)
                }
                val cookies = CookieManager.getInstance().getCookie(currentUrl.toExternalForm())
                if (!cookies.isNullOrBlank()) {
                    connection.setRequestProperty("Cookie", cookies)
                }

                val responseCode = connection.responseCode
                if (responseCode in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("Private download redirect has no destination")
                    currentUrl = URL(currentUrl, location)
                    continue
                }
                if (responseCode !in 200..299) {
                    throw IOException("Private download server returned HTTP $responseCode")
                }

                val responseMimeType = connection.contentType
                    ?.substringBefore(';')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                connection.inputStream.use { input ->
                    FileOutputStream(destination).use { output ->
                        input.copyTo(output)
                    }
                }
                return responseMimeType
                    ?: fallbackMimeType?.takeIf { it.isNotBlank() }
                    ?: URLConnection.guessContentTypeFromName(destination.name)
                    ?: "*/*"
            } finally {
                privateDownloadConnections.remove(id, connection)
                connection.disconnect()
            }
        }
        throw IOException("Private download exceeded the redirect limit")
    }

    fun openDownload(item: MilaDownload) {
        if (privateMode) {
            val file = privateDownloadFiles[item.id]
            if (item.status != "Complete" || file == null || !file.isFile) {
                toastText = "Private download isn't complete yet"
                return
            }
            try {
                val fileUri = FileProvider.getUriForFile(
                    activity,
                    "${activity.packageName}.private-downloads",
                    file
                )
                val mimeType = privateDownloadMimeTypes[item.id]
                    ?: URLConnection.guessContentTypeFromName(file.name)
                    ?: "*/*"
                activity.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(fileUri, mimeType)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                )
            } catch (_: ActivityNotFoundException) {
                toastText = "No app can open this file"
            } catch (_: Throwable) {
                toastText = "This private download couldn't be opened"
            }
            return
        }
        try {
            val manager = downloadManager
            val fileUri = manager.getUriForDownloadedFile(item.id)
            if (fileUri == null) {
                refreshDownloadsFromSystem()
                toastText = "Download isn't complete yet"
                return
            }
            val mimeType = manager.getMimeTypeForDownloadedFile(item.id) ?: "*/*"
            val openIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(fileUri, mimeType)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            activity.startActivity(openIntent)
        } catch (_: ActivityNotFoundException) {
            toastText = "No app can open this file"
        } catch (_: Throwable) {
            toastText = "This downloaded file couldn't be opened"
        }
    }

    fun removeDownload(item: MilaDownload) {
        if (privateMode) {
            privateDownloadJobs.remove(item.id)?.cancel()
            privateDownloadConnections.remove(item.id)?.let {
                try { it.disconnect() } catch (_: Throwable) { }
            }
            privateDownloadFiles.remove(item.id)?.delete()
            privateDownloadMimeTypes.remove(item.id)
            downloads.removeAll { it.id == item.id }
            toastText = "Private download removed"
            return
        }
        try {
            downloadManager.remove(item.id)
            refreshDownloadsFromSystem()
            toastText = "Download removed"
        } catch (_: Throwable) {
            toastText = "This download couldn't be removed"
        }
    }

    private fun recordHistory(url: String, title: String, profileId: String) {
        if (privateMode || url == "about:blank" || !url.startsWith("http")) return
        history.add(0, MilaHistoryItem(UUID.randomUUID().toString(), profileId, title, url, System.currentTimeMillis()))
        while (history.size > 500) history.removeAt(history.lastIndex)
        persistHistory()
    }

    fun notifyToast(message: String) { toastText = message }
    fun consumeToast() { toastText = "" }

    private fun normalizeAddress(input: String): String =
        normalizeBrowserInput(input, searchEngine)
    private fun webNameFor(profileId: String): String =
        profiles.firstOrNull { it.id == profileId }?.webProfileName ?: "mila_profile_" + profileId

    private fun persistProfiles() {
        if (privateMode) return
        val array = JSONArray()
        profiles.forEach { p ->
            array.put(JSONObject().put("id", p.id).put("name", p.name).put("accent", p.accent).put("web", p.webProfileName).put("default", p.isDefault))
        }
        prefs.edit().putString("profiles", array.toString()).apply()
    }

    private fun persistTabs() {
        if (privateMode) return
        val array = JSONArray()
        tabs.filterNot { it.isPrivate }.forEach { t ->
            array.put(JSONObject().put("id", t.id).put("profile", t.profileId).put("web", t.webProfileName)
                .put("url", t.url).put("title", t.title).put("thumbnail", t.thumbnailPath ?: ""))
        }
        val activeMap = JSONObject()
        activeTabIdsByProfile.forEach { (profileId, tabId) ->
            if (tabs.any { it.id == tabId && it.profileId == profileId }) {
                activeMap.put(profileId, tabId)
            }
        }
        activeTabIdsByProfile.keys.retainAll(activeMap.keys().asSequence().toList())
        prefs.edit()
            .putString("tabs", array.toString())
            .putString("profileActiveTabIds", activeMap.toString())
            .putString("activeProfileId", activeProfileId)
            .putString("activeTabId", activeTabId)
            .apply()
    }

    private fun persistBookmarks() {
        if (privateMode) return
        val array = JSONArray()
        bookmarks.forEach { b -> array.put(JSONObject().put("id", b.id).put("profile", b.profileId).put("title", b.title).put("url", b.url)) }
        prefs.edit().putString("bookmarks", array.toString()).apply()
    }

    private fun persistHistory() {
        if (privateMode) return
        val array = JSONArray()
        history.forEach { h -> array.put(JSONObject().put("id", h.id).put("profile", h.profileId).put("title", h.title).put("url", h.url).put("at", h.visitedAt)) }
        prefs.edit().putString("history", array.toString()).apply()
    }

    /** Read the regular-profile DownloadManager queue. Private Mode never queries it. */
    private fun refreshDownloadsFromSystem() {
        if (privateMode) return
        try {
            val rows = mutableListOf<Pair<Long, MilaDownload>>()
            downloadManager.query(DownloadManager.Query())?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
                val titleColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)
                val urlColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)
                val statusColumn = cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                val modifiedColumn = cursor.getColumnIndex(DownloadManager.COLUMN_LAST_MODIFIED_TIMESTAMP)
                while (cursor.moveToNext()) {
                    val status = when (cursor.getInt(statusColumn)) {
                        DownloadManager.STATUS_PENDING -> "Queued"
                        DownloadManager.STATUS_RUNNING -> "Downloading"
                        DownloadManager.STATUS_PAUSED -> "Paused"
                        DownloadManager.STATUS_SUCCESSFUL -> "Complete"
                        DownloadManager.STATUS_FAILED -> "Failed"
                        else -> "Unknown"
                    }
                    val item = MilaDownload(
                        cursor.getLong(idColumn),
                        cursor.getString(titleColumn).orEmpty(),
                        cursor.getString(urlColumn).orEmpty(),
                        status
                    )
                    val modifiedAt = if (modifiedColumn >= 0) cursor.getLong(modifiedColumn) else 0L
                    rows.add(modifiedAt to item)
                }
            }
            downloads.clear()
            downloads.addAll(rows.sortedByDescending { it.first }.map { it.second })
        } catch (_: Throwable) {
            // Keep the last successful snapshot if the system service is temporarily unavailable.
        }
    }

    private fun persistScripts() {
        if (privateMode) return
        val array = JSONArray()
        scripts.forEach { s ->
            array.put(JSONObject().put("id", s.id).put("profile", s.profileId).put("name", s.name)
                .put("match", s.matchPattern).put("source", s.source).put("enabled", s.enabled).put("private", s.allowPrivate))
        }
        prefs.edit().putString("scripts", array.toString()).apply()
    }

    private fun loadProfileVisualSettings(profileId: String) {
        if (privateMode) {
            accentStrength = "Strong"
            toolbarDensity = "Compact"
            toolbarHeightDp = 64
            toolbarCornerRadiusDp = 36
            tabPreviewHeightDp = DEFAULT_TAB_PREVIEW_HEIGHT_DP
            tabPreviewWidthDp = DEFAULT_TAB_PREVIEW_WIDTH_DP
            toolbarGradientIndex = -1
            showToolbarHomeButton = true
            showToolbarSearchEngineControl = true
            showToolbarTabCounter = true
            showToolbarMoreTools = true
            return
        }

        val densityKey = "toolbarDensity:$profileId"
        val heightKey = "toolbarHeightDp:$profileId"
        val radiusKey = "toolbarCornerRadiusDp:$profileId"
        val strengthKey = "accentStrength:$profileId"

        // Migrate the old global values only to the profile that was active
        // when those preferences were created. New profiles get clean defaults.
        val legacyDensity = if (profileId == legacyVisualSettingsProfileId) {
            prefs.getString("toolbarDensity", "Compact") ?: "Compact"
        } else "Compact"
        val migratedDensity = prefs.getString(densityKey, null) ?: legacyDensity
        val presetHeight = if (migratedDensity == "Comfortable") 72 else 64

        toolbarDensity = migratedDensity
        toolbarHeightDp = normalizeToolbarHeightDp(prefs.getInt(heightKey, presetHeight))
        toolbarCornerRadiusDp = normalizeToolbarCornerRadiusDp(prefs.getInt(radiusKey, 36))
        accentStrength = prefs.getString(
            strengthKey,
            if (profileId == legacyVisualSettingsProfileId) {
                prefs.getString("accentStrength", "Strong") ?: "Strong"
            } else "Strong"
        ) ?: "Strong"

        if (!prefs.contains(densityKey)) prefs.edit().putString(densityKey, toolbarDensity).apply()
        if (!prefs.contains(heightKey)) prefs.edit().putInt(heightKey, toolbarHeightDp).apply()
        if (!prefs.contains(radiusKey)) prefs.edit().putInt(radiusKey, toolbarCornerRadiusDp).apply()
        if (!prefs.contains(strengthKey)) prefs.edit().putString(strengthKey, accentStrength).apply()

        val previewHeightKey = "tabPreviewHeightDp:$profileId"
        val previewWidthKey = "tabPreviewWidthDp:$profileId"
        val savedPreviewHeight = if (prefs.contains(previewHeightKey)) {
            prefs.getInt(previewHeightKey, DEFAULT_TAB_PREVIEW_HEIGHT_DP)
        } else null
        val savedPreviewWidth = if (prefs.contains(previewWidthKey)) {
            prefs.getInt(previewWidthKey, DEFAULT_TAB_PREVIEW_WIDTH_DP)
        } else null

        tabPreviewHeightDp = resolveTabPreviewHeightDp(savedPreviewHeight)
        tabPreviewWidthDp = resolveTabPreviewWidthDp(savedPreviewWidth)
        // Migrate old defaults and initialize new profiles without overwriting
        // intentional dimensions chosen by the user.
        if (savedPreviewHeight != tabPreviewHeightDp) {
            persistSetting(previewHeightKey, tabPreviewHeightDp)
        }
        if (savedPreviewWidth != tabPreviewWidthDp) {
            persistSetting(previewWidthKey, tabPreviewWidthDp)
        }
        toolbarGradientIndex = prefs.getInt("toolbarGradientIndex:$profileId", -1)
            .takeIf { it in -1 until milaGradients.size } ?: -1
        showToolbarHomeButton = prefs.getBoolean(profileScopedPreferenceKey("toolbarHomeButtonVisible", profileId), true)
        showToolbarSearchEngineControl = prefs.getBoolean(profileScopedPreferenceKey("toolbarSearchEngineControlVisible", profileId), true)
        showToolbarTabCounter = prefs.getBoolean(profileScopedPreferenceKey("toolbarTabCounterVisible", profileId), true)
        showToolbarMoreTools = prefs.getBoolean(profileScopedPreferenceKey("toolbarMoreToolsVisible", profileId), true)
        if (!toolbarSettingsAccessAvailable(showToolbarTabCounter, showToolbarMoreTools)) {
            // Existing settings must never hide both routes into Profiles, Tools and Settings.
            showToolbarMoreTools = true
            prefs.edit()
                .putBoolean(profileScopedPreferenceKey("toolbarMoreToolsVisible", profileId), true)
                .apply()
        }

        // The old globals are retained only until the initial profile has been
        // migrated; no new profile ever inherits them.
        if (profileId == legacyVisualSettingsProfileId) {
            prefs.edit().remove("toolbarDensity").remove("accentStrength").apply()
        }
    }

    private fun loadPreferences(includeNavigationState: Boolean = true) {
        if (includeNavigationState) {
            activeProfileId = prefs.getString("activeProfileId", "personal") ?: "personal"
            activeTabId = prefs.getString("activeTabId", "") ?: ""
            activeTabIdsByProfile.clear()
            try {
                val activeMap = JSONObject(prefs.getString("profileActiveTabIds", "{}"))
                val keys = activeMap.keys()
                while (keys.hasNext()) {
                    val profileId = keys.next()
                    val tabId = activeMap.optString(profileId)
                    if (tabId.isNotBlank()) activeTabIdsByProfile[profileId] = tabId
                }
            } catch (_: Throwable) {
                activeTabIdsByProfile.clear()
            }
        }
        darkMode = prefs.getBoolean("darkMode", false)
        webSurfaceColor = if (darkMode) 0xFF111512.toInt() else 0xFFF8FAF8.toInt()
        dynamicPalette = prefs.getBoolean("dynamicPalette", false)
        showTabPreviews = prefs.getBoolean("showTabPreviews", true)
        confirmCloseTabs = prefs.getBoolean("confirmCloseTabs", true)
        legacyVisualSettingsProfileId = activeProfileId
        accentStrength = prefs.getString("accentStrength", "Strong") ?: "Strong"
        paletteIndex = prefs.getInt("paletteIndex", 0).coerceIn(0, milaPalettes.lastIndex)
        safeBrowsingEnabled = prefs.getBoolean("safeBrowsingEnabled", true)
        migrateLegacyProfileBrowsingPreferences()
        loadProfileBrowsingPreferences(if (privateMode) "private" else activeProfileId)
        // Remove legacy controls that no longer map to real toolbar or animation behavior.
        prefs.edit()
            .remove("animationsEnabled")
            .remove("toolbarShowProfile")
            .remove("toolbarShowMenu")
            .remove("toolbarShowBack")
            .remove("toolbarShowPageIcon")
            .remove("toolbarShowReload")
            .apply()
    }

    private fun profileBrowsingPreferencesFor(profileId: String): ProfileBrowsingPreferences {
        val key: (String) -> String = { name -> profileScopedPreferenceKey(name, profileId) }
        return ProfileBrowsingPreferences(
            searchEngine = normalizeBrowserSearchEngine(
                prefs.getString(key("searchEngine"), "Google") ?: "Google"
            ),
            javaScriptEnabled = prefs.getBoolean(key("websiteJavaScriptEnabled"), true),
            thirdPartyCookiesEnabled = prefs.getBoolean(key("thirdPartyCookiesEnabled"), true),
            popupsEnabled = prefs.getBoolean(key("popupsEnabled"), true),
            imagesEnabled = prefs.getBoolean(key("imagesEnabled"), true),
            pageTextSize = normalizePageTextSize(prefs.getInt(key("pageTextSize"), 100))
        )
    }

    private fun loadProfileBrowsingPreferences(profileId: String) {
        val settings = profileBrowsingPreferencesFor(profileId)
        searchEngine = settings.searchEngine
        websiteJavaScriptEnabled = settings.javaScriptEnabled
        thirdPartyCookiesEnabled = settings.thirdPartyCookiesEnabled
        popupsEnabled = settings.popupsEnabled
        imagesEnabled = settings.imagesEnabled
        pageTextSize = settings.pageTextSize
    }

    /**
     * Move legacy app-wide website preferences to the profile that was active
     * when the new profile-scoped model is first installed. New profiles receive
     * defaults and never inherit another profile's privacy or content choices.
     */
    private fun migrateLegacyProfileBrowsingPreferences() {
        if (privateMode || prefs.getBoolean("profileBrowsingPreferencesMigrated_v1", false)) return
        val ownerProfileId = activeProfileId.ifBlank { "personal" }
        val editor = prefs.edit()

        fun migrateString(name: String, fallback: String) {
            val scopedKey = profileScopedPreferenceKey(name, ownerProfileId)
            if (prefs.contains(name) && !prefs.contains(scopedKey)) {
                editor.putString(scopedKey, prefs.getString(name, fallback) ?: fallback)
            }
        }

        fun migrateBoolean(name: String, fallback: Boolean) {
            val scopedKey = profileScopedPreferenceKey(name, ownerProfileId)
            if (prefs.contains(name) && !prefs.contains(scopedKey)) {
                editor.putBoolean(scopedKey, prefs.getBoolean(name, fallback))
            }
        }

        fun migrateInt(name: String, fallback: Int) {
            val scopedKey = profileScopedPreferenceKey(name, ownerProfileId)
            if (prefs.contains(name) && !prefs.contains(scopedKey)) {
                editor.putInt(scopedKey, prefs.getInt(name, fallback))
            }
        }

        migrateString("searchEngine", "Google")
        migrateBoolean("websiteJavaScriptEnabled", true)
        migrateBoolean("thirdPartyCookiesEnabled", true)
        migrateBoolean("popupsEnabled", true)
        migrateBoolean("imagesEnabled", true)
        migrateInt("pageTextSize", 100)
        editor.putBoolean("profileBrowsingPreferencesMigrated_v1", true).apply()
    }

    private fun forEachWebViewInProfile(profileId: String, action: (WebView) -> Unit) {
        webViews.toList().forEach { (tabId, view) ->
            if (tabs.firstOrNull { it.id == tabId }?.profileId == profileId) {
                action(view)
            }
        }
    }

    private fun queueProfileStoreDeletion(name: String) {
        val pending = (prefs.getStringSet("pending_profile_deletes", emptySet()) ?: emptySet()).toMutableSet()
        pending.add(name)
        prefs.edit().putStringSet("pending_profile_deletes", pending).apply()
    }

    private fun deletePendingProfileStores() {
        if (!profileIsolationAvailable) return
        val pending = (prefs.getStringSet("pending_profile_deletes", emptySet()) ?: emptySet()).toMutableSet()
        if (pending.isEmpty()) return
        val remaining = pending.toMutableSet()
        pending.forEach { name ->
            try {
                ProfileStore.getInstance().deleteProfile(name)
                remaining.remove(name)
            } catch (_: Throwable) { }
        }
        prefs.edit().putStringSet("pending_profile_deletes", remaining).apply()
    }

    private fun loadProfiles() {
        val stored = mutableListOf<BrowserProfile>()
        try {
            val array = JSONArray(prefs.getString("profiles", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val id = o.getString("id")
                stored.add(
                    BrowserProfile(
                        id,
                        o.getString("name"),
                        o.optInt("accent", 0xFF4285F4.toInt()),
                        o.optString("web", "mila_profile_" + id),
                        o.optBoolean("default", false)
                    )
                )
            }
        } catch (_: Throwable) {
            stored.clear()
        }
        profiles.clear()
        profiles.addAll(normalizeBrowserProfiles(stored))
        // Persist the canonical list so the permanent Personal slot is first,
        // IDs are unique and no app-managed list exceeds 50 total profiles.
        persistProfiles()
    }

    private fun loadTabs() {
        try {
            val array = JSONArray(prefs.getString("tabs", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val profile = o.optString("profile", activeProfileId)
                tabs.add(BrowserTab(o.getString("id"), profile, o.optString("web", webNameFor(profile)),
                    o.optString("url", "about:blank"), o.optString("title", "New tab"),
                    thumbnailPath = o.optString("thumbnail").ifBlank { null }))
            }
        } catch (_: Throwable) { tabs.clear() }
    }

    private fun loadCollections() {
        try {
            val b = JSONArray(prefs.getString("bookmarks", "[]"))
            for (i in 0 until b.length()) {
                val o = b.getJSONObject(i)
                bookmarks.add(MilaBookmark(o.getString("id"), o.getString("profile"), o.getString("title"), o.getString("url")))
            }
            val h = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until h.length()) {
                val o = h.getJSONObject(i)
                history.add(MilaHistoryItem(o.getString("id"), o.getString("profile"), o.getString("title"), o.getString("url"), o.optLong("at")))
            }
        } catch (_: Throwable) { }
        loadDownloads()
        loadScripts()
    }

    private fun loadDownloads() {
        refreshDownloadsFromSystem()
    }

    private fun privateScriptsPayload(): String {
        val payload = JSONArray()
        scripts.filter {
            it.enabled && it.allowPrivate &&
                it.profileId == activeProfileId
        }.forEach { item ->
            payload.put(JSONObject()
                .put("id", item.id)
                .put("profile", "private")
                .put("name", item.name)
                .put("match", item.matchPattern)
                .put("source", item.source)
                .put("enabled", true)
                .put("private", true))
        }
        return payload.toString()
    }

    private fun loadScripts(serialized: String? = null) {
        if (scripts.isNotEmpty()) return
        try {
            val stored = JSONArray(serialized ?: prefs.getString("scripts", "[]"))
            for (i in 0 until stored.length()) {
                val item = stored.getJSONObject(i)
                val defaultProfileId = profiles.firstOrNull { it.id == "personal" || it.isDefault }?.id ?: "personal"
                val storedProfileId = normalizeStoredScriptProfile(
                    item.getString("profile"),
                    privateMode,
                    defaultProfileId
                )
                scripts.add(MilaUserScript(
                    item.getString("id"),
                    storedProfileId,
                    item.getString("name"),
                    item.optString("match", "*://*/*"),
                    item.getString("source"),
                    item.optBoolean("enabled", true),
                    item.optBoolean("private", false)
                ))
            }
        } catch (_: Throwable) { }
    }

    private fun persistSetting(key: String, value: Any) {
        if (privateMode) return
        val editor = prefs.edit()
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is String -> editor.putString(key, value)
        }
        editor.apply()
    }

    fun updateDarkMode(value: Boolean) {
        darkMode = value
        webSurfaceColor = if (value) 0xFF111512.toInt() else 0xFFF8FAF8.toInt()
        persistSetting("darkMode", value)
    }
    fun updateDynamicPalette(value: Boolean) { dynamicPalette = value; persistSetting("dynamicPalette", value) }
    fun setPreviews(value: Boolean) { showTabPreviews = value; persistSetting("showTabPreviews", value) }
    fun setConfirmClose(value: Boolean) { confirmCloseTabs = value; persistSetting("confirmCloseTabs", value) }
    fun updateAccentStrength(value: String) {
        accentStrength = value
        if (!privateMode) persistSetting("accentStrength:$activeProfileId", value)
    }
    fun setPalette(value: Int) {
        paletteIndex = value.coerceIn(0, milaPalettes.lastIndex)
        // Choosing a palette should immediately apply it to the app surfaces,
        // not only recolor the active profile's accent icon.
        dynamicPalette = true
        persistSetting("dynamicPalette", true)
        if (!privateMode) {
            activeProfile?.let { profile ->
                updateProfile(profile.id, profile.name, paletteColorAt(paletteIndex))
            }
        }
        persistSetting("paletteIndex", paletteIndex)
    }
    fun updateTabPreviewHeightDp(value: Int) {
        tabPreviewHeightDp = normalizeTabPreviewHeightDp(value)
        if (!privateMode) persistSetting("tabPreviewHeightDp:$activeProfileId", tabPreviewHeightDp)
    }

    fun updateTabPreviewWidthDp(value: Int) {
        tabPreviewWidthDp = normalizeTabPreviewWidthDp(value)
        if (!privateMode) persistSetting("tabPreviewWidthDp:$activeProfileId", tabPreviewWidthDp)
    }

    fun updateToolbarHeightDp(value: Int) {
        toolbarHeightDp = normalizeToolbarHeightDp(value)
        toolbarDensity = if (toolbarHeightDp < 68) "Compact" else "Comfortable"
        if (!privateMode) {
            persistSetting("toolbarHeightDp:$activeProfileId", toolbarHeightDp)
            persistSetting("toolbarDensity:$activeProfileId", toolbarDensity)
        }
    }

    fun updateToolbarCornerRadiusDp(value: Int) {
        toolbarCornerRadiusDp = normalizeToolbarCornerRadiusDp(value)
        if (!privateMode) {
            persistSetting("toolbarCornerRadiusDp:$activeProfileId", toolbarCornerRadiusDp)
        }
    }

    fun updateToolbarGradient(index: Int) {
        toolbarGradientIndex = index.coerceIn(-1, milaGradients.lastIndex)
        if (!privateMode) persistSetting("toolbarGradientIndex:$activeProfileId", toolbarGradientIndex)
    }

    fun updateToolbarHomeButtonVisible(value: Boolean) {
        showToolbarHomeButton = value
        if (!privateMode) persistSetting(profileScopedPreferenceKey("toolbarHomeButtonVisible", activeProfileId), value)
    }

    fun updateToolbarSearchEngineControlVisible(value: Boolean) {
        showToolbarSearchEngineControl = value
        if (!privateMode) persistSetting(profileScopedPreferenceKey("toolbarSearchEngineControlVisible", activeProfileId), value)
    }

    fun updateToolbarTabCounterVisible(value: Boolean) {
        if (!value && !showToolbarMoreTools) {
            toastText = "Keep More tools visible so you can still reach Profiles and Settings."
            return
        }
        showToolbarTabCounter = value
        if (!privateMode) persistSetting(profileScopedPreferenceKey("toolbarTabCounterVisible", activeProfileId), value)
    }

    fun updateToolbarMoreToolsVisible(value: Boolean) {
        if (!value && !showToolbarTabCounter) {
            toastText = "Keep the tab counter visible so you can still reach Tools and Settings."
            return
        }
        showToolbarMoreTools = value
        if (!privateMode) persistSetting(profileScopedPreferenceKey("toolbarMoreToolsVisible", activeProfileId), value)
    }

    fun updateSearchEngine(value: String) {
        searchEngine = normalizeBrowserSearchEngine(value)
        persistSetting(profileScopedPreferenceKey("searchEngine", activeProfileId), searchEngine)
    }

    fun updateToolbarDensity(value: String) {
        val normalized = if (value == "Comfortable") "Comfortable" else "Compact"
        toolbarDensity = normalized
        val presetHeight = if (normalized == "Comfortable") 72 else 64
        updateToolbarHeightDp(presetHeight)
        if (!privateMode) persistSetting("toolbarDensity:$activeProfileId", normalized)
    }

    fun restoreToolbarDefaults() {
        toolbarDensity = "Compact"
        toolbarHeightDp = 64
        toolbarCornerRadiusDp = 36
        toolbarGradientIndex = -1
        showToolbarHomeButton = true
        showToolbarSearchEngineControl = true
        showToolbarTabCounter = true
        showToolbarMoreTools = true
        if (!privateMode) {
            persistSetting("toolbarDensity:$activeProfileId", "Compact")
            persistSetting("toolbarHeightDp:$activeProfileId", 64)
            persistSetting("toolbarCornerRadiusDp:$activeProfileId", 36)
            persistSetting("toolbarGradientIndex:$activeProfileId", -1)
            persistSetting(profileScopedPreferenceKey("toolbarHomeButtonVisible", activeProfileId), true)
            persistSetting(profileScopedPreferenceKey("toolbarSearchEngineControlVisible", activeProfileId), true)
            persistSetting(profileScopedPreferenceKey("toolbarTabCounterVisible", activeProfileId), true)
            persistSetting(profileScopedPreferenceKey("toolbarMoreToolsVisible", activeProfileId), true)
        }
    }

    fun openBrowserMenu() {
        sheet = if (sheet == MilaSheet.PROFILES) MilaSheet.PROFILE_TOOLS else MilaSheet.BROWSER_MENU
    }

    fun openProfiles() {
        sheet = MilaSheet.PROFILES
    }

    fun updateWebsiteJavaScriptEnabled(value: Boolean) {
        websiteJavaScriptEnabled = value
        forEachWebViewInProfile(activeProfileId) { it.settings.javaScriptEnabled = value }
        persistSetting(profileScopedPreferenceKey("websiteJavaScriptEnabled", activeProfileId), value)
    }

    fun updateSafeBrowsingEnabled(value: Boolean) {
        safeBrowsingEnabled = value
        // Safe Browsing is intentionally app-wide: a profile must not weaken the
        // browser's baseline protection for other profiles.
        webViews.values.forEach { it.settings.safeBrowsingEnabled = value }
        persistSetting("safeBrowsingEnabled", value)
    }

    fun updateThirdPartyCookiesEnabled(value: Boolean) {
        thirdPartyCookiesEnabled = value
        forEachWebViewInProfile(activeProfileId) { view ->
            val tabId = tabs.firstOrNull { webViews[it.id] === view }?.id
            if (tabId != null) cookieManagerForTab(tabId)?.setAcceptThirdPartyCookies(view, value)
        }
        persistSetting(profileScopedPreferenceKey("thirdPartyCookiesEnabled", activeProfileId), value)
    }

    fun updatePopupsEnabled(value: Boolean) {
        popupsEnabled = value
        forEachWebViewInProfile(activeProfileId) { view ->
            view.settings.javaScriptCanOpenWindowsAutomatically = value
            view.settings.setSupportMultipleWindows(true)
        }
        persistSetting(profileScopedPreferenceKey("popupsEnabled", activeProfileId), value)
    }

    fun updateImagesEnabled(value: Boolean) {
        imagesEnabled = value
        forEachWebViewInProfile(activeProfileId) { it.settings.loadsImagesAutomatically = value }
        persistSetting(profileScopedPreferenceKey("imagesEnabled", activeProfileId), value)
    }

    fun updatePageTextSize(value: Int) {
        pageTextSize = normalizePageTextSize(value)
        forEachWebViewInProfile(activeProfileId) { it.settings.textZoom = pageTextSize }
        persistSetting(profileScopedPreferenceKey("pageTextSize", activeProfileId), pageTextSize)
    }

    fun dispose() {
        activityResumed = false
        activityHasWindowFocus = false
        saveAllTabNavigationStates()
        previewCaptureJobs.values.toList().forEach { it.cancel() }
        previewCaptureJobs.clear()
        previewCaptureVersions.clear()
        if (privateMode) {
            clearPrivateDownloadStorage()
            downloads.clear()
        }
        ioScope.cancel()
        cancelFileChooserForTab()
        cancelPendingSitePermission()
        webViews.values.toList().forEach { view ->
            try {
                view.stopLoading()
                view.clearHistory()
                view.clearFormData()
                if (privateMode) view.clearCache(true)
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                view.destroy()
            } catch (_: Throwable) { }
        }
        webViews.clear()
        if (privateMode) {
            privateExitTimeout?.let(privateExitHandler::removeCallbacks)
            privateExitTimeout = null
            // A new private session must pass the comprehensive provider cleanup gate
            // in PrivateBrowserActivity before any WebView can be created.
        } else {
            persistTabs()
            persistProfiles()
        }
    }
}
