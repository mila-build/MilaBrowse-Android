@file:Suppress("RequiresFeature", "UseKtx")
package com.milagro.browser

import android.app.role.RoleManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.net.Uri
import androidx.core.net.toUri
import androidx.core.view.isVisible
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.content.ContentValues
import android.os.Build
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
import android.webkit.JavascriptInterface
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import android.util.Log
import androidx.activity.ComponentActivity
import com.milagro.browser.browser.PrivateBrowserActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val WEB_VIEW_STATES_KEY = "mila_webview_states"
private const val MAX_WEBVIEW_STATE_PER_TAB_BYTES = 32 * 1024
private const val MAX_SAVED_WEBVIEW_STATE_BYTES = 384 * 1024
private const val MAX_SAVED_WEBVIEW_TABS = 12
private const val MAX_PRIVATE_DOWNLOAD_CONCURRENCY = 3
private const val DOWNLOAD_NOTIFICATION_REQUEST = 7203
private const val TAB_PERSIST_DEBOUNCE_MILLIS = 160L
private const val CHROME_PULL_TO_REFRESH_SCROLL_COOL_OFF_MILLIS = 180L
private const val PAGE_REFRESH_STUCK_GUARD_MILLIS = 15_000L
private const val TOOLBAR_HIDE_SCROLL_STEP_PX = 6
private const val TOOLBAR_HIDE_SCROLL_MIN_PX = 96
private const val PAGE_LOAD_WATCHDOG_MILLIS = 22_000L
private data class PendingBrowserUndo(
    val message: String,
    val undo: () -> Unit,
    val commit: () -> Unit
)

/** Pure navigation policy used by the WebView callback and its regression tests. */
internal fun shouldReissueDoNotTrackNavigation(
    enabled: Boolean,
    isMainFrame: Boolean,
    hasUserGesture: Boolean,
    isPendingProgrammaticLoad: Boolean
): Boolean = enabled && isMainFrame && hasUserGesture && !isPendingProgrammaticLoad

/** A stopped initial URL needs loadUrl(), not reload() of a temporary about:blank WebView. */
internal fun shouldLoadStoppedPendingNavigation(
    wasStoppedBeforeCommit: Boolean,
    currentWebViewUrl: String?,
    requestedUrl: String?
): Boolean = wasStoppedBeforeCommit &&
    !requestedUrl.isNullOrBlank() &&
    requestedUrl != "about:blank" &&
    currentWebViewUrl != requestedUrl

/** PixelCopy may only read the selected, unobscured page that owns the tab. */
internal fun shouldAcceptTabPreviewCopy(
    tabStillExists: Boolean,
    sameWebView: Boolean,
    browserScreenVisible: Boolean,
    activityResumed: Boolean,
    latestCapture: Boolean,
    isActiveTab: Boolean,
    noOverlay: Boolean,
    viewAttached: Boolean,
    viewVisible: Boolean
): Boolean = tabStillExists && sameWebView && browserScreenVisible &&
    activityResumed && latestCapture && isActiveTab && noOverlay && viewAttached && viewVisible

internal fun shouldBlockMilaPullRefresh(
    childCanScrollUp: Boolean,
    javascriptEnabled: Boolean,
    pageProbeAvailable: Boolean,
    pageAllowsRefresh: Boolean,
    recentPageScroll: Boolean = false
): Boolean = recentPageScroll || childCanScrollUp ||
    (pageProbeAvailable && !pageAllowsRefresh)

internal class MilaPullRefreshPageProbe {
    @Volatile private var hasBoundaryReport = false
    @Volatile private var allowsViewportRefresh = false

    @JavascriptInterface
    fun reportTouchBoundary(canChainToViewport: Boolean) {
        allowsViewportRefresh = canChainToViewport
        hasBoundaryReport = true
    }

    fun resetForTouchStart() {
        hasBoundaryReport = false
        allowsViewportRefresh = false
    }

    fun blocksRefresh(): Boolean = hasBoundaryReport && !allowsViewportRefresh
}

private const val MILA_PULL_REFRESH_PROBE_SCRIPT = """
(() => {
  if (window.__milaPullRefreshProbeInstalled) return;
  window.__milaPullRefreshProbeInstalled = true;
  const contained = value => value === 'contain' || value === 'none';
  const preventsVerticalPanning = value =>
    value === 'none' || value === 'pan-x' || value === 'pan-left' || value === 'pan-right';
  const canChainToViewport = event => {
    if (!event || !event.touches || event.touches.length !== 1) return false;
    const target = event.target;
    if (target && target.closest &&
        target.closest('input,textarea,select,[contenteditable="true"],[contenteditable=""]')) return false;
    const path = typeof event.composedPath === 'function'
      ? event.composedPath()
      : (() => { const nodes = []; let node = target;
          while (node) { nodes.push(node); node = node.parentElement; } return nodes; })();
    for (const node of path) {
      if (!node || node.nodeType !== 1) continue;
      const style = window.getComputedStyle(node);
      if (contained(style.overscrollBehaviorY) || preventsVerticalPanning(style.touchAction)) {
        return false;
      }
      if (node !== document.documentElement && node !== document.body) {
        const scrollable = /(auto|scroll|overlay)/.test(style.overflowY) &&
          node.scrollHeight > node.clientHeight + 1;
        if (scrollable && node.scrollTop > 1) return false;
      }
    }
    const root = document.scrollingElement || document.documentElement;
    if (root && root.scrollTop > 1) return false;
    const rootStyle = window.getComputedStyle(document.documentElement);
    const bodyStyle = document.body ? window.getComputedStyle(document.body) : null;
    if (contained(rootStyle.overscrollBehaviorY) ||
        rootStyle.overflowY === 'hidden' || rootStyle.overflowY === 'clip' ||
        preventsVerticalPanning(rootStyle.touchAction) ||
        (bodyStyle && (
          contained(bodyStyle.overscrollBehaviorY) ||
          bodyStyle.overflowY === 'hidden' ||
          bodyStyle.overflowY === 'clip' ||
          preventsVerticalPanning(bodyStyle.touchAction)
        ))) return false;
    return true;
  };
  let contentConsumedThisGesture = false;
  const reportBoundary = canChain => {
    try { window.MilaPullRefreshProbe.reportTouchBoundary(canChain); } catch (_) {}
  };
  const settleBoundaryAfterDispatch = event => {
    // Content consumption is sticky for this gesture. Stop the style/layout
    // ancestor walk for later touchmove events.
    if (contentConsumedThisGesture) {
      reportBoundary(false);
      return;
    }
    requestAnimationFrame(() => {
      if (!contentConsumedThisGesture &&
          (event.defaultPrevented || !canChainToViewport(event))) {
        contentConsumedThisGesture = true;
      }
      reportBoundary(!contentConsumedThisGesture);
    });
  };
  window.addEventListener('touchstart', event => {
    contentConsumedThisGesture = !canChainToViewport(event);
    settleBoundaryAfterDispatch(event);
  }, {capture: true, passive: true});
  // Chromium stops refresh for the entire gesture once the page consumes an
  // initial scroll update. Keep that decision sticky even when a nested scroller
  // reaches its edge later in the same finger sequence.
  window.addEventListener('touchmove', event => {
    if (contentConsumedThisGesture) return;
    settleBoundaryAfterDispatch(event);
  }, {capture: true, passive: true});
})();
""".trimIndent()

internal fun isPageRefreshActiveForTab(
    activeTabId: String,
    refreshingPageTabIds: Set<String>
): Boolean = activeTabId.isNotBlank() && activeTabId in refreshingPageTabIds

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
    private val webViews = LinkedHashMap<String, WebView>()
    private val pausedWebViewIds = mutableSetOf<String>()
    private val refreshingPageTabIds = mutableSetOf<String>()
    private val pageLoadWatchdogs = mutableMapOf<String, Runnable>()
    private val lastKnownScrollY = mutableMapOf<String, Int>()
    private val rendererCrashTimestamps = mutableMapOf<String, MutableList<Long>>()
    private val rendererCrashStoppedTabs = mutableSetOf<String>()
    /** UI hook used to close the omnibox editor when the page receives a touch. */
    var onPageTouch: (() -> Unit)? = null
    private val receivedPageFavicons = mutableMapOf<String, Bitmap>()
    var pageFaviconRevision by mutableIntStateOf(0)
        private set
    private val originalUserAgents = mutableMapOf<String, String>()
    private val doNotTrackScriptHandlers = mutableMapOf<String, ScriptHandler>()
    private val pullRefreshScriptHandlers = mutableMapOf<String, ScriptHandler>()
    private val pullRefreshPageProbes = mutableMapOf<String, MilaPullRefreshPageProbe>()
    private val lastPageScrollAt = mutableMapOf<String, Long>()
    // One-shot URL marker for a posted DNT-header navigation. It prevents the
    // programmatic load from being intercepted and re-issued recursively.
    private val pendingDoNotTrackNavigationUrls = mutableMapOf<String, String>()
    // Most-recent-first tab visit history; newest visited tab is stored last.
    private val tabVisitHistory = mutableListOf<String>()
    private val pendingRestoredWebViewStates = mutableMapOf<String, Bundle>()
    // A recently closed tab may be reopened before its asynchronous WebView state
    // snapshot reaches disk. Hold its replacement tab until that snapshot is ready.
    private val pendingRecentlyClosedStateCaptures = mutableSetOf<String>()
    private val pendingRecentlyClosedRestoreTabIds = mutableMapOf<String, String>()
    private val pendingRecentlyClosedRestoreLoadIds = mutableSetOf<String>()
    private val restoredWebViewTabIds = mutableSetOf<String>()
    // Remember the selected tab independently for every profile so switching away
    // and back restores the same live WebView instead of choosing or reloading a tab.
    private val activeTabIdsByProfile = mutableMapOf<String, String>()
    private var boundWebViewHost: android.widget.FrameLayout? = null
    private var lastBoundSelectedTabId = ""
    private var lastBoundSelectedWebViewTarget = ""
    private var lastBoundTabSignature: Pair<String, Int>? = null
    private var lastBoundScreen: MilaScreen? = null
    // Defer first-time WebView construction until after the tab-selection frame is
    // committed. This keeps a click responsive while Chromium/profile setup runs.
    private val pendingWebViewMaterializations = mutableSetOf<String>()
    // One latest pending initial/navigation load per tab. Older attach callbacks
    // must not replay stale URLs or duplicate the same first navigation.
    private val pendingWebViewLoads = mutableMapOf<String, Pair<WebView, String>>()
    // Prevent a newly materialized WebView from replaying an initial URL after Stop Loading.
    private val stoppedPendingNavigationTabIds = mutableSetOf<String>()
    private val failedMainFrameLoads = mutableMapOf<String, Boolean>()
    private var networkReconnectCallback: Any? = null
    private var networkReconnectRegistered = false
    private val tabCreationGate = TabCreationGate()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val webViewUpdateHandler = Handler(Looper.getMainLooper())
    private val webViewUpdateJobs = mutableMapOf<String, Runnable>()
    // Tab persistence snapshots are serialized in the background and revision-gated
    // so delayed work cannot overwrite a newer selection.
    private val tabPersistenceLock = Any()
    private var tabPersistenceRevision = 0L
    private var pendingTabPersistence: Runnable? = null
    private val historyPersistenceLock = Any()
    @Volatile private var historyPersistenceRevision = 0L
    private var historyPersistenceJob: Job? = null
    // Collection JSON is snapshotted on main, serialized on I/O, and revision-gated
    // so rapid taps cannot enqueue stale full-list writes after newer state.
    private val collectionPersistenceLock = Any()
    private val collectionPersistenceRevisions = mutableMapOf<String, Long>()
    private val adBlockRepository = AdBlockFilterRepository(activity.applicationContext.filesDir)
    @Volatile private var adBlockRuleSet = AdBlockRuleSet.builtInOnly()
    // Serialize tab-preview persistence per tab. A newer visual-state callback replaces
    // the older pending capture instead of leaving orphaned files behind.
    private val previewCaptureJobs = mutableMapOf<String, Job>()
    private val previewCaptureVersions = mutableMapOf<String, Long>()
    private val previewCaptureRunnables = mutableMapOf<String, Runnable>()
    // Tabs that were active when a tab/profile switch started. Their capture is
    // accepted even after the selection moves, so the outgoing card stays fresh.
    private val previewCaptureOutgoingTabs = mutableSetOf<String>()
    private val previewCaptureLastAt = mutableMapOf<String, Long>()
    private val previewCaptureLastUrl = mutableMapOf<String, String>()
    // High-frequency renderer progress is isolated per tab so it cannot invalidate
    // the global tabs SnapshotStateList and rebind the browser surface on every tick.
    private val tabProgressStates = mutableMapOf<String, MutableState<Int>>()
    private var activityResumed = true
    private var activityHasWindowFocus = false
    private var webViewCacheClearInProgress = false
    // Private downloads stay in this :private process and cache. Every regular
    // profile has its own persistent Mila Advanced Download Manager queue.
    private val profileDownloadEngines = mutableMapOf<String, ProfileDownloadEngine>()
    private val profileDownloadEngineCreationJobs = mutableMapOf<String, Job>()
    private val pendingProfileDownloadEngineActions = mutableMapOf<String, MutableList<(ProfileDownloadEngine) -> Unit>>()
    private val privateDownloadFiles = mutableMapOf<Long, File>()
    private val privateDownloadMimeTypes = mutableMapOf<Long, String>()
    private val privateDownloadJobs = mutableMapOf<Long, Job>()
    private val privateDownloadPreparationJobs = mutableMapOf<Long, Job>()
    private val privateDownloadStorageReady = CompletableDeferred<Boolean>()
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
    private val publishedDownloadPaths = mutableSetOf<String>()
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
    var softUiEnabled by mutableStateOf(false)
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
    var paletteIndex by mutableIntStateOf(0)
    var toolbarDensity by mutableStateOf("Compact")
    var tabPreviewSize by mutableStateOf("Compact")
    var toolbarPosition by mutableStateOf("Top")
    var hideToolbarOnScroll by mutableStateOf(false)
    var isToolbarHiddenByScroll by mutableStateOf(false)
        private set
    var addressDisplayMode by mutableStateOf("Page title")
    var pageCacheEnabled by mutableStateOf(true)
    var dataSaverEnabled by mutableStateOf(false)
    var homePageMode by mutableStateOf("Home")
    var startPageUrl by mutableStateOf("")
    var swipeToRefreshEnabled by mutableStateOf(true)
    var hapticFeedbackEnabled by mutableStateOf(DEFAULT_HAPTIC_FEEDBACK_ENABLED)
    var profileSwitchSoundEnabled by mutableStateOf(DEFAULT_PROFILE_SWITCH_SOUND_ENABLED)
    var showTabGroupInOmnibox by mutableStateOf(DEFAULT_TAB_GROUP_OMNIBOX_ENABLED)
    var pageLoadingStyle by mutableStateOf(DEFAULT_PAGE_LOADING_STYLE)
    var downloadConcurrency by mutableIntStateOf(5)
        private set
    var wifiOnlyDownloads by mutableStateOf(false)
        private set
    private var pullRefreshTabId by mutableStateOf<String?>(null)
    val isPullRefreshActive: Boolean
        get() = pullRefreshTabId != null && pullRefreshTabId == activeTabId

    var pageRefreshActive by mutableStateOf(false)
        private set

    private fun syncPageRefreshActive() {
        pageRefreshActive = isPageRefreshActiveForTab(activeTabId, refreshingPageTabIds)
    }

    private fun schedulePageRefreshStuckGuard(tabId: String) {
        webViewUpdateHandler.postDelayed({
            if (tabId in refreshingPageTabIds) {
                removingPageRefreshState(tabId)
            }
        }, PAGE_REFRESH_STUCK_GUARD_MILLIS)
    }

    private fun removingPageRefreshState(tabId: String) {
        refreshingPageTabIds.remove(tabId)
        syncPageRefreshActive()
        if (pullRefreshTabId == tabId) pullRefreshTabId = null
    }

    private fun cancelPageLoadWatchdog(tabId: String) {
        pageLoadWatchdogs.remove(tabId)?.let(webViewUpdateHandler::removeCallbacks)
    }

    /**
     * Bound every main-frame navigation. A dead or stalled page can otherwise
     * leave loading state and pull-to-refresh alive forever. The watchdog runs
     * on the main thread, stops the renderer, and presents Mila's retry page.
     */
    private fun schedulePageLoadWatchdog(
        tabId: String,
        view: WebView,
        delayMillis: Long = PAGE_LOAD_WATCHDOG_MILLIS
    ) {
        cancelPageLoadWatchdog(tabId)
        lateinit var runnable: Runnable
        runnable = Runnable {
            if (pageLoadWatchdogs[tabId] !== runnable) return@Runnable
            pageLoadWatchdogs.remove(tabId)
            if (activity.isFinishing || activity.isDestroyed) return@Runnable
            if (webViews[tabId] !== view) return@Runnable
            val tab = tabs.firstOrNull { it.id == tabId } ?: return@Runnable
            if (!tab.loading) return@Runnable
            runCatching { view.stopLoading() }
            removingPageRefreshState(tabId)
            failedMainFrameLoads[tabId] = true
            setTabPageProgress(tabId, 0)
            updateTab(tabId) {
                it.copy(
                    loading = false,
                    progress = 0,
                    errorMessage = if (isHttpOrHttpsUrl(tab.url)) {
                        "net::ERR_TIMED_OUT"
                    } else {
                        "The page took too long to load"
                    }
                )
            }
        }
        pageLoadWatchdogs[tabId] = runnable
        webViewUpdateHandler.postDelayed(runnable, delayMillis)
    }
    var toolbarGradientIndex by mutableIntStateOf(0)
    var toolbarShowBack by mutableStateOf(false)
    var toolbarShowPageIcon by mutableStateOf(false)
    var toolbarShowReload by mutableStateOf(false)
    var showStopLoadingButton by mutableStateOf(true)
    var toolbarShowHome by mutableStateOf(true)
    var toolbarShowTabs by mutableStateOf(true)
    var websiteJavaScriptEnabled by mutableStateOf(true)
    var safeBrowsingEnabled by mutableStateOf(true)
    var thirdPartyCookiesEnabled by mutableStateOf(true)
    var popupsEnabled by mutableStateOf(true)
    var dialogsEnabled by mutableStateOf(true)
    var warningsEnabled by mutableStateOf(true)
    var imagesEnabled by mutableStateOf(true)
    // General Settings and Profiles > More tools share these single persisted preferences.
    var contentBlockerEnabled by mutableStateOf(DEFAULT_TRACKER_BLOCKING_ENABLED)
    var doNotTrackEnabled by mutableStateOf(DEFAULT_DO_NOT_TRACK_ENABLED)
    var isDefaultBrowser by mutableStateOf(false)
        private set
    var adBlockFilterCount by mutableIntStateOf(AdBlockRuleSet.builtInOnly().ruleCount)
        private set
    var adBlockListsUpdatedAt by mutableLongStateOf(0L)
        private set
    var adBlockListsRefreshing by mutableStateOf(false)
        private set
    var adBlockListsError by mutableStateOf("")
        private set
    private val adBlockBlockedByProfile = HashMap<String, Int>()
    private val adBlockBlockedLock = Any()
    @Volatile private var adBlockCounterFlushScheduled = false
    private val adBlockCounterFlushRunnable = Runnable {
        adBlockCounterFlushScheduled = false
        adBlockBlockedRevision += 1
    }
    var adBlockBlockedRevision by mutableIntStateOf(0)
        private set
    var externalAppLinkMode by mutableStateOf(DEFAULT_EXTERNAL_APP_LINK_MODE)
    var pendingExternalAppLink by mutableStateOf<String?>(null)
        private set
    private var pendingExternalAppLinkTabId: String? = null
    var reducedMotionEnabled by mutableStateOf(MilaTokens.Motion.reduceMotionByDefault)
    var reduceBlurEnabled by mutableStateOf(false)
    var readerTextScale by mutableIntStateOf(100)
    var readerLineSpacing by mutableIntStateOf(150)
    var readerTheme by mutableStateOf("Light")
    var pageTextSize by mutableIntStateOf(100)
    var toastText by mutableStateOf("")
        private set
    var toastActionLabel by mutableStateOf("")
        private set
    data class PendingDownloadConfirmation(
        val tabId: String,
        val url: String,
        val title: String,
        val userAgent: String?,
        val disposition: String?,
        val mimeType: String?
    )
    var pendingDownloadConfirmation by mutableStateOf<PendingDownloadConfirmation?>(null)
        private set
    fun confirmPendingDownload() {
        val pending = pendingDownloadConfirmation ?: return
        pendingDownloadConfirmation = null
        proceedDownload(pending.tabId, pending.url, pending.userAgent, pending.disposition, pending.mimeType)
    }
    fun dismissPendingDownload() {
        pendingDownloadConfirmation = null
    }
    var downloadProgressDialogVisible by mutableStateOf(false)
        private set
    fun dismissDownloadProgressDialog() {
        downloadProgressDialogVisible = false
    }
    fun downloadProgressItemForCurrentProfile(): MilaDownload? =
        downloadsForCurrentProfile().lastOrNull()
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
    private var offlinePagesLoading = false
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
    var profileDraftAccent by mutableIntStateOf(0)
    var profileDraftIconKey by mutableStateOf("person")
    var profileDraftIconOrbEnabled by mutableStateOf(true)
    var profileDraftGroupIconKey by mutableStateOf("folder")
    var profileDraftToolbarGradientIndex by mutableIntStateOf(0)
    var profileDraftOmniboxLoadingStyle by mutableStateOf(DEFAULT_PAGE_LOADING_STYLE)
    var offlineSaveDialogPage by mutableStateOf<MilaOfflinePage?>(null)
    private data class PendingFileChooserRequest(
        val tabId: String,
        val callback: ValueCallback<Array<Uri>>,
        val params: WebChromeClient.FileChooserParams
    )
    private var pendingFileChooserRequest: PendingFileChooserRequest? = null
    private val fileChooserCameraRequestCode = 65516
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var fileChooserTabId: String? = null
    private var fullscreenVideoView: View? = null
    private var fullscreenVideoCallback: WebChromeClient.CustomViewCallback? = null
    private var fullscreenVideoTabId: String? = null
    private var originalDecorSystemUiVisibility = 0
    private var fullscreenOriginalDecorBackground: android.graphics.drawable.Drawable? = null
    private var hadFullscreenWindowFlag = false
    private var hadKeepScreenOnFlag = false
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
        get() = sheet == MilaSheet.PAGE_CONTEXT_MENU ||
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
            // The :private process may retain cache files from a previous
            // session. Delete them on I/O before enabling any new private transfer.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val ready = runCatching {
                    val directory = privateDownloadDirectory()
                    directory.deleteRecursively() || !directory.exists()
                }.getOrDefault(false)
                privateDownloadStorageReady.complete(ready)
                withContext(Dispatchers.Main) {
                    if (!ready && !activity.isFinishing && !activity.isDestroyed) {
                        toastText = "Private download storage could not be reset; downloads remain unavailable for this session."
                    }
                }
            }
            createTabInternal("private", "about:blank", true, "private")
        } else {
            privateDownloadStorageReady.complete(true)
            loadPreferences()
            deletePendingProfileStores()
            loadProfiles()
            loadTabs()
            loadRecentlyClosedTabs()
            cleanupOrphanedTabPreviews()
            loadCollections()
            if (profiles.none { it.id == "personal" || it.isDefault }) {
                profiles.add(0, BrowserProfile("personal", "Personal", MilaTokens.Colors.defaultAccent.toArgb(), "mila_profile_personal", true))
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
        startNetworkReconnectMonitor()
        loadAdBlockRules()
    }

    private fun startNetworkReconnectMonitor() {
        if (networkReconnectRegistered) return
        val connectivity = activity.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                webViewUpdateHandler.post { reloadFailedTabsOnReconnect() }
            }
        }
        runCatching {
            connectivity.registerDefaultNetworkCallback(callback)
            networkReconnectCallback = callback
            networkReconnectRegistered = true
        }
    }

    private fun stopNetworkReconnectMonitor() {
        val callback = networkReconnectCallback as? android.net.ConnectivityManager.NetworkCallback ?: return
        runCatching {
            activity.getSystemService(android.net.ConnectivityManager::class.java)
                ?.unregisterNetworkCallback(callback)
        }
        networkReconnectCallback = null
        networkReconnectRegistered = false
    }

    /** Reload pages that failed because the device was offline once a network returns. */
    private fun reloadFailedTabsOnReconnect() {
        if (activity.isFinishing || activity.isDestroyed) return
        val failedTabs = tabs.filter { tab ->
            val message = tab.errorMessage
            !tab.loading && !message.isNullOrBlank() &&
                (message.startsWith("net::") || message.contains("took too long", ignoreCase = true))
        }
        if (failedTabs.isEmpty()) return
        failedTabs.forEach { tab ->
            failedMainFrameLoads.remove(tab.id)
            val view = webViews[tab.id]
            if (view != null) {
                refreshingPageTabIds.add(tab.id)
                if (activeTabId == tab.id) syncPageRefreshActive()
                schedulePageRefreshStuckGuard(tab.id)
                setTabPageProgress(tab.id, 5)
                updateTab(tab.id) { it.copy(loading = true, progress = 5, errorMessage = null) }
                runCatching { view.reload() }.onFailure { error ->
                    removingPageRefreshState(tab.id)
                    updateTab(tab.id) {
                        it.copy(
                            loading = false,
                            progress = 0,
                            errorMessage = error.message ?: "This page could not be reloaded"
                        )
                    }
                }
                schedulePageLoadWatchdog(tab.id, view)
            } else {
                updateTab(tab.id) {
                    it.copy(
                        loading = true,
                        progress = 0,
                        errorMessage = null,
                        webViewGeneration = it.webViewGeneration + 1
                    )
                }
            }
        }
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
                scheduleWebViewUpdates("content-blocker-css") { _, view ->
                    applyAdBlockCosmetics(view, view.url)
                }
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
                    scheduleWebViewUpdates("adblock-refresh") { _, view ->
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
            // resumeTimers() is process-global and wakes every profile's inactive
            // WebView. Resume only this selected renderer.
            runCatching { view.onResume() }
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
            // Do not wait on postVisualStateCallback: that synchronously waits for
            // the renderer and is a known freeze source on heavy pages.
            view.invalidate()
            view.postInvalidateOnAnimation()
            view.sendAccessibilityEvent(
                android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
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
        // A profile/tab sheet can take focus without pausing the Activity.
        // Do not discard an outgoing tab snapshot during that transition.
        logPreviewLifecycle(if (hasFocus) "WINDOW_FOCUSED" else "WINDOW_FOCUS_LOST")
    }

    private fun cancelPendingPreviewCaptures() {
        previewCaptureRunnables.values.toList().forEach(webViewUpdateHandler::removeCallbacks)
        previewCaptureRunnables.clear()
        previewCaptureJobs.values.toList().forEach { it.cancel() }
        previewCaptureJobs.clear()
        previewCaptureOutgoingTabs.clear()
        previewCaptureLastAt.clear()
        previewCaptureLastUrl.clear()
        pendingFileChooserRequest = null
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
        // Snapshot referenced paths on main; directory traversal and file metadata
        // belong on I/O even though this is startup maintenance.
        val referenced = tabs.mapNotNull { it.thumbnailPath }.toSet()
        ioScope.launch {
            val folder = File(activity.filesDir, "tab-previews")
            val orphaned = folder.listFiles()
                ?.filter { it.isFile && it.absolutePath !in referenced }
                .orEmpty()
            orphaned.forEach { file -> runCatching { file.delete() } }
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
        val requestedIds = tabIds.toHashSet()
        if (requestedIds.isEmpty()) return
        val profileId = activeProfileId
        val ids = tabs.asSequence()
            .filter { it.id in requestedIds && it.profileId == profileId && it.isPrivate == privateMode }
            .map { it.id }
            .toList()
        if (ids.isEmpty()) return
        performImportantHapticFeedback()

        // Closing many renderers also schedules snapshots and persistence. Keep
        // the tap callback free and let a small number of closes run per frame.
        val handler = Handler(Looper.getMainLooper())
        var index = 0
        fun closeNextBatch() {
            if (activity.isFinishing || activity.isDestroyed || (privateMode && privateExitStarted)) return
            val end = (index + 2).coerceAtMost(ids.size)
            while (index < end) {
                closeTab(ids[index++], provideFeedback = false)
            }
            if (index < ids.size) handler.postDelayed({ closeNextBatch() }, 16L)
        }
        handler.post { closeNextBatch() }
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
        val requestedIds = tabIds.toHashSet()
        if (requestedIds.isEmpty()) return
        val existingUrls = bookmarks.asSequence()
            .filter { it.profileId == activeProfileId }
            .map { it.url }
            .toMutableSet()
        val additions = tabs.asSequence()
            .filter { it.id in requestedIds && it.profileId == activeProfileId }
            .filter { it.url != "about:blank" && existingUrls.add(it.url) }
            .map { tab ->
                MilaBookmark(UUID.randomUUID().toString(), tab.profileId, tab.title, tab.url, "General")
            }
            .toList()
        if (additions.isNotEmpty()) {
            // Preserve the former add-at-index-zero visual order.
            bookmarks.addAll(0, additions.asReversed())
            persistBookmarks()
            toastText = "${additions.size} tabs bookmarked"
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
        if (closed.webViewStatePath.isNullOrBlank() && closed.id in pendingRecentlyClosedStateCaptures) {
            pendingRecentlyClosedRestoreTabIds[closed.id] = newId
        } else {
            closed.webViewStatePath?.let { statePath ->
                // The recently-closed file is bounded, but storage and Parcel
                // decoding still do not belong in the tab-selection click.
                pendingRecentlyClosedRestoreLoadIds.add(newId)
                ioScope.launch {
                    val savedState = loadRecentlyClosedWebViewState(statePath)
                    runCatching { File(statePath).delete() }
                    withContext(Dispatchers.Main) {
                        pendingRecentlyClosedRestoreLoadIds.remove(newId)
                        if (savedState != null && tabs.any { it.id == newId }) {
                            pendingRestoredWebViewStates[newId] = savedState
                        }
                        if (activeTabId == newId) {
                            boundWebViewHost?.let { host ->
                                lastBoundSelectedTabId = ""
                                bindWebViewHost(host, tabs.firstOrNull { it.id == newId })
                            }
                        }
                    }
                }
            }
        }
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
        withProfileDownloadEngine(profileId) { engine -> engine.refresh() }
    }

    fun refreshDownloadProgress() {
        if (privateMode) return
        val engines = profileDownloadEngines.values.toList()
        if (engines.isNotEmpty()) {
            ioScope.launch {
                engines.forEach { engine -> runCatching { engine.refresh() } }
            }
        }
    }

    fun sitePermissionsForCurrentProfile(): List<MilaSitePermission> =
        if (privateMode) emptyList() else sitePermissionsForProfile(sitePermissions, activeProfileId)

    private fun setStoredLocationPermission(item: MilaSitePermission, allowed: Boolean): Boolean =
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
            if (allowed) permissions.allow(item.origin) else permissions.clear(item.origin)
        }.isSuccess

    fun removeSitePermission(id: String) {
        if (privateMode) return
        val permissionIndex = sitePermissions.indexOfFirst {
            it.id == id && it.profileId == activeProfileId
        }
        if (permissionIndex < 0) return
        val item = sitePermissions.removeAt(permissionIndex)
        persistSitePermissions()

        // ProfileStore lookup and WebView's geolocation store are platform calls.
        // Defer them until after the tap has returned so the row disappears at once.
        if (item.permission == "Location") {
            toastText = "Removing the saved location decision…"
            Handler(Looper.getMainLooper()).postDelayed({
                val revoked = setStoredLocationPermission(item, allowed = false)
                if (sitePermissions.none { it.id == item.id }) {
                    toastText = if (revoked) {
                        "Location decision removed for this profile and origin"
                    } else {
                        "Saved Mila location decision removed; this WebView could not revoke its stored origin permission"
                    }
                }
            }, 48L)
        } else {
            toastText = "Saved site decision removed; Android app permission remains in system Settings"
        }

        offerUndo("Site permission removed", undo = {
            if (profiles.any { it.id == item.profileId } && sitePermissions.none { it.id == item.id }) {
                if (item.permission == "Location") {
                    Handler(Looper.getMainLooper()).postDelayed({
                        setStoredLocationPermission(item, allowed = true)
                    }, 48L)
                }
                sitePermissions.add(permissionIndex.coerceIn(0, sitePermissions.size), item)
                persistSitePermissions()
            }
        })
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
        // Tab previews are already refreshed from the visible page on navigation
        // and scroll-idle. Do not queue a window capture while replacing the screen.
        sheet = MilaSheet.NONE
        screen = target
        isToolbarHiddenByScroll = false
        if (target == MilaScreen.DOWNLOADS && !privateMode) {
            refreshDownloadsForProfile(activeProfileId)
        }
    }

    fun openTabsManager() {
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
            val title = tab.title.ifBlank { tab.url.toUri().host ?: "Mila page" }.trim()
            val launchIntent = Intent(activity, com.milagro.browser.browser.BrowserActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                data = tab.url.toUri()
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
            // Open tabs are deliberately excluded from the omnibox list.
            tabs = emptyList(),
            downloads = downloadsForCurrentProfile()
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
        val tabId = tab.id
        val profileId = tab.profileId
        val pageUrl = tab.url
        val fallbackTitle = tab.title
        val extraction = """
            (function() {
              const clean = n => n ? (n.innerText || n.textContent || '') : '';
              const article = document.querySelector('article,[role="main"],main');
              const candidate = article && clean(article).trim().length > 400
                ? article : (document.body || document.documentElement);
              return JSON.stringify({
                title: document.title || '',
                text: clean(candidate).replace(/\n{3,}/g, '\n\n').trim().slice(0, 300000)
              });
            })();
        """.trimIndent()
        view.evaluateJavascript(extraction) { encoded ->
            if (privateMode || activeTabId != tabId || webViews[tabId] !== view) {
                return@evaluateJavascript
            }
            // JSON decoding and article text normalization can be sizeable for
            // long pages; keep it off the UI callback along with the disk write.
            ioScope.launch {
                val extracted = runCatching {
                    val jsonText = org.json.JSONTokener(encoded ?: "null").nextValue() as? String
                        ?: throw IllegalStateException("No page text returned")
                    val json = JSONObject(jsonText)
                    val content = json.optString("text").trim()
                    if (content.isBlank()) throw IllegalStateException("No readable text found")
                    val title = json.optString("title").takeIf { it.isNotBlank() } ?: fallbackTitle
                    title to content
                }
                if (extracted.isFailure) {
                    withContext(Dispatchers.Main) { toastText = "This page has no readable text" }
                    return@launch
                }

                val (title, content) = extracted.getOrThrow()
                val id = UUID.randomUUID().toString()
                val profileFolder = profileId.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val directory = File(activity.filesDir, "offline_reading/$profileFolder")
                val output = File(directory, "$id.txt")
                val writeFailure = runCatching {
                    if (!directory.exists() && !directory.mkdirs()) {
                        throw IOException("Offline storage is unavailable")
                    }
                    output.writeText(content, Charsets.UTF_8)
                }.exceptionOrNull()
                if (writeFailure != null) {
                    output.delete()
                    withContext(Dispatchers.Main) { toastText = "Couldn't save this page offline" }
                    return@launch
                }

                val evictedPaths = withContext(Dispatchers.Main) {
                    if (privateMode || activity.isFinishing || activity.isDestroyed ||
                        profiles.none { it.id == profileId }
                    ) {
                        null
                    } else {
                        val savedPage = MilaOfflinePage(
                            id = id,
                            profileId = profileId,
                            title = title,
                            url = pageUrl,
                            contentPath = output.absolutePath,
                            savedAt = System.currentTimeMillis()
                        )
                        offlinePages.add(0, savedPage)
                        val removedPaths = mutableListOf<String>()
                        while (offlinePages.size > 100) {
                            removedPaths += offlinePages.removeAt(offlinePages.lastIndex).contentPath
                        }
                        persistOfflinePages()
                        offlineSaveDialogPage = savedPage
                        toastText = "Article text saved offline; images and interactive content are not stored"
                        removedPaths
                    }
                }
                if (evictedPaths == null) {
                    output.delete()
                    return@launch
                }
                evictedPaths.forEach { path -> runCatching { File(path).delete() } }
            }
        }
    }

    fun dismissOfflineSaveDialog() {
        offlineSaveDialogPage = null
    }

    fun viewSavedOfflinePage() {
        val page = offlineSaveDialogPage
        offlineSaveDialogPage = null
        if (page != null) openOfflinePage(page.id)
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
            if (profiles.any { it.id == page.profileId } && offlinePages.none { it.id == page.id }) {
                offlinePages.add(index.coerceIn(0, offlinePages.size), page)
                persistOfflinePages()
            }
        }, commit = {
            ioScope.launch { runCatching { File(page.contentPath).delete() } }
        })
    }

    private fun persistOfflinePages(synchronous: Boolean = false) {
        if (privateMode) return
        val snapshot = offlinePages.take(100).toList()
        persistJsonCollection("offlinePages", snapshot, synchronous) { items ->
            JSONArray().apply {
                items.forEach { page ->
                    put(JSONObject()
                        .put("id", page.id)
                        .put("profile", page.profileId)
                        .put("title", page.title)
                        .put("url", page.url)
                        .put("path", page.contentPath)
                        .put("savedAt", page.savedAt))
                }
            }.toString()
        }
    }

    private fun loadOfflinePages() {
        if (offlinePagesLoaded || offlinePagesLoading || privateMode) return
        offlinePagesLoading = true
        val serialized = prefs.getString("offlinePages", "[]").orEmpty()
        val allowedProfiles = profiles.map { it.id }.toSet()
        ioScope.launch {
            val loadedPages = runCatching {
                val json = JSONArray(serialized)
                val canonicalRoot = activity.filesDir.canonicalFile
                val pages = mutableListOf<MilaOfflinePage>()
                for (index in 0 until json.length().coerceAtMost(100)) {
                    currentCoroutineContext().ensureActive()
                    val item = json.getJSONObject(index)
                    val profileId = item.optString("profile")
                    val path = item.optString("path")
                    if (profileId !in allowedProfiles || path.isBlank()) continue
                    val canonicalFile = File(path).canonicalFile
                    if (
                        !canonicalFile.isFile ||
                        !canonicalFile.path.startsWith(canonicalRoot.path + File.separator)
                    ) continue
                    val url = item.optString("url")
                    if (!isHttpOrHttpsUrl(url)) continue
                    pages += MilaOfflinePage(
                        id = item.optString("id", UUID.randomUUID().toString()),
                        profileId = profileId,
                        title = item.optString("title", canonicalFile.nameWithoutExtension),
                        url = url,
                        contentPath = canonicalFile.absolutePath,
                        savedAt = item.optLong("savedAt", 0L)
                    )
                }
                pages
            }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                offlinePagesLoading = false
                if (activity.isFinishing || activity.isDestroyed || privateMode) return@withContext
                offlinePages.clear()
                offlinePages.addAll(loadedPages)
                offlinePagesLoaded = true
            }
        }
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
        val tabId = tab.id
        val pageUrl = tab.url
        val fallbackTitle = tab.title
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
              if (bestText.length < 300) {
                const paragraphs = Array.from(document.querySelectorAll('p, li'))
                  .map(block => clean(block))
                  .filter(text => text.length >= 40)
                  .join('\n\n');
                if (paragraphs.length > bestText.length) bestText = paragraphs;
              }
              if (bestText.length < 220) {
                const body = document.body || document.documentElement;
                const bodyText = body ? stripNoise(body.cloneNode(true)) : '';
                if (bodyText.length > bestText.length) bestText = bodyText;
              }
              return JSON.stringify({
                ok: bestText.length >= 180,
                title: document.title || '',
                text: bestText.slice(0, 200000)
              });
            })();
        """.trimIndent()
        view.evaluateJavascript(extraction) { encoded ->
            if (tabs.none { it.id == tabId } || webViews[tabId] !== view) return@evaluateJavascript
            ioScope.launch {
                val parsed = runCatching {
                    val jsonText = org.json.JSONTokener(encoded ?: "null").nextValue() as? String
                        ?: throw IllegalStateException("No reader text returned")
                    val json = JSONObject(jsonText)
                    val text = json.optString("text").trim()
                    if (!json.optBoolean("ok", text.length >= 180) || text.isBlank()) {
                        throw IllegalStateException("This page has no readable article text")
                    }
                    MilaReaderDocument(
                        title = json.optString("title").takeIf { it.isNotBlank() } ?: fallbackTitle,
                        url = pageUrl,
                        text = text
                    )
                }
                withContext(Dispatchers.Main) {
                    if (activity.isFinishing || activity.isDestroyed || activeTabId != tabId ||
                        tabs.none { it.id == tabId } || webViews[tabId] !== view
                    ) return@withContext
                    parsed.onSuccess { document ->
                        readerDocument = document
                        sheet = MilaSheet.NONE
                        screen = MilaScreen.READER
                    }.onFailure {
                        toastText = "Reader Mode isn't available for this page"
                    }
                }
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
    private var privateProviderCleanupCompleted = false
    private var privateDownloadFilesCleanupCompleted = true

    fun exitPrivateMode() {
        if (!privateMode || privateExitStarted) return
        privateExitStarted = true
        val pendingDownloadPreparations = privateDownloadPreparationJobs.values.toList()
        clearPrivateDownloadStorage(deleteFiles = false)
        downloads.clear()
        privateProviderCleanupCompleted = false
        privateDownloadFilesCleanupCompleted = false

        // Private download folders can contain large files. Keep the browser
        // responsive while deleting them, but do not mark exit clean until this
        // and the WebView provider cleanup have both completed.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // Wait for startup cleanup before doing a final delete. An in-flight
            // startup delete must never finish after this session-exit cleanup.
            runCatching { privateDownloadStorageReady.await() }
            // Do not delete before an in-flight mkdirs() call has returned: that
            // would let a cancelled preparation recreate the private folder after
            // cleanup had already reported success.
            pendingDownloadPreparations.forEach { preparation -> preparation.join() }
            val downloadFilesDeleted = runCatching {
                val directory = privateDownloadDirectory()
                directory.deleteRecursively() || !directory.exists()
            }.getOrDefault(false)
            withContext(Dispatchers.Main) {
                privateDownloadFilesCleanupCompleted = downloadFilesDeleted
                if (!downloadFilesDeleted) {
                    toastText = "Private downloads could not be fully removed. The next private launch will retry cleanup."
                }
                finishPrivateExitIfReady()
            }
        }

        // A WebView provider callback must not be able to trap the user in Private Mode.
        // If full cleanup stalls, the timeout closes this Activity; the next private
        // launch still repeats the provider cleanup gate before creating a WebView.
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
                privateProviderCleanupCompleted = true
                finishPrivateExitIfReady()
            }
        }

        val viewsToClear = webViews.toList()
        var nextViewIndex = 0
        fun clearNextWebViewBatch() {
            // If the timeout has already finished this Activity, dispose() owns
            // the remaining renderer teardown and startup repeats provider cleanup.
            if (activity.isFinishing || activity.isDestroyed) return
            val endIndex = (nextViewIndex + 2).coerceAtMost(viewsToClear.size)
            while (nextViewIndex < endIndex) {
                val (tabId, view) = viewsToClear[nextViewIndex++]
                if (webViews[tabId] !== view) continue
                try {
                    view.stopLoading()
                    view.clearHistory()
                    view.clearFormData()
                    view.clearCache(true)
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view.destroy()
                } catch (_: Throwable) { }
                webViews.remove(tabId)
                originalUserAgents.remove(tabId)
            }
            if (nextViewIndex < viewsToClear.size) {
                privateExitHandler.postDelayed({ clearNextWebViewBatch() }, 16L)
            } else {
                webViews.clear()
                originalUserAgents.clear()
                beginPrivateProviderCleanup(finishAfterCleanup)
            }
        }

        privateExitHandler.post { clearNextWebViewBatch() }
    }

    private fun beginPrivateProviderCleanup(finishAfterCleanup: () -> Unit) {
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
            // Do not substitute legacy WebStorage APIs: they do not guarantee
            // removal of installed service workers. Startup still verifies the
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
        if (url != "about:blank" &&
            !tabCreationGate.accept(profileId, url, privateMode, android.os.SystemClock.elapsedRealtime())
        ) return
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
        syncPageRefreshActive()
        activeTabIdsByProfile[profileId] = tab.id
    }

    fun selectTab(tabId: String, recordBackHistory: Boolean = true, preserveSheet: Boolean = false) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (recordBackHistory && tabId != activeTabId) {
            val updatedHistory = updateTabVisitHistoryForSelection(
                tabVisitHistory, activeTabId, tabId, MAX_TAB_VISIT_HISTORY
            )
            tabVisitHistory.clear()
            tabVisitHistory.addAll(updatedHistory)
        }
        // Switching tabs is a visibility-only operation. Do not run PixelCopy
        // or thumbnail decoding on the selection path; the cached preview stays
        // visible and a new one is captured after the page settles.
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
                            title = liveTitle
                        )
                    }
                }
            }
        }
        activeTabIdsByProfile[activeProfileId] = activeTabId
        activeTabId = tab.id
        activeProfileId = tab.profileId
        syncPageRefreshActive()
        activeTabIdsByProfile[tab.profileId] = tab.id
        screen = MilaScreen.BROWSER
        isToolbarHiddenByScroll = false
        if (!preserveSheet && sheet != MilaSheet.PAGE_CONTEXT_MENU) {
            sheet = MilaSheet.NONE
        }
        if (!privateMode) persistActiveTabSelection()
    }

    fun requestCloseTab(tabId: String) {
        closeTabReturnsToProfiles = sheet == MilaSheet.PROFILES
        if (confirmCloseTabs && dialogsEnabled) {
            pendingCloseTabId = tabId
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
        failedMainFrameLoads.remove(tabId)
        if (pullRefreshTabId == tabId) pullRefreshTabId = null
        if (provideFeedback) performImportantHapticFeedback()
        if (pageContextMenu?.tabId == tabId) {
            pageContextMenu = null
            if (sheet == MilaSheet.PAGE_CONTEXT_MENU) sheet = MilaSheet.NONE
        }
        val wasActive = activeTabId == tabId
        refreshingPageTabIds.remove(tabId)
        syncPageRefreshActive()
        val openerId = tab.openerTabId
        removeTabFromVisitHistory(tabId)
        tabs.indices.forEach { index ->
            if (tabs[index].openerTabId == tabId) tabs[index] = tabs[index].copy(openerTabId = null)
        }
        tabCreationGate.reset()
        previewCaptureVersions[tabId] = (previewCaptureVersions[tabId] ?: 0L) + 1L
        previewCaptureJobs.remove(tabId)?.cancel()
        val previousPreview = tab.thumbnailPath?.let(::File)
        val closingWebView = webViews[tabId]
        // Prefer the live document URL/title when a page redirected or updated
        // its SPA route after the tab record was last written.
        val liveUrl = closingWebView?.url
            ?.takeIf { it.isNotBlank() && it != "about:blank" }
        // tab.url is updated on navigation start and SPA route changes, so it is
        // the user-visible address. Fall back to the live document only when the
        // tab record has no HTTP(S) URL yet.
        val recentUrl = tab.url.takeIf { isHttpOrHttpsUrl(it) } ?: liveUrl ?: tab.url
        val recentTitle = closingWebView?.title
            ?.takeIf { it.isNotBlank() && it != recentUrl }
            ?: tab.title
        // Only HTTP(S) pages can be restored in the recent list; keeping the same
        // predicate for recording, persistence and loading prevents entries that
        // silently disappear after an app restart.
        val hasClosedPage = isHttpOrHttpsUrl(recentUrl)
        val captureRecentlyClosedState = !privateMode && hasClosedPage &&
            closingWebView != null
        if (!privateMode && hasClosedPage) {
            recentlyClosedTabs.add(0, tab.copy(
                url = recentUrl,
                title = recentTitle,
                thumbnailPath = null,
                loading = false,
                canGoBack = false,
                canGoForward = false,
                webViewStatePath = null
            ))
            while (recentlyClosedTabs.size > 20) {
                val discarded = recentlyClosedTabs.removeAt(recentlyClosedTabs.lastIndex)
                discarded.webViewStatePath?.let { path ->
                    ioScope.launch { deleteRecentlyClosedWebViewState(path) }
                }
            }
            persistRecentlyClosedTabs()
        }
        if (captureRecentlyClosedState) {
            // Render the next tab first. The WebView snapshot happens after the
            // close action has already updated the visible tab manager.
            pendingRecentlyClosedStateCaptures.add(tabId)
            captureRecentlyClosedWebViewStateAsync(tabId, closingWebView!!)
        } else if (closingWebView != null) {
            // Let the close animation and next-tab selection render before asking
            // Chromium to stop and destroy this renderer.
            scheduleWebViewDestroy(tabId, closingWebView)
        }
        tabs.removeAll { it.id == tabId }
        tabProgressStates.remove(tabId)
        if (activeTabIdsByProfile[tab.profileId] == tabId) activeTabIdsByProfile.remove(tab.profileId)
        if (previousPreview != null) ioScope.launch { previousPreview.delete() }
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
                syncPageRefreshActive()
                activeTabIdsByProfile[next.profileId] = next.id
            }
            return
        }
        if (wasActive) {
            val nextId = resolveBackTabId(tabs.toList(), tabId, tab.profileId, false, openerId, tabVisitHistory)
                ?: tabs.firstOrNull { it.profileId == tab.profileId && !it.isPrivate }?.id
            if (nextId != null) {
                removeTabFromVisitHistory(nextId)
                selectTab(nextId, recordBackHistory = false, preserveSheet = true)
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
            syncPageRefreshActive()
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
                    .putExtra("private_scripts", privateScriptsPayload())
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
            }
            activity.startActivity(Intent.createChooser(intent, "Share link"))
        }.onFailure { toastText = "Couldn't share this link" }
    }

    fun playContextVideo() {
        val target = contextMenuTarget("Video") ?: return
        val data = target.first
        val view = webViews[data.tabId]
        if (view == null) {
            openContextInCurrentTab("Video")
            return
        }
        val script = "(function(){const target=" + JSONObject.quote(target.second) +
            ";const nodes=Array.from(document.querySelectorAll('video'));" +
            "const video=nodes.find(v=>v.currentSrc===target||v.src===target||" +
            "Array.from(v.querySelectorAll('source')).some(s=>s.src===target));" +
            "if(!video)return false;try{video.controls=true;const p=video.play();if(p&&p.catch)p.catch(()=>{});return true;}" +
            "catch(e){return false;}})();"
        dismissPageContextMenu()
        view.evaluateJavascript(script) { result ->
            if (result != "true" && tabs.any { it.id == data.tabId }) {
                selectTab(data.tabId)
                navigate(target.second)
            }
        }
    }

    fun downloadContextResource(kind: String) {
        val data = pageContextMenu ?: return
        val owner = tabs.firstOrNull { it.id == data.tabId } ?: return
        val url = when (kind) {
            "Video" -> data.videoUrl
            "Image" -> data.imageUrl
            else -> data.linkUrl ?: data.imageUrl ?: data.videoUrl
        }?.takeIf { isHttpOrHttpsUrl(it) } ?: return
        val mime = when (kind) {
            "Video" -> "video/*"
            "Image" -> "image/*"
            else -> null
        }
        val userAgent = webViews[owner.id]?.settings?.userAgentString
        dismissPageContextMenu()
        startDownload(owner.id, url, userAgent, null, mime)
    }

    fun switchProfile(profileId: String) {
        if (privateMode) return
        val switchingProfile = profileId != activeProfileId
        if (switchingProfile) rememberCurrentTabForBack()
        // A profile switch must stay lightweight: no screenshot capture and no
        // page reload. Each profile keeps its live WebView/document in memory.
        val targetProfile = profiles.firstOrNull { it.id == profileId } ?: return
        if (!canOpenIsolatedProfile(targetProfile, profileIsolationAvailable)) {
            toastText = "This Android System WebView cannot open isolated profiles. Update WebView and try again."
            return
        }
        if (activeTabId.isNotBlank() && tabs.any { it.id == activeTabId && it.profileId == activeProfileId }) {
            activeTabIdsByProfile[activeProfileId] = activeTabId
        }
        activeProfileId = profileId
        val rememberedId = activeTabIdsByProfile[profileId]
        val existing = tabs.firstOrNull { it.id == rememberedId && it.profileId == profileId }
            ?: tabs.firstOrNull { it.profileId == profileId }
        val createdTab = existing == null
        if (existing != null) {
            activeTabId = existing.id
            syncPageRefreshActive()
            activeTabIdsByProfile[profileId] = existing.id
        } else {
            createTabInternal(profileId, "about:blank", false, webNameFor(profileId))
        }
        // Selecting an existing profile is a small active-map update, not a full
        // serialization of every tab on the click's critical path.
        if (createdTab) persistTabs() else persistActiveTabSelection()
        // persistTabs()/persistActiveTabSelection() already commit the active IDs.
        if (sheet != MilaSheet.PROFILES && sheet != MilaSheet.PAGE_CONTEXT_MENU) {
            sheet = MilaSheet.NONE
        }
        if (switchingProfile && profileSwitchSoundEnabled) {
            // Audio setup is outside the click's critical path.
            activity.window.decorView.post { playProfileSwitchSound() }
        }
    }

    fun createProfile(
        name: String,
        accent: Int,
        iconKey: String = "person",
        iconOrbEnabled: Boolean = true,
        groupIconKey: String = "folder",
        toolbarGradientIndex: Int = activeToolbarGradientIndex,
        omniboxLoadingStyle: String = activeOmniboxLoadingStyle
    ) {
        if (privateMode) return
        if (!profileIsolationAvailable || !WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            profileIsolationAvailable = false
            toastText = "This Android System WebView does not support isolated profiles"
            return
        }
        val id = UUID.randomUUID().toString()
        profiles.add(BrowserProfile(
            id, name.ifBlank { "Profile " + (profiles.size + 1) }, accent, "mila_profile_" + id,
            tabPreviewSize = activeTabPreviewSize,
            toolbarDensity = activeToolbarDensity,
            toolbarGradientIndex = toolbarGradientIndex.coerceIn(0, milaGradients.lastIndex),
            toolbarShowBack = activeToolbarShowBack,
            toolbarShowPageIcon = activeToolbarShowPageIcon,
            toolbarShowReload = activeToolbarShowReload,
            iconKey = iconKey,
            iconOrbEnabled = iconOrbEnabled,
            groupIconKey = groupIconKey.takeIf { it in profileIconKeys } ?: "folder",
            omniboxLoadingStyle = normalizePageLoadingStyle(omniboxLoadingStyle)
        ))
        persistProfiles()
        switchProfile(id)
    }

    fun openProfileEditor(profile: BrowserProfile? = null) {
        if (privateMode) {
            toastText = "Profile management is unavailable in Private Mode."
            return
        }
        if (profile == null && !profileIsolationAvailable) {
            toastText = "Adding profiles needs Android System WebView with isolated-profile support. Update WebView and reopen Mila Browse."
            return
        }
        if (profile != null && !canEditProfile(profile, profileIsolationAvailable)) {
            toastText = "This profile cannot be edited by the installed WebView provider. Update Android System WebView and try again."
            return
        }
        profileEditorReturnsToProfiles = sheet == MilaSheet.PROFILES
        profileEditorId = profile?.id
        profileDraftName = profile?.name.orEmpty()
        profileDraftAccent = if (profile == null) activePaletteIndex else {
            paletteIndexForAccent(profile.accent, activePaletteIndex)
        }
        profileDraftIconKey = profile?.iconKey ?: "person"
        profileDraftIconOrbEnabled = profile?.iconOrbEnabled ?: true
        profileDraftGroupIconKey = profile?.groupIconKey?.takeIf { it in profileIconKeys } ?: "folder"
        profileDraftToolbarGradientIndex = profile?.toolbarGradientIndex
            ?.takeIf { it in milaGradients.indices } ?: activeToolbarGradientIndex
        profileDraftOmniboxLoadingStyle = profile?.omniboxLoadingStyle
            ?.takeIf { it in pageLoadingStyleOptions } ?: activeOmniboxLoadingStyle
        sheet = MilaSheet.PROFILE_EDITOR
    }

    fun saveProfileDraft() {
        val color = milaPalettes[profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
        val id = profileEditorId
        if (id == null) {
            if (!profileIsolationAvailable) {
                toastText = "Adding profiles needs Android System WebView with isolated-profile support."
                return
            }
            createProfile(
                profileDraftName,
                color,
                profileDraftIconKey,
                profileDraftIconOrbEnabled,
                profileDraftGroupIconKey,
                profileDraftToolbarGradientIndex,
                profileDraftOmniboxLoadingStyle
            )
        } else {
            val profile = profiles.firstOrNull { it.id == id } ?: run {
                toastText = "This profile no longer exists."
                return
            }
            if (!canEditProfile(profile, profileIsolationAvailable)) {
                toastText = "This profile cannot be edited by the installed WebView provider. Update Android System WebView and try again."
                return
            }
            updateProfile(
                id,
                profileDraftName,
                color,
                profileDraftIconKey,
                profileDraftIconOrbEnabled,
                profileDraftGroupIconKey,
                profileDraftToolbarGradientIndex,
                profileDraftOmniboxLoadingStyle
            )
        }
        profileEditorId = null
        sheet = if (profileEditorReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        profileEditorReturnsToProfiles = false
        toastText = if (id == null) "Profile created" else "Profile updated"
    }

    fun cancelProfileEditor() {
        profileEditorId = null
        sheet = if (profileEditorReturnsToProfiles) MilaSheet.PROFILES else MilaSheet.NONE
        profileEditorReturnsToProfiles = false
    }

    fun updateProfile(
        id: String,
        name: String,
        accent: Int,
        iconKey: String? = null,
        iconOrbEnabled: Boolean? = null,
        groupIconKey: String? = null,
        toolbarGradientIndex: Int? = null,
        omniboxLoadingStyle: String? = null
    ) {
        val index = profiles.indexOfFirst { it.id == id }
        if (index < 0) return
        profiles[index] = profiles[index].copy(
            name = name.ifBlank { profiles[index].name },
            accent = accent,
            iconKey = iconKey ?: profiles[index].iconKey,
            iconOrbEnabled = iconOrbEnabled ?: profiles[index].iconOrbEnabled,
            groupIconKey = groupIconKey?.takeIf { it in profileIconKeys } ?: profiles[index].groupIconKey,
            toolbarGradientIndex = toolbarGradientIndex?.coerceIn(0, milaGradients.lastIndex)
                ?: profiles[index].toolbarGradientIndex,
            omniboxLoadingStyle = omniboxLoadingStyle?.let(::normalizePageLoadingStyle)
                ?: profiles[index].omniboxLoadingStyle
        )
        persistProfiles()
    }

    fun deleteProfile(id: String) {
        if (privateMode) return
        val profile = profiles.firstOrNull { it.id == id } ?: return
        if (!canDeleteProfile(profile, profiles.size)) return
        performImportantHapticFeedback()
        // The download engine closes after the profile UI has been removed. This
        // avoids doing Fetch queue/database work inside the profile-delete tap.
        Handler(Looper.getMainLooper()).post { closeProfileDownloadEngine(id) }

        // Publish the profile/tab removal first. WebView destruction remains on
        // the main thread, but is staggered after the new tab surface can render.
        val profileTabs = tabs.filter { it.profileId == id }.toList()
        val filesToDelete = mutableListOf<File>()
        profileTabs.forEachIndexed { index, tab ->
            previewCaptureVersions[tab.id] = (previewCaptureVersions[tab.id] ?: 0L) + 1L
            previewCaptureJobs.remove(tab.id)?.cancel()
            tab.thumbnailPath?.let { filesToDelete += File(it) }
            webViews[tab.id]?.let { view ->
                scheduleWebViewDestroy(tab.id, view, delayMillis = 48L + index * 16L)
            }
        }
        tabs.removeAll { it.profileId == id }
        activeTabIdsByProfile.remove(id)
        bookmarks.removeAll { it.profileId == id }
        history.removeAll { it.profileId == id }
        val removedRecentlyClosed = recentlyClosedTabs.filter { it.profileId == id }.toList()
        removedRecentlyClosed.mapNotNull { it.webViewStatePath }.forEach(::deleteRecentlyClosedWebViewState)
        recentlyClosedTabs.removeAll { it.profileId == id }
        val removedOfflinePages = offlinePages.filter { it.profileId == id }.toList()
        removedOfflinePages.forEach { filesToDelete += File(it.contentPath) }
        offlinePages.removeAll { it.profileId == id }
        persistOfflinePages()
        scripts.removeAll { it.profileId == id }
        sitePermissions.removeAll { it.profileId == id }
        val profileFolderName = "profile-" + id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?.let { filesToDelete += File(it, profileFolderName) }
        downloads.removeAll { it.profileId == id }
        profiles.removeAll { it.id == id }
        prefs.edit().remove("bookmarkFolders:$id").apply()
        persistBookmarks()
        persistHistory()
        persistRecentlyClosedTabs()
        persistScripts()
        persistSitePermissions()

        // Filesystem cleanup can be large (especially a profile's download folder).
        // It never belongs in the tap callback.
        val uniqueFiles = filesToDelete.distinctBy { it.absolutePath }
        if (uniqueFiles.isNotEmpty()) {
            ioScope.launch {
                uniqueFiles.forEach { file -> runCatching { file.deleteRecursively() } }
            }
        }

        // ProfileStore deletion waits until the staggered WebView releases have
        // run; otherwise AndroidX WebKit may reject deletion while a Profile is live.
        val profileStoreName = profile.webProfileName
        val profileStoreDelay = 64L + profileTabs.size * 16L
        Handler(Looper.getMainLooper()).postDelayed({
            if (profileIsolationAvailable && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                try {
                    ProfileStore.getInstance().deleteProfile(profileStoreName)
                } catch (_: Throwable) {
                    queueProfileStoreDeletion(profileStoreName)
                }
            } else {
                queueProfileStoreDeletion(profileStoreName)
            }
        }, profileStoreDelay)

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
        // Deleting some other profile must not move the user off the current tab.
        if (tabs.none { it.id == activeTabId && it.profileId == activeProfileId }) {
            val rememberedId = activeTabIdsByProfile[activeProfileId]
            activeTabId = (tabs.firstOrNull { it.id == rememberedId && it.profileId == activeProfileId }
                ?: tabs.first { it.profileId == activeProfileId }).id
        }
        syncPageRefreshActive()
        activeTabIdsByProfile[activeProfileId] = activeTabId
        persistProfiles()
        persistTabs()
        toastText = "${profile.name} deleted"
    }

    fun handleExternalAppLink(rawUrl: String, sourceTabId: String) {
        when {
            shouldBlockExternalAppLinks(externalAppLinkMode) -> {
                toastText = "App link blocked by Mila Browse"
            }
            shouldAskBeforeOpeningExternalApp(externalAppLinkMode) -> {
                pendingExternalAppLink = rawUrl
                pendingExternalAppLinkTabId = sourceTabId
            }
            else -> launchExternalAppLink(rawUrl)
        }
    }

    fun confirmPendingExternalAppLink() {
        val url = pendingExternalAppLink ?: return
        val sourceTabId = pendingExternalAppLinkTabId
        pendingExternalAppLink = null
        pendingExternalAppLinkTabId = null
        if (sourceTabId == null || tabs.none { it.id == sourceTabId }) {
            toastText = "This app link request has expired"
            return
        }
        launchExternalAppLink(url)
    }

    fun dismissPendingExternalAppLink() {
        pendingExternalAppLink = null
        pendingExternalAppLinkTabId = null
        toastText = "Stayed in Mila Browse"
    }

    private fun launchExternalAppLink(rawUrl: String) {
        val parsed = runCatching {
            if (rawUrl.toUri().scheme.equals("intent", ignoreCase = true)) {
                Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, rawUrl.toUri())
            }
        }.getOrNull()
        if (parsed == null) {
            toastText = "This app link couldn't be opened"
            return
        }
        val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
            ?.takeIf(::isHttpOrHttpsUrl)
        val destination = parsed.data
        if (destination == null || destination.scheme.isNullOrBlank()) {
            toastText = "This app link doesn't contain a valid destination"
            return
        }
        val targetPackage = parsed.getPackage()?.takeIf {
            it.matches(Regex("^[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+$"))
        }
        // Rebuild a plain browsable VIEW intent. Keep only a validated package hint
        // from intent://, never its explicit component, selector, flags or extras.
        val safeIntent = Intent(Intent.ACTION_VIEW, destination).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (targetPackage != null) setPackage(targetPackage)
            flags = 0
        }
        runCatching {
            activity.startActivity(safeIntent)
        }.onFailure {
            if (fallbackUrl != null) {
                navigate(fallbackUrl)
            } else {
                toastText = "No app can open this link"
            }
        }
    }

    fun updateExternalAppLinkMode(value: String) {
        externalAppLinkMode = normalizeExternalAppLinkMode(value)
        // This is an app-wide safety preference, not private browsing data.
        prefs.edit().putString("externalAppLinkMode", externalAppLinkMode).apply()
        if (pendingExternalAppLink != null && shouldBlockExternalAppLinks(externalAppLinkMode)) {
            dismissPendingExternalAppLink()
        }
    }

    fun openIntentUrl(input: String) {
        val value = input.trim()
        if (value.isBlank()) return

        // An external VIEW/SHARE intent must take the user back to the browser,
        // not leave a Profiles/Tools/confirmation sheet covering the destination.
        // Cancel any pending close confirmation rather than carrying it across
        // navigation initiated by another app or Android's resolver.
        sheet = MilaSheet.NONE
        pendingCloseTabId = null
        closeTabReturnsToProfiles = false

        val current = activeTab
        if (current == null || current.url == "about:blank") {
            navigate(value)
        } else {
            // The duplicate-tap guard must not swallow this tab, or the link
            // would load over the page the user is reading.
            tabCreationGate.reset()
            val previousTabId = activeTabId
            createTab("about:blank", if (privateMode) "private" else activeProfileId)
            if (activeTabId != previousTabId) navigate(value)
        }
    }

    private fun fallbackPageTitle(url: String): String {
        if (url == "about:blank") return "New tab"
        val host = runCatching { url.toUri().host }.getOrNull()?.removePrefix("www.")
        return host?.takeIf { it.isNotBlank() } ?: "Web page"
    }

    fun navigate(input: String) {
        val tab0 = activeTab
        if (tab0 != null) {
            rendererCrashStoppedTabs.remove(tab0.id)
            rendererCrashTimestamps.remove(tab0.id)
        }
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val target = normalizeAddress(trimmed)
        val tab = activeTab ?: run {
            createTab()
            activeTab ?: return
        }
        stoppedPendingNavigationTabIds.remove(tab.id)
        pendingWebViewLoads.remove(tab.id)
        setTabPageProgress(tab.id, 0)
        updateTab(tab.id) { it.copy(url = target, title = target, loading = true, progress = 0, errorMessage = null) }
        sheet = MilaSheet.NONE
        screen = MilaScreen.BROWSER
        // If this tab already owns a WebView, schedule the navigation on its attached surface.
        // Otherwise BrowserScreen creates it and onWebViewAttached() dispatches the saved URL.
        webViews[tab.id]?.let { view -> loadUrlWhenAttached(tab.id, view, target) }
    }

    /**
     * Stop navigation for the active tab only. Other tabs and their WebViews keep
     * running unchanged.
     */
    fun stopCurrentPageLoading() = stopCurrentPageLoadingInternal(keepToolsOpen = false)

    fun stopCurrentPageLoadingFromProfileTools() =
        stopCurrentPageLoadingInternal(keepToolsOpen = true)

    private fun stopCurrentPageLoadingInternal(keepToolsOpen: Boolean) {
        val tab = activeTab ?: return
        if (!tab.loading) {
            toastText = "No page is currently loading"
            return
        }
        // Cancel both an attached renderer and a URL waiting for WebView
        // creation/attachment; the marker prevents a later attach from replaying.
        stoppedPendingNavigationTabIds.add(tab.id)
        pendingWebViewLoads.remove(tab.id)
        pendingDoNotTrackNavigationUrls.remove(tab.id)
        cancelPageLoadWatchdog(tab.id)
        if (pullRefreshTabId == tab.id) pullRefreshTabId = null
        refreshingPageTabIds.remove(tab.id)
        syncPageRefreshActive()
        setTabPageProgress(tab.id, 0)
        try {
            webViews[tab.id]?.stopLoading()
            updateTab(tab.id) { it.copy(loading = false, progress = 0) }
            if (!keepToolsOpen) sheet = MilaSheet.NONE
            toastText = "Page loading stopped"
        } catch (_: Throwable) {
            updateTab(tab.id) { it.copy(loading = false, progress = 0) }
            if (!keepToolsOpen) sheet = MilaSheet.NONE
            toastText = "Page loading could not be stopped"
        }
    }

    /** Pause currently playing page media without pausing every profile's WebView timers. */
    fun pauseCurrentPageMedia() {
        val tab = activeTab ?: run {
            toastText = "No active page to pause"
            return
        }
        val view = webViews[tab.id] ?: run {
            toastText = "The active page is not ready"
            return
        }
        val pauseMediaScript = """
            (function() {
                let paused = 0;
                document.querySelectorAll('video, audio').forEach(function(media) {
                    try {
                        if (!media.paused) {
                            media.pause();
                            paused += 1;
                        }
                    } catch (_) {}
                });
                return paused;
            })();
        """.trimIndent()
        try {
            view.evaluateJavascript(pauseMediaScript) { encodedCount ->
                if (activeTabId != tab.id || webViews[tab.id] !== view) return@evaluateJavascript
                val pausedCount = encodedCount?.trim()?.trim('"')?.toIntOrNull() ?: 0
                toastText = if (pausedCount > 0) {
                    if (pausedCount == 1) "Page media paused" else "$pausedCount media items paused"
                } else {
                    "No playing audio or video on this page"
                }
            }
        } catch (_: Throwable) {
            toastText = "Page media could not be paused"
        }
    }

    /**
     * Clear WebView's application-wide HTTP resource cache.
     * Android documents WebView.clearCache(true) as shared across every WebView
     * in this app, including named profiles. Cookies and site storage are untouched.
     */
    fun clearWebViewResourceCache() {
        if (webViewCacheClearInProgress || activity.isFinishing || activity.isDestroyed) return
        webViewCacheClearInProgress = true
        toastText = if (privateMode) "Clearing Private session cache…" else "Clearing temporary cache…"
        Handler(Looper.getMainLooper()).post {
            var temporaryView: WebView? = null
            try {
                // In Private Mode this process owns only the Private session, so
                // clearCache clears Private cache and never touches profiles.
                val view = webViews[activeTabId]
                    ?: webViews.values.firstOrNull()
                    ?: WebView(activity).also { temporaryView = it }
                view.clearCache(true)
                performImportantHapticFeedback()
                toastText = if (privateMode) "Private session cache cleared" else "Temporary cache cleared"
            } catch (_: Throwable) {
                toastText = if (privateMode) "Private session cache could not be cleared" else "Temporary cache could not be cleared"
            } finally {
                runCatching { temporaryView?.destroy() }
                webViewCacheClearInProgress = false
            }
        }
    }

    fun canActiveWebViewScrollUp(): Boolean {
        val tab = activeTab ?: return true
        if (pageRefreshActive) return true
        if (webViews[tab.id] == null) return true
        // Never call WebView.canScrollVertically() on every touch MOVE. It crosses
        // the renderer boundary on some providers and stalls gesture handling.
        // The WebView scroll listener keeps this value fresh without IPC.
        val pageCanScrollUp = (lastKnownScrollY[tab.id] ?: 0) > 0
        val probe = pullRefreshPageProbes[tab.id]
        val lastScrollAt = lastPageScrollAt[tab.id]
        val recentlyConsumedScroll = lastScrollAt != null &&
            android.os.SystemClock.uptimeMillis() - lastScrollAt <
                CHROME_PULL_TO_REFRESH_SCROLL_COOL_OFF_MILLIS
        return shouldBlockMilaPullRefresh(
            childCanScrollUp = pageCanScrollUp,
            javascriptEnabled = websiteJavaScriptEnabled,
            pageProbeAvailable = probe != null,
            pageAllowsRefresh = probe?.blocksRefresh() == false,
            recentPageScroll = recentlyConsumedScroll
        )
    }

    fun resetActivePullRefreshProbe() {
        activeTabId.takeIf { it.isNotBlank() }?.let { tabId ->
            pullRefreshPageProbes[tabId]?.resetForTouchStart()
            // A fresh gesture may start pulling again even after the previous
            // scroll cooldown. Only scrolls during this gesture should block it.
            lastPageScrollAt.remove(tabId)
        }
    }

    private fun configurePullRefreshProbe(tabId: String, view: WebView) {
        val probe = MilaPullRefreshPageProbe()
        pullRefreshPageProbes[tabId] = probe
        view.addJavascriptInterface(probe, "MilaPullRefreshProbe")
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                pullRefreshScriptHandlers[tabId] = WebViewCompat.addDocumentStartJavaScript(
                    view,
                    MILA_PULL_REFRESH_PROBE_SCRIPT,
                    setOf("http://*", "https://*")
                )
            }
        }
    }

    private fun removePullRefreshProbe(tabId: String, view: WebView? = webViews[tabId]) {
        pullRefreshScriptHandlers.remove(tabId)?.let { handler -> runCatching { handler.remove() } }
        pullRefreshPageProbes.remove(tabId)
        if (view != null) runCatching { view.removeJavascriptInterface("MilaPullRefreshProbe") }
    }

    /** Unified entry point for the toolbar button, menu, shortcut and pull gesture. */
    fun reload() {
        val tab = activeTab ?: return
        if (tab.url == "about:blank" || tab.url.isBlank()) {
            performPageRefresh(tab, fromPullGesture = false)
            return
        }
        // The toolbar reload shares the pull-to-refresh morph indicator.
        if (!pullToRefresh()) performPageRefresh(tab, fromPullGesture = false)
    }

    /** Only a user-initiated edge pull owns the expressive refresh morph. */
    fun pullToRefresh(): Boolean {
        val tab = activeTab ?: return false
        if (tab.url == "about:blank" || tab.url.isBlank()) return false
        if (pageRefreshActive && pullRefreshTabId != tab.id) return false
        val hadActivePull = pullRefreshTabId == tab.id
        pullRefreshTabId = tab.id
        val accepted = performPageRefresh(tab, fromPullGesture = true)
        if (!accepted && !hadActivePull && pullRefreshTabId == tab.id) {
            pullRefreshTabId = null
        }
        if (accepted) performImportantHapticFeedback()
        return accepted
    }

    private fun performPageRefresh(tab: BrowserTab, fromPullGesture: Boolean): Boolean {
        rendererCrashStoppedTabs.remove(tab.id)
        rendererCrashTimestamps.remove(tab.id)
        val wasStoppedBeforeCommit = stoppedPendingNavigationTabIds.remove(tab.id)
        val view = webViews[tab.id]
        cancelPageLoadWatchdog(tab.id)
        if (view != null) {
            // Restart even when another refresh was already running. The previous
            // guard did an early return and left pull-refresh visually dead.
            refreshingPageTabIds.add(tab.id)
            syncPageRefreshActive()
            schedulePageRefreshStuckGuard(tab.id)
            if (shouldLoadStoppedPendingNavigation(wasStoppedBeforeCommit, view.url, tab.url)) {
                // This WebView exists but never committed the requested URL.
                // Queue the original URL instead of reloading its about:blank page.
                setTabPageProgress(tab.id, 0)
                updateTab(tab.id) {
                    it.copy(
                        loading = true,
                        progress = 0,
                        errorMessage = it.errorMessage
                            ?.takeIf { message -> message.startsWith("net::") }
                    )
                }
                loadUrlWhenAttached(tab.id, view, tab.url)
                schedulePageLoadWatchdog(tab.id, view)
            } else {
                setTabPageProgress(tab.id, 5)
                updateTab(tab.id) {
                    it.copy(
                        loading = true,
                        progress = 5,
                        errorMessage = it.errorMessage
                            ?.takeIf { message -> message.startsWith("net::") }
                    )
                }
                runCatching { view.reload() }.onFailure { error ->
                    cancelPageLoadWatchdog(tab.id)
                    removingPageRefreshState(tab.id)
                    updateTab(tab.id) {
                        it.copy(
                            loading = false,
                            progress = 0,
                            errorMessage = error.message ?: "This page could not be refreshed"
                        )
                    }
                }
                schedulePageLoadWatchdog(tab.id, view)
            }
            return true
        }
        // There is no live renderer to keep the swipe spinner attached to.
        // Let the normal tab loading indicator represent WebView recreation.
        refreshingPageTabIds.remove(tab.id)
        syncPageRefreshActive()
        if (fromPullGesture && pullRefreshTabId == tab.id) pullRefreshTabId = null
        setTabPageProgress(tab.id, 0)
        updateTab(tab.id) {
            it.copy(
                loading = true,
                progress = 0,
                errorMessage = it.errorMessage
                    ?.takeIf { message -> message.startsWith("net::") },
                webViewGeneration = it.webViewGeneration + 1
            )
        }
        // The stable FrameLayout host observes the new generation and creates a
        // replacement renderer without replacing the host or any other live tab.
        sheet = MilaSheet.NONE
        screen = MilaScreen.BROWSER
        return false
    }

    fun updateHomePageMode(value: String) {
        val normalized = value.takeIf { it in setOf("Home", "New tab", "Start page", "History") } ?: "Home"
        homePageMode = normalized
        persistSetting("homePageMode", normalized)
    }

    fun updateStartPageUrl(value: String) {
        startPageUrl = value.trim()
        persistSetting("startPageUrl", startPageUrl)
    }

    fun goHome() {
        when (homePageMode) {
            "History" -> {
                navigateToScreen(MilaScreen.HISTORY)
                return
            }
            "New tab" -> {
                sheet = MilaSheet.NONE
                if (privateMode) {
                    createTabInternal("private", "about:blank", true, "private")
                    screen = MilaScreen.BROWSER
                } else {
                    createTab("about:blank")
                }
                return
            }
            "Start page" -> {
                val raw = startPageUrl.trim()
                if (raw.isBlank()) {
                    toastText = "Add a Start page URL in Settings > Search & home"
                    sheet = MilaSheet.NONE
                    screen = MilaScreen.SETTINGS
                    return
                }
                val startUrl = if (raw.contains("://")) raw else "https://$raw"
                if (isHttpOrHttpsUrl(startUrl)) {
                    sheet = MilaSheet.NONE
                    screen = MilaScreen.BROWSER
                    navigate(startUrl)
                    return
                }
                toastText = "The Start page URL is not valid. Use http or https."
                return
            }
        }
        val tab = activeTab ?: return
        rendererCrashStoppedTabs.remove(tab.id)
        rendererCrashTimestamps.remove(tab.id)
        setTabPageProgress(tab.id, 0)
        updateTab(tab.id) {
            it.copy(url = "about:blank", title = "New tab", loading = false, progress = 0,
                canGoBack = false, canGoForward = false, errorMessage = null)
        }
        webViews[tab.id]?.let { view -> loadUrlWhenAttached(tab.id, view, "about:blank") }
        sheet = MilaSheet.NONE
        screen = MilaScreen.BROWSER
        isToolbarHiddenByScroll = false
        if (!privateMode) persistTabs()
    }

    fun goBack(): Boolean {
        val view = currentWebView ?: return false
        if (!view.canGoBack()) return false
        view.goBack()
        return true
    }

    fun goForward(): Boolean {
        val view = currentWebView ?: return false
        if (!view.canGoForward()) return false
        view.goForward()
        return true
    }

    private fun showFullscreenVideo(
        tabId: String,
        customView: View,
        callback: WebChromeClient.CustomViewCallback
    ) {
        if (fullscreenVideoView != null) {
            runCatching { callback.onCustomViewHidden() }
            return
        }
        val decor = activity.window.decorView
        val root = decor as? ViewGroup
        if (root == null) {
            runCatching { callback.onCustomViewHidden() }
            return
        }
        fullscreenVideoView = customView
        fullscreenVideoCallback = callback
        fullscreenVideoTabId = tabId
        fullscreenOriginalDecorBackground = decor.background
        hadFullscreenWindowFlag =
            (activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0
        hadKeepScreenOnFlag =
            (activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        activity.window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN or
                android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        decor.setBackgroundColor(android.graphics.Color.BLACK)
        val insetsController = androidx.core.view.WindowInsetsControllerCompat(activity.window, decor)
        insetsController.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        (customView.parent as? ViewGroup)?.removeView(customView)
        customView.setBackgroundColor(android.graphics.Color.BLACK)
        root.addView(
            customView,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        customView.requestFocus()
        isFullscreenVideo = true
    }

    fun enterPictureInPictureIfPlaying() {
        if (!isFullscreenVideo) return
        runCatching {
            val builder = android.app.PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9))
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(true)
            }
            fullscreenVideoView?.let { view ->
                val rect = android.graphics.Rect()
                view.getGlobalVisibleRect(rect)
                if (!rect.isEmpty) builder.setSourceRectHint(rect)
            }
            val params = builder.build()
            activity.enterPictureInPictureMode(params)
        }.onFailure {
            toastText = "Picture-in-picture is unavailable on this device"
        }
    }

    fun hideFullscreenVideo() {
        val view = fullscreenVideoView ?: return
        fullscreenVideoView = null
        fullscreenVideoTabId = null
        val callback = fullscreenVideoCallback
        fullscreenVideoCallback = null
        (view.parent as? ViewGroup)?.removeView(view)
        val decor = activity.window.decorView
        if (hadFullscreenWindowFlag) {
            activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
        if (!hadKeepScreenOnFlag) {
            activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val insetsController = androidx.core.view.WindowInsetsControllerCompat(activity.window, decor)
        insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        decor.background = fullscreenOriginalDecorBackground
        isFullscreenVideo = false
        runCatching { callback?.onCustomViewHidden() }
    }

    /**
     * Browser-level Back for toolbar actions and Android system Back.
     * The active WebView history always wins; only when it is exhausted do we
     * restore a popup opener or the most recently visited eligible tab.
     */
    fun goBackOrPreviousTab(): Boolean {
        if (goBack()) return true
        val current = activeTab ?: return false
        val previousTab = takePreviousTabForBack(current) ?: return false
        if (current.openerTabId == previousTab.id) closeTab(current.id)
        else selectTab(previousTab.id, recordBackHistory = false)
        return true
    }

    /**
     * Leaving a sheet by swipe down or scrim tap runs the same cleanup as Back:
     * deny a pending site permission, cancel close-tab or profile editor, and
     * return Tools panels to their parent sheet.
     */
    fun dismissSheetFromUserGesture() {
        if (sitePermissionDeniesOnSystemBack(sheet)) {
            denySitePermission()
            return
        }
        when (sheet) {
            MilaSheet.PAGE_CONTEXT_MENU -> dismissPageContextMenu()
            MilaSheet.FIND_IN_PAGE -> {
                clearFind()
                sheet = MilaSheet.NONE
            }
            MilaSheet.CLOSE_TAB -> {
                cancelCloseTab()
                sheet = MilaSheet.NONE
            }
            MilaSheet.PROFILE_EDITOR -> {
                cancelProfileEditor()
                sheet = MilaSheet.NONE
            }
            MilaSheet.PROFILE_TOOLS, MilaSheet.TABS_TOOLS, MilaSheet.BROWSER_MENU ->
                sheet = MilaSheet.NONE
            MilaSheet.NONE -> Unit
            else -> sheet = MilaSheet.NONE
        }
    }

    fun handleBack(): Boolean {
        if (isFullscreenVideo) {
            hideFullscreenVideo()
            return true
        }
        if (sheet != MilaSheet.NONE) {
            dismissSheetFromUserGesture()
            return true
        }
        if (screen == MilaScreen.SCRIPTS && isScriptEditorOpen) {
            isScriptEditorOpen = false
            scriptEditorId = null
            return true
        }
        when (screen) {
            MilaScreen.TABS, MilaScreen.SCRIPTS, MilaScreen.SETTINGS,
            MilaScreen.BOOKMARKS, MilaScreen.HISTORY, MilaScreen.DOWNLOADS,
            MilaScreen.SITE_PERMISSIONS, MilaScreen.READER, MilaScreen.READING_LIST -> {
                screen = MilaScreen.BROWSER
                return true
            }
            MilaScreen.BROWSER -> Unit
        }
        if (goBackOrPreviousTab()) return true
        if (privateMode) {
            exitPrivateMode()
            return true
        }
        return false
    }

    /**
     * Called by BrowserScreen after AndroidView creates this tab's WebView.
     * WebView construction is deliberately separate from navigation; the initial URL is delivered only once the view is attached.
     */
    fun onWebViewAttached(tabId: String, view: WebView) {
        val loadCurrentTab = loadCurrentTab@{
            if (webViews[tabId] === view) {
                if (restoredWebViewTabIds.remove(tabId)) {
                    // restoreState has already supplied the browser history and started
                    // restoring its current entry. Do not issue a duplicate loadUrl here.
                    val restoredHistory = view.copyBackForwardList()
                    val restoredItem = restoredHistory.currentItem
                    val restoredUrl = restoredItem?.url?.takeIf { it.isNotBlank() }
                    updateTab(tabId) {
                        it.copy(
                            url = restoredUrl ?: it.url,
                            title = restoredItem?.title?.takeIf { title -> title.isNotBlank() } ?: it.title,
                            canGoBack = restoredHistory.currentIndex > 0,
                            canGoForward = restoredHistory.currentIndex < restoredHistory.size - 1
                        )
                    }
                } else {
                    val currentTab = tabs.firstOrNull { it.id == tabId }
                    val target = currentTab?.url?.takeUnless { it == "about:blank" }
                    if (tabId !in stoppedPendingNavigationTabIds &&
                        !target.isNullOrBlank() && view.url != target
                    ) {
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
                val requestHeaders = doNotTrackRequestHeaders(doNotTrackEnabled, url)
                if (requestHeaders.isEmpty()) view.loadUrl(url) else view.loadUrl(url, requestHeaders)
                schedulePageLoadWatchdog(tabId, view)
            } catch (error: Throwable) {
                cancelPageLoadWatchdog(tabId)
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
     * Detach the selected WebView only when leaving the browser page route.
     * Modal sheets stay above the live browser host, so opening Profiles or Tabs
     * never removes the renderer from its parent or interrupts its document.
     */
    fun unbindWebViewHost() {
        val selectedId = lastBoundSelectedTabId
        val host = boundWebViewHost
        val view = selectedId.takeIf { it.isNotBlank() }?.let(webViews::get)
        if (view != null) {
            view.clearFocus()
            if (view.parent === host) (host as? ViewGroup)?.removeView(view)
            view.visibility = View.INVISIBLE
            view.isFocusable = false
            view.isFocusableInTouchMode = false
            view.isClickable = false
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            pausedWebViewIds.remove(selectedId)
            runCatching { view.onResume() }
        }
        boundWebViewHost = null
        lastBoundSelectedTabId = ""
        lastBoundSelectedWebViewTarget = ""
        lastBoundTabSignature = null
        lastBoundScreen = null
    }

    /**
     * Attach only the selected tab to the visible browser viewport. Other opened
     * tabs remain detached and paused in controller ownership; selecting one
     * reuses its existing WebView, history, document and profile storage.
     */
    fun bindWebViewHost(
        host: android.widget.FrameLayout,
        selectedTab: BrowserTab?
    ) {
        // BrowserScreen already resolved activeTab from controller state. Use that
        // exact object rather than filtering/scanning the entire tabs list again.
        val resolvedTab = selectedTab?.takeIf { it.isPrivate == privateMode }
        val resolvedSelectedId = resolvedTab?.id.orEmpty()
        val selectedWebViewTarget = resolvedTab
            ?.takeIf { webViews[it.id] == null }
            ?.url
            .orEmpty()
        val selectedSignature = resolvedTab?.let { it.id to it.webViewGeneration }
        val currentScreen = screen
        val hostChanged = boundWebViewHost !== host

        if (
            !hostChanged &&
            lastBoundSelectedTabId == resolvedSelectedId &&
            lastBoundSelectedWebViewTarget == selectedWebViewTarget &&
            lastBoundTabSignature == selectedSignature &&
            lastBoundScreen == currentScreen
        ) return

        val previousSelectedTabId = lastBoundSelectedTabId
        boundWebViewHost = host
        lastBoundSelectedTabId = resolvedSelectedId
        lastBoundSelectedWebViewTarget = selectedWebViewTarget
        lastBoundTabSignature = selectedSignature
        lastBoundScreen = currentScreen

        fun deactivateRetainedWebView(
            tabId: String,
            view: WebView
        ) {
            // Keep inactive renderer/document instances cached, but detach their Views
            // from the active host. This prevents stacked invisible Android surfaces;
            // selecting the tab reattaches the same WebView without reloading its page.
            if (shouldDetachInactiveWebViewFromHost(tabId, resolvedSelectedId)) {
                (view.parent as? ViewGroup)?.removeView(view)
            }
            view.clearFocus()
            view.visibility = View.INVISIBLE
            view.isFocusable = false
            view.isFocusableInTouchMode = false
            view.isClickable = false
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            // Pausing inactive renderers is essential: an attached-but-invisible
            // WebView still runs its renderer and competes for CPU/GPU, which is
            // what made pages and the app appear frozen. Resume only on selection.
            pauseWebViewRenderer(tabId, view)
        }

        var deferredOutgoingCleanup: (() -> Unit)? = null
        if (hostChanged) {
            // A host recreation is rare (Activity/window lifecycle). Reconcile all
            // retained views once; ordinary tab and profile switches remain O(1).
            webViews.forEach { (tabId, view) ->
                if (tabId != resolvedSelectedId) {
                    deactivateRetainedWebView(tabId, view)
                }
            }
        } else if (previousSelectedTabId.isNotBlank() &&
            previousSelectedTabId != resolvedSelectedId
        ) {
            val outgoingView = webViews[previousSelectedTabId]
            val incomingExisting = resolvedTab?.let { webViews[it.id] }
            val canCrossFade = outgoingView != null && incomingExisting != null &&
                currentScreen == MilaScreen.BROWSER && resolvedTab != null &&
                incomingExisting.parent !== host &&
                pendingRecentlyClosedRestoreTabIds.values.none { it == resolvedTab.id } &&
                resolvedTab.id !in pendingRecentlyClosedRestoreLoadIds &&
                resolvedTab.id !in rendererCrashStoppedTabs &&
                shouldMaterializeWebViewForTab(true, resolvedTab.isPopup, resolvedTab.url)
            if (canCrossFade) {
                // Keep the outgoing document visible underneath while the incoming
                // live WebView fades in. Removing the old view first exposed the
                // background for a frame and looked like a reload/flash on profile
                // and tab switches.
                val outgoing = outgoingView!!
                deferredOutgoingCleanup = {
                    // Skip cleanup if the user already switched back to this tab.
                    if (webViews[activeTabId] !== outgoing) {
                        deactivateRetainedWebView(previousSelectedTabId, outgoing)
                    }
                }
            } else {
                outgoingView?.let {
                    deactivateRetainedWebView(previousSelectedTabId, it)
                }
            }
        }
        fun flushDeferredOutgoingCleanup() {
            deferredOutgoingCleanup?.invoke()
            deferredOutgoingCleanup = null
        }

        if (currentScreen != MilaScreen.BROWSER) {
            flushDeferredOutgoingCleanup()
            return
        }
        val tab = resolvedTab ?: run {
            flushDeferredOutgoingCleanup()
            return
        }
        if (pendingRecentlyClosedRestoreTabIds.values.any { it == tab.id }) {
            flushDeferredOutgoingCleanup()
            return
        }
        if (tab.id in pendingRecentlyClosedRestoreLoadIds) {
            flushDeferredOutgoingCleanup()
            return
        }
        if (tab.id in rendererCrashStoppedTabs) {
            flushDeferredOutgoingCleanup()
            return
        }

        val existing = webViews[tab.id]
        if (!shouldMaterializeWebViewForTab(
                hasExistingView = existing != null,
                isPopup = tab.isPopup,
                url = tab.url
            )
        ) {
            flushDeferredOutgoingCleanup()
            return
        }

        if (existing == null) {
            flushDeferredOutgoingCleanup()
            if (pendingWebViewMaterializations.add(tab.id)) {
                host.postOnAnimation {
                    pendingWebViewMaterializations.remove(tab.id)
                    if (
                        boundWebViewHost === host &&
                        activeTabId == tab.id &&
                        screen == MilaScreen.BROWSER &&
                        tabs.any { it.id == tab.id && it.webViewGeneration == tab.webViewGeneration }
                    ) {
                        val createdView = try {
                            obtainWebView(tab.id)
                        } catch (error: Throwable) {
                            updateTab(tab.id) {
                                it.copy(
                                    loading = false,
                                    progress = 0,
                                    errorMessage = error.message
                                        ?: "This tab's isolated storage could not be opened"
                                )
                            }
                            return@postOnAnimation
                        }
                        lastBoundSelectedTabId = ""
                        lastBoundSelectedWebViewTarget = ""
                        lastBoundTabSignature = null
                        bindWebViewHost(host, tab)
                        if (webViews[tab.id] === createdView) {
                            onWebViewAttached(tab.id, createdView)
                        }
                    }
                }
            }
            return
        }

        val attachedFresh = existing.parent !== host
        if (attachedFresh) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            host.addView(
                existing,
                android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        existing.visibility = View.VISIBLE
        existing.isFocusable = true
        existing.isFocusableInTouchMode = true
        existing.isClickable = true
        existing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        if (activityResumed) resumeWebViewRenderer(tab.id, existing)
        existing.bringToFront()
        existing.alpha = 1f
        if (attachedFresh && deferredOutgoingCleanup != null) {
            // Draw the incoming document immediately over the outgoing one.
            // Fading from alpha 0 exposed the empty host as a blank screen.
            if (reducedMotionEnabled) {
                flushDeferredOutgoingCleanup()
            } else {
                existing.animate().cancel()
                host.postDelayed({ flushDeferredOutgoingCleanup() }, 90L)
            }
        } else {
            flushDeferredOutgoingCleanup()
        }

        existing.invalidate()
        // VisualStateCallback waits for the renderer to flush a frame; calling it
        // on every tab switch is a known freeze source. Accessibility and preview
        // capture are deferred to a plain post instead.
        existing.post {
            if (webViews[tab.id] !== existing || activeTabId != tab.id ||
                screen != MilaScreen.BROWSER
            ) return@post
            runCatching {
                existing.sendAccessibilityEvent(
                    android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                )
            }
            if (showTabPreviews && !privateMode && sheet == MilaSheet.NONE &&
                activityResumed && existing.isAttachedToWindow && existing.isVisible
            ) {
                scheduleTabPreviewCapture(tab.id, existing, delayMillis = 250L)
            }
        }
    }

    private fun scheduleRestoredWebViewAccessibilityRefresh(
        tabId: String,
        view: WebView,
        source: String
    ) {
        view.postDelayed({
            if (
                webViews[tabId] !== view ||
                activeTabId != tabId ||
                screen != MilaScreen.BROWSER ||
                !activityResumed ||
                !view.isAttachedToWindow ||
                !view.isVisible ||
                view.alpha <= 0f
            ) return@postDelayed

            // API 31's older WebView provider can keep a previously hidden virtual
            // accessibility subtree suppressed after its renderer and URL return.
            // Re-publish only the active view; this does not navigate or recreate it.
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            view.post {
                if (
                    webViews[tabId] !== view ||
                    activeTabId != tabId ||
                    screen != MilaScreen.BROWSER ||
                    !activityResumed ||
                    !view.isAttachedToWindow ||
                    !view.isVisible ||
                    view.alpha <= 0f
                ) return@post

                view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                view.isFocusable = true
                view.isFocusableInTouchMode = true
                view.requestFocus()
                view.sendAccessibilityEvent(
                    android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                )
                view.rootView.sendAccessibilityEvent(
                    android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                )
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d(
                        "MilaBrowseWebView",
                        "ACCESSIBILITY_TREE_REPUBLISHED source=$source tab=$tabId url=${view.url} " +
                            "attached=${view.isAttachedToWindow} shown=${view.isShown} " +
                            "importance=${view.importantForAccessibility} size=${view.width}x${view.height}"
                    )
                }
            }
        }, 380L)
    }

    /**
     * Refresh the existing active page after an in-app Compose destination has
     * covered it. This is especially important for older System WebView providers,
     * which can retain an incomplete virtual accessibility subtree across overlays.
     * The WebView instance, document, scroll position and navigation history are kept.
     */
    fun refreshActiveWebViewAfterOverlay() {
        if (screen != MilaScreen.BROWSER || !activityResumed) return
        val tabId = activeTabId
        val view = webViews[tabId] ?: return
        resumeWebViewRenderer(tabId, view)
        view.post {
            if (webViews[tabId] !== view || activeTabId != tabId || screen != MilaScreen.BROWSER) {
                return@post
            }
            // Invalidate only. Waiting on a renderer visual-state round trip here
            // made sheet dismissal and tab switches janky on slow pages.
            view.invalidate()
            view.postInvalidateOnAnimation()
            view.sendAccessibilityEvent(
                android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            )
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    fun obtainWebView(tabId: String): WebView {
        webViews[tabId]?.let { return it }
        val tab = tabs.firstOrNull { it.id == tabId } ?: error("Tab no longer exists")
        var view: WebView = WebView(activity)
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
                    val owningStoreName = profiles.firstOrNull { it.id == tab.profileId }?.webProfileName
                        ?: webNameFor(tab.profileId)
                    if (tab.webProfileName != owningStoreName) {
                        updateTab(tabId) { it.copy(webProfileName = owningStoreName) }
                    }
                    val namedProfile = ProfileStore.getInstance().getOrCreateProfile(owningStoreName)
                    if (namedProfile.name != owningStoreName) {
                        throw IllegalStateException("WebView profile store could not be created for its owner")
                    }
                    WebViewCompat.setProfile(view, namedProfile.name)
                    val assignedStoreName = WebViewCompat.getProfile(view).name
                    if (!webProfileAssignmentMatches(owningStoreName, assignedStoreName)) {
                        throw IllegalStateException(
                            "WebView attached to '$assignedStoreName' instead of '$owningStoreName'"
                        )
                    }
                    if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                        Log.d(
                            "MilaBrowseWebView",
                            "PROFILE_STORE_VERIFIED tab=$tabId expected=$owningStoreName actual=$assignedStoreName"
                        )
                    }
                } catch (error: Throwable) {
                    // MULTI_PROFILE was advertised, so falling back to WebView's
                    // process-global default store would silently mix Personal with
                    // another profile or make the profile label lie. Fail closed
                    // for every profile rather than opening an unverified WebView.
                    view.destroy()
                    throw IllegalStateException(
                        "The selected profile's isolated WebView store could not be opened; default-store fallback was refused",
                        error
                    )
                }
            } else if (tab.profileId != "personal" &&
                profiles.none { it.id == tab.profileId && it.isDefault }
            ) {
                view.destroy()
                throw IllegalStateException("This Android System WebView does not support isolated profiles")
            }
        }
        // WebView exposes HTML form fields as virtual autofill children. Mark the
        // renderer eligible so the user's installed Android Autofill provider can
        // fill supported forms; Mila never stores passwords itself.
        view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_YES
        val originalUa = view.settings.userAgentString.orEmpty()
        originalUserAgents[tabId] = originalUa
        val desktopEnabled = tab.desktopSite
        view.settings.userAgentString = if (desktopEnabled) desktopSiteUserAgent(originalUa) else originalUa
        view.settings.useWideViewPort = desktopEnabled
        view.settings.loadWithOverviewMode = desktopEnabled
        // Chromium's WebView compositor can otherwise paint over sibling
        // Compose content in the same window while its surface is attached.
        // Give the WebView an explicit bounds outline so its surface stays clipped
        // to the measured AndroidView area and the Mila address toolbar remains visible.
        view.outlineProvider = android.view.ViewOutlineProvider.BOUNDS
        view.clipToOutline = true
        view.setBackgroundColor(webSurfaceColor)
        // Scrollbars and glow overscroll are drawn by the page compositor in
        // most sites; skip the extra native drawing layer for a lighter frame.
        view.overScrollMode = View.OVER_SCROLL_NEVER
        view.isVerticalScrollBarEnabled = false
        view.isHorizontalScrollBarEnabled = false
        // WebView's platform default is IMPORTANT regardless of visibility.
        // Leave the priority policy untouched; retain pages by controlling only
        // the selected instance's onPause()/onResume() lifecycle.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
            runCatching {
                WebSettingsCompat.setWebAuthenticationSupport(
                    view.settings,
                    WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP
                )
            }
        }
        view.settings.apply {
            javaScriptEnabled = this@BrowserController.websiteJavaScriptEnabled
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = this@BrowserController.imagesEnabled
            blockNetworkImage = shouldBlockNetworkImages(
                imagesEnabled = this@BrowserController.imagesEnabled,
                dataSaverEnabled = this@BrowserController.dataSaverEnabled
            )
            // Both user-gesture and script-created windows follow the user's
            // Pop-up windows setting; the WebChromeClient routes each into a tab.
            javaScriptCanOpenWindowsAutomatically = this@BrowserController.popupsEnabled
            // Keep multiple-window callbacks enabled so user-clicked target=_blank links
            // can be opened as tabs even when automatic/script popups are disabled.
            setSupportMultipleWindows(true)
            builtInZoomControls = true
            displayZoomControls = false
            // Stop autoplaying media from freezing the page or running audio
            // in a background tab until the user taps it.
            mediaPlaybackRequiresUserGesture = true
            textZoom = this@BrowserController.pageTextSize
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = this@BrowserController.safeBrowsingEnabled
            cacheMode = if (!this@BrowserController.pageCacheEnabled) {
                android.webkit.WebSettings.LOAD_NO_CACHE
            } else if (this@BrowserController.dataSaverEnabled) {
                android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK
            } else {
                android.webkit.WebSettings.LOAD_DEFAULT
            }
        }

        // CookieManager.getInstance() addresses only WebView's default profile.
        // Each named Mila profile owns a separate CookieManager and cookie jar.
        // Configure the manager belonging to this WebView, not the global default.
        val profileCookieManager = if (!privateMode && profileIsolationAvailable) {
            WebViewCompat.getProfile(view).getCookieManager()
        } else {
            CookieManager.getInstance()
        }
        profileCookieManager.setAcceptThirdPartyCookies(view, thirdPartyCookiesEnabled)
        configurePullRefreshProbe(tabId, view)

        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (contentBlockerEnabled && !request.isForMainFrame) {
                    val requestUrl = request.url.toString()
                    val pageUrl = request.requestHeaders.entries
                        .firstOrNull { it.key.equals("Referer", ignoreCase = true) }
                        ?.value
                    val isGoogleAuthResource = shouldBypassGoogleOAuthResourceBlocking(requestUrl, pageUrl)
                    val resourceType = AdBlockResourceType.fromRequest(request.requestHeaders, requestUrl)
                    if (!isGoogleAuthResource && adBlockRuleSet.shouldBlock(requestUrl, pageUrl, resourceType)) {
                        recordAdBlockHit(tabs.firstOrNull { it.id == tabId }?.profileId ?: activeProfileId)
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (!request.isForMainFrame) return false
                if (isExternalAppLinkScheme(scheme)) {
                    handleExternalAppLink(uri.toString(), tabId)
                    return true
                }
                if (isHttpOrHttpsUrl(uri.toString())) {
                    val navigationUrl = uri.toString()

                    // The DNT load is posted outside this callback. When Chromium
                    // reports that app-initiated request here, let it continue with
                    // the custom headers already attached. Calling loadUrl() from
                    // inside shouldOverrideUrlLoading re-enters Chromium navigation.
                    val isPendingProgrammaticLoad =
                        pendingDoNotTrackNavigationUrls[tabId] == navigationUrl
                    if (isPendingProgrammaticLoad) {
                        pendingDoNotTrackNavigationUrls.remove(tabId)
                    }

                    if (
                        shouldReissueDoNotTrackNavigation(
                            enabled = doNotTrackEnabled,
                            isMainFrame = request.isForMainFrame,
                            hasUserGesture = request.hasGesture(),
                            isPendingProgrammaticLoad = isPendingProgrammaticLoad
                        )
                    ) {
                        pendingDoNotTrackNavigationUrls[tabId] = navigationUrl
                        view.post {
                            if (
                                webViews[tabId] !== view ||
                                tabs.none { it.id == tabId } ||
                                pendingDoNotTrackNavigationUrls[tabId] != navigationUrl
                            ) return@post

                            try {
                                val requestHeaders = doNotTrackRequestHeaders(
                                    enabled = doNotTrackEnabled,
                                    rawUrl = navigationUrl
                                )
                                if (requestHeaders.isEmpty()) {
                                    view.loadUrl(navigationUrl)
                                } else {
                                    view.loadUrl(navigationUrl, requestHeaders)
                                }
                                // Providers that do not report this load through
                                // shouldOverrideUrlLoading must not leave a stale bypass.
                                webViewUpdateHandler.postDelayed({
                                    if (pendingDoNotTrackNavigationUrls[tabId] == navigationUrl) {
                                        pendingDoNotTrackNavigationUrls.remove(tabId)
                                    }
                                }, 1800L)
                            } catch (error: Throwable) {
                                pendingDoNotTrackNavigationUrls.remove(tabId)
                                updateTab(tabId) {
                                    it.copy(
                                        loading = false,
                                        progress = 0,
                                        errorMessage = error.message ?: "This page could not be loaded"
                                    )
                                }
                            }
                        }
                        return true
                    }
                    // Ordinary HTTP(S) links always navigate in this WebView.
                    return false
                }
                // Allow inline and internal schemes so redirects and player
                // hand-offs are not mistaken for unsupported external apps.
                return scheme !in setOf("about", "data", "blob", "javascript", "file", "content")
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                val current = url ?: return
                stoppedPendingNavigationTabIds.remove(tabId)
                failedMainFrameLoads[tabId] = false
                lastKnownScrollY[tabId] = 0
                lastPageScrollAt.remove(tabId)
                schedulePageLoadWatchdog(tabId, view)
                // Some WebView providers do not report app-initiated loadUrl() back
                // through shouldOverrideUrlLoading. Clear the one-shot marker when
                // that navigation actually starts, preventing a later same-URL click
                // from accidentally using an old DNT bypass.
                if (pendingDoNotTrackNavigationUrls[tabId] == current) {
                    pendingDoNotTrackNavigationUrls.remove(tabId)
                }
                if (doNotTrackEnabled && doNotTrackScriptHandlers[tabId] == null) {
                    // Older WebView providers may not support document-start scripts.
                    // This is a best-effort fallback; the script skips Google account pages.
                    view.evaluateJavascript(DO_NOT_TRACK_DOCUMENT_START_SCRIPT, null)
                }

                if (pullRefreshScriptHandlers[tabId] == null) {
                    // Fallback for providers without document-start script support.
                    view.evaluateJavascript(MILA_PULL_REFRESH_PROBE_SCRIPT, null)
                }

                // Invalidate pending captures but keep the last completed thumbnail
                // until a replacement from the new document has been committed.
                // This avoids blank tab cards during a navigation in progress.
                previewCaptureVersions[tabId] = (previewCaptureVersions[tabId] ?: 0L) + 1L
                previewCaptureRunnables.remove(tabId)?.let(webViewUpdateHandler::removeCallbacks)
                previewCaptureJobs.remove(tabId)?.cancel()
                setTabPageProgress(tabId, 5)
                updateTab(tabId) {
                    it.copy(
                        url = current,
                        title = fallbackPageTitle(current),
                        loading = true,
                        progress = 5,
                        // Keep Mila's error page over WebView's own error document
                        // while a retry is still loading. A successful load clears it.
                        errorMessage = it.errorMessage
                            ?.takeIf { message -> message.startsWith("net::") }
                    )
                }
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                if (url.isBlank()) return
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d("MilaBrowseWebView", "HISTORY_UPDATE tab=$tabId url=$url reload=$isReload back=${view.canGoBack()} forward=${view.canGoForward()}")
                }
                val currentTitle = view.title?.takeIf { it.isNotBlank() && it != url }
                    ?: fallbackPageTitle(url)
                // Single-page apps can change the current URL without loading a new
                // document. Keep the active tab, Back/Forward state and persisted URL
                // synchronized without calling loadUrl() or recreating the WebView.
                updateTab(tabId) {
                    it.copy(
                        url = url,
                        title = currentTitle,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward()
                    )
                }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                cancelPageLoadWatchdog(tabId)
                if (webViews[tabId] === view) {
                    if (pullRefreshTabId == tabId) pullRefreshTabId = null
                    refreshingPageTabIds.remove(tabId)
                    syncPageRefreshActive()
                    rendererCrashStoppedTabs.remove(tabId)
                    rendererCrashTimestamps.remove(tabId)
                }
                val current = url ?: view.url ?: return
                applyReducedPageBlur(view)
                applyAdBlockCosmetics(view, current)
                val title = view.title?.takeIf { it.isNotBlank() && it != current }
                    ?: fallbackPageTitle(current)
                setTabPageProgress(tabId, 100)
                updateTab(tabId) {
                    it.copy(
                        url = current,
                        title = title,
                        loading = false,
                        progress = 100,
                        canGoBack = view.canGoBack(),
                        canGoForward = view.canGoForward(),
                        errorMessage = if (failedMainFrameLoads[tabId] == true) {
                            it.errorMessage
                        } else null
                    )
                }
                if (!privateMode) recordHistory(current, title, tab.profileId)
                applyScripts(view, current, tab.profileId)

                // Avoid postVisualStateCallback here: it blocks on the renderer
                // flushing a frame and is a known freeze source on heavy pages.
                // Preview capture and invalidation are deferred to the UI thread.
                view.post {
                    if (webViews[tabId] !== view) return@post
                    view.invalidate()
                    if (activeTabId == tabId && screen == MilaScreen.BROWSER &&
                        sheet == MilaSheet.NONE && showTabPreviews && !privateMode &&
                        activityResumed
                    ) {
                        scheduleTabPreviewCapture(tabId, view, delayMillis = 500L)
                    }
                }
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    val provider = WebView.getCurrentWebViewPackage()
                    Log.d(
                        "MilaBrowseWebView",
                        "PAGE_FINISHED tab=$tabId api=${android.os.Build.VERSION.SDK_INT} provider=${provider?.packageName}/${provider?.versionName} multiProfile=${profileIsolationAvailable} profile=${tab.webProfileName} attached=${view.isAttachedToWindow} shown=${view.isShown} hardware=${view.isHardwareAccelerated} size=${view.width}x${view.height} url=$current"
                    )
                }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    cancelPageLoadWatchdog(tabId)
                    if (webViews[tabId] === view) {
                        if (pullRefreshTabId == tabId) pullRefreshTabId = null
                        refreshingPageTabIds.remove(tabId)
                        syncPageRefreshActive()
                    }
                    failedMainFrameLoads[tabId] = true
                    setTabPageProgress(tabId, 0)
                    updateTab(tabId) {
                        it.copy(
                            loading = false,
                            progress = 0,
                            errorMessage = milaWebViewErrorCodeName(
                                error.description?.toString(),
                                error.errorCode
                            )
                        )
                    }
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                cancelPageLoadWatchdog(tabId)
                lastKnownScrollY.remove(tabId)
                val now = android.os.SystemClock.uptimeMillis()
                val crashTimes = rendererCrashTimestamps.getOrPut(tabId) { mutableListOf() }
                crashTimes.removeAll { now - it > 30_000L }
                crashTimes.add(now)
                val crashLoop = crashTimes.size >= 3
                if (crashLoop) rendererCrashStoppedTabs.add(tabId)
                if (webViews[tabId] === view) {
                    if (pullRefreshTabId == tabId) pullRefreshTabId = null
                    refreshingPageTabIds.remove(tabId)
                    syncPageRefreshActive()
                }
                setTabPageProgress(tabId, 0)
                cancelPendingCallbacksForTab(tabId)
                pendingWebViewLoads.remove(tabId)
                pendingDoNotTrackNavigationUrls.remove(tabId)
                lastPageScrollAt.remove(tabId)
                removeDoNotTrackScriptHandler(tabId)
                removePullRefreshProbe(tabId, view)
                if (webViews[tabId] === view) webViews.remove(tabId)
                pausedWebViewIds.remove(tabId)
                originalUserAgents.remove(tabId)
                restoredWebViewTabIds.remove(tabId)
                try {
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view.destroy()
                } catch (_: Throwable) { }
                updateTab(tabId) {
                    it.copy(
                        loading = false,
                        progress = 0,
                        webViewGeneration = if (crashLoop) it.webViewGeneration else it.webViewGeneration + 1,
                        errorMessage = "The page renderer stopped. Reload this tab to restore it."
                    )
                }
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (view == null || webViews[tabId] !== view) return
                setTabPageProgress(tabId, newProgress)
                if (newProgress < 100 && tabs.firstOrNull { it.id == tabId }?.loading == true) {
                    schedulePageLoadWatchdog(tabId, view)
                }
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                val current = view?.url ?: return
                val displayTitle = title?.takeIf { it.isNotBlank() && it != current }
                    ?: fallbackPageTitle(current)
                updateTab(tabId) { it.copy(title = displayTitle) }
            }

            override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                if (icon == null || icon.isRecycled || webViews[tabId] !== view) return
                val copy = runCatching { icon.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
                receivedPageFavicons.put(tabId, copy)?.let { previous ->
                    if (!previous.isRecycled) previous.recycle()
                }
                pageFaviconRevision++
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                handleWebPermissionRequest(tabId, request)
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (pendingPermissionTabId == tabId && pendingPermissionRequest === request) {
                    // Chromium has already cancelled this request. Clear the matching
                    // sheet without trying to grant/deny an expired WebView request.
                    clearPendingSitePermission()
                }
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                handleGeolocationPermissionRequest(tabId, origin, callback)
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                if (!shouldOpenWindowInNewTab(popupsEnabled, isUserGesture)) return false
                val opener = tabs.firstOrNull { webViews[it.id] === view } ?: return false
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.d(
                        "MilaBrowseWindows",
                        "CREATE openerTab=${opener.id} openerUrl=${view.url} gesture=$isUserGesture dialog=$isDialog"
                    )
                }
                rememberCurrentTabForBack()
                val popupTab = BrowserTab(
                    id = UUID.randomUUID().toString(),
                    profileId = opener.profileId,
                    webProfileName = profiles.firstOrNull { it.id == opener.profileId }?.webProfileName
                        ?: webNameFor(opener.profileId),
                    isPrivate = privateMode,
                    isPopup = true,
                    openerTabId = opener.id
                )
                tabs.add(0, popupTab)
                activeTabId = popupTab.id
                syncPageRefreshActive()
                activeProfileId = popupTab.profileId
                activeTabIdsByProfile[popupTab.profileId] = popupTab.id
                screen = MilaScreen.BROWSER
                val popupView = try {
                    obtainWebView(popupTab.id)
                } catch (error: Throwable) {
                    tabs.removeAll { it.id == popupTab.id }
                    removeTabFromVisitHistory(opener.id)
                    activeTabId = opener.id
                    syncPageRefreshActive()
                    activeProfileId = opener.profileId
                    activeTabIdsByProfile[opener.profileId] = opener.id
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
                    Log.d("MilaBrowseWindows", "CLOSE_REQUEST popupTab=$popupId url=${window.url}")
                }
                // Defer WebView destruction until Chromium has unwound this callback.
                Handler(Looper.getMainLooper()).post {
                    if (tabs.any { it.id == popupId }) closeTab(popupId)
                }
            }

            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                showFullscreenVideo(tabId, view, callback)
            }

            override fun onHideCustomView() {
                if (fullscreenVideoTabId == tabId) hideFullscreenVideo()
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams
            ): Boolean {
                return showAndroidFilePicker(tabId, filePathCallback, fileChooserParams)
            }
        }
        view.setDownloadListener(DownloadListener { url, userAgent, disposition, mimeType, _ ->
            startDownload(tabId, url, userAgent, disposition, mimeType)
        })
        view.setFindListener { activeOrdinal, numberOfMatches, _ ->
            findActiveMatchIndex = if (numberOfMatches > 0) activeOrdinal + 1 else 0
            findMatchCount = numberOfMatches
        }
        var lastLongPressX = 0f
        var lastLongPressY = 0f
        var longPressPointerDown = false
        var cachedLongPressLinkUrl: String? = null
        var cachedLongPressImageUrl: String? = null
        var cachedLongPressVideoUrl: String? = null
        var cachedLongPressLabel: String? = null
        var cachedLongPressEditable = false
        var longPressProbeRunnable: Runnable? = null
        var longPressStartX = 0f
        var longPressStartY = 0f
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    // The page owns this touch: close URL editing before doing any
                    // probe work so the keyboard dismisses without lag.
                    onPageTouch?.invoke()
                    lastLongPressX = event.x
                    lastLongPressY = event.y
                    longPressStartX = event.x
                    longPressStartY = event.y
                    longPressPointerDown = true
                    cachedLongPressLinkUrl = null
                    cachedLongPressImageUrl = null
                    cachedLongPressVideoUrl = null
                    cachedLongPressLabel = null
                    cachedLongPressEditable = false
                    longPressProbeRunnable?.let(view::removeCallbacks)

                    val probeX = event.x
                    val probeY = event.y
                    val longPressSlopPx = android.view.ViewConfiguration.get(view.context).scaledTouchSlop.toFloat()
                    val density = activity.resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
                    // Do not call WebView.scale here: it is a synchronous IPC to the
                    // renderer and stalled page taps. Use CSS pixels at zoom 1; the
                    // native hit test remains the fallback for zoomed pages.
                    val cssScale = density
                    val cssX = (probeX / cssScale).coerceAtLeast(0f)
                    val cssY = (probeY / cssScale).coerceAtLeast(0f)
                    val videoAndElementProbe = """
                        (function(){
                          const e = document.elementFromPoint($cssX, $cssY);
                          const a = e && (e.closest ? e.closest('a[href]') : null);
                          const img = a ? null : (e && (e.closest ? e.closest('img') : null));
                          const video = a ? null : ((e && e.closest ? e.closest('video') : null) ||
                            (e && e.querySelector ? e.querySelector('video') : null));
                          const href = a && a.href && /^https?:/i.test(a.href) ? a.href : null;
                          return JSON.stringify({
                            link: href,
                            image: img ? (img.currentSrc || img.src) : null,
                            video: video ? (video.currentSrc || video.src || (video.querySelector && video.querySelector('source') && video.querySelector('source').src) || video.poster) : null,
                            editable: !!(e && (e.isContentEditable ||
                              (e.closest && e.closest('input,textarea,select,[contenteditable="true"]')))),
                            label: a ? (a.innerText || a.getAttribute('aria-label') || '') :
                              (e ? (e.innerText || e.getAttribute('aria-label') || e.alt || '') : '')
                          });
                        })();
                    """.trimIndent()
                    val probeRunnable = Runnable {
                        if (
                            longPressPointerDown &&
                            kotlin.math.abs(lastLongPressX - probeX) <= longPressSlopPx &&
                            kotlin.math.abs(lastLongPressY - probeY) <= longPressSlopPx
                        ) {
                            view.evaluateJavascript(videoAndElementProbe) { encoded ->
                                if (
                                    !longPressPointerDown ||
                                    kotlin.math.abs(lastLongPressX - probeX) > longPressSlopPx ||
                                    kotlin.math.abs(lastLongPressY - probeY) > longPressSlopPx
                                ) return@evaluateJavascript
                                runCatching {
                                    val jsonText = org.json.JSONTokener(encoded ?: "null").nextValue() as? String
                                    val json = JSONObject(jsonText ?: "{}")
                                    fun cleanProbe(value: String?): String? =
                                        value?.takeIf { it.isNotBlank() && it != "null" }
                                    cachedLongPressLinkUrl = cleanProbe(json.optString("link"))
                                    cachedLongPressImageUrl = cleanProbe(json.optString("image"))
                                    cachedLongPressVideoUrl = cleanProbe(json.optString("video"))
                                    cachedLongPressEditable = json.optBoolean("editable", false)
                                    cachedLongPressLabel = cleanProbe(json.optString("label"))
                                }
                            }
                        }
                    }
                    longPressProbeRunnable = probeRunnable
                    val probeDelay = (android.view.ViewConfiguration.getLongPressTimeout().toLong() - 160L)
                        .coerceAtLeast(140L)
                    view.postDelayed(probeRunnable, probeDelay)
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    lastLongPressX = event.x
                    lastLongPressY = event.y
                    val longPressSlopPx = android.view.ViewConfiguration.get(view.context).scaledTouchSlop.toFloat()
                    if (
                        longPressPointerDown &&
                        (kotlin.math.abs(event.x - longPressStartX) > longPressSlopPx ||
                            kotlin.math.abs(event.y - longPressStartY) > longPressSlopPx)
                    ) {
                        longPressPointerDown = false
                        longPressProbeRunnable?.let(view::removeCallbacks)
                        longPressProbeRunnable = null
                    }
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    longPressPointerDown = false
                    longPressProbeRunnable?.let(view::removeCallbacks)
                    longPressProbeRunnable = null
                }
            }
            // WebView keeps all page input except a top-edge drag accepted by MilaPullRefreshLayout.
            false
        }
        view.setOnLongClickListener {
            // Editable text inputs and contenteditable elements always retain
            // WebView's native selection handles, even inside linked content.
            if (cachedLongPressEditable) return@setOnLongClickListener false
            val hit = view.hitTestResult
            val hitType = hit?.type ?: WebView.HitTestResult.UNKNOWN_TYPE
            // An OnLongClickListener that always returns true suppresses WebView's
            // built-in word selection, text handles, and editable-field selection.
            // Only intercept documented link/image hits. Unknown hits (including
            // video elements, which have no public HitTestResult type), email/phone
            // links, normal page text and form controls stay with native WebView.
            if (!shouldUseCustomWebContextMenu(hitType)) {
                // WebView has no public VIDEO hit-test constant. For UNKNOWN_TYPE,
                // use the cached touch-position probe and intercept only a real DOM
                // link/image/video. Plain text, editable fields, phone and email
                // targets continue to use WebView's native selection and context UI.
                if (hitType != WebView.HitTestResult.UNKNOWN_TYPE) {
                    return@setOnLongClickListener false
                }
                val link = cachedLongPressLinkUrl
                val image = cachedLongPressImageUrl
                val video = cachedLongPressVideoUrl
                if (!shouldUseCustomWebContextMenuForTarget(
                        hitTestType = hitType,
                        hasLink = !link.isNullOrBlank(),
                        hasImage = !image.isNullOrBlank(),
                        hasVideo = !video.isNullOrBlank(),
                        isEditableTarget = cachedLongPressEditable
                    )
                ) {
                    return@setOnLongClickListener false
                }
                val viewLocation = IntArray(2)
                view.getLocationInWindow(viewLocation)
                pageContextMenu = MilaPageContextMenu(
                    tabId = tabId,
                    linkUrl = link,
                    imageUrl = image,
                    videoUrl = video,
                    linkLabel = cachedLongPressLabel,
                    anchorX = viewLocation[0] + lastLongPressX.toInt(),
                    anchorY = viewLocation[1] + lastLongPressY.toInt()
                )
                sheet = MilaSheet.PAGE_CONTEXT_MENU
                return@setOnLongClickListener true
            }
            val density = activity.resources.displayMetrics.density.takeIf { it > 0f } ?: 1f
            val cssScale = density
            val cssX = (lastLongPressX / cssScale).coerceAtLeast(0f)
            val cssY = (lastLongPressY / cssScale).coerceAtLeast(0f)
            val nativeHitExtra = hit?.extra
            val probe = """
                (function(){
                  const e = document.elementFromPoint($cssX, $cssY);
                  const a = e && (e.closest ? e.closest('a[href]') : null);
                  const img = a ? null : (e && (e.closest ? e.closest('img') : null));
                  const video = a ? null : (e && (e.closest ? e.closest('video') : null));
                  return JSON.stringify({
                    link: a ? a.href : (e && e.href ? e.href : null),
                    image: img ? (img.currentSrc || img.src) : null,
                    video: video ? (video.currentSrc || video.src || (video.querySelector && video.querySelector('source') && video.querySelector('source').src) || video.poster) : null,
                    selection: window.getSelection ? String(window.getSelection()) : '',
                    label: a ? (a.innerText || a.getAttribute('aria-label') || '') :
                      (e ? (e.innerText || e.getAttribute('aria-label') || e.alt || '') : '')
                  });
                })();
            """.trimIndent()
            view.evaluateJavascript(probe) { encoded ->
                if (webViews[tabId] !== view || activeTabId != tabId) return@evaluateJavascript
                runCatching {
                    val jsonText = org.json.JSONTokener(encoded ?: "null").nextValue() as? String
                    val json = JSONObject(jsonText ?: "{}")
                    val viewLocation = IntArray(2)
                    view.getLocationInWindow(viewLocation)
                    fun clean(value: String?): String? =
                        value?.takeIf { it.isNotBlank() && it != "null" }
                    val probedLink = clean(json.optString("link"))
                    val probedImage = clean(json.optString("image"))
                    val probedVideo = clean(json.optString("video"))
                    val extra = clean(nativeHitExtra)
                    val isLinkHit = hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                        hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                    val isImageHit = hitType == WebView.HitTestResult.IMAGE_TYPE ||
                        hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                    val data = MilaPageContextMenu(
                        tabId = tabId,
                        linkUrl = probedLink ?: extra.takeIf { isLinkHit },
                        imageUrl = probedImage ?: extra.takeIf { isImageHit },
                        videoUrl = probedVideo,
                        linkLabel = clean(json.optString("label")),
                        selectedText = clean(json.optString("selection")),
                        anchorX = viewLocation[0] + lastLongPressX.toInt(),
                        anchorY = viewLocation[1] + lastLongPressY.toInt()
                    )
                    if (data.hasLink || data.hasImage || data.hasVideo) {
                        pageContextMenu = data
                        sheet = MilaSheet.PAGE_CONTEXT_MENU
                    }
                }
            }
            true
        }

        webViews[tabId] = view
        view.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            lastKnownScrollY[tabId] = scrollY
            if (scrollY != oldScrollY) {
                lastPageScrollAt[tabId] = android.os.SystemClock.uptimeMillis()
                if (tabId == activeTabId && hideToolbarOnScroll &&
                    sheet == MilaSheet.NONE && screen == MilaScreen.BROWSER
                ) {
                    if (scrollY > oldScrollY + TOOLBAR_HIDE_SCROLL_STEP_PX &&
                        scrollY > TOOLBAR_HIDE_SCROLL_MIN_PX
                    ) {
                        isToolbarHiddenByScroll = true
                    } else if (scrollY < oldScrollY - TOOLBAR_HIDE_SCROLL_STEP_PX || scrollY <= 0) {
                        isToolbarHiddenByScroll = false
                    }
                }
            }
        }
        configureDoNotTrackForWebView(tabId, view)
        // Initial URL delivery is owned exclusively by onWebViewAttached().
        // Keeping navigation out of construction prevents duplicate loads and keeps
        // WebView creation separate from the navigation event path.
        // Ordinary tab switches keep this same instance and its live page state.
        pendingRestoredWebViewStates.remove(tabId)?.let { savedState ->
            try {
                val restoredHistory = view.restoreState(savedState)
                if (restoredHistory != null && restoredHistory.size > 0) {
                    restoredWebViewTabIds.add(tabId)
                    if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                        Log.d("MilaBrowseWebView", "RESTORE_STATE_OK tab=$tabId entries=${restoredHistory.size} index=${restoredHistory.currentIndex}")
                    }
                    val current = restoredHistory.currentItem
                    updateTab(tabId) {
                        it.copy(
                            url = current?.url?.takeIf { url -> url.isNotBlank() } ?: it.url,
                            title = current?.title?.takeIf { title -> title.isNotBlank() } ?: it.title,
                            canGoBack = restoredHistory.currentIndex > 0,
                            canGoForward = restoredHistory.currentIndex < restoredHistory.size - 1,
                            loading = true,
                            progress = 5,
                            errorMessage = null
                        )
                    }
                }
            } catch (error: Throwable) {
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.w("MilaBrowseWebView", "RESTORE_STATE_FAILED tab=$tabId reason=${error.message}")
                }
            }
        }
        return view
    }

    fun setWebSurfaceColor(color: Int) {
        webSurfaceColor = color
        scheduleWebViewUpdates("surface-color") { _, view -> view.setBackgroundColor(color) }
    }

    private fun scheduleWebViewDestroy(
        tabId: String,
        expectedView: WebView,
        delayMillis: Long = 48L
    ) {
        Handler(Looper.getMainLooper()).postDelayed({
            if (webViews[tabId] === expectedView && tabs.none { it.id == tabId }) {
                destroyWebView(tabId, false)
            }
        }, delayMillis.coerceAtLeast(0L))
    }

    fun destroyWebView(tabId: String, capturePreview: Boolean) {
        cancelPageLoadWatchdog(tabId)
        lastKnownScrollY.remove(tabId)
        previewCaptureRunnables.remove(tabId)?.let(webViewUpdateHandler::removeCallbacks)
        pendingWebViewMaterializations.remove(tabId)
        if (fullscreenVideoTabId == tabId) hideFullscreenVideo()
        cancelPendingCallbacksForTab(tabId)
        pendingWebViewLoads.remove(tabId)
        stoppedPendingNavigationTabIds.remove(tabId)
        pendingDoNotTrackNavigationUrls.remove(tabId)
        removeDoNotTrackScriptHandler(tabId)
        refreshingPageTabIds.remove(tabId)
        syncPageRefreshActive()
        val view = webViews.remove(tabId) ?: return
        lastPageScrollAt.remove(tabId)
        removePullRefreshProbe(tabId, view)
        pausedWebViewIds.remove(tabId)
        receivedPageFavicons.remove(tabId)?.let {
            if (!it.isRecycled) it.recycle()
            pageFaviconRevision++
        }
        originalUserAgents.remove(tabId)
        restoredWebViewTabIds.remove(tabId)
        pendingRestoredWebViewStates.remove(tabId)
        pendingRecentlyClosedRestoreLoadIds.remove(tabId)
        // Keep the last screenshot captured while the page was unobscured; never
        // take a new PixelCopy snapshot during tab destruction.
        try {
            view.stopLoading()
            view.onPause()
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.destroy()
        } catch (_: Throwable) { }
    }

    /**
     * Refresh the lightweight tab thumbnail after page rendering or scrolling settles.
     * Each new scroll event replaces the previous callback, so a long scroll produces
     * one PixelCopy request instead of taking a screenshot on every movement.
     */
    /**
     * Capture the currently visible page once, without waiting for it to finish.
     * Used before a tab switch, profile switch or sheet opening so the tab grid
     * always shows a fresh lightweight thumbnail for the page the user just left.
     */
    /** Refresh the active tab card once overlays close, without blocking the sheet. */
    fun captureActiveTabPreviewSoon() {
        if (privateMode || !showTabPreviews || !activityResumed) return
        if (screen != MilaScreen.BROWSER || sheet != MilaSheet.NONE) return
        val tabId = activeTabId.takeIf { it.isNotBlank() } ?: return
        val view = webViews[tabId] ?: return
        scheduleTabPreviewCapture(tabId, view, delayMillis = 220L)
    }

    private fun requestActiveTabPreviewCapture(allowWhileSheetOpen: Boolean = false) {
        if (privateMode || !showTabPreviews || !activityResumed) return
        if (screen != MilaScreen.BROWSER) return
        val tabId = activeTabId.takeIf { it.isNotBlank() } ?: return
        val view = webViews[tabId] ?: return
        scheduleTabPreviewCapture(
            tabId,
            view,
            delayMillis = 0L,
            allowWhileSheetOpen = allowWhileSheetOpen
        )
    }

    private fun scheduleTabPreviewCapture(
        tabId: String,
        view: WebView,
        delayMillis: Long = 96L,
        allowWhileSheetOpen: Boolean = false
    ) {
        val outgoingCapture = tabId in previewCaptureOutgoingTabs
        if (privateMode || !showTabPreviews || !activityResumed ||
            screen != MilaScreen.BROWSER ||
            (sheet != MilaSheet.NONE && !allowWhileSheetOpen) ||
            (!outgoingCapture && activeTabId != tabId)
        ) {
            previewCaptureOutgoingTabs.remove(tabId)
            return
        }

        previewCaptureRunnables.remove(tabId)?.let(webViewUpdateHandler::removeCallbacks)
        lateinit var captureRunnable: Runnable
        captureRunnable = Runnable {
            if (previewCaptureRunnables[tabId] === captureRunnable) {
                previewCaptureRunnables.remove(tabId)
            }
            if (
                webViews[tabId] !== view ||
                (activeTabId != tabId && tabId !in previewCaptureOutgoingTabs) ||
                screen != MilaScreen.BROWSER ||
                (sheet != MilaSheet.NONE && !allowWhileSheetOpen) ||
                !activityResumed ||
                !showTabPreviews ||
                !view.isAttachedToWindow ||
                !view.isVisible
            ) return@Runnable

            val latestTab = tabs.firstOrNull { it.id == tabId } ?: return@Runnable
            capturePreview(view, latestTab, allowWhileSheetOpen = allowWhileSheetOpen)
        }
        previewCaptureRunnables[tabId] = captureRunnable
        webViewUpdateHandler.postDelayed(captureRunnable, delayMillis.coerceAtLeast(0L))
    }

    private fun capturePreview(
        view: WebView,
        tab: BrowserTab,
        onComplete: (() -> Unit)? = null,
        allowWhileSheetOpen: Boolean = false
    ) {
        fun complete() { runCatching { onComplete?.invoke() } }
        val outgoingCapture = tab.id in previewCaptureOutgoingTabs
        if (
            privateMode || !activityResumed || !showTabPreviews ||
            screen != MilaScreen.BROWSER ||
            (sheet != MilaSheet.NONE && !allowWhileSheetOpen) ||
            (!outgoingCapture && activeTabId != tab.id) || webViews[tab.id] !== view ||
            !view.isAttachedToWindow || !view.isVisible ||
            view.width <= 0 || view.height <= 0
        ) {
            previewCaptureOutgoingTabs.remove(tab.id)
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.d(
                    "MilaBrowsePreview",
                    "CAPTURE_BLOCKED tab=${tab.id} private=$privateMode resumed=$activityResumed trackedFocus=$activityHasWindowFocus actualFocus=${activity.hasWindowFocus()} pid=${android.os.Process.myPid()}"
                )
            }
            complete()
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (tab.thumbnailPath != null && previewCaptureLastUrl[tab.id] == tab.url &&
            now - (previewCaptureLastAt[tab.id] ?: 0L) < 900L
        ) {
            previewCaptureOutgoingTabs.remove(tab.id)
            complete()
            return
        }
        previewCaptureLastAt[tab.id] = now
        previewCaptureLastUrl[tab.id] = tab.url
        // Allocate a new generation before the asynchronous PixelCopy request.
        // Navigation or a newer capture invalidates this request immediately.
        val captureToken = (previewCaptureVersions[tab.id] ?: 0L) + 1L
        previewCaptureVersions[tab.id] = captureToken
        previewCaptureJobs.remove(tab.id)?.cancel()

        val (previewWidth, previewHeight) = tabPreviewBitmapDimensions(view.width, view.height, targetWidth = 440)
        val bitmap = try {
            createBitmap(previewWidth, previewHeight, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            previewCaptureOutgoingTabs.remove(tab.id)
            complete()
            return
        }

        val location = IntArray(2)
        view.getLocationInWindow(location)
        val sourceRect = android.graphics.Rect(
            location[0],
            location[1],
            location[0] + view.width,
            location[1] + view.height
        )
        try {
            android.view.PixelCopy.request(
                activity.window,
                sourceRect,
                bitmap,
                { result ->
                    if (
                        !shouldAcceptTabPreviewCopy(
                            tabStillExists = tabs.any { it.id == tab.id },
                            sameWebView = webViews[tab.id] === view,
                            browserScreenVisible = screen == MilaScreen.BROWSER,
                            activityResumed = activityResumed,
                            latestCapture = previewCaptureVersions[tab.id] == captureToken,
                            isActiveTab = activeTabId == tab.id || tab.id in previewCaptureOutgoingTabs,
                            noOverlay = sheet == MilaSheet.NONE || allowWhileSheetOpen,
                            viewAttached = view.isAttachedToWindow,
                            viewVisible = view.isVisible
                        )
                    ) {
                        previewCaptureOutgoingTabs.remove(tab.id)
                        bitmap.recycle()
                        complete()
                    } else if (result == android.view.PixelCopy.SUCCESS) {
                        persistPreviewBitmap(
                            tab = tab,
                            bitmap = bitmap,
                            token = captureToken,
                            onComplete = onComplete,
                            allowWhileSheetOpen = allowWhileSheetOpen
                        )
                    } else {
                        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                            Log.w("MilaBrowsePreview", "PIXEL_COPY_FAILED tab=$tab.id result=$result")
                        }
                        previewCaptureOutgoingTabs.remove(tab.id)
                        bitmap.recycle()
                        complete()
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (error: Throwable) {
            bitmap.recycle()
            previewCaptureOutgoingTabs.remove(tab.id)
            if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Log.w("MilaBrowsePreview", "PIXEL_COPY_REQUEST_FAILED tab=${tab.id}", error)
            }
            complete()
        }
    }

    private fun persistPreviewBitmap(
        tab: BrowserTab,
        bitmap: Bitmap,
        token: Long,
        onComplete: (() -> Unit)? = null,
        allowWhileSheetOpen: Boolean = false
    ) {
        if (previewCaptureVersions[tab.id] != token) {
            previewCaptureOutgoingTabs.remove(tab.id)
            bitmap.recycle()
            runCatching { onComplete?.invoke() }
            return
        }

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
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
                }
                if (!encoded) {
                    temporaryFile.delete()
                    return@launch
                }

                withContext(Dispatchers.Main) {
                    val currentTab = tabs.firstOrNull { it.id == tab.id }
                    if (
                        currentTab == null || privateMode || !activityResumed ||
                        !showTabPreviews ||
                        (activeTabId != tab.id && tab.id !in previewCaptureOutgoingTabs) ||
                        previewCaptureVersions[tab.id] != token
                    ) {
                        temporaryFile.delete()
                        if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                            Log.d(
                                "MilaBrowsePreview",
                                "CAPTURE_DISCARDED tab=${tab.id} tabExists=${currentTab != null} resumed=$activityResumed previews=$showTabPreviews superseded=${previewCaptureVersions[tab.id] != token}"
                            )
                        }
                        return@withContext
                    }
                    if (!temporaryFile.renameTo(previewFile)) {
                        temporaryFile.delete()
                        return@withContext
                    }
                    previewCaptureOutgoingTabs.remove(tab.id)
                    val previousPreview = currentTab.thumbnailPath?.let(::File)
                    updateTab(tab.id) { it.copy(thumbnailPath = previewFile.absolutePath) }
                    if (previousPreview != null && previousPreview != previewFile) {
                        ioScope.launch { runCatching { previousPreview.delete() } }
                    }
                    if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                        Log.d(
                            "MilaBrowsePreview",
                            "CAPTURE_SAVED tab=${tab.id} bytes=${previewFile.length()} file=${previewFile.name}"
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                temporaryFile.delete()
                previewFile.delete()
                if ((activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    Log.w("MilaBrowsePreview", "CAPTURE_SAVE_FAILED tab=${tab.id}", error)
                }
            } finally {
                temporaryFile.delete()
                bitmap.recycle()
                if (onComplete != null) {
                    withContext(NonCancellable + Dispatchers.Main) {
                        runCatching { onComplete.invoke() }
                    }
                }
            }
        }
        previewCaptureJobs[tab.id] = job
        job.start()
    }

    /**
     * Read renderer progress as tab-local Compose state. A WebChromeClient can
     * emit many progress callbacks for a single navigation; observing this value
     * invalidates only the toolbar or tab card that displays this tab's progress.
     */
    fun tabPageProgress(tabId: String): Int {
        val state = tabProgressStates[tabId] ?: run {
            val initial = tabs.firstOrNull { it.id == tabId }?.progress ?: 0
            mutableIntStateOf(initial).also { tabProgressStates[tabId] = it }
        }
        return state.value
    }

    private fun setTabPageProgress(tabId: String, progress: Int) {
        if (tabId.isBlank()) return
        val state = tabProgressStates[tabId] ?: run {
            val initial = tabs.firstOrNull { it.id == tabId }?.progress ?: progress
            mutableIntStateOf(initial).also { tabProgressStates[tabId] = it }
        }
        val bounded = progress.coerceIn(0, 100)
        if (state.value != bounded) state.value = bounded
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index < 0) return
        val previous = tabs[index]
        val updated = transform(previous)
        if (updated == previous) return
        tabs[index] = updated
        // High-frequency renderer progress lives in tabProgressStates; this list
        // stores tab metadata and changes only for meaningful browser state updates.
        val durableChange = previous.url != updated.url ||
            previous.title != updated.title ||
            previous.profileId != updated.profileId ||
            previous.thumbnailPath != updated.thumbnailPath ||
            previous.isPinned != updated.isPinned ||
            previous.groupName != updated.groupName ||
            previous.desktopSite != updated.desktopSite
        if (!privateMode && durableChange) persistTabs()
    }

    fun addBookmark() {
        val tab = activeTab ?: return
        if (tab.url == "about:blank") return
        if (bookmarks.any { it.url == tab.url && it.profileId == tab.profileId }) return
        bookmarks.add(0, MilaBookmark(UUID.randomUUID().toString(), tab.profileId, tab.title, tab.url, "General"))
        persistBookmarks()
        toastText = "Saved"
    }

    fun removeBookmark(id: String) {
        if (privateMode) return
        val index = bookmarks.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (index < 0) return
        val removed = bookmarks.removeAt(index)
        persistBookmarks()
        offerUndo("Bookmark removed", undo = {
            if (profiles.any { it.id == removed.profileId } &&
                bookmarks.none { it.id == removed.id || (it.profileId == removed.profileId && it.url == removed.url) }
            ) {
                bookmarks.add(index.coerceIn(0, bookmarks.size), removed)
                persistBookmarks()
            }
        })
    }

    fun updateBookmark(id: String, title: String, url: String) {
        if (privateMode) return
        val index = bookmarks.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (index < 0) return
        val cleanTitle = title.trim().take(120)
        val cleanUrl = url.trim()
        if (cleanTitle.isBlank() || !isHttpOrHttpsUrl(cleanUrl)) {
            toastText = "Enter a title and a valid web address"
            return
        }
        if (bookmarks.any { it.profileId == activeProfileId && it.id != id && it.url == cleanUrl }) {
            toastText = "This page is already bookmarked in this profile"
            return
        }
        bookmarks[index] = bookmarks[index].copy(title = cleanTitle, url = cleanUrl)
        persistBookmarks()
        toastText = "Bookmark updated"
    }
    val bookmarkFoldersForCurrentProfile: List<String>
        get() {
            bookmarkFoldersRevision
            val saved = prefs.getStringSet("bookmarkFolders:$activeProfileId", emptySet()).orEmpty()
            return (saved + bookmarksForCurrentProfile().map { it.folder.ifBlank { "General" } } + "General")
                .filter { it.isNotBlank() }.distinct().sorted()
        }

    fun moveBookmarkToFolder(id: String, folder: String) {
        if (privateMode) return
        val normalized = folder.trim().take(40).ifBlank { "General" }
        val index = bookmarks.indexOfFirst { it.id == id && it.profileId == activeProfileId }
        if (index < 0) return
        bookmarks[index] = bookmarks[index].copy(folder = normalized)
        createBookmarkFolder(normalized)
        persistBookmarks()
    }

    fun createBookmarkFolder(folder: String) {
        if (privateMode) return
        val normalized = folder.trim().take(40)
        if (normalized.isBlank()) return
        val key = "bookmarkFolders:$activeProfileId"
        val folders = prefs.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        folders.add(normalized)
        prefs.edit().putStringSet(key, folders).apply()
        bookmarkFoldersRevision++
        toastText = "Folder ready"
    }

    fun importBookmarkHtml(content: String, targetProfileId: String = activeProfileId) {
        if (privateMode) return
        if (profiles.none { it.id == targetProfileId }) {
            toastText = "The selected bookmark profile no longer exists"
            return
        }
        // Netscape bookmark HTML can be large. Parse it off-main, then merge into
        // the latest profile collection on main so imports cannot overwrite edits
        // made while parsing is in progress.
        ioScope.launch {
            val imported = runCatching { parseBookmarkHtml(content, targetProfileId) }
                .getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                if (privateMode || profiles.none { it.id == targetProfileId }) {
                    toastText = "The selected bookmark profile no longer exists"
                    return@withContext
                }
                if (imported.isEmpty()) {
                    toastText = "No valid web bookmarks found; saved bookmarks were left unchanged"
                    return@withContext
                }
                val existing = bookmarks.filter { it.profileId == targetProfileId }
                val unique = uniqueBookmarksForImport(imported, existing)
                if (unique.isNotEmpty()) {
                    bookmarks.addAll(0, unique)
                    persistBookmarks()
                }
                val skipped = imported.size - unique.size
                toastText = if (unique.isEmpty()) {
                    "All ${skipped} imported bookmarks were duplicates"
                } else {
                    "${unique.size} bookmarks imported; ${skipped} duplicates skipped"
                }
            }
        }
    }

    fun shareBookmarkExport() {
        if (privateMode) return
        val bookmarkSnapshot = bookmarksForCurrentProfile().toList()
        if (bookmarkSnapshot.isEmpty()) {
            toastText = "No bookmarks to export"
            return
        }
        ioScope.launch {
            val content = exportBookmarkHtml(bookmarkSnapshot)
            withContext(Dispatchers.Main) {
                if (privateMode || activity.isFinishing || activity.isDestroyed) return@withContext
                runCatching {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/html"
                        putExtra(Intent.EXTRA_SUBJECT, "Mila Browse bookmarks")
                        putExtra(Intent.EXTRA_TEXT, content)
                    }
                    activity.startActivity(Intent.createChooser(intent, "Export bookmarks"))
                }.onFailure { toastText = "Couldn't export bookmarks" }
            }
        }
    }


    fun openBookmark(bookmark: MilaBookmark) {
        if (privateMode) {
            navigate(bookmark.url)
        } else {
            if (bookmark.profileId != activeProfileId) switchProfile(bookmark.profileId)
            if (activeProfileId != bookmark.profileId) return
            createTab(bookmark.url, bookmark.profileId)
        }
        sheet = MilaSheet.NONE
        screen = MilaScreen.BROWSER
    }

    fun openHistory(item: MilaHistoryItem) {
        if (privateMode) return
        if (item.profileId != activeProfileId) switchProfile(item.profileId)
        if (activeProfileId != item.profileId) return
        createTab(item.url, item.profileId)
        if (activeTab?.url == item.url) {
            sheet = MilaSheet.NONE
            screen = MilaScreen.BROWSER
        }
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
        val index = scripts.indexOfFirst { it.id == id && (privateMode || it.profileId == activeProfileId) }
        if (index < 0) return
        val removed = scripts.removeAt(index)
        persistScripts()
        offerUndo("User script removed", undo = {
            if (privateMode || profiles.any { it.id == removed.profileId }) {
                if (scripts.none { it.id == removed.id }) {
                    scripts.add(index.coerceIn(0, scripts.size), removed)
                    persistScripts()
                }
            }
        })
    }

    fun openScriptEditor(item: MilaUserScript?) {
        scriptEditorId = item?.id
        isScriptEditorOpen = true
        scriptDraftName = item?.name.orEmpty()
        scriptDraftMatch = item?.matchPattern.orEmpty()
        scriptDraftCode = item?.source.orEmpty()
        scriptDraftEnabled = item?.enabled ?: false
        scriptDraftAllowPrivate = item?.allowPrivate ?: false
        sheet = MilaSheet.NONE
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

    fun importScript(content: String, fileName: String, mimeType: String? = null) {
        if (content.length > 512_000) {
            toastText = "Script files must be 512 KB or smaller"
            return
        }
        if (!isSupportedUserScriptFileName(fileName) && !isTextMimeType(mimeType)) {
            toastText = "Choose a text or JavaScript source file"
            return
        }
        val metadata = parseUserScriptImportMetadata(content, fileName)
        val requestedMatch = metadata.matchPattern?.takeIf { isValidUserScriptMatchPattern(it) }
            ?: "*://*/*"
        scripts.add(MilaUserScript(
            id = UUID.randomUUID().toString(),
            profileId = if (privateMode) "private" else activeProfileId,
            name = metadata.name ?: "Imported script",
            matchPattern = requestedMatch,
            source = content,
            enabled = false,
            allowPrivate = false,
            metadataHeader = metadata.header
        ))
        persistScripts()
        toastText = "Imported"
    }

    private fun applyScripts(view: WebView, url: String, profileId: String) {
        val host = url.toUri().host?.lowercase().orEmpty()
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
        if (params.isCaptureEnabled &&
            androidx.core.content.ContextCompat.checkSelfPermission(activity, android.Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingFileChooserRequest = PendingFileChooserRequest(tabId, callback, params)
            runCatching {
                activity.requestPermissions(
                    arrayOf(android.Manifest.permission.CAMERA),
                    fileChooserCameraRequestCode
                )
            }.onFailure {
                pendingFileChooserRequest = null
                launchAndroidFilePicker(tabId, callback, params)
            }
            return true
        }
        return launchAndroidFilePicker(tabId, callback, params)
    }

    private fun launchAndroidFilePicker(
        tabId: String,
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean {
        val documentIntent = try {
            params.createIntent().apply {
                if (type.isNullOrBlank()) type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Throwable) {
            fileChooserCallback = null
            fileChooserTabId = null
            runCatching { callback.onReceiveValue(null) }
            toastText = "Android couldn't open the file picker"
            // The callback is already answered; returning false would answer it twice.
            return true
        }

        val cameraPermissionGranted =
            androidx.core.content.ContextCompat.checkSelfPermission(activity, android.Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        if (!params.isCaptureEnabled || !cameraPermissionGranted) {
            return runCatching {
                openFilePicker(documentIntent)
                true
            }.getOrElse {
                if (fileChooserCallback === callback) {
                    fileChooserCallback = null
                    fileChooserTabId = null
                }
                runCatching { callback.onReceiveValue(null) }
                toastText = "Android couldn't open the file picker"
                true
            }
        }

        // Camera availability, cache-directory creation and FileProvider's
        // canonical-path resolution can touch package manager and disk state.
        // Prepare them on I/O; ActivityResult launch remains on main.
        ioScope.launch {
            val camera = runCatching {
                val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                if (cameraIntent.resolveActivity(activity.packageManager) == null) {
                    null
                } else {
                    val captureDirectory = File(activity.cacheDir, "web_upload_camera")
                    if (!captureDirectory.exists() && !captureDirectory.mkdirs()) {
                        throw IOException("Camera capture storage is unavailable")
                    }
                    val captureFile = File(captureDirectory, "capture-${UUID.randomUUID()}.jpg")
                    val authority = if (privateMode) {
                        "${activity.packageName}.private-upload-capture"
                    } else {
                        "${activity.packageName}.upload-capture"
                    }
                    val captureUri = FileProvider.getUriForFile(activity, authority, captureFile)
                    cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, captureUri)
                    cameraIntent.clipData = ClipData.newUri(
                        activity.contentResolver,
                        "Camera capture",
                        captureUri
                    )
                    cameraIntent.addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                    Triple(
                        Intent.createChooser(documentIntent, "Choose file").apply {
                            putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cameraIntent))
                        },
                        captureUri,
                        captureFile
                    )
                }
            }
            withContext(NonCancellable + Dispatchers.Main) {
                val callbackStillOwned = fileChooserCallback === callback &&
                    fileChooserTabId == tabId &&
                    tabs.any { it.id == tabId } &&
                    webViews.containsKey(tabId) &&
                    !activity.isFinishing && !activity.isDestroyed
                if (!callbackStillOwned) {
                    camera.getOrNull()?.third?.let(::deleteTemporaryFileOffMain)
                    return@withContext
                }

                val cameraDetails = camera.getOrNull()
                if (cameraDetails != null) {
                    pendingCameraCaptureUri = cameraDetails.second
                    pendingCameraCaptureFile = cameraDetails.third
                }
                runCatching { openFilePicker(cameraDetails?.first ?: documentIntent) }
                    .onFailure {
                        clearPendingCameraCapture(deleteFile = true)
                        if (fileChooserCallback === callback) {
                            fileChooserCallback = null
                            fileChooserTabId = null
                        }
                        runCatching { callback.onReceiveValue(null) }
                        toastText = "Android couldn't open the file picker"
                    }
            }
        }
        return true
    }

    private fun deleteTemporaryFileOffMain(file: File) {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { file.delete() }
        }
    }

    private fun clearPendingCameraCapture(deleteFile: Boolean) {
        val file = pendingCameraCaptureFile
        pendingCameraCaptureUri = null
        pendingCameraCaptureFile = null
        if (deleteFile) file?.let(::deleteTemporaryFileOffMain)
    }

    fun onFilePickerResult(resultCode: Int, data: Intent?) {
        val callback = fileChooserCallback ?: return
        val ownerTabId = fileChooserTabId
        fileChooserCallback = null
        fileChooserTabId = null
        val cameraUri = pendingCameraCaptureUri
        val cameraFile = pendingCameraCaptureFile
        pendingCameraCaptureUri = null
        pendingCameraCaptureFile = null
        val successful = resultCode == android.app.Activity.RESULT_OK

        // Validate camera output on I/O. Deliver the WebView callback and refresh
        // its live accessibility tree on main after the file check has completed.
        ioScope.launch {
            val verifiedCameraUri = if (successful && cameraUri != null && cameraFile != null) {
                runCatching {
                    if (cameraFile.isFile && cameraFile.length() > 0L) cameraUri else null
                }.getOrNull()
            } else null
            withContext(NonCancellable + Dispatchers.Main) {
                val ownerIsAlive = ownerTabId != null &&
                    tabs.any { it.id == ownerTabId } &&
                    webViews.containsKey(ownerTabId)
                val selectedUris = if (ownerIsAlive && successful) {
                    WebChromeClient.FileChooserParams.parseResult(resultCode, data)
                } else null
                val result = resolveFileChooserUris(
                    ownerTabAlive = ownerIsAlive,
                    successful = successful,
                    selectedUris = selectedUris?.toList(),
                    cameraUri = verifiedCameraUri
                )?.toTypedArray()
                val cameraOutputWasSelected = verifiedCameraUri != null &&
                    result?.contains(verifiedCameraUri) == true

                runCatching { callback.onReceiveValue(result) }
                if (!cameraOutputWasSelected) cameraFile?.let(::deleteTemporaryFileOffMain)

                // DocumentsUI is an external Activity. On older System WebView
                // providers, refresh the same live document after the Activity returns.
                if (ownerIsAlive && ownerTabId != null) {
                    activity.window.decorView.postDelayed({
                        if (activeTabId == ownerTabId && screen == MilaScreen.BROWSER) {
                            refreshActiveWebViewAfterOverlay()
                        }
                    }, 280L)
                }
            }
        }
    }

    private fun isCallbackOwnedByTab(ownerTabId: String?, requestedTabId: String): Boolean =
        ownerTabId != null && ownerTabId == requestedTabId

    private fun cancelFileChooserForTab(tabId: String? = null) {
        if (tabId == null || pendingFileChooserRequest?.tabId == tabId) {
            pendingFileChooserRequest = null
        }
        val ownerTabId = fileChooserTabId ?: return
        if (tabId != null && !isCallbackOwnedByTab(ownerTabId, tabId)) return
        val callback = fileChooserCallback
        fileChooserCallback = null
        fileChooserTabId = null
        clearPendingCameraCapture(deleteFile = true)
        // The WebView upload callback is owned by its renderer. Notify it once
        // on main before the tab/Activity is detached.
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
        val ownerTab = tabs.firstOrNull { it.id == tabId }
        if (ownerTab == null) {
            runCatching { request.deny() }
            return
        }
        val requested = request.resources.filter {
            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
        }.toTypedArray()
        if (requested.isEmpty()) {
            runCatching { request.deny() }
            return
        }
        val permissionNames = requested.mapNotNull(::sitePermissionName)
        val decisions = permissionNames.map { permission ->
            sitePermissionDecisionForProfile(sitePermissions, ownerTab.profileId, request.origin.toString(), permission)
        }
        if (decisions.any { it == false }) {
            runCatching { request.deny() }
            return
        }
        if (decisions.size == permissionNames.size && decisions.all { it == true }) {
            val runtimePermissions = buildList {
                if (requested.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) add(android.Manifest.permission.CAMERA)
                if (requested.contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) add(android.Manifest.permission.RECORD_AUDIO)
            }
            if (runtimePermissions.all {
                    androidx.core.content.ContextCompat.checkSelfPermission(activity, it) == PackageManager.PERMISSION_GRANTED
                }
            ) {
                runCatching { request.grant(requested) }
                return
            }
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
        val ownerTab = tabs.firstOrNull { it.id == tabId }
        if (ownerTab == null) {
            runCatching { callback.invoke(origin, false, false) }
            return
        }
        sitePermissionDecisionForProfile(sitePermissions, ownerTab.profileId, origin, "Location")?.let { allowed ->
            if (!allowed) {
                runCatching { callback.invoke(origin, false, false) }
                return
            }
            val runtimeLocationGranted =
                androidx.core.content.ContextCompat.checkSelfPermission(
                    activity,
                    android.Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED ||
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        activity,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
            if (runtimeLocationGranted) {
                runCatching { callback.invoke(origin, true, false) }
                return
            }
            // The user may revoke Android's runtime permission in system settings.
            // A remembered site allow cannot override that revocation; fall through
            // and ask for the runtime permission again before granting the site.
        }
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
        finishSitePermissionDecision(false)
    }

    fun onRuntimePermissionResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode == fileChooserCameraRequestCode) {
            val pending = pendingFileChooserRequest
            pendingFileChooserRequest = null
            if (pending == null || fileChooserCallback !== pending.callback) return
            val ownerAlive = tabs.any { it.id == pending.tabId } &&
                webViews.containsKey(pending.tabId) &&
                !activity.isFinishing && !activity.isDestroyed
            if (!ownerAlive) {
                fileChooserCallback = null
                fileChooserTabId = null
                runCatching { pending.callback.onReceiveValue(null) }
                return
            }
            launchAndroidFilePicker(pending.tabId, pending.callback, pending.params)
            return
        }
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
        val ownerTab = pendingPermissionTabId?.let { ownerId -> tabs.firstOrNull { it.id == ownerId } }
        val decisions = if (pendingPermissionDescription == "Location") {
            listOf("Location")
        } else {
            resources.mapNotNull(::sitePermissionName)
        }
        if (!privateMode && ownerTab != null && geoOrigin.isNotBlank()) {
            decisions.forEach { permission ->
                storeSitePermissionDecision(ownerTab.profileId, geoOrigin, permission, granted)
            }
        }
        clearPendingSitePermission()
        if (granted) {
            runCatching { request?.grant(resources) }
            runCatching { geoCallback?.invoke(geoOrigin, true, false) }
        } else {
            runCatching { request?.deny() }
            runCatching { geoCallback?.invoke(geoOrigin, false, false) }
        }
    }

    private fun sitePermissionName(resource: String): String? = when (resource) {
        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> "Camera"
        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> "Microphone"
        else -> null
    }

    private fun storeSitePermissionDecision(
        profileId: String,
        origin: String,
        permission: String,
        allowed: Boolean
    ) {
        val id = "$profileId|$origin|$permission"
        val value = MilaSitePermission(id, profileId, origin, permission, allowed, System.currentTimeMillis())
        val index = sitePermissions.indexOfFirst { it.id == id }
        if (index >= 0) sitePermissions[index] = value else sitePermissions.add(0, value)
        persistSitePermissions()
    }

    private fun persistSitePermissions(synchronous: Boolean = false) {
        if (privateMode) return
        val snapshot = sitePermissions.toList()
        persistJsonCollection("sitePermissions", snapshot, synchronous) { items ->
            JSONArray().apply {
                items.sortedByDescending { it.updatedAt }.forEach { item ->
                    put(
                        JSONObject()
                            .put("id", item.id)
                            .put("profile", item.profileId)
                            .put("origin", item.origin)
                            .put("permission", item.permission)
                            .put("allowed", item.allowed)
                            .put("updatedAt", item.updatedAt)
                    )
                }
            }.toString()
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
        const val MAX_TAB_VISIT_HISTORY = 100
    }

    fun clearCurrentProfileBrowsingData(
        clearHistory: Boolean,
        clearSiteData: Boolean,
        clearDownloads: Boolean,
        clearOfflinePages: Boolean
    ) {
        if (privateMode) {
            toastText = "Private browsing data is cleared when the session ends"
            return
        }
        val profile = activeProfile ?: return
        val profileId = profile.id
        if (clearHistory || clearSiteData || clearDownloads || clearOfflinePages) {
            performImportantHapticFeedback()
        }

        if (clearHistory) {
            history.removeAll { it.profileId == profileId }
            val profileViews = webViews.toList().filter { (tabId, _) ->
                tabs.firstOrNull { it.id == tabId }?.profileId == profileId
            }
            scheduleWebViewUpdates("clear-history-$profileId", profileViews) { _, view ->
                view.clearHistory()
            }
            recentlyClosedTabs.filter { it.profileId == profileId }
                .forEach { deleteRecentlyClosedWebViewState(it.webViewStatePath) }
            recentlyClosedTabs.removeAll { it.profileId == profileId }
            persistRecentlyClosedTabs()
            persistHistory()
        }

        if (clearDownloads) {
            val items = downloadsForCurrentProfile().toList()
            // Fetch operations are queued in short main-thread batches after the
            // current interaction has rendered; no loop of delete requests runs
            // inside the confirm button callback.
            val handler = Handler(Looper.getMainLooper())
            var index = 0
            fun removeNextBatch() {
                if (activity.isFinishing || activity.isDestroyed) return
                val end = (index + 3).coerceAtMost(items.size)
                while (index < end) removeDownload(items[index++])
                if (index < items.size) handler.postDelayed({ removeNextBatch() }, 16L)
            }
            handler.post { removeNextBatch() }
        }

        if (clearOfflinePages) {
            val pagesToDelete = offlinePagesForCurrentProfile().toList()
            offlinePages.removeAll { it.profileId == profileId }
            if (pagesToDelete.isNotEmpty()) {
                ioScope.launch {
                    pagesToDelete.forEach { page -> runCatching { File(page.contentPath).delete() } }
                }
            }
            persistOfflinePages()
        }

        if (!clearSiteData) {
            toastText = "Selected browsing data cleared for " + profile.name
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            toastText = if (clearHistory || clearDownloads || clearOfflinePages) {
                "Other selected data was cleared; update Android System WebView to clear site data"
            } else {
                "Update Android System WebView to clear cookies and site data"
            }
            return
        }

        toastText = "Clearing website data for " + profile.name + "…"
        // WebKit profile lookup is deferred until after the sheet's confirm tap
        // has returned. WebStorageCompat then owns its asynchronous data deletion.
        Handler(Looper.getMainLooper()).postDelayed({
            if (activity.isFinishing || activity.isDestroyed || profiles.none { it.id == profileId }) return@postDelayed
            try {
                val storage = if (profileIsolationAvailable) {
                    ProfileStore.getInstance().getProfile(profile.webProfileName)?.webStorage
                        ?: throw IllegalStateException("The selected profile storage is unavailable")
                } else {
                    val isDefault = profile.id == "personal" || profile.isDefault
                    if (!isDefault) {
                        throw IllegalStateException("Isolated profile storage is unavailable")
                    }
                    WebStorage.getInstance()
                }
                WebStorageCompat.deleteBrowsingData(storage) {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        toastText = "Selected browsing data cleared for " + profile.name
                    }
                }
            } catch (_: Throwable) {
                toastText = "Website data could not be cleared for " + profile.name
            }
        }, 48L)
    }

    fun clearCurrentSiteData() {
        val tab = activeTab ?: return
        val tabId = tab.id
        val pageUrl = tab.url
        val profileId = tab.profileId
        val parsed = pageUrl.toUri()
        val host = parsed.host?.takeIf { it.isNotBlank() } ?: return
        if (!privateMode && !canAccessProfileStorage(
                profiles.firstOrNull { it.id == profileId },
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

        toastText = "Clearing site data for $host…"
        Handler(Looper.getMainLooper()).postDelayed({
            if (activity.isFinishing || activity.isDestroyed ||
                tabs.none { it.id == tabId && it.profileId == profileId } ||
                webViews[tabId] == null
            ) return@postDelayed
            try {
                val storage = if (!privateMode && profileIsolationAvailable) {
                    val view = webViews[tabId]
                        ?: throw IllegalStateException("The active profile WebView is not available")
                    WebViewCompat.getProfile(view).webStorage
                } else {
                    // The Personal fallback store or the isolated :private process store.
                    WebStorage.getInstance()
                }
                WebStorageCompat.deleteBrowsingDataForSite(storage, pageUrl) {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        toastText = "Site data cleared"
                    }
                }
            } catch (_: Throwable) {
                toastText = "Site-data clearing isn't supported by this WebView"
            }
        }, 48L)
    }

    fun findOnPage(query: String) {
        findText = query
        findMatchCount = 0
        findActiveMatchIndex = 0
        currentWebView?.findAllAsync(query)
    }

    fun findNext() {
        if (findText.isNotBlank()) currentWebView?.findNext(true)
    }

    fun findPrevious() {
        if (findText.isNotBlank()) currentWebView?.findNext(false)
    }

    fun clearFind() {
        currentWebView?.clearMatches()
        findText = ""
        findMatchCount = 0
        findActiveMatchIndex = 0
    }

    val activeTlsCertificate: android.net.http.SslCertificate?
        get() = activeTab?.let { webViews[it.id]?.certificate }

    private fun cookieManagerForTab(tabId: String): CookieManager? {
        if (privateMode) return CookieManager.getInstance()
        val tab = tabs.firstOrNull { it.id == tabId } ?: return null
        val view = webViews[tabId] ?: return null
        val isDefaultProfile = tab.profileId == "personal" ||
            profiles.any { it.id == tab.profileId && it.isDefault }
        if (!profileIsolationAvailable) {
            // The global jar is valid only when MULTI_PROFILE is genuinely unsupported
            // and this is the sole Personal profile. Other providers must use the
            // exact named store or fail closed.
            return if (mayUseProcessDefaultStore(
                    privateMode = false,
                    multiProfileAvailable = false,
                    isDefaultProfile = isDefaultProfile
                )
            ) CookieManager.getInstance() else null
        }
        // Never fall back to the process-global Default jar after a named-profile
        // lookup failure. That would give a profile the wrong website identity.
        return runCatching { WebViewCompat.getProfile(view).getCookieManager() }.getOrNull()
    }

    private fun createProfileDownloadEngine(profileId: String): ProfileDownloadEngine =
        ProfileDownloadEngine.obtain(
            context = activity,
            profileId = profileId,
            concurrentLimit = downloadConcurrency,
            onDownloadsChanged = { ownerProfileId, snapshot ->
                // Fetch callbacks are already marshalled to the main thread.
                if (!activity.isFinishing && !activity.isDestroyed &&
                    profiles.any { it.id == ownerProfileId }
                ) {
                    downloads.removeAll {
                        it.profileId == ownerProfileId && it.source == "fetch"
                    }
                    downloads.addAll(0, snapshot)
                    snapshot.filter { it.status == "Complete" }.forEach(::publishDownloadToPublicStorage)
                }
            },
            onError = { message ->
                if (!activity.isFinishing && !activity.isDestroyed &&
                    profiles.any { it.id == profileId }
                ) {
                    toastText = message
                }
            }
        )

    /**
     * Run Fetch operations on I/O using an already-loaded profile manager, or
     * create it once on I/O and replay queued actions in order. Multiple fast
     * taps for one profile share the same pending creation.
     */
    private fun dispatchProfileDownloadEngineActions(
        profileId: String,
        engine: ProfileDownloadEngine,
        actions: List<(ProfileDownloadEngine) -> Unit>
    ) {
        ioScope.launch {
            for (action in actions) {
                val failure = runCatching { action(engine) }.exceptionOrNull() ?: continue
                withContext(Dispatchers.Main) {
                    if (!activity.isFinishing && !activity.isDestroyed &&
                        profiles.any { it.id == profileId }
                    ) {
                        toastText = "The profile download action couldn't be completed"
                    }
                }
            }
        }
    }

    private fun withProfileDownloadEngine(
        profileId: String,
        action: (ProfileDownloadEngine) -> Unit
    ) {
        if (privateMode || activity.isFinishing || activity.isDestroyed ||
            profiles.none { it.id == profileId }
        ) return

        profileDownloadEngines[profileId]?.let { engine ->
            dispatchProfileDownloadEngineActions(profileId, engine, listOf(action))
            return
        }

        pendingProfileDownloadEngineActions.getOrPut(profileId) { mutableListOf() }.add(action)
        if (profileDownloadEngineCreationJobs.containsKey(profileId)) return

        val creation = ioScope.launch {
            val created = runCatching { createProfileDownloadEngine(profileId) }
            withContext(NonCancellable + Dispatchers.Main) {
                profileDownloadEngineCreationJobs.remove(profileId)
                val actions = pendingProfileDownloadEngineActions.remove(profileId).orEmpty()
                if (
                    activity.isFinishing || activity.isDestroyed || privateMode ||
                    profiles.none { it.id == profileId }
                ) {
                    created.getOrNull()?.let { staleEngine ->
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            runCatching { staleEngine.clearAndClose() }
                        }
                    }
                    return@withContext
                }

                val candidate = created.getOrElse {
                    toastText = "The profile download queue couldn't be opened"
                    return@withContext
                }
                val engine = profileDownloadEngines[profileId] ?: candidate
                if (engine !== candidate) candidate.detach()
                profileDownloadEngines[profileId] = engine
                dispatchProfileDownloadEngineActions(profileId, engine, actions)
            }
        }
        profileDownloadEngineCreationJobs[profileId] = creation
    }

    /** Detach UI listeners without closing Fetch: background profile transfers continue. */
    fun detachDownloadObservers() {
        profileDownloadEngineCreationJobs.values.toList().forEach { it.cancel() }
        profileDownloadEngineCreationJobs.clear()
        pendingProfileDownloadEngineActions.clear()
        profileDownloadEngines.values.forEach { it.detach() }
        profileDownloadEngines.clear()
    }

    private fun closeProfileDownloadEngine(profileId: String) {
        profileDownloadEngineCreationJobs.remove(profileId)?.cancel()
        pendingProfileDownloadEngineActions.remove(profileId)
        val engine = profileDownloadEngines.remove(profileId)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { DownloadExecutionCoordinator.stopProfile(activity, profileId) }
            runCatching { engine?.clearAndClose() }
        }
    }

    private fun requestDownloadNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
        val permission = android.Manifest.permission.POST_NOTIFICATIONS
        if (activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return

        val alreadyPrompted = prefs.getBoolean("downloadNotificationPrompted", false)
        if (alreadyPrompted) {
            toastText = "Download notifications are disabled. Enable them in Android app settings."
            return
        }
        prefs.edit().putBoolean("downloadNotificationPrompted", true).apply()
        activity.requestPermissions(arrayOf(permission), DOWNLOAD_NOTIFICATION_REQUEST)
    }

    private fun startDownload(
        tabId: String,
        url: String,
        userAgent: String?,
        disposition: String?,
        mimeType: String?
    ) {
        if (privateMode) {
            startPrivateDownload(url, userAgent, mimeType, disposition)
            return
        }
        // Ask the user to accept or reject before starting any download.
        val downloadTitle = resolveDownloadFileName(url, disposition, mimeType)
            .takeIf { it.isNotBlank() && it != "download" }
            ?: fallbackPageTitle(url)
        pendingDownloadConfirmation = PendingDownloadConfirmation(
            tabId = tabId,
            url = url,
            title = downloadTitle,
            userAgent = userAgent,
            disposition = disposition,
            mimeType = mimeType
        )
    }

    private fun proceedDownload(
        tabId: String,
        url: String,
        userAgent: String?,
        disposition: String?,
        mimeType: String?
    ) {
        val sourceTab = tabs.firstOrNull { it.id == tabId } ?: return
        requestDownloadNotificationPermissionIfNeeded()

        // Resolve the owning profile's CookieManager on main, then read its
        // cookie header on I/O. CookieManager.getCookie is synchronous.
        val cookieManager = cookieManagerForTab(tabId)
        ioScope.launch {
            val cookies = runCatching { cookieManager?.getCookie(url) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed || privateMode ||
                    profiles.none { it.id == sourceTab.profileId }
                ) return@withContext
                enqueueProfileDownload(
                    sourceTab.profileId,
                    url,
                    userAgent,
                    disposition,
                    mimeType,
                    cookies
                )
            }
        }
    }

    private fun enqueueProfileDownload(
        profileId: String,
        url: String,
        userAgent: String?,
        disposition: String?,
        mimeType: String?,
        cookies: String?
    ) {
        if (privateMode || profiles.none { it.id == profileId } || !isHttpOrHttpsUrl(url)) return
        val existingEngine = profileDownloadEngines[profileId]
        toastText = "Preparing download…"

        ioScope.launch {
            val prepared = runCatching {
                val name = resolveDownloadFileName(url, disposition, mimeType)
                val storedFileName = UUID.randomUUID().toString() + "__" + name
                val downloadsRoot = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: throw IllegalStateException("Download storage is unavailable")
                val profileFolderName = "profile-" + profileId.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val profileFolder = File(downloadsRoot, profileFolderName)
                if (!profileFolder.exists() && !profileFolder.mkdirs()) {
                    throw IllegalStateException("Profile download storage is unavailable")
                }
                File(profileFolder, storedFileName)
            }
            val engineResult = if (existingEngine != null) {
                Result.success(existingEngine)
            } else {
                runCatching { createProfileDownloadEngine(profileId) }
            }

            val destination = prepared.getOrElse {
                withContext(Dispatchers.Main) {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        toastText = "Download couldn't start"
                    }
                }
                return@launch
            }
            val resolvedEngine = engineResult.getOrElse {
                withContext(Dispatchers.Main) {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        toastText = "Download couldn't start"
                    }
                }
                return@launch
            }

            // Register the manager in the controller's main-thread-owned map,
            // then call Fetch and schedule its OS runner away from the UI thread.
            val engine = withContext(NonCancellable + Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed || privateMode ||
                    profiles.none { it.id == profileId }
                ) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        runCatching { resolvedEngine.clearAndClose() }
                    }
                    return@withContext null
                }
                val current = profileDownloadEngines[profileId] ?: resolvedEngine
                if (current !== resolvedEngine) {
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        runCatching { resolvedEngine.detach() }
                    }
                }
                profileDownloadEngines[profileId] = current
                current
            } ?: return@launch

            val enqueueResult = runCatching {
                engine.enqueue(url, destination, userAgent, cookies, mimeType, wifiOnlyDownloads)
                DownloadExecutionCoordinator.ensureActive(activity, profileId, wifiOnlyDownloads)
            }
            withContext(Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed || privateMode ||
                    profiles.none { it.id == profileId }
                ) return@withContext
                if (enqueueResult.isSuccess) {
                    sheet = MilaSheet.NONE
                    downloadProgressDialogVisible = true
                    toastText = "Download started"
                } else {
                    toastText = "Download couldn't start"
                }
            }
        }
    }

    private fun privateDownloadDirectory(): File =
        File(activity.cacheDir, "mila-private-downloads")

    /** Removes session-only downloads and aborts any in-flight private transfer. */
    private fun finishPrivateExitIfReady() {
        if (
            privateCleanupCompleted ||
            !privateProviderCleanupCompleted ||
            !privateDownloadFilesCleanupCompleted
        ) return
        privateCleanupCompleted = true
        privateExitTimeout?.let(privateExitHandler::removeCallbacks)
        privateExitTimeout = null
        activity.finish()
    }

    private fun clearPrivateDownloadStorage(deleteFiles: Boolean = true) {
        privateDownloadPreparationJobs.values.toList().forEach { it.cancel() }
        privateDownloadPreparationJobs.clear()
        privateDownloadJobs.values.toList().forEach { it.cancel() }
        privateDownloadJobs.clear()
        privateDownloadPauseRequests.clear()
        privateDownloadQueue.clear()
        privateDownloadUserAgents.clear()
        privateDownloadRequestedMimeTypes.clear()
        privateDownloadConnections.values.toList().forEach { connection ->
            try { connection.disconnect() } catch (_: Throwable) { }
        }
        privateDownloadConnections.clear()
        privateDownloadFiles.clear()
        privateDownloadMimeTypes.clear()
        if (deleteFiles) privateDownloadDirectory().deleteRecursively()
    }

    private fun startPrivateDownload(
        url: String,
        userAgent: String?,
        mimeType: String?,
        disposition: String? = null
    ) {
        if (!isHttpOrHttpsUrl(url)) {
            toastText = "Private downloads support HTTP and HTTPS links only"
            return
        }
        if (privateExitStarted || activity.isFinishing || activity.isDestroyed) return
        val name = resolveDownloadFileName(url, disposition, mimeType)
        val id = nextPrivateDownloadId--
        val destination = File(
            privateDownloadDirectory(),
            UUID.randomUUID().toString() + "__" + name
        )
        toastText = "Preparing private download…"

        val preparationJob = ioScope.launch(start = CoroutineStart.LAZY) {
            try {
                val storageReady = runCatching {
                    if (!privateDownloadStorageReady.await()) {
                        throw IOException("Private download storage could not be reset")
                    }
                    val directory = privateDownloadDirectory()
                    if (!directory.exists() && !directory.mkdirs()) {
                        throw IOException("Private download storage is unavailable")
                    }
                    destination
                }
                withContext(Dispatchers.Main) {
                    if (
                        privateExitStarted || !privateMode ||
                        activity.isFinishing || activity.isDestroyed
                    ) {
                        return@withContext
                    }
                    val readyDestination = storageReady.getOrElse {
                        toastText = "Private download storage is unavailable"
                        return@withContext
                    }
                    privateDownloadFiles[id] = readyDestination
                    downloads.add(0, MilaDownload(
                        id = id,
                        title = name,
                        url = url,
                        status = "Queued",
                        profileId = "private",
                        mimeType = mimeType,
                        source = "private"
                    ))
                    privateDownloadUserAgents[id] = userAgent
                    privateDownloadRequestedMimeTypes[id] = mimeType
                    privateDownloadQueue.add(id)
                    sheet = MilaSheet.NONE
                    screen = MilaScreen.DOWNLOADS
                    pumpPrivateDownloadQueue()
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    privateDownloadPreparationJobs.remove(id)
                }
            }
        }
        privateDownloadPreparationJobs[id] = preparationJob
        preparationJob.start()
    }

    private fun pumpPrivateDownloadQueue() {
        while (privateDownloadJobs.values.count { it.isActive } < MAX_PRIVATE_DOWNLOAD_CONCURRENCY &&
            privateDownloadQueue.isNotEmpty()
        ) {
            val id = privateDownloadQueue.removeAt(0)
            val item = downloads.firstOrNull { it.id == id } ?: continue
            if (item.status != "Queued") continue
            val destination = privateDownloadFiles[id] ?: continue
            launchPrivateDownloadTransfer(
                id = id,
                url = item.url,
                userAgent = privateDownloadUserAgents[id],
                mimeType = privateDownloadRequestedMimeTypes[id],
                destination = destination
            )
        }
    }

    private fun queuePrivateDownload(id: Long) {
        val item = downloads.firstOrNull { it.id == id } ?: return
        if (item.status == "Downloading" || privateDownloadQueue.contains(id)) return
        if (!privateDownloadQueue.contains(id)) privateDownloadQueue.add(id)
        val index = downloads.indexOfFirst { it.id == id }
        if (index >= 0) downloads[index] = downloads[index].copy(status = "Queued")
        pumpPrivateDownloadQueue()
    }

    private fun launchPrivateDownloadTransfer(
        id: Long,
        url: String,
        userAgent: String?,
        mimeType: String?,
        destination: File
    ) {
        if (privateDownloadJobs[id]?.isActive == true) return
        privateDownloadPauseRequests.remove(id)
        val rowIndex = downloads.indexOfFirst { it.id == id }
        if (rowIndex >= 0) downloads[rowIndex] = downloads[rowIndex].copy(status = "Downloading")
        privateDownloadJobs[id] = ioScope.launch {
            try {
                val result = downloadPrivateFile(
                    id = id,
                    url = url,
                    userAgent = userAgent,
                    fallbackMimeType = mimeType,
                    destination = destination
                )
                val completedBytes = result.file.length()
                val discardResult = withContext(Dispatchers.Main) {
                    privateDownloadJobs.remove(id)
                    privateDownloadMimeTypes[id] = result.mimeType
                    val index = downloads.indexOfFirst { it.id == id }
                    if (index >= 0) {
                        privateDownloadFiles[id] = result.file
                        downloads[index] = downloads[index].copy(
                            title = result.file.name.substringAfter("__", result.file.name),
                            status = "Complete",
                            downloadedBytes = completedBytes,
                            totalBytes = completedBytes,
                            mimeType = result.mimeType
                        )
                    }
                    privateDownloadUserAgents.remove(id)
                    privateDownloadRequestedMimeTypes.remove(id)
                    pumpPrivateDownloadQueue()
                    index < 0
                }
                if (discardResult) {
                    runCatching { result.file.delete() }
                    runCatching { partialDownloadFile(destination).delete() }
                }
            } catch (cancelled: CancellationException) {
                val partialBytes = runCatching { partialDownloadFile(destination).length() }.getOrDefault(0L)
                withContext(NonCancellable + Dispatchers.Main) {
                    privateDownloadJobs.remove(id)
                    val index = downloads.indexOfFirst { it.id == id }
                    val wasPaused = privateDownloadPauseRequests.remove(id)
                    if (index >= 0 && wasPaused) {
                        downloads[index] = downloads[index].copy(
                            status = "Paused",
                            downloadedBytes = partialBytes
                        )
                    }
                    pumpPrivateDownloadQueue()
                }
                throw cancelled
            } catch (error: Throwable) {
                val pausedByDisconnect = privateDownloadPauseRequests.remove(id)
                val partialBytes = runCatching { partialDownloadFile(destination).length() }.getOrDefault(0L)
                withContext(NonCancellable + Dispatchers.Main) {
                    privateDownloadJobs.remove(id)
                    val index = downloads.indexOfFirst { it.id == id }
                    if (index >= 0) {
                        downloads[index] = downloads[index].copy(
                            status = if (pausedByDisconnect) "Paused" else "Failed",
                            downloadedBytes = partialBytes
                        )
                    }
                    if (!pausedByDisconnect) toastText = "Private download failed"
                    pumpPrivateDownloadQueue()
                }
            }
        }
    }

    private fun partialDownloadFile(destination: File): File =
        File(destination.parentFile, destination.name + ".part")

    private data class PrivateDownloadResult(val file: File, val mimeType: String)

    /**
     * Private downloads stay in the :private process and cache. Range requests
     * resume a paused partial file; redirects are followed manually so cookies
     * are obtained for the destination URL rather than forwarded across origins.
     * The final response headers determine the saved filename and extension.
     */
    private suspend fun downloadPrivateFile(
        id: Long,
        url: String,
        userAgent: String?,
        fallbackMimeType: String?,
        destination: File,
        forceRestart: Boolean = false
    ): PrivateDownloadResult {
        var currentUrl = URL(url)
        val partial = partialDownloadFile(destination)
        if (forceRestart) partial.delete()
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
                val offset = partial.length()
                if (offset > 0L && !forceRestart) {
                    connection.setRequestProperty("Range", "bytes=$offset-")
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
                if (responseCode == 416 && offset > 0L && !forceRestart) {
                    partial.delete()
                    connection.disconnect()
                    return downloadPrivateFile(
                        id, url, userAgent, fallbackMimeType, destination, forceRestart = true
                    )
                }
                if (responseCode !in 200..299) {
                    throw IOException("Private download server returned HTTP $responseCode")
                }

                val rangeHeader = connection.getHeaderField("Content-Range")
                val rangeStart = contentRangeStart(rangeHeader, offset)
                if (responseCode == 206 && rangeStart != offset) {
                    partial.delete()
                    throw IOException("Download server returned an invalid byte range")
                }
                val append = responseCode == 206 && offset > 0L && rangeStart == offset
                val actualOffset = if (append) offset else 0L
                val contentLength = connection.contentLengthLong
                val totalBytes = connection.getHeaderField("Content-Range")
                    ?.substringAfterLast('/')
                    ?.toLongOrNull()
                    ?: if (contentLength >= 0L) actualOffset + contentLength else -1L
                val responseMimeType = connection.contentType
                    ?.substringBefore(';')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                val responseDisposition = connection.getHeaderField("Content-Disposition")
                val resolvedName = resolveDownloadFileName(
                    currentUrl.toExternalForm(),
                    responseDisposition,
                    responseMimeType ?: fallbackMimeType
                )
                val filePrefix = destination.name.substringBefore("__", destination.name)
                val completedDestination = File(destination.parentFile, "${filePrefix}__${resolvedName}")
                var bytesWritten = actualOffset
                var lastUpdateAt = android.os.SystemClock.elapsedRealtime()
                var lastUpdateBytes = bytesWritten
                connection.inputStream.use { input ->
                    FileOutputStream(partial, append).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            bytesWritten += read
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (bytesWritten - lastUpdateBytes >= 128 * 1024L || now - lastUpdateAt >= 300L) {
                                withContext(Dispatchers.Main) {
                                    val index = downloads.indexOfFirst { it.id == id }
                                    if (index >= 0) {
                                        downloads[index] = downloads[index].copy(
                                            status = "Downloading",
                                            downloadedBytes = bytesWritten,
                                            totalBytes = totalBytes,
                                            mimeType = responseMimeType ?: fallbackMimeType
                                        )
                                    }
                                }
                                lastUpdateAt = now
                                lastUpdateBytes = bytesWritten
                            }
                        }
                    }
                }
                if (totalBytes >= 0L && bytesWritten != totalBytes) {
                    throw IOException("Private download ended before all expected bytes arrived")
                }
                destination.parentFile?.mkdirs()
                if (completedDestination.exists() && completedDestination != destination) {
                    throw IOException("A file with the resolved download name already exists")
                }
                if (completedDestination == destination && destination.exists() && !destination.delete()) {
                    throw IOException("Couldn't replace the existing download file")
                }
                if (!partial.renameTo(completedDestination)) {
                    partial.copyTo(completedDestination, overwrite = false)
                    partial.delete()
                }
                if (completedDestination != destination) destination.delete()
                val resolvedMime = responseMimeType
                    ?: fallbackMimeType?.takeIf { it.isNotBlank() }
                    ?: URLConnection.guessContentTypeFromName(completedDestination.name)
                    ?: "*/*"
                return PrivateDownloadResult(completedDestination, resolvedMime)
            } finally {
                privateDownloadConnections.remove(id, connection)
                connection.disconnect()
            }
        }
        throw IOException("Private download exceeded the redirect limit")
    }

    fun updateDownloadConcurrency(value: Int) {
        val normalized = value.coerceIn(1, 8)
        if (downloadConcurrency == normalized) return
        downloadConcurrency = normalized
        val engines = profileDownloadEngines.values.toList()
        if (engines.isNotEmpty()) {
            ioScope.launch {
                engines.forEach { engine -> runCatching { engine.setConcurrentLimit(normalized) } }
            }
        }
        persistSetting("downloadConcurrency", normalized)
    }

    fun updateWifiOnlyDownloads(enabled: Boolean) {
        wifiOnlyDownloads = enabled
        persistSetting("wifiOnlyDownloads", enabled)
    }

    fun updateDownloadPriority(item: MilaDownload, priorityName: String) {
        if (item.source != "fetch" || privateMode) return
        val priority = when (priorityName) {
            "High" -> com.tonyodev.fetch2.Priority.HIGH
            "Low" -> com.tonyodev.fetch2.Priority.LOW
            else -> com.tonyodev.fetch2.Priority.NORMAL
        }
        withProfileDownloadEngine(item.profileId) { engine ->
            engine.setPriority(item.id.toInt(), priority)
        }
    }

    fun canPauseDownload(item: MilaDownload): Boolean =
        if (privateMode) {
            item.source == "private" && item.id < 0L && item.status in setOf("Downloading", "Queued")
        } else {
            item.source == "fetch" && item.status in setOf("Downloading", "Queued")
        }

    fun canResumeDownload(item: MilaDownload): Boolean =
        if (privateMode) {
            item.source == "private" && item.id < 0L && item.status == "Paused"
        } else {
            item.source == "fetch" && item.status == "Paused"
        }

    fun pauseDownload(item: MilaDownload) {
        if (!privateMode && item.source == "fetch") {
            withProfileDownloadEngine(item.profileId) { engine ->
                engine.pause(item.id.toInt())
            }
            return
        }
        if (!privateMode) {
            toastText = "This older system-managed download cannot be paused in Mila"
            return
        }
        if (!canPauseDownload(item)) return
        if (privateDownloadQueue.remove(item.id)) {
            val index = downloads.indexOfFirst { it.id == item.id }
            if (index >= 0) downloads[index] = downloads[index].copy(status = "Paused")
            return
        }
        privateDownloadPauseRequests.add(item.id)
        privateDownloadConnections.remove(item.id)?.let { connection ->
            runCatching { connection.disconnect() }
        }
        privateDownloadJobs[item.id]?.cancel(CancellationException("Paused by user"))
    }

    fun resumeDownload(item: MilaDownload) {
        if (!privateMode && item.source == "fetch" && canResumeDownload(item)) {
            withProfileDownloadEngine(item.profileId) { engine ->
                engine.resume(item.id.toInt())
                DownloadExecutionCoordinator.ensureActive(activity, item.profileId, wifiOnlyDownloads)
            }
            return
        }
        if (!privateMode || !canResumeDownload(item)) return
        if (privateDownloadFiles[item.id] == null) return
        privateDownloadUserAgents.putIfAbsent(item.id, null)
        privateDownloadRequestedMimeTypes.putIfAbsent(item.id, item.mimeType)
        queuePrivateDownload(item.id)
    }

    fun canCancelDownload(item: MilaDownload): Boolean =
        if (privateMode) {
            item.source == "private" && item.status in setOf("Downloading", "Queued", "Paused")
        } else {
            item.source == "fetch" && item.status in setOf("Downloading", "Queued", "Paused")
        }

    fun cancelDownload(item: MilaDownload) {
        if (privateMode) {
            removeDownload(item)
        } else if (item.source == "fetch") {
            withProfileDownloadEngine(item.profileId) { engine ->
                engine.cancel(item.id.toInt())
            }
        } else {
            toastText = "This older system-managed download cannot be cancelled here"
        }
    }

    fun retryDownload(item: MilaDownload) {
        if (item.status !in setOf("Failed", "Cancelled")) return
        if (privateMode) {
            val destination = privateDownloadFiles[item.id]
            if (destination != null) {
                privateDownloadRequestedMimeTypes[item.id] = item.mimeType
                queuePrivateDownload(item.id)
            } else {
                startPrivateDownload(item.url, null, item.mimeType)
            }
            return
        }
        if (item.source != "fetch") {
            toastText = "This item is not in Mila's advanced download queue"
            return
        }
        if (profiles.none { it.id == item.profileId }) {
            toastText = "The original download profile no longer exists"
            return
        }
        withProfileDownloadEngine(item.profileId) { engine ->
            engine.retry(item.id.toInt())
            DownloadExecutionCoordinator.ensureActive(activity, item.profileId, wifiOnlyDownloads)
        }
    }

    /** Publish a completed profile download to the public Downloads collection. */
    fun publishDownloadToPublicStorage(item: MilaDownload) {
        if (item.status != "Complete" || item.filePath.isNullOrBlank()) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val source = File(item.filePath)
        if (!source.isFile) return
        val key = source.absolutePath
        if (key in publishedDownloadPaths) return
        publishedDownloadPaths.add(key)
        ioScope.launch {
            runCatching {
                val resolver = activity.contentResolver
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val displayName = item.title.ifBlank { source.name.substringAfter("__", source.name) }
                val relativePath = "Download/"
                val projection = arrayOf(MediaStore.Downloads._ID)
                val selection = "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?"
                val selectionArgs = arrayOf(displayName, relativePath)
                resolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
                    if (cursor.moveToFirst()) return@runCatching
                }
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                    put(MediaStore.Downloads.MIME_TYPE, item.mimeType ?: "*/*")
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values) ?: return@runCatching
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
        }
    }

    /** An extension-less ZIP with AndroidManifest.xml and classes.dex is an APK. */
    private fun isAndroidPackageArchive(file: File): Boolean = runCatching {
        java.util.zip.ZipFile(file).use { zip ->
            zip.getEntry("AndroidManifest.xml") != null && zip.getEntry("classes.dex") != null
        }
    }.getOrDefault(false)

    /** Local file for a completed download, including the private download store. */
    fun resolveDownloadFile(item: MilaDownload): File? = if (privateMode) {
        privateDownloadFiles[item.id]
    } else {
        item.filePath?.let(::File)
    }

    fun openDownload(item: MilaDownload) {
        if (item.status != "Complete") {
            toastText = if (privateMode) {
                "Private download isn't complete yet"
            } else {
                "Download isn't complete yet"
            }
            return
        }
        val file = if (privateMode) {
            privateDownloadFiles[item.id]
        } else {
            item.filePath?.let(::File)
        }
        if (file == null) {
            toastText = "Downloaded file is unavailable"
            return
        }
        val authority = if (privateMode) {
            "${activity.packageName}.private-downloads"
        } else {
            "${activity.packageName}.upload-capture"
        }
        val fallbackMime = if (privateMode) {
            privateDownloadMimeTypes[item.id]
        } else {
            item.mimeType
        }

        // File existence checks, MIME sniffing and FileProvider's canonical-path
        // resolution touch disk. Prepare the URI off-main, then launch Android's
        // chooser for media/files and the package installer for APKs.
        ioScope.launch {
            val prepared = runCatching {
                if (!file.isFile) throw IOException("Downloaded file is missing")
                val uri = FileProvider.getUriForFile(activity, authority, file)
                val header = ByteArray(64).let { buffer ->
                    file.inputStream().use { input ->
                        val count = input.read(buffer)
                        if (count > 0) buffer.copyOf(count) else ByteArray(0)
                    }
                }
                var mimeType = resolveDownloadOpenMimeType(file.name, fallbackMime, header)
                val extension = file.name.substringAfterLast('.', "").lowercase()
                if (mimeType == "application/zip" &&
                    extension in setOf("", "zip", "bin", "dat", "download") &&
                    isAndroidPackageArchive(file)
                ) {
                    mimeType = "application/vnd.android.package-archive"
                }
                val isPackage = mimeType == "application/vnd.android.package-archive"
                val viewIntent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .apply { clipData = ClipData.newRawUri("download", uri) }
                if (isPackage) {
                    viewIntent
                } else {
                    Intent.createChooser(viewIntent, "Open with").apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
            }
            withContext(Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed) return@withContext
                prepared.onSuccess { intent ->
                    runCatching { activity.startActivity(intent) }
                        .onFailure { toastText = "No app can open this file" }
                }.onFailure {
                    toastText = if (privateMode) {
                        "This private download couldn't be opened"
                    } else {
                        "This downloaded file couldn't be opened"
                    }
                }
            }
        }
    }

    fun removeDownload(item: MilaDownload) {
        if (privateMode) {
            privateDownloadQueue.remove(item.id)
            privateDownloadPauseRequests.remove(item.id)
            privateDownloadUserAgents.remove(item.id)
            privateDownloadRequestedMimeTypes.remove(item.id)
            privateDownloadJobs.remove(item.id)?.cancel()
            privateDownloadConnections.remove(item.id)?.let {
                try { it.disconnect() } catch (_: Throwable) { }
            }
            privateDownloadFiles.remove(item.id)?.let { destination ->
                ioScope.launch {
                    runCatching {
                        destination.delete()
                        partialDownloadFile(destination).delete()
                    }
                }
            }
            privateDownloadMimeTypes.remove(item.id)
            downloads.removeAll { it.id == item.id }
            pumpPrivateDownloadQueue()
            toastText = "Private download removed"
            return
        }
        if (item.source == "fetch") {
            withProfileDownloadEngine(item.profileId) { engine ->
                engine.delete(item.id.toInt())
            }
            return
        }
        toastText = "This item is not in Mila's advanced download queue"
    }

    private fun recordHistory(url: String, title: String, profileId: String) {
        if (privateMode || url == "about:blank" || !url.startsWith("http")) return
        history.add(0, MilaHistoryItem(UUID.randomUUID().toString(), profileId, title, url, System.currentTimeMillis()))
        while (history.size > 500) history.removeAt(history.lastIndex)
        persistHistory()
    }

    private fun offerUndo(
        message: String,
        undo: () -> Unit,
        commit: () -> Unit = {}
    ) {
        pendingUndoActions.add(PendingBrowserUndo(message, undo, commit))
        while (pendingUndoActions.size > 12) {
            pendingUndoActions.removeAt(0).commit()
        }
        undoMessage = if (pendingUndoActions.size == 1) message
        else "${pendingUndoActions.size} items changed"
        undoVersion++
    }

    fun undoLastAction() {
        val pending = pendingUndoActions.removeLastOrNull() ?: return
        runCatching { pending.undo() }
            .onFailure { toastText = "Undo couldn't restore this item" }
        undoMessage = when (pendingUndoActions.size) {
            0 -> ""
            1 -> pendingUndoActions.last().message
            else -> "${pendingUndoActions.size} items changed"
        }
        undoVersion++
    }

    fun commitPendingUndoActions() {
        pendingUndoActions.toList().forEach { action ->
            runCatching { action.commit() }
        }
        pendingUndoActions.clear()
        undoMessage = ""
        undoVersion++
    }

    fun notifyToast(
        message: String,
        actionLabel: String? = null,
        action: (() -> Unit)? = null
    ) {
        toastActionLabel = actionLabel.orEmpty()
        toastAction = action
        toastText = message
    }

    fun consumeToast() {
        toastText = ""
        toastActionLabel = ""
        toastAction = null
    }

    fun performToastAction() {
        val action = toastAction
        consumeToast()
        runCatching { action?.invoke() }
            .onFailure { toastText = "That action couldn't be completed" }
    }

    private fun normalizeAddress(input: String): String =
        normalizeBrowserInput(input, searchEngine)
    /**
     * WebView APIs must stay on the main thread, but iterating every retained
     * renderer in a tap callback can still monopolize that frame. Apply a small
     * first batch immediately, then continue across frames. Repeated changes to
     * the same setting replace the older queued work with the newest value.
     */
    private fun scheduleWebViewUpdates(
        key: String,
        snapshot: List<Pair<String, WebView>> = webViews.toList().sortedBy { it.first != activeTabId },
        update: (String, WebView) -> Unit
    ) {
        webViewUpdateJobs.remove(key)?.let(webViewUpdateHandler::removeCallbacks)
        if (snapshot.isEmpty()) return

        var nextIndex = 0
        lateinit var runnable: Runnable
        runnable = Runnable {
            if (activity.isFinishing || activity.isDestroyed) {
                if (webViewUpdateJobs[key] === runnable) webViewUpdateJobs.remove(key)
                return@Runnable
            }
            val endIndex = (nextIndex + 3).coerceAtMost(snapshot.size)
            while (nextIndex < endIndex) {
                val (tabId, view) = snapshot[nextIndex++]
                if (webViews[tabId] === view) runCatching { update(tabId, view) }
            }
            if (nextIndex < snapshot.size) {
                webViewUpdateHandler.postDelayed(runnable, 16L)
            } else if (webViewUpdateJobs[key] === runnable) {
                webViewUpdateJobs.remove(key)
            }
        }
        webViewUpdateJobs[key] = runnable
        webViewUpdateHandler.post(runnable)
    }

    private fun webNameFor(profileId: String): String =
        profiles.firstOrNull { it.id == profileId }?.webProfileName ?: "mila_profile_" + profileId

    private fun <T> persistJsonCollection(
        key: String,
        snapshot: List<T>,
        synchronous: Boolean = false,
        serialize: (List<T>) -> String
    ) {
        if (privateMode) return
        val revision = synchronized(collectionPersistenceLock) {
            val next = (collectionPersistenceRevisions[key] ?: 0L) + 1L
            collectionPersistenceRevisions[key] = next
            next
        }
        val writeSnapshot: () -> Unit = {
            val encoded = serialize(snapshot)
            synchronized(collectionPersistenceLock) {
                if (collectionPersistenceRevisions[key] == revision) {
                    prefs.edit().putString(key, encoded).apply()
                }
            }
        }
        if (synchronous) {
            runCatching { writeSnapshot() }
        } else {
            ioScope.launch {
                val isCurrent = synchronized(collectionPersistenceLock) {
                    collectionPersistenceRevisions[key] == revision
                }
                if (!isCurrent) return@launch
                runCatching { writeSnapshot() }
            }
        }
    }

    private fun persistProfiles(synchronous: Boolean = false) {
        if (privateMode) return
        val snapshot = profiles.toList()
        val defaultShowBack = toolbarShowBack
        val defaultShowPageIcon = toolbarShowPageIcon
        val defaultShowReload = toolbarShowReload
        val defaultShowHome = toolbarShowHome
        val defaultShowTabs = toolbarShowTabs
        persistJsonCollection("profiles", snapshot, synchronous) { items ->
            JSONArray().apply {
                items.forEach { profile ->
                    put(JSONObject().put("id", profile.id).put("name", profile.name).put("accent", profile.accent)
                        .put("web", profile.webProfileName).put("default", profile.isDefault)
                        .put("tabPreviewSize", profile.tabPreviewSize).put("toolbarDensity", profile.toolbarDensity)
                        .put("toolbarGradientIndex", profile.toolbarGradientIndex)
                        .put("toolbarShowBack", profile.toolbarShowBack ?: defaultShowBack)
                        .put("toolbarShowPageIcon", profile.toolbarShowPageIcon ?: defaultShowPageIcon)
                        .put("toolbarShowReload", profile.toolbarShowReload ?: defaultShowReload)
                        .put("toolbarShowHome", profile.toolbarShowHome ?: defaultShowHome)
                        .put("toolbarShowTabs", profile.toolbarShowTabs ?: defaultShowTabs)
                        .put("icon", profile.iconKey)
                        .put("iconOrb", profile.iconOrbEnabled)
                        .put("groupIcon", profile.groupIconKey)
                        .put("omniboxLoadingStyle", profile.omniboxLoadingStyle)
                        .put("desktopSite", profile.desktopSite))
                }
            }.toString()
        }
    }

    private fun persistTabs(synchronous: Boolean = false) {
        if (privateMode) return
        pendingTabPersistence?.let(webViewUpdateHandler::removeCallbacks)
        pendingTabPersistence = null
        if (synchronous) {
            persistTabsSnapshot(synchronous = true)
            return
        }
        lateinit var pending: Runnable
        pending = Runnable {
            if (pendingTabPersistence === pending) pendingTabPersistence = null
            if (!activity.isFinishing && !activity.isDestroyed) persistTabsSnapshot()
        }
        pendingTabPersistence = pending
        webViewUpdateHandler.postDelayed(pending, TAB_PERSIST_DEBOUNCE_MILLIS)
    }

    private fun persistActiveTabSelection() {
        if (privateMode) return
        if (activeTabId.isNotBlank()) activeTabIdsByProfile[activeProfileId] = activeTabId
        val activeMapJson = JSONObject().apply {
            activeTabIdsByProfile.forEach { (profileId, tabId) -> put(profileId, tabId) }
        }
        val visitHistoryJson = JSONArray().apply { tabVisitHistory.forEach { put(it) } }
        val profileSnapshot = activeProfileId
        val tabSnapshot = activeTabId
        val revision = synchronized(tabPersistenceLock) { ++tabPersistenceRevision }
        synchronized(tabPersistenceLock) {
            if (revision == tabPersistenceRevision) {
                prefs.edit()
                    .putString("tabVisitHistory", visitHistoryJson.toString())
                    .putString("profileActiveTabIds", activeMapJson.toString())
                    .putString("activeProfileId", profileSnapshot)
                    .putString("activeTabId", tabSnapshot)
                    .apply()
            }
        }
    }

    private fun persistTabsSnapshot(synchronous: Boolean = false) {
        if (privateMode) return

        // Snapshot after the rapid interaction burst has settled, then serialize
        // and write away from the main thread for ordinary tab metadata changes.
        val tabSnapshot = tabs.filterNot { it.isPrivate }.toList()

        val activeTabSnapshot = activeTabIdsByProfile.toMap()
        val visitHistorySnapshot = tabVisitHistory.toList()
        val activeProfileSnapshot = activeProfileId
        val activeTabSnapshotId = activeTabId
        val validTabProfiles = tabSnapshot.associate { it.id to it.profileId }
        val validActiveTabs = activeTabSnapshot.filter { (profileId, tabId) ->
            validTabProfiles[tabId] == profileId
        }
        activeTabIdsByProfile.keys.retainAll(validActiveTabs.keys)
        val validVisitHistory = visitHistorySnapshot.filter { it in validTabProfiles }

        val revision = synchronized(tabPersistenceLock) {
            ++tabPersistenceRevision
        }
        val persistSnapshot: () -> Unit = {
            val tabsJson = JSONArray().apply {
                tabSnapshot.forEach { tab ->
                    put(
                        JSONObject()
                            .put("id", tab.id)
                            .put("profile", tab.profileId)
                            .put("web", tab.webProfileName)
                            .put("url", tab.url)
                            .put("title", tab.title)
                            .put("thumbnail", tab.thumbnailPath ?: "")
                            .put("pinned", tab.isPinned)
                            .put("group", tab.groupName ?: "")
                            .put("groupIcon", tab.groupIconKey ?: "")
                            .put("desktopSite", tab.desktopSite)
                            .put("opener", tab.openerTabId ?: "")
                    )
                }
            }
            val activeMapJson = JSONObject().apply {
                validActiveTabs.forEach { (profileId, tabId) -> put(profileId, tabId) }
            }
            val visitHistoryJson = JSONArray().apply {
                validVisitHistory.forEach { put(it) }
            }

            // Serialize and write only the newest snapshot. The check and
            // preference update share the short revision lock.
            synchronized(tabPersistenceLock) {
                if (revision == tabPersistenceRevision) {
                    prefs.edit()
                        .putString("tabs", tabsJson.toString())
                        .putString("tabVisitHistory", visitHistoryJson.toString())
                        .putString("profileActiveTabIds", activeMapJson.toString())
                        // Keep the legacy single-profile keys synchronized for migration.
                        .putString("activeProfileId", activeProfileSnapshot)
                        .putString("activeTabId", activeTabSnapshotId)
                        .apply()
                }
            }
        }
        if (synchronous) persistSnapshot() else ioScope.launch { persistSnapshot() }
    }

    private fun recentlyClosedStateDirectory(): File =
        File(activity.filesDir, "mila/recently-closed")

    private fun isValidRecentlyClosedStatePath(path: String): Boolean = runCatching {
        val root = recentlyClosedStateDirectory().canonicalFile
        val candidate = File(path).canonicalFile
        candidate.path.startsWith(root.path + File.separator) &&
            candidate.isFile &&
            candidate.length() in 1..MAX_WEBVIEW_STATE_PER_TAB_BYTES.toLong()
    }.getOrDefault(false)

    private fun captureRecentlyClosedWebViewStateAsync(tabId: String, view: WebView) {
        Handler(Looper.getMainLooper()).postDelayed({
            if (webViews[tabId] !== view) return@postDelayed

            // WebView state APIs must run on the view's main thread. Defer this
            // bounded snapshot until after the close transition has rendered.
            val savedState = runCatching {
                val state = Bundle()
                if (WebViewFeature.isFeatureSupported(WebViewFeature.SAVE_STATE)) {
                    WebViewCompat.saveState(view, state, MAX_WEBVIEW_STATE_PER_TAB_BYTES, true)
                } else {
                    view.saveState(state)
                }
                state
            }.getOrNull()

            destroyWebView(tabId, false)
            if (savedState == null) {
                pendingRecentlyClosedStateCaptures.remove(tabId)
                val restoreTabId = pendingRecentlyClosedRestoreTabIds.remove(tabId)
                if (restoreTabId != null && activeTabId == restoreTabId) {
                    boundWebViewHost?.let { host ->
                        lastBoundSelectedTabId = ""
                        bindWebViewHost(host, tabs.firstOrNull { it.id == restoreTabId })
                    }
                }
                return@postDelayed
            }

            // Parcel serialization and disk writes are kept off the UI thread.
            ioScope.launch {
                val path = runCatching {
                    val parcel = Parcel.obtain()
                    val bytes = try {
                        parcel.writeBundle(savedState)
                        parcel.marshall()
                    } finally {
                        parcel.recycle()
                    }
                    if (bytes.isEmpty() || bytes.size > MAX_WEBVIEW_STATE_PER_TAB_BYTES) {
                        null
                    } else {
                        val directory = recentlyClosedStateDirectory()
                        if (!directory.exists() && !directory.mkdirs()) {
                            null
                        } else {
                            val file = File(directory, UUID.randomUUID().toString() + ".state")
                            val pending = File(directory, file.name + ".part")
                            pending.writeBytes(bytes)
                            if (pending.renameTo(file)) file.absolutePath
                            else {
                                pending.delete()
                                null
                            }
                        }
                    }
                }.getOrNull()

                withContext(Dispatchers.Main) {
                    pendingRecentlyClosedStateCaptures.remove(tabId)
                    val restoreTabId = pendingRecentlyClosedRestoreTabIds.remove(tabId)
                    if (restoreTabId != null && tabs.any { it.id == restoreTabId }) {
                        pendingRestoredWebViewStates[restoreTabId] = savedState
                        if (path != null) ioScope.launch { File(path).delete() }
                        if (activeTabId == restoreTabId) {
                            boundWebViewHost?.let { host ->
                                lastBoundSelectedTabId = ""
                                bindWebViewHost(host, tabs.firstOrNull { it.id == restoreTabId })
                            }
                        }
                    } else {
                        val index = recentlyClosedTabs.indexOfFirst { it.id == tabId }
                        if (index >= 0 && path != null) {
                            recentlyClosedTabs[index] = recentlyClosedTabs[index].copy(webViewStatePath = path)
                            persistRecentlyClosedTabs()
                        } else if (path != null) {
                            ioScope.launch { File(path).delete() }
                        }
                    }
                }
            }
        }, 96L)
    }

    private fun loadRecentlyClosedWebViewState(path: String): Bundle? {
        if (!isValidRecentlyClosedStatePath(path)) return null
        return runCatching {
            val bytes = File(path).readBytes()
            val parcel = Parcel.obtain()
            try {
                parcel.unmarshall(bytes, 0, bytes.size)
                parcel.setDataPosition(0)
                parcel.readBundle(activity.classLoader)?.apply { classLoader = activity.classLoader }
            } finally {
                parcel.recycle()
            }
        }.getOrNull()
    }

    private fun deleteRecentlyClosedWebViewState(path: String?) {
        if (path.isNullOrBlank()) return
        ioScope.launch {
            runCatching {
                if (isValidRecentlyClosedStatePath(path)) File(path).delete()
            }
        }
    }

    private fun persistRecentlyClosedTabs(synchronous: Boolean = false) {
        if (privateMode) return
        val snapshot = recentlyClosedTabs.take(20)
            .filter { isHttpOrHttpsUrl(it.url) }
            .toList()
        persistJsonCollection("recentlyClosedTabs", snapshot, synchronous) { items ->
            JSONArray().apply {
                items.forEach { tab ->
                    put(JSONObject()
                        .put("id", tab.id)
                        .put("profile", tab.profileId)
                        .put("web", tab.webProfileName)
                        .put("url", tab.url)
                        .put("title", tab.title)
                        .put("pinned", tab.isPinned)
                        .put("group", tab.groupName ?: "").put("groupIcon", tab.groupIconKey ?: "")
                        .put("desktopSite", tab.desktopSite)
                        .put("webViewStatePath", tab.webViewStatePath ?: ""))
                }
            }.toString()
        }
    }

    private fun loadRecentlyClosedTabs() {
        if (privateMode) return
        recentlyClosedTabs.clear()
        val array = runCatching {
            JSONArray(prefs.getString("recentlyClosedTabs", "[]"))
        }.getOrNull() ?: return
        for (index in 0 until array.length().coerceAtMost(20)) {
            // Skip only the broken row. The old single try/catch cleared the entire
            // recent list when one persisted entry was malformed.
            runCatching {
                val item = array.getJSONObject(index)
                val profileId = item.optString("profile", activeProfileId)
                if (profiles.none { it.id == profileId }) return@runCatching
                val url = item.optString("url")
                if (!isHttpOrHttpsUrl(url)) return@runCatching
                val title = item.optString("title").takeIf {
                    it.isNotBlank() && it != url && !it.startsWith("http://") && !it.startsWith("https://")
                } ?: fallbackPageTitle(url)
                recentlyClosedTabs.add(
                    BrowserTab(
                        id = item.optString("id", UUID.randomUUID().toString()),
                        profileId = profileId,
                        webProfileName = item.optString("web", webNameFor(profileId)),
                        url = url,
                        title = title,
                        isPinned = item.optBoolean("pinned", false),
                        groupName = normalizeTabGroupName(item.optString("group").ifBlank { null }),
                        groupIconKey = item.optString("groupIcon").takeIf { it in profileIconKeys },
                        desktopSite = item.optBoolean("desktopSite", profiles.firstOrNull { it.id == profileId }?.desktopSite == true),
                        // Canonical-path and file-size validation runs when the user
                        // reopens this entry, on I/O, not during startup restoration.
                        webViewStatePath = item.optString("webViewStatePath").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    private fun persistBookmarks(synchronous: Boolean = false) {
        if (privateMode) return
        val snapshot = bookmarks.toList()
        persistJsonCollection("bookmarks", snapshot, synchronous) { items ->
            JSONArray().apply {
                items.forEach { bookmark ->
                    put(JSONObject().put("id", bookmark.id).put("profile", bookmark.profileId)
                        .put("title", bookmark.title).put("url", bookmark.url).put("folder", bookmark.folder))
                }
            }.toString()
        }
    }

    private fun persistHistory(synchronous: Boolean = false) {
        if (privateMode) return

        // Page-finished callbacks can arrive often. Snapshot the bounded history
        // list quickly, then serialize it on I/O and cancel superseded snapshots.
        val historySnapshot = history.toList()
        val revision = synchronized(historyPersistenceLock) {
            ++historyPersistenceRevision
        }

        fun persistSnapshot() {
            val array = JSONArray()
            historySnapshot.forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("profile", item.profileId)
                        .put("title", item.title)
                        .put("url", item.url)
                        .put("at", item.visitedAt)
                )
            }
            synchronized(historyPersistenceLock) {
                if (revision == historyPersistenceRevision) {
                    prefs.edit().putString("history", array.toString()).apply()
                }
            }
        }

        historyPersistenceJob?.cancel()
        if (synchronous) {
            persistSnapshot()
        } else {
            historyPersistenceJob = ioScope.launch {
                val array = JSONArray()
                for (item in historySnapshot) {
                    currentCoroutineContext().ensureActive()
                    if (revision != historyPersistenceRevision) return@launch
                    array.put(
                        JSONObject()
                            .put("id", item.id)
                            .put("profile", item.profileId)
                            .put("title", item.title)
                            .put("url", item.url)
                            .put("at", item.visitedAt)
                    )
                }
                synchronized(historyPersistenceLock) {
                    if (revision == historyPersistenceRevision) {
                        prefs.edit().putString("history", array.toString()).apply()
                    }
                }
            }
        }
    }

    private fun persistScripts(synchronous: Boolean = false) {
        if (privateMode) return
        val snapshot = scripts.toList()
        persistJsonCollection("scripts", snapshot, synchronous) { items ->
            JSONArray().apply {
                items.forEach { script ->
                    put(JSONObject().put("id", script.id).put("profile", script.profileId).put("name", script.name)
                        .put("match", script.matchPattern).put("source", script.source)
                        .put("enabled", script.enabled).put("private", script.allowPrivate)
                        .put("metadataHeader", script.metadataHeader))
                }
            }.toString()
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
        searchEngine = prefs.getString("searchEngine", "Google") ?: "Google"
        addressSuggestionsEnabled = prefs.getBoolean("addressSuggestionsEnabled", true)
        contentBlockerEnabled = prefs.getBoolean("contentBlockerEnabled", DEFAULT_TRACKER_BLOCKING_ENABLED)
        doNotTrackEnabled = prefs.getBoolean("doNotTrackEnabled", DEFAULT_DO_NOT_TRACK_ENABLED)
        externalAppLinkMode = normalizeExternalAppLinkMode(
            prefs.getString("externalAppLinkMode", DEFAULT_EXTERNAL_APP_LINK_MODE)
        )
        reducedMotionEnabled = prefs.getBoolean(
            "reducedMotionEnabled",
            MilaTokens.Motion.reduceMotionByDefault
        )
        reduceBlurEnabled = prefs.getBoolean("reduceBlurEnabled", false)
        readerTextScale = prefs.getInt("readerTextScale", 100).coerceIn(80, 180)
        readerLineSpacing = prefs.getInt("readerLineSpacing", 150).coerceIn(130, 200)
        readerTheme = prefs.getString("readerTheme", "Light")?.takeIf { it in setOf("Light", "Dark") } ?: "Light"
        val legacyDarkMode = prefs.getBoolean("darkMode", false).takeIf { prefs.contains("darkMode") }
        themeMode = initialMilaThemeMode(prefs.getString("themeMode", null), legacyDarkMode)
        darkMode = resolveMilaDarkMode(themeMode, systemAppearanceIsDark())
        dynamicPalette = prefs.getBoolean("dynamicPalette", false)
        softUiEnabled = prefs.getBoolean("softUiEnabled", false)
        showTabPreviews = prefs.getBoolean("showTabPreviews", true)
        showHomeQuickLinks = prefs.getBoolean("showHomeQuickLinks", true)
        showHomeSavedPages = prefs.getBoolean("showHomeSavedPages", true)
        showHomeRecentPages = prefs.getBoolean("showHomeRecentPages", true)
        newTabDensity = prefs.getString("newTabDensity", "Compact")
            ?.takeIf { it in setOf("Compact", "Comfortable") } ?: "Compact"
        interfaceDensity = normalizeInterfaceDensity(prefs.getString("interfaceDensity", "Compact"))
        actionLabelMode = normalizeActionLabelMode(prefs.getString("actionLabelMode", DEFAULT_ACTION_LABEL_MODE))
        iconSizeMode = prefs.getString("iconSizeMode", "Small")
            ?.takeIf { it in setOf("Small", "Standard", "Large") } ?: "Small"
        cornerStyle = prefs.getString("cornerStyle", "Rounded")
            ?.takeIf { it in setOf("Soft", "Rounded", "Square") } ?: "Rounded"
        confirmCloseTabs = prefs.getBoolean("confirmCloseTabs", true)
        accentStrength = prefs.getString("accentStrength", "Strong") ?: "Strong"
        paletteIndex = prefs.getInt("paletteIndex", 0).coerceIn(0, milaPalettes.lastIndex)
        toolbarDensity = prefs.getString("toolbarDensity", "Compact") ?: "Compact"
        tabPreviewSize = prefs.getString("tabPreviewSize", "Compact") ?: "Compact"
        toolbarPosition = prefs.getString("toolbarPosition", "Top")
            ?.takeIf { it in setOf("Top", "Bottom", "Split floating") } ?: "Top"
        hideToolbarOnScroll = prefs.getBoolean("hideToolbarOnScroll", false)
        addressDisplayMode = prefs.getString("addressDisplayMode", "Page title")
            ?.takeIf { it in setOf("Page title", "Domain", "Subdomain") } ?: "Page title"
        pageCacheEnabled = prefs.getBoolean("pageCacheEnabled", true)
        dataSaverEnabled = prefs.getBoolean("dataSaverEnabled", false)
        homePageMode = prefs.getString("homePageMode", "Home")
            ?.takeIf { it in setOf("Home", "New tab", "Start page", "History") } ?: "Home"
        startPageUrl = prefs.getString("startPageUrl", "").orEmpty()
        swipeToRefreshEnabled = prefs.getBoolean("swipeToRefreshEnabled", true)
        hapticFeedbackEnabled = prefs.getBoolean("hapticFeedbackEnabled", DEFAULT_HAPTIC_FEEDBACK_ENABLED)
        profileSwitchSoundEnabled = prefs.getBoolean("profileSwitchSoundEnabled", DEFAULT_PROFILE_SWITCH_SOUND_ENABLED)
        showTabGroupInOmnibox = prefs.getBoolean(
            "showTabGroupInOmnibox", DEFAULT_TAB_GROUP_OMNIBOX_ENABLED
        )
        pageLoadingStyle = normalizePageLoadingStyle(prefs.getString("pageLoadingStyle", DEFAULT_PAGE_LOADING_STYLE))
        downloadConcurrency = prefs.getInt("downloadConcurrency", 5).coerceIn(1, 8)
        wifiOnlyDownloads = prefs.getBoolean("wifiOnlyDownloads", false)
        toolbarGradientIndex = prefs.getInt("toolbarGradientIndex", 0).coerceIn(0, milaGradients.lastIndex)
        toolbarShowBack = prefs.getBoolean("toolbarShowBack", false)
        toolbarShowPageIcon = prefs.getBoolean("toolbarShowPageIcon", false)
        toolbarShowHome = prefs.getBoolean("toolbarShowHome", true)
        toolbarShowTabs = prefs.getBoolean("toolbarShowTabs", true)
        toolbarShowReload = prefs.getBoolean("toolbarShowReload", false)
        showStopLoadingButton = prefs.getBoolean("showStopLoadingButton", true)
        websiteJavaScriptEnabled = prefs.getBoolean("websiteJavaScriptEnabled", true)
        safeBrowsingEnabled = prefs.getBoolean("safeBrowsingEnabled", true)
        thirdPartyCookiesEnabled = prefs.getBoolean("thirdPartyCookiesEnabled", true)
        popupsEnabled = prefs.getBoolean("popupsEnabled", true)
        dialogsEnabled = prefs.getBoolean("dialogsEnabled", true)
        warningsEnabled = prefs.getBoolean("warningsEnabled", true)
        imagesEnabled = prefs.getBoolean("imagesEnabled", true)
        pageTextSize = normalizePageTextSize(prefs.getInt("pageTextSize", 100))
        // Surface color needs the loaded palette, accent strength and dynamic palette.
        webSurfaceColor = currentWebSurfaceColor()
        // Remove legacy controls that no longer map to real toolbar or animation behavior.
        prefs.edit()
            .remove("animationsEnabled")
            .remove("toolbarShowProfile")
            .remove("toolbarShowMenu")
            .apply()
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
        try {
            val array = JSONArray(prefs.getString("profiles", "[]"))
            val restored = buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val id = o.getString("id")
                    add(BrowserProfile(
                        id = id,
                        name = o.getString("name"),
                        accent = o.optInt("accent", MilaTokens.Colors.defaultAccent.toArgb()),
                        webProfileName = o.optString("web").ifBlank { "mila_profile_" + id },
                        isDefault = o.optBoolean("default", false),
                        tabPreviewSize = o.optString("tabPreviewSize", ""),
                        toolbarDensity = o.optString("toolbarDensity", ""),
                        toolbarGradientIndex = o.optInt("toolbarGradientIndex", -1),
                        toolbarShowBack = if (o.has("toolbarShowBack")) o.optBoolean("toolbarShowBack") else null,
                        toolbarShowPageIcon = if (o.has("toolbarShowPageIcon")) o.optBoolean("toolbarShowPageIcon") else null,
                        toolbarShowReload = if (o.has("toolbarShowReload")) o.optBoolean("toolbarShowReload") else null,
                        toolbarShowHome = if (o.has("toolbarShowHome")) o.optBoolean("toolbarShowHome") else null,
                        toolbarShowTabs = if (o.has("toolbarShowTabs")) o.optBoolean("toolbarShowTabs") else null,
                        iconKey = o.optString("icon", "person"),
                        desktopSite = o.optBoolean("desktopSite", false),
                        iconOrbEnabled = o.optBoolean("iconOrb", true),
                        groupIconKey = o.optString("groupIcon", "folder")
                            .takeIf { it in profileIconKeys } ?: "folder",
                        omniboxLoadingStyle = normalizePageLoadingStyle(
                            o.optString("omniboxLoadingStyle", prefs.getString("pageLoadingStyle", DEFAULT_PAGE_LOADING_STYLE))
                        ),
                    ))
                }
            }
            val legacySharedStores = duplicateProfileWebStoreNames(restored)
            val normalized = normalizeProfileWebStoreNames(restored)
            profiles.clear()
            profiles.addAll(normalized)
            if (normalized != restored) {
                // Do not copy or merge data from a legacy shared cookie jar. Every
                // affected profile now has a fresh store, and the orphaned shared
                // namespace is queued for deletion on the next safe startup.
                persistProfiles()
                legacySharedStores.forEach(::queueProfileStoreDeletion)
                // No WebViews have been created yet, so the legacy jars can be
                // deleted now; failures remain queued for the next safe startup.
                deletePendingProfileStores()
                toastText = "Profile website storage was separated. Sign in again in affected profiles."
            }
        } catch (_: Throwable) {
            profiles.clear()
        }
    }

    private fun loadTabs() {
        try {
            val array = JSONArray(prefs.getString("tabs", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val profile = o.optString("profile", activeProfileId)
                // The owning profile is the source of truth for its cookie jar.
                // Never restore a tab with a stale or shared legacy WebView name.
                tabs.add(BrowserTab(o.getString("id"), profile, webNameFor(profile),
                    o.optString("url", "about:blank"), o.optString("title", "New tab"),
                    thumbnailPath = o.optString("thumbnail").ifBlank { null },
                    isPinned = o.optBoolean("pinned", false),
                    groupName = normalizeTabGroupName(o.optString("group").ifBlank { null }),
                    groupIconKey = o.optString("groupIcon").takeIf { it in profileIconKeys },
                    desktopSite = o.optBoolean("desktopSite", profiles.firstOrNull { it.id == profile }?.desktopSite == true),
                    openerTabId = o.optString("opener").ifBlank { null }
                ))
            }
        } catch (_: Throwable) { tabs.clear() }
        tabVisitHistory.clear()
        try {
            val storedHistory = JSONArray(prefs.getString("tabVisitHistory", "[]"))
            for (index in 0 until storedHistory.length()) {
                storedHistory.optString(index).takeIf { id ->
                    id.isNotBlank() && tabs.any { it.id == id && !it.isPrivate }
                }?.let(tabVisitHistory::add)
            }
        } catch (_: Throwable) {
            tabVisitHistory.clear()
        }
        if (tabVisitHistory.isEmpty() && tabs.count { it.profileId == activeProfileId && !it.isPrivate } > 1) {
            tabs.filter { it.profileId == activeProfileId && !it.isPrivate && it.id != activeTabId }
                .asReversed()
                .forEach { tabVisitHistory.add(it.id) }
        }
    }

    private fun loadCollections() {
        try {
            val b = JSONArray(prefs.getString("bookmarks", "[]"))
            for (i in 0 until b.length()) {
                val o = b.getJSONObject(i)
                bookmarks.add(MilaBookmark(o.getString("id"), o.getString("profile"), o.getString("title"), o.getString("url"), o.optString("folder", "General")))
            }
            val h = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until h.length()) {
                val o = h.getJSONObject(i)
                history.add(MilaHistoryItem(o.getString("id"), o.getString("profile"), o.getString("title"), o.getString("url"), o.optLong("at")))
            }
            val storedPermissions = JSONArray(prefs.getString("sitePermissions", "[]"))
            for (i in 0 until storedPermissions.length()) {
                val item = storedPermissions.getJSONObject(i)
                sitePermissions.add(
                    MilaSitePermission(
                        item.getString("id"),
                        item.getString("profile"),
                        item.getString("origin"),
                        item.getString("permission"),
                        item.optBoolean("allowed", false),
                        item.optLong("updatedAt")
                    )
                )
            }
        } catch (_: Throwable) { }
        // Fetch queues are restored lazily by DownloadsScreen or when a new
        // transfer starts. Creating a Fetch instance for every profile here
        // blocks the first browser frame and duplicates work already owned by
        // the OS-managed background transfer runner.
        loadScripts()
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
                .put("private", true)
                .put("metadataHeader", item.metadataHeader))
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
                    item.optBoolean("private", false),
                    item.optString("metadataHeader", "")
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

    private fun systemAppearanceIsDark(): Boolean =
        (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun currentWebSurfaceColor(systemIsDark: Boolean = systemAppearanceIsDark()): Int =
        resolveMilaSurfaceColor(
            themeMode = themeMode,
            systemIsDark = systemIsDark,
            dynamicPalette = dynamicPalette,
            accent = androidx.compose.ui.graphics.Color(
                accentColorForStrength(
                    milaPalettes[activePaletteIndex].color.toInt(),
                    accentStrength
                )
            ),
            softUi = softUiEnabled
        )

    private fun applyResolvedThemeMode() {
        val systemIsDark = systemAppearanceIsDark()
        val resolvedDark = resolveMilaDarkMode(themeMode, systemIsDark)
        val resolvedSurfaceColor = currentWebSurfaceColor(systemIsDark)
        darkMode = resolvedDark
        // Dark and AMOLED are both dark themes, but have different backing
        // surfaces. Always refresh WebViews when the actual surface color changes.
        if (webSurfaceColor != resolvedSurfaceColor) setWebSurfaceColor(resolvedSurfaceColor)
        persistSetting("darkMode", resolvedDark)
    }

    /** Re-resolve System mode after Activity resume or a handled uiMode change. */
    private fun reloadSharedProtectionPreferences() {
        val storedBlocker = prefs.getBoolean("contentBlockerEnabled", DEFAULT_TRACKER_BLOCKING_ENABLED)
        if (storedBlocker != contentBlockerEnabled) {
            contentBlockerEnabled = storedBlocker
            if (storedBlocker && !privateMode && adBlockRepository.needsRefresh()) {
                refreshAdBlockLists(silent = true)
            }
        }
        externalAppLinkMode = normalizeExternalAppLinkMode(
            prefs.getString("externalAppLinkMode", DEFAULT_EXTERNAL_APP_LINK_MODE)
        )
        if (pendingExternalAppLink != null && shouldBlockExternalAppLinks(externalAppLinkMode)) {
            dismissPendingExternalAppLink()
        }
        val storedDoNotTrack = prefs.getBoolean("doNotTrackEnabled", DEFAULT_DO_NOT_TRACK_ENABLED)
        if (storedDoNotTrack != doNotTrackEnabled) {
            doNotTrackEnabled = storedDoNotTrack
            scheduleWebViewUpdates("do-not-track") { tabId, view ->
                configureDoNotTrackForWebView(tabId, view)
            }
        }
    }

    fun updateSystemThemeIfNeeded() {
        if (themeMode == "System") applyResolvedThemeMode()
    }

    fun updateThemeMode(value: String) {
        val normalized = normalizeMilaThemeMode(value)
        themeMode = normalized
        persistSetting("themeMode", normalized)
        // Persist the current resolved value for legacy Activity/window integrations.
        applyResolvedThemeMode()
        persistSetting("darkMode", darkMode)
    }

    fun updateDarkMode(value: Boolean) {
        updateThemeMode(if (value) "Dark" else "Light")
    }
    val activeDesktopSite: Boolean
        get() = activeTab?.desktopSite == true

    fun updateDesktopSite(value: Boolean) {
        val tab = activeTab ?: return
        if (tab.desktopSite == value) return
        updateTab(tab.id) { it.copy(desktopSite = value) }
        val view = webViews[tab.id]
        if (view != null) {
            val original = originalUserAgents[tab.id] ?: view.settings.userAgentString.orEmpty()
            originalUserAgents[tab.id] = original
            view.settings.userAgentString = if (value) desktopSiteUserAgent(original) else original
            view.settings.useWideViewPort = value
            view.settings.loadWithOverviewMode = value
            // Only this tab must re-request its page layout after a User-Agent change.
            if (isHttpOrHttpsUrl(view.url.orEmpty())) view.reload()
        }
        toastText = if (value) "Desktop site enabled for this tab" else "Mobile site enabled for this tab"
    }

    fun updateDynamicPalette(value: Boolean) {
        dynamicPalette = value
        persistSetting("dynamicPalette", value)
        val resolved = currentWebSurfaceColor()
        if (webSurfaceColor != resolved) setWebSurfaceColor(resolved)
    }
    fun setPreviews(value: Boolean) {
        showTabPreviews = value
        persistSetting("showTabPreviews", value)
        if (!value) {
            cancelPendingPreviewCaptures()
        } else if (screen == MilaScreen.BROWSER && sheet == MilaSheet.NONE) {
            webViews[activeTabId]?.let { activeView ->
                scheduleTabPreviewCapture(activeTabId, activeView, delayMillis = 0L)
            }
        }
    }
    fun updateHomeQuickLinks(value: Boolean) {
        showHomeQuickLinks = value
        persistSetting("showHomeQuickLinks", value)
    }
    fun updateHomeSavedPages(value: Boolean) {
        showHomeSavedPages = value
        persistSetting("showHomeSavedPages", value)
    }
    fun updateHomeRecentPages(value: Boolean) {
        showHomeRecentPages = value
        persistSetting("showHomeRecentPages", value)
    }
    fun updateNewTabDensity(value: String) {
        val normalized = value.takeIf { it in setOf("Compact", "Comfortable") } ?: "Compact"
        newTabDensity = normalized
        persistSetting("newTabDensity", normalized)
    }
    fun updateInterfaceDensity(value: String) {
        val normalized = normalizeInterfaceDensity(value)
        interfaceDensity = normalized
        persistSetting("interfaceDensity", normalized)
    }
    fun updateActionLabelMode(value: String) {
        val normalized = normalizeActionLabelMode(value)
        actionLabelMode = normalized
        persistSetting("actionLabelMode", normalized)
    }
    fun updateIconSizeMode(value: String) {
        val normalized = value.takeIf { it in setOf("Small", "Standard", "Large") } ?: "Small"
        iconSizeMode = normalized
        persistSetting("iconSizeMode", normalized)
    }
    fun updateCornerStyle(value: String) {
        val normalized = value.takeIf { it in setOf("Soft", "Rounded", "Square") } ?: "Rounded"
        cornerStyle = normalized
        persistSetting("cornerStyle", normalized)
    }
    fun setConfirmClose(value: Boolean) { confirmCloseTabs = value; persistSetting("confirmCloseTabs", value) }
    fun updateHapticFeedbackEnabled(value: Boolean) {
        hapticFeedbackEnabled = value
        persistSetting("hapticFeedbackEnabled", value)
    }
    fun updateProfileSwitchSoundEnabled(value: Boolean) {
        profileSwitchSoundEnabled = value
        persistSetting("profileSwitchSoundEnabled", value)
    }
    private fun performImportantHapticFeedback() {
        if (!hapticFeedbackEnabled) return
        val performed = runCatching {
            activity.window.decorView.performHapticFeedback(
                HapticFeedbackConstants.CONTEXT_CLICK,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }.getOrDefault(false)
        if (performed) return
        // Some WebView-heavy devices report the decor view as not haptic-capable.
        // Fall back to the platform vibrator so the setting still works.
        runCatching {
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                (activity.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE)
                    as android.os.VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                (activity.getSystemService(android.content.Context.VIBRATOR_SERVICE)
                    as android.os.Vibrator)
            }
            if (!vibrator.hasVibrator()) return
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    android.os.VibrationEffect.createOneShot(
                        18L,
                        android.os.VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(18L)
            }
        }
    }
    private fun playProfileSwitchSound() {
        if (!profileSwitchSoundEnabled) return
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 60) }.getOrNull() ?: return
        val started = runCatching { tone.startTone(ToneGenerator.TONE_PROP_ACK, 45) }.getOrDefault(false)
        if (!started) {
            runCatching { tone.release() }
            return
        }
        Handler(Looper.getMainLooper()).postDelayed({ runCatching { tone.release() } }, 140L)
    }
    fun updateAccentStrength(value: String) {
        val normalized = value.takeIf { it in accentStrengthOptions } ?: "Strong"
        accentStrength = normalized
        persistSetting("accentStrength", normalized)
        val resolved = currentWebSurfaceColor()
        if (webSurfaceColor != resolved) setWebSurfaceColor(resolved)
        toastText = "Accent strength: $normalized"
    }
    fun updateSoftUiEnabled(value: Boolean) {
        softUiEnabled = value
        persistSetting("softUiEnabled", value)
        val resolved = currentWebSurfaceColor()
        if (webSurfaceColor != resolved) setWebSurfaceColor(resolved)
    }
    fun setPalette(value: Int) {
        paletteIndex = value.coerceIn(0, milaPalettes.lastIndex)
        // The Settings palette is app-wide. Do not rewrite the active profile's
        // accent: profiles keep the color selected in their own editor.
        dynamicPalette = true
        persistSetting("dynamicPalette", true)
        persistSetting("paletteIndex", paletteIndex)
        val resolved = currentWebSurfaceColor()
        if (webSurfaceColor != resolved) setWebSurfaceColor(resolved)
        toastText = "${milaPalettes[paletteIndex].name} Mila colors applied"
    }
    fun updateSearchEngine(value: String) {
        val normalized = value.takeIf {
            it in setOf("Google", "Bing", "DuckDuckGo", "Brave", "Yahoo", "Yandex", "Startpage")
        } ?: "Google"
        searchEngine = normalized
        persistSetting("searchEngine", normalized)
    }
    fun updateAddressSuggestionsEnabled(value: Boolean) {
        addressSuggestionsEnabled = value
        persistSetting("addressSuggestionsEnabled", value)
    }
    fun updateToolbarPosition(value: String) {
        val normalized = normalizeToolbarPosition(value)
        toolbarPosition = normalized
        persistSetting("toolbarPosition", normalized)
    }
    fun updateHideToolbarOnScroll(value: Boolean) {
        hideToolbarOnScroll = value
        if (!value) isToolbarHiddenByScroll = false
        persistSetting("hideToolbarOnScroll", value)
    }
    fun revealToolbar() {
        if (isToolbarHiddenByScroll) isToolbarHiddenByScroll = false
    }
    fun updateAddressDisplayMode(value: String) {
        val normalized = value.takeIf { it in setOf("Page title", "Domain", "Subdomain") } ?: "Page title"
        addressDisplayMode = normalized
        persistSetting("addressDisplayMode", normalized)
    }
    fun updatePageCacheEnabled(value: Boolean) {
        pageCacheEnabled = value
        val mode = when {
            !value -> android.webkit.WebSettings.LOAD_NO_CACHE
            dataSaverEnabled -> android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK
            else -> android.webkit.WebSettings.LOAD_DEFAULT
        }
        scheduleWebViewUpdates("page-cache-mode") { _, webView ->
            webView.settings.cacheMode = mode
        }
        persistSetting("pageCacheEnabled", value)
        toastText = if (value) "Page cache enabled" else "Page cache disabled"
    }
    fun updateSwipeToRefreshEnabled(value: Boolean) {
        swipeToRefreshEnabled = value
        persistSetting("swipeToRefreshEnabled", value)
    }
    fun updateShowStopLoadingButton(value: Boolean) {
        showStopLoadingButton = value
        persistSetting("showStopLoadingButton", value)
    }
    fun updateShowTabGroupInOmnibox(value: Boolean) {
        showTabGroupInOmnibox = value
        persistSetting("showTabGroupInOmnibox", value)
    }
    fun updatePageLoadingStyle(value: String) {
        val normalized = normalizePageLoadingStyle(value)
        pageLoadingStyle = normalized
        persistSetting("pageLoadingStyle", normalized)
    }
    fun updateToolbarDensity(value: String) {
        val normalized = value.takeIf { it in setOf("Compact", "Comfortable") } ?: "Compact"
        toolbarDensity = normalized
        updateActiveToolbarProfile { it.copy(toolbarDensity = normalized) }
    }
    fun updateTabPreviewSize(value: String) {
        val normalized = value.takeIf { it in setOf("Compact", "Comfortable", "Spacious") } ?: "Compact"
        tabPreviewSize = normalized
        persistSetting("tabPreviewSize", normalized)
    }
    private fun updateActiveToolbarProfile(transform: (BrowserProfile) -> BrowserProfile) {
        val index = profiles.indexOfFirst { it.id == activeProfileId }
        if (index < 0) return
        profiles[index] = transform(profiles[index])
        // persistProfiles() is a no-op for Private Mode; the updated value remains
        // available to active-profile getters only for this transient controller.
        persistProfiles()
    }

    fun setToolbarGradient(value: Int) {
        val normalized = value.coerceIn(0, milaGradients.lastIndex)
        toolbarGradientIndex = normalized
        updateActiveToolbarProfile { it.copy(toolbarGradientIndex = normalized) }
    }
    fun updateToolbarShowBack(value: Boolean) {
        toolbarShowBack = value
        updateActiveToolbarProfile { it.withToolbarPreferences(showBack = value) }
    }
    fun updateToolbarShowPageIcon(value: Boolean) {
        toolbarShowPageIcon = value
        updateActiveToolbarProfile { it.withToolbarPreferences(showPageIcon = value) }
    }
    fun updateToolbarShowReload(value: Boolean) {
        toolbarShowReload = value
        updateActiveToolbarProfile { it.withToolbarPreferences(showReload = value) }
    }
    fun updateToolbarShowHome(value: Boolean) {
        toolbarShowHome = value
        updateActiveToolbarProfile { it.withToolbarPreferences(showHome = value) }
    }
    fun updateToolbarShowTabs(value: Boolean) {
        toolbarShowTabs = value
        updateActiveToolbarProfile { it.withToolbarPreferences(showTabs = value) }
    }

    /**
     * Restore the Settings-owned appearance and browser-layout controls to their
     * clean-install defaults. Toolbar options are profile-aware, so update both
     * the current profile and the app-level fallback values used by legacy profiles.
     * Profile accent colors are deliberately independent and remain untouched.
     */
    fun restoreToolbarDefaults() {
        updateThemeMode("System")
        updateDynamicPalette(false)
        updateSoftUiEnabled(false)
        paletteIndex = 0
        persistSetting("paletteIndex", paletteIndex)
        updateAccentStrength("Strong")

        setPreviews(true)
        updateHomeQuickLinks(true)
        updateHomeSavedPages(true)
        updateHomeRecentPages(true)
        updateNewTabDensity("Compact")

        updateInterfaceDensity("Compact")
        updateActionLabelMode(DEFAULT_ACTION_LABEL_MODE)
        updateIconSizeMode("Small")
        updateCornerStyle("Rounded")
        updateReducedMotion(true)
        updateReduceBlur(false)

        updateTabPreviewSize("Compact")
        updateToolbarDensity("Compact")
        updateToolbarPosition("Top")
        updateHideToolbarOnScroll(false)
        updateAddressDisplayMode("Page title")
        setToolbarGradient(0)
        updateToolbarShowBack(false)
        updateToolbarShowPageIcon(false)
        updateToolbarShowReload(false)
        updateToolbarShowHome(true)
        updateToolbarShowTabs(true)

        // These profile-aware controls also keep app-level fallback values for
        // older profile records. Persist both so reset remains consistent after
        // switching profiles or restarting the app.
        persistSetting("toolbarDensity", toolbarDensity)
        persistSetting("toolbarGradientIndex", toolbarGradientIndex)
        persistSetting("toolbarShowBack", toolbarShowBack)
        persistSetting("toolbarShowPageIcon", toolbarShowPageIcon)
        persistSetting("toolbarShowReload", toolbarShowReload)
        persistSetting("toolbarShowHome", toolbarShowHome)
        persistSetting("toolbarShowTabs", toolbarShowTabs)

        updatePageCacheEnabled(true)
        updateSwipeToRefreshEnabled(true)
        updateShowStopLoadingButton(true)
        updateShowTabGroupInOmnibox(DEFAULT_TAB_GROUP_OMNIBOX_ENABLED)
        updatePageLoadingStyle(DEFAULT_PAGE_LOADING_STYLE)
    }

    /** Toolbar/New Tab overflow: independent of Profiles and always closes to Browser. */
    fun openBrowserMenu() {
        sheet = MilaSheet.BROWSER_MENU
    }

    /** Nested More tools panel launched from the Profiles sheet. */
    fun openProfileTools() {
        sheet = MilaSheet.PROFILE_TOOLS
    }

    fun openProfiles() {
        // Show Profiles immediately. Thumbnail copies are already refreshed when
        // pages finish or scroll settles; do not allocate a screenshot on sheet open.
        screen = MilaScreen.BROWSER
        sheet = MilaSheet.PROFILES
    }

    fun updateWebsiteJavaScriptEnabled(value: Boolean) {
        websiteJavaScriptEnabled = value
        scheduleWebViewUpdates("javascript-enabled") { tabId, view ->
            view.settings.javaScriptEnabled = value
            if (value && pullRefreshScriptHandlers[tabId] == null) {
                // Re-enable the edge probe in the current document on providers
                // without document-start JavaScript support.
                view.evaluateJavascript(MILA_PULL_REFRESH_PROBE_SCRIPT, null)
            }
        }
        persistSetting("websiteJavaScriptEnabled", value)
    }

    fun updateSafeBrowsingEnabled(value: Boolean) {
        safeBrowsingEnabled = value
        scheduleWebViewUpdates("safe-browsing-enabled") { _, view ->
            view.settings.safeBrowsingEnabled = value
        }
        persistSetting("safeBrowsingEnabled", value)
    }

    fun updateThirdPartyCookiesEnabled(value: Boolean) {
        thirdPartyCookiesEnabled = value
        scheduleWebViewUpdates("third-party-cookies") { tabId, view ->
            cookieManagerForTab(tabId)?.setAcceptThirdPartyCookies(view, value)
        }
        persistSetting("thirdPartyCookiesEnabled", value)
    }

    fun updatePopupsEnabled(value: Boolean) {
        popupsEnabled = value
        scheduleWebViewUpdates("popups-enabled") { _, view ->
            view.settings.javaScriptCanOpenWindowsAutomatically = value
            view.settings.setSupportMultipleWindows(true)
        }
        persistSetting("popupsEnabled", value)
    }

    fun updateDialogsEnabled(value: Boolean) {
        dialogsEnabled = value
        persistSetting("dialogsEnabled", value)
        if (!value) {
            pendingExternalAppLink = null
            pendingExternalAppLinkTabId = null
            pendingDownloadConfirmation = null
            downloadProgressDialogVisible = false
        }
    }

    fun updateWarningsEnabled(value: Boolean) {
        warningsEnabled = value
        persistSetting("warningsEnabled", value)
    }

    fun updateImagesEnabled(value: Boolean) {
        imagesEnabled = value
        scheduleWebViewUpdates("images-enabled") { _, view ->
            view.settings.loadsImagesAutomatically = value
            view.settings.blockNetworkImage = shouldBlockNetworkImages(value, dataSaverEnabled)
        }
        persistSetting("imagesEnabled", value)
    }

    fun updateDataSaverEnabled(value: Boolean) {
        dataSaverEnabled = value
        val cacheMode = when {
            !pageCacheEnabled -> android.webkit.WebSettings.LOAD_NO_CACHE
            value -> android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK
            else -> android.webkit.WebSettings.LOAD_DEFAULT
        }
        scheduleWebViewUpdates("data-saver-enabled") { _, view ->
            view.settings.blockNetworkImage = shouldBlockNetworkImages(imagesEnabled, value)
            view.settings.cacheMode = cacheMode
        }
        persistSetting("dataSaverEnabled", value)
        toastText = if (value) {
            "Data Saver enabled: network images are skipped and cached files are reused"
        } else {
            "Data Saver disabled"
        }
    }

    private fun isBlockedTrackerHost(hostValue: String?): Boolean =
        isKnownTrackerHost(hostValue)

    private fun applyAdBlockCosmetics(view: WebView, pageUrl: String?) {
        // Compute the cosmetic CSS off the main thread; it can scan thousands of
        // selectors. Apply it only if the WebView is still the live one for its
        // tab and the page URL hasn't changed.
        ioScope.launch {
            val css = if (contentBlockerEnabled && !isGoogleOAuthUrl(pageUrl.orEmpty())) {
                adBlockRuleSet.cosmeticCssForPage(pageUrl)
            } else {
                ""
            }
            withContext(Dispatchers.Main) {
                if (activity.isFinishing || activity.isDestroyed) return@withContext
                if (!webViews.values.any { it === view }) return@withContext
                val currentUrl = view.url
                if (pageUrl != null && currentUrl != null && currentUrl != pageUrl) return@withContext
                val script = if (css.isBlank()) {
                    "document.getElementById('mila-adblock-cosmetics')?.remove();"
                } else {
                    "(()=>{let s=document.getElementById('mila-adblock-cosmetics');if(!s){s=document.createElement('style');s.id='mila-adblock-cosmetics';(document.head||document.documentElement).appendChild(s);}s.textContent=${JSONObject.quote(css)};})();"
                }
                runCatching { view.evaluateJavascript(script, null) }
            }
        }
    }

    private fun applyReducedPageBlur(view: WebView) {
        // Reduced Motion controls Mila's native Compose transitions only. Applying
        // blanket animation/transition CSS to third-party documents changes their
        // behavior and can break sign-in dialogs, menus and page scripts.
        val allowPageBlurOverride = reduceBlurEnabled && !isGoogleOAuthUrl(view.url.orEmpty())
        val css = if (allowPageBlurOverride) {
            "*{backdrop-filter:none!important;-webkit-backdrop-filter:none!important}"
        } else {
            ""
        }
        val script = if (css.isBlank()) {
            "document.getElementById('mila-reduced-page-blur')?.remove();"
        } else {
            "(()=>{let s=document.getElementById('mila-reduced-page-blur');if(!s){s=document.createElement('style');s.id='mila-reduced-page-blur';(document.head||document.documentElement).appendChild(s);}s.textContent=${JSONObject.quote(css)};})();"
        }
        view.evaluateJavascript(script, null)
    }

    private fun removeDoNotTrackScriptHandler(tabId: String) {
        doNotTrackScriptHandlers.remove(tabId)?.let { handler ->
            runCatching { handler.remove() }
        }
    }

    private fun configureDoNotTrackForWebView(tabId: String, view: WebView) {
        if (doNotTrackEnabled) {
            if (doNotTrackScriptHandlers[tabId] == null &&
                WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) {
                runCatching {
                    doNotTrackScriptHandlers[tabId] = WebViewCompat.addDocumentStartJavaScript(
                        view,
                        DO_NOT_TRACK_DOCUMENT_START_SCRIPT,
                        setOf("http://*", "https://*")
                    )
                }
            }
            view.evaluateJavascript(DO_NOT_TRACK_DOCUMENT_START_SCRIPT, null)
        } else {
            removeDoNotTrackScriptHandler(tabId)
            view.evaluateJavascript(DO_NOT_TRACK_DISABLED_SCRIPT, null)
        }
    }

    fun updateDoNotTrack(value: Boolean) {
        doNotTrackEnabled = value
        prefs.edit().putBoolean("doNotTrackEnabled", value).apply()
        scheduleWebViewUpdates("do-not-track") { tabId, view ->
            configureDoNotTrackForWebView(tabId, view)
        }
    }

    private fun resolvedDefaultBrowserPackage(): String? {
        val browserIntent = Intent(Intent.ACTION_VIEW, "https://example.com".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
        return runCatching {
            activity.packageManager.resolveActivity(
                browserIntent,
                PackageManager.MATCH_DEFAULT_ONLY
            )?.activityInfo?.packageName
        }.getOrNull()
    }

    fun refreshDefaultBrowserStatus() {
        isDefaultBrowser = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val roleManager = activity.getSystemService(RoleManager::class.java)
            if (roleManager?.isRoleAvailable(RoleManager.ROLE_BROWSER) == true) {
                roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
            } else {
                isDefaultBrowserPackage(resolvedDefaultBrowserPackage(), activity.packageName)
            }
        } else {
            isDefaultBrowserPackage(resolvedDefaultBrowserPackage(), activity.packageName)
        }
    }

    fun requestDefaultBrowser() {
        // Always ask Android itself. Android 10+ owns the browser role through
        // RoleManager; older and OEM devices open the system default-app page.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = activity.getSystemService(RoleManager::class.java)
            if (roleManager != null) {
                val roleAvailable = runCatching {
                    roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)
                }.getOrDefault(false)
                val roleHeld = roleAvailable && runCatching {
                    roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
                }.getOrDefault(false)
                if (roleHeld) {
                    toastText = "Mila Browse is already the default browser"
                    return
                }
                // Android hides the role request dialog after the user declines it
                // twice. After that, open Android's own default-apps screen so the
                // user can still pick Mila Browse.
                val promptCount = prefs.getInt("defaultBrowserRolePromptCount", 0)
                if (roleAvailable && promptCount < 2) {
                    val roleIntent = runCatching {
                        roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
                    }.getOrNull()
                    if (roleIntent != null) {
                        val openedRoleChooser = runCatching {
                            activity.startActivityForResult(roleIntent, 4012)
                        }.isSuccess
                        if (openedRoleChooser) {
                            prefs.edit()
                                .putInt("defaultBrowserRolePromptCount", promptCount + 1)
                                .apply()
                            toastText = "Choose Mila Browse as your default browser"
                            return
                        }
                    }
                }
            }
        }
        val fallbackIntents = listOf(
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent("android.settings.BROWSER_SETTINGS"),
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${activity.packageName}")
            )
        )
        val opened = fallbackIntents.any { intent ->
            runCatching { activity.startActivity(intent) }.isSuccess
        }
        toastText = if (opened) {
            "Open Default apps > Browser app and choose Mila Browse"
        } else {
            "Couldn't open Android default-app settings. Open Settings > Apps > Default apps > Browser app to choose Mila Browse"
        }
    }

    fun adBlockBlockedCountForCurrentProfile(): Int {
        // Reading the revision makes Compose observe coalesced counter updates.
        adBlockBlockedRevision
        synchronized(adBlockBlockedLock) {
            return adBlockBlockedByProfile[activeProfileId] ?: 0
        }
    }

    private fun recordAdBlockHit(profileId: String) {
        synchronized(adBlockBlockedLock) {
            adBlockBlockedByProfile[profileId] = (adBlockBlockedByProfile[profileId] ?: 0) + 1
        }
        if (!adBlockCounterFlushScheduled) {
            adBlockCounterFlushScheduled = true
            webViewUpdateHandler.postDelayed(adBlockCounterFlushRunnable, 350L)
        }
    }

    fun updateContentBlocker(value: Boolean) {
        contentBlockerEnabled = value
        // This is a shared protection preference, so Private Mode writes the same key.
        prefs.edit().putBoolean("contentBlockerEnabled", value).apply()
        scheduleWebViewUpdates("content-blocker-css") { _, view ->
            applyAdBlockCosmetics(view, view.url)
        }
        if (value && !privateMode && adBlockRepository.needsRefresh()) {
            refreshAdBlockLists(silent = true)
        }
    }

    fun updateReducedMotion(value: Boolean) {
        reducedMotionEnabled = value
        // Reduced Motion is an app UI preference. Website CSS/animations are
        // left untouched so each page retains its own interaction behavior.
        persistSetting("reducedMotionEnabled", value)
    }

    fun updateReduceBlur(value: Boolean) {
        reduceBlurEnabled = value
        persistSetting("reduceBlurEnabled", value)
        scheduleWebViewUpdates("reduced-page-blur") { _, view -> applyReducedPageBlur(view) }
    }

    fun updateReaderTextScale(value: Int) {
        readerTextScale = value.coerceIn(80, 180)
        persistSetting("readerTextScale", readerTextScale)
    }

    fun updateReaderLineSpacing(value: Int) {
        readerLineSpacing = value.coerceIn(130, 200)
        persistSetting("readerLineSpacing", readerLineSpacing)
    }

    fun updateReaderTheme(value: String) {
        readerTheme = value.takeIf { it == "Light" || it == "Dark" } ?: "Light"
        persistSetting("readerTheme", readerTheme)
    }

    fun updatePageTextSize(value: Int) {
        pageTextSize = normalizePageTextSize(value)
        val zoom = pageTextSize
        scheduleWebViewUpdates("page-text-size") { _, view -> view.settings.textZoom = zoom }
        persistSetting("pageTextSize", zoom)
    }

    fun dispose() {
        stopNetworkReconnectMonitor()
        activityResumed = false
        activityHasWindowFocus = false
        detachDownloadObservers()
        hideFullscreenVideo()
        previewCaptureRunnables.values.toList().forEach(webViewUpdateHandler::removeCallbacks)
        previewCaptureRunnables.clear()
        previewCaptureJobs.values.toList().forEach { it.cancel() }
        previewCaptureJobs.clear()
        previewCaptureVersions.clear()
        pendingWebViewMaterializations.clear()
        pendingTabPersistence?.let(webViewUpdateHandler::removeCallbacks)
        pendingTabPersistence = null
        unbindWebViewHost()
        pendingDoNotTrackNavigationUrls.clear()
        pullRefreshScriptHandlers.values.forEach { handler -> runCatching { handler.remove() } }
        pullRefreshScriptHandlers.clear()
        pullRefreshPageProbes.clear()
        pageLoadWatchdogs.values.forEach(webViewUpdateHandler::removeCallbacks)
        pageLoadWatchdogs.clear()
        lastPageScrollAt.clear()
        lastKnownScrollY.clear()
        if (privateMode) {
            // Activity teardown must not recursively delete session files on main.
            // Explicit exit owns its joined cleanup task; unexpected disposal gets
            // the same cleanup on a detached I/O scope.
            val pendingDownloadPreparations = privateDownloadPreparationJobs.values.toList()
            clearPrivateDownloadStorage(deleteFiles = false)
            downloads.clear()
            if (!privateExitStarted) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    runCatching { privateDownloadStorageReady.await() }
                    pendingDownloadPreparations.forEach { preparation -> preparation.join() }
                    runCatching { privateDownloadDirectory().deleteRecursively() }
                }
            }
        }
        webViewUpdateJobs.values.forEach(webViewUpdateHandler::removeCallbacks)
        webViewUpdateJobs.clear()
        ioScope.cancel()
        cancelFileChooserForTab()
        cancelPendingSitePermission()
        val viewsToDispose = webViews.toList()
        webViews.clear()
        originalUserAgents.clear()
        var disposeIndex = 0
        fun disposeNextWebViewBatch() {
            val endIndex = (disposeIndex + 2).coerceAtMost(viewsToDispose.size)
            while (disposeIndex < endIndex) {
                val (_, view) = viewsToDispose[disposeIndex++]
                try {
                    view.stopLoading()
                    view.clearHistory()
                    view.clearFormData()
                    if (privateMode) view.clearCache(true)
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view.destroy()
                } catch (_: Throwable) { }
            }
            if (disposeIndex < viewsToDispose.size) {
                webViewUpdateHandler.postDelayed({ disposeNextWebViewBatch() }, 16L)
            }
        }
        if (viewsToDispose.isNotEmpty()) webViewUpdateHandler.post { disposeNextWebViewBatch() }
        pausedWebViewIds.clear()
        pendingRestoredWebViewStates.clear()
        pendingRecentlyClosedStateCaptures.clear()
        pendingRecentlyClosedRestoreTabIds.clear()
        pendingRecentlyClosedRestoreLoadIds.clear()
        restoredWebViewTabIds.clear()
        if (privateMode) {
            privateExitTimeout?.let(privateExitHandler::removeCallbacks)
            privateExitTimeout = null
            // A new private session must pass the comprehensive provider cleanup gate
            // in PrivateBrowserActivity before any WebView can be created.
        } else {
            // The normal path serializes tab snapshots off-main. During Activity
            // disposal the background scope has already been cancelled, so flush
            // this one final snapshot synchronously before the process can exit.
            persistTabs(synchronous = true)
            persistHistory(synchronous = true)
            persistProfiles(synchronous = true)
            persistRecentlyClosedTabs(synchronous = true)
            persistBookmarks(synchronous = true)
            persistScripts(synchronous = true)
            persistOfflinePages(synchronous = true)
            persistSitePermissions(synchronous = true)
        }
    }
}