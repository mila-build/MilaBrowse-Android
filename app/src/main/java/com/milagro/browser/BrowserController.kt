package com.milagro.browser

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebResponse

class BrowserController(
    val activity: ComponentActivity,
    val privateMode: Boolean = false,
    private val requestedPrivateSourceProfileId: String? = null,
    private val requestedPrivatePreferences: Bundle? = null,
    private val requestedPrivateScriptSnapshotPath: String? = null,
    private val openFilePicker: (Intent) -> Unit = {}
) {
    private val prefs = activity.getSharedPreferences("mila_browser_v1", Context.MODE_PRIVATE)
    private val webViews = LinkedHashMap<String, MilaGeckoTabView>()
    // Observable host ids keep every cached WebView attached to Compose for its lifetime.
    // Route changes hide the browser surface behind destination screens instead of
    // releasing an AndroidView and trying to reattach a view that Compose has released.
    val webViewTabIds = mutableStateListOf<String>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val profiles = mutableStateListOf<BrowserProfile>()
    val tabs = mutableStateListOf<BrowserTab>()
    val bookmarks = mutableStateListOf<MilaBookmark>()
    val history = mutableStateListOf<MilaHistoryItem>()
    val scripts = mutableStateListOf<MilaUserScript>()
    val downloads = mutableStateListOf<MilaDownload>()

    var activeTabId by mutableStateOf("")
        private set
    var activeProfileId by mutableStateOf("personal")
        private set
    private var privateSourceProfileId: String = "personal"

    val scriptScopeProfileId: String
        get() = if (privateMode) privateSourceProfileId else activeProfileId

    var screen by mutableStateOf(MilaScreen.BROWSER)
    var sheet by mutableStateOf(MilaSheet.NONE)
    var siteInfoOrigin by mutableStateOf("")
    var searchEngine by mutableStateOf("Google")
    var darkMode by mutableStateOf(false)
    var dynamicPalette by mutableStateOf(false)
    var animationsEnabled by mutableStateOf(false)
    var showTabPreviews by mutableStateOf(true)
    var confirmCloseTabs by mutableStateOf(true)
    var accentStrength by mutableStateOf("Strong")
    var paletteIndex by mutableStateOf(0)
    var toolbarDensity by mutableStateOf("Compact")
    var toastText by mutableStateOf("")
        private set
    var profileIsolationAvailable by mutableStateOf(true)
        private set
    var findText by mutableStateOf("")
    var scriptEditorId by mutableStateOf<String?>(null)
    var isScriptEditorOpen by mutableStateOf(false)
    var pendingCloseTabId by mutableStateOf<String?>(null)
    var scriptDraftName by mutableStateOf("")
    var scriptDraftMatch by mutableStateOf("*://*/*")
    var scriptDraftCode by mutableStateOf("")
    var scriptDraftEnabled by mutableStateOf(true)
    var scriptDraftAllowPrivate by mutableStateOf(false)
    var profileEditorId by mutableStateOf<String?>(null)
    var profileDraftName by mutableStateOf("")
    var profileDraftAccent by mutableStateOf(0)
    private var privateExitStarted = false
    private var pendingFilePrompt: GeckoSession.PromptDelegate.FilePrompt? = null
    private var pendingFilePromptResult: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? = null
    private var pendingContentPermissionResult: GeckoResult<Int>? = null
    private var pendingAndroidPermissionCallback: GeckoSession.PermissionDelegate.Callback? = null
    private var pendingMediaPermissionCallback: GeckoSession.PermissionDelegate.MediaCallback? = null
    private var pendingVideoSource: GeckoSession.PermissionDelegate.MediaSource? = null
    private var pendingAudioSource: GeckoSession.PermissionDelegate.MediaSource? = null
    var pendingPermissionOrigin by mutableStateOf("")
        private set
    var pendingPermissionDescription by mutableStateOf("")
        private set
    private var pendingRuntimePermissions: Array<String> = emptyArray()
    var webSurfaceColor: Int = 0xFFF8FAF8.toInt()
        private set

    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    val activeProfile: BrowserProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId }

    val currentWebView: MilaGeckoTabView?
        get() = activeTab?.let { webViews[it.id] }

    init {
        profileIsolationAvailable = true
        if (privateMode) {
            // Share appearance/search preferences and explicitly permitted user scripts,
            // but never load the personal browsing collections or tab list in private mode.
            loadPrivatePreferences(requestedPrivatePreferences)
            privateSourceProfileId = requestedPrivateSourceProfileId
                ?.takeIf { it.isNotBlank() }
                ?: activeProfileId
            loadUserScripts(requestedPrivateScriptSnapshotPath)
            profiles.add(BrowserProfile("private", "Private", 0xFF7C75D8.toInt(), "private"))
            activeProfileId = "private"
            createTabInternal("private", "about:blank", true, "private")
        } else {
            loadPreferences()
            loadProfiles()
            loadTabs()
            loadCollections()
            if (profiles.isEmpty()) {
                profiles.add(BrowserProfile("personal", "Personal", 0xFF4285F4.toInt(), "mila_profile_personal", true))
            }
            if (profiles.none { it.id == activeProfileId }) activeProfileId = profiles.first().id
            if (tabs.isEmpty()) createTabInternal(activeProfileId, "about:blank", false, webNameFor(activeProfileId))
            if (tabs.none { it.id == activeTabId }) activeTabId = tabs.first().id
        }
    }

    fun tabsForCurrentProfile(): List<BrowserTab> =
        tabs.filter { it.profileId == activeProfileId && it.isPrivate == privateMode }

    fun navigateToScreen(target: MilaScreen) {
        if (target != MilaScreen.BROWSER) captureActivePreview()
        screen = target
    }

    private fun captureActivePreview() {
        if (screen != MilaScreen.BROWSER) return
        val tab = activeTab ?: return
        val view = webViews[tab.id] ?: return
        if (showTabPreviews && !privateMode && tab.url != "about:blank" &&
            view.visibility == android.view.View.VISIBLE
        ) {
            capturePreview(view, tab)
        }
    }

    fun ensureWebView(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.url != "about:blank" && !webViews.containsKey(tabId)) {
            obtainWebView(tabId)
        }
    }

    fun openSiteInformation() {
        siteInfoOrigin = activeTab?.url?.let(::originOf).orEmpty()
        sheet = MilaSheet.SITE_INFO
    }

    fun openPrivateMode() {
        if (privateMode) return
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) {
            toastText = "Private browsing requires Android 8 or newer"
            return
        }
        val settings = Bundle().apply {
            putString("searchEngine", searchEngine)
            putBoolean("darkMode", darkMode)
            putBoolean("dynamicPalette", dynamicPalette)
            putBoolean("animationsEnabled", animationsEnabled)
            putBoolean("showTabPreviews", showTabPreviews)
            putBoolean("confirmCloseTabs", confirmCloseTabs)
            putString("accentStrength", accentStrength)
            putInt("paletteIndex", paletteIndex)
            putString("toolbarDensity", toolbarDensity)
        }
        val scriptsJson = serializeUserScripts()
        val snapshotFile = File(activity.cacheDir, "private-user-scripts-${UUID.randomUUID()}.json")
        toastText = "Opening private browsing"
        ioScope.launch {
            val written = try {
                FileOutputStream(snapshotFile).use { output ->
                    output.write(scriptsJson.toByteArray(Charsets.UTF_8))
                    output.fd.sync()
                }
                true
            } catch (_: Throwable) {
                snapshotFile.delete()
                false
            }
            withContext(Dispatchers.Main) {
                if (!written) {
                    toastText = "Couldn't prepare the private script snapshot"
                    return@withContext
                }
                try {
                    activity.startActivity(
                        Intent(activity, com.milagro.browser.browser.PrivateBrowserActivity::class.java)
                            .putExtra("start_url", "about:blank")
                            .putExtra("source_profile_id", activeProfileId)
                            .putExtra("browser_preferences", settings)
                            .putExtra("script_snapshot_path", snapshotFile.absolutePath)
                    )
                } catch (_: Throwable) {
                    snapshotFile.delete()
                    toastText = "Couldn't open private browsing"
                }
            }
        }
    }

    private fun serializeUserScripts(): String = JSONArray().apply {
        scripts.forEach { script ->
            put(
                JSONObject()
                    .put("id", script.id)
                    .put("profile", script.profileId)
                    .put("name", script.name)
                    .put("match", script.matchPattern)
                    .put("source", script.source)
                    .put("enabled", script.enabled)
                    .put("private", script.allowPrivate)
            )
        }
    }.toString()

    fun exitPrivateMode() {
        if (!privateMode || privateExitStarted) return
        privateExitStarted = true

        webViews.values.toList().forEach { view ->
            try { view.stopLoading() } catch (_: Throwable) { }
            try { (view.parent as? android.view.ViewGroup)?.removeView(view) } catch (_: Throwable) { }
            view.closeSession()
        }
        webViews.clear()
        webViewTabIds.clear()

        clearPrivateBrowsingData {
            activity.runOnUiThread { activity.finish() }
        }
    }

    fun createTab(url: String = "about:blank", profileId: String = activeProfileId) {
        captureActivePreview()
        createTabInternal(
            if (privateMode) "private" else profileId,
            url,
            privateMode,
            if (privateMode) "private" else webNameFor(profileId)
        )
        screen = MilaScreen.BROWSER
        if (!privateMode) persistTabs()
        if (url != "about:blank") activeTab?.let { obtainWebView(it.id) }
    }

    private fun createTabInternal(profileId: String, url: String, isPrivate: Boolean, webName: String) {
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
    }

    fun selectTab(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        captureActivePreview()
        activeTabId = tab.id
        activeProfileId = tab.profileId
        screen = MilaScreen.BROWSER
        ensureWebView(tab.id)
        if (!privateMode) prefs.edit().putString("activeTabId", tab.id).putString("activeProfileId", activeProfileId).apply()
    }

    fun requestCloseTab(tabId: String) {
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
        sheet = MilaSheet.NONE
        if (id != null) closeTab(id)
    }

    fun cancelCloseTab() {
        pendingCloseTabId = null
        sheet = MilaSheet.NONE
    }

    fun closeTab(tabId: String) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        destroyWebView(tab.id, true)
        tabs.removeAll { it.id == tabId }
        if (privateMode) {
            if (tabs.isEmpty()) {
                exitPrivateMode()
                return
            }
            // Keep the active selection valid when the active private tab is closed.
            if (activeTabId == tabId) {
                val next = tabs.first()
                activeTabId = next.id
            }
            return
        }
        if (tabs.isEmpty()) createTabInternal(activeProfileId, "about:blank", false, webNameFor(activeProfileId))
        if (activeTabId == tabId) {
            val next = tabs.firstOrNull { it.profileId == activeProfileId } ?: tabs.first()
            activeTabId = next.id
            activeProfileId = next.profileId
        }
        persistTabs()
        prefs.edit().putString("activeTabId", activeTabId).apply()
    }

    fun switchProfile(profileId: String) {
        if (privateMode) return
        if (profiles.none { it.id == profileId }) return
        captureActivePreview()
        if (!profileIsolationAvailable && profileId != "personal") {
            toastText = "Separate profile storage isn't supported by this WebView provider"
            return
        }
        activeProfileId = profileId
        val existing = tabs.firstOrNull { it.profileId == profileId }
        if (existing != null) activeTabId = existing.id
        else createTabInternal(profileId, "about:blank", false, webNameFor(profileId))
        screen = MilaScreen.TABS
        persistTabs()
        prefs.edit().putString("activeProfileId", profileId).putString("activeTabId", activeTabId).apply()
    }

    fun createProfile(name: String, accent: Int) {
        if (privateMode) return
        val id = UUID.randomUUID().toString()
        val contextId = "mila_profile_" + id
        profiles.add(BrowserProfile(id, name.ifBlank { "Profile " + (profiles.size + 1) }, accent, contextId))
        persistProfiles()
        switchProfile(id)
    }

    fun updateProfile(id: String, name: String, accent: Int) {
        val index = profiles.indexOfFirst { it.id == id }
        if (index < 0) return
        profiles[index] = profiles[index].copy(name = name.ifBlank { profiles[index].name }, accent = accent)
        persistProfiles()
    }

    fun openProfileEditor(profile: BrowserProfile?) {
        if (privateMode) return
        profileEditorId = profile?.id
        profileDraftName = profile?.name.orEmpty()
        profileDraftAccent = profile?.let { item ->
            milaPalettes.indexOfFirst { it.color.toInt() == item.accent }.coerceAtLeast(0)
        } ?: paletteIndex
        sheet = MilaSheet.PROFILE_EDITOR
    }

    fun saveProfileEditor() {
        if (privateMode) return
        val accent = milaPalettes[profileDraftAccent.coerceIn(0, milaPalettes.lastIndex)].color.toInt()
        val id = profileEditorId
        if (id == null) createProfile(profileDraftName, accent)
        else updateProfile(id, profileDraftName, accent)
        profileEditorId = null
        sheet = MilaSheet.NONE
        screen = MilaScreen.TABS
    }

    fun cancelProfileEditor() {
        profileEditorId = null
        sheet = MilaSheet.NONE
    }

    fun deleteProfile(id: String) {
        if (privateMode || profiles.size <= 1) return
        val profile = profiles.firstOrNull { it.id == id } ?: return
        tabs.filter { it.profileId == id }.map { it.id }.forEach { destroyWebView(it, true) }
        tabs.removeAll { it.profileId == id }
        profiles.removeAll { it.id == id }
        try { MilaGeckoRuntime.get(activity).storageController.clearDataForSessionContext(profile.webProfileName) } catch (_: Throwable) { }
        if (activeProfileId == id) activeProfileId = profiles.first().id
        if (tabs.none { it.profileId == activeProfileId }) {
            createTabInternal(activeProfileId, "about:blank", false, webNameFor(activeProfileId))
        }
        activeTabId = tabs.first { it.profileId == activeProfileId }.id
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
        updateTab(tab.id) { it.copy(url = target, title = target, loading = true, progress = 0, errorMessage = null) }
        val existingView = webViews[tab.id]
        if (existingView != null) existingView.loadUrl(target) else obtainWebView(tab.id)
        screen = MilaScreen.BROWSER
    }

    fun reload() {
        val tab = activeTab ?: return
        val view = webViews[tab.id]
        if (view != null) {
            view.reloadPage()
            return
        }

        // A terminated Gecko process is replaced with a fresh session using the same profile context.
        updateTab(tab.id) {
            it.copy(
                loading = true,
                progress = 0,
                errorMessage = null,
                rendererGeneration = it.rendererGeneration + 1
            )
        }
        ensureWebView(tab.id)
    }

    fun goBack(): Boolean = currentWebView?.goBackInPage() ?: false

    fun goForward(): Boolean = currentWebView?.goForwardInPage() ?: false

    fun handleBack(): Boolean {
        when (sheet) {
            MilaSheet.SITE_PERMISSION -> { denySitePermission(); return true }
            MilaSheet.CLOSE_TAB -> { cancelCloseTab(); return true }
            MilaSheet.PROFILE_EDITOR -> { cancelProfileEditor(); return true }
            MilaSheet.NONE -> Unit
            else -> { sheet = MilaSheet.NONE; return true }
        }
        if (screen == MilaScreen.SCRIPTS && isScriptEditorOpen) {
            isScriptEditorOpen = false
            scriptEditorId = null
            return true
        }
        when (screen) {
            MilaScreen.SCRIPTS -> { screen = MilaScreen.CUSTOMIZATIONS; return true }
            MilaScreen.CUSTOMIZATIONS, MilaScreen.SETTINGS, MilaScreen.BOOKMARKS,
            MilaScreen.HISTORY, MilaScreen.DOWNLOADS -> { screen = MilaScreen.BROWSER; return true }
            MilaScreen.PROFILES -> { screen = MilaScreen.TABS; return true }
            MilaScreen.TABS -> { screen = MilaScreen.BROWSER; return true }
            MilaScreen.BROWSER -> Unit
        }
        val tab = activeTab
        if (tab != null && tab.url != "about:blank" && webViews[tab.id] == null) {
            // A restored tab may not have a renderer attached yet. Recreate it first;
            // don't let a fast Back press finish the Activity while that work is pending.
            ensureWebView(tab.id)
            return true
        }
        if (goBack()) return true
        if (tabs.size > 1 && tab != null) {
            requestCloseTab(tab.id)
            return true
        }
        if (privateMode) {
            exitPrivateMode()
            return true
        }
        return false
    }


    fun obtainWebView(tabId: String): MilaGeckoTabView {
        webViews[tabId]?.let { return it }
        val tab = tabs.firstOrNull { it.id == tabId } ?: error("Tab no longer exists")
        lateinit var view: MilaGeckoTabView
        view = MilaGeckoTabView(
            context = activity,
            runtime = MilaGeckoRuntime.get(activity),
            contextId = if (privateMode) "mila-private-session" else tab.webProfileName,
            privateMode = privateMode,
            onLocationChanged = { url ->
                updateTab(tabId) { it.copy(url = url, loading = true, progress = it.progress.coerceAtLeast(5), errorMessage = null) }
            },
            onTitleChanged = { title -> updateTab(tabId) { it.copy(title = title) } },
            onProgressChanged = { progress ->
                updateTab(tabId) { it.copy(progress = progress, loading = progress < 100) }
            },
            onPageStopped = { success ->
                val current = tabs.firstOrNull { it.id == tabId } ?: tab
                updateTab(tabId) {
                    it.copy(
                        loading = false,
                        progress = if (success) 100 else 0,
                        errorMessage = if (success) null else "The page couldn't finish loading."
                    )
                }
                if (success && !privateMode) {
                    val active = tabs.firstOrNull { it.id == tabId } ?: current
                    recordHistory(view.currentUrl, active.title, active.profileId)
                }
            },
            onNavigationChanged = { back, forward ->
                updateTab(tabId) { it.copy(canGoBack = back, canGoForward = forward) }
            },
            onExternalNavigation = { url -> openExternalNavigation(url) },
            onExternalResponse = { response -> saveGeckoDownload(response) },
            onRendererCrashed = {
                webViews.remove(tabId)
                webViewTabIds.remove(tabId)
                try { (view.parent as? android.view.ViewGroup)?.removeView(view) } catch (_: Throwable) { }
                view.closeSession()
                updateTab(tabId) {
                    it.copy(
                        loading = false,
                        progress = 0,
                        rendererGeneration = it.rendererGeneration + 1,
                        errorMessage = "The page process stopped. Reload this tab to restore it."
                    )
                }
            },
            onNewSession = { _ -> createPopupSession(tab.profileId) },
            onContentPermissionRequest = { permission -> requestGeckoContentPermission(permission) },
            onAndroidPermissionsRequest = { permissions, callback -> requestGeckoAndroidPermissions(permissions, callback) },
            onMediaPermissionRequest = { uri, video, audio, callback ->
                requestGeckoMediaPermission(uri, video, audio, callback)
            },
            onFilePrompt = { prompt -> beginGeckoFilePrompt(prompt) },
            getUserScripts = { url -> userScriptsForPage(url, tab.profileId) }
        )
        view.updateSurfaceColor(webSurfaceColor)
        webViews[tabId] = view
        if (!webViewTabIds.contains(tabId)) webViewTabIds.add(tabId)
        if (tab.url != "about:blank") view.loadUrl(tab.url)
        trimWebViewCache()
        return view
    }

    private fun openExternalNavigation(url: String) {
        try {
            val uri = Uri.parse(url)
            if (uri.scheme.equals("intent", ignoreCase = true)) {
                activity.startActivity(Intent.parseUri(url, Intent.URI_INTENT_SCHEME))
            } else {
                activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        } catch (_: Throwable) {
            toastText = "No app can open this link"
        }
    }

    private fun saveGeckoDownload(response: WebResponse) {
        val source = response.body
        if (source == null) {
            toastText = "This download did not provide a readable file stream"
            return
        }
        val name = Uri.parse(response.uri).lastPathSegment?.takeIf { it.isNotBlank() } ?: "download"
        val safeName = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120).ifBlank { "download" }
        toastText = "Saving $safeName"
        ioScope.launch {
            val folder = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(activity.filesDir, "downloads")
            val output = File(folder, safeName)
            val saved = try {
                folder.mkdirs()
                source.use { input -> FileOutputStream(output).use { out -> input.copyTo(out) } }
                true
            } catch (_: Throwable) {
                output.delete()
                false
            }
            withContext(Dispatchers.Main) {
                if (saved) {
                    downloads.add(0, MilaDownload(-System.currentTimeMillis(), safeName, response.uri, "Saved"))
                    toastText = "Download saved"
                } else {
                    toastText = "Download couldn't be saved"
                }
            }
        }
    }

    fun setWebSurfaceColor(color: Int) {
        webSurfaceColor = color
        webViews.values.forEach { it.updateSurfaceColor(color) }
    }

    private fun trimWebViewCache() {
        while (webViews.size > 4) {
            val inactive = webViews.keys.firstOrNull { it != activeTabId } ?: break
            destroyWebView(inactive, true)
        }
    }

    fun destroyWebView(tabId: String, capturePreview: Boolean) {
        val view = webViews[tabId] ?: return
        val tab = tabs.firstOrNull { it.id == tabId }
        if (capturePreview && tab != null && showTabPreviews && !privateMode) capturePreview(view, tab)
        webViews.remove(tabId)
        webViewTabIds.remove(tabId)
        try { view.stopLoading() } catch (_: Throwable) { }
        try { (view.parent as? android.view.ViewGroup)?.removeView(view) } catch (_: Throwable) { }
        view.closeSession()
    }

    private fun capturePreview(view: MilaGeckoTabView, tab: BrowserTab) {
        // Only snapshot an actually visible surface. Hidden tabs already have their last
        // captured preview and must not overwrite it with an empty/black frame.
        if (view.visibility != android.view.View.VISIBLE || view.width <= 0 || view.height <= 0) return
        val bitmap = try {
            Bitmap.createBitmap(360, 220, Bitmap.Config.RGB_565).also { preview ->
                val canvas = Canvas(preview)
                canvas.scale(360f / view.width, 220f / view.height)
                view.draw(canvas)
            }
        } catch (_: Throwable) {
            return
        }
        val folder = File(activity.filesDir, "tab-previews")
        val file = File(folder, tab.id + ".jpg")
        ioScope.launch {
            val saved = try {
                if (!folder.exists()) folder.mkdirs()
                FileOutputStream(file).use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 62, output)
                }
            } catch (_: Throwable) {
                false
            } finally {
                bitmap.recycle()
            }
            if (saved) {
                withContext(Dispatchers.Main) {
                    if (tabs.any { it.id == tab.id }) {
                        updateTab(tab.id) { it.copy(thumbnailPath = file.absolutePath) }
                    } else {
                        file.delete()
                    }
                }
            } else {
                file.delete()
            }
        }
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
        if (privateMode) navigate(bookmark.url) else {
            if (bookmark.profileId != activeProfileId) switchProfile(bookmark.profileId)
            createTab(bookmark.url, bookmark.profileId)
        }
        screen = MilaScreen.BROWSER
    }

    fun addUserScript(
        name: String,
        match: String,
        source: String,
        enabled: Boolean = true,
        allowPrivate: Boolean = false
    ) {
        scripts.add(MilaUserScript(
            UUID.randomUUID().toString(),
            if (privateMode) privateSourceProfileId else activeProfileId,
            name.ifBlank { "New script" },
            match.ifBlank { "*://*/*" },
            source,
            enabled,
            allowPrivate
        ))
        persistScripts()
    }

    fun updateUserScript(item: MilaUserScript) {
        val index = scripts.indexOfFirst { it.id == item.id }
        if (index >= 0) scripts[index] = item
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
        scriptDraftMatch = item?.matchPattern ?: "*://*/*"
        scriptDraftCode = item?.source.orEmpty()
        scriptDraftEnabled = item?.enabled ?: true
        scriptDraftAllowPrivate = item?.allowPrivate ?: false
        screen = MilaScreen.SCRIPTS
    }

    fun saveScriptDraft() {
        if (scriptDraftCode.isBlank()) {
            toastText = "Add JavaScript before saving"
            return
        }
        val id = scriptEditorId
        if (id == null) {
            addUserScript(
                scriptDraftName,
                scriptDraftMatch,
                scriptDraftCode,
                scriptDraftEnabled,
                scriptDraftAllowPrivate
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
        addUserScript(fileName.substringBeforeLast('.', fileName), "*://*/*", content)
        toastText = "Imported"
    }

    private fun userScriptsForPage(url: String, profileId: String): JSONArray {
        val effectiveProfileId = if (privateMode) privateSourceProfileId else profileId
        return JSONArray().apply {
            scripts.filter { item ->
                item.enabled &&
                    (item.profileId == effectiveProfileId || item.profileId == "global") &&
                    (!privateMode || item.allowPrivate) &&
                    UserScriptMatcher.matches(item.matchPattern, url)
            }.forEach { item ->
                put(JSONObject().put("id", item.id).put("source", item.source))
            }
        }
    }

    private fun beginGeckoFilePrompt(
        prompt: GeckoSession.PromptDelegate.FilePrompt
    ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
        pendingFilePrompt?.dismiss()
        val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
        pendingFilePrompt = prompt
        pendingFilePromptResult = result
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = prompt.mimeTypes?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE)
        }
        try {
            openFilePicker(picker)
        } catch (_: Throwable) {
            pendingFilePrompt = null
            pendingFilePromptResult = null
            result.complete(prompt.dismiss())
            toastText = "Android couldn't open the file picker"
        }
        return result
    }

    fun onFilePickerResult(resultCode: Int, data: Intent?) {
        val prompt = pendingFilePrompt ?: return
        val result = pendingFilePromptResult ?: return
        pendingFilePrompt = null
        pendingFilePromptResult = null
        val uris = if (resultCode == android.app.Activity.RESULT_OK) {
            val clip = data?.clipData
            when {
                clip != null -> Array(clip.itemCount) { index -> clip.getItemAt(index).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> emptyArray()
            }
        } else emptyArray()
        result.complete(if (uris.isNotEmpty()) prompt.confirm(activity, uris) else prompt.dismiss())
    }

    private fun createPopupSession(profileId: String): GeckoResult<GeckoSession>? {
        val targetProfile = if (privateMode) "private" else profileId
        createTabInternal(
            targetProfile,
            "about:blank",
            privateMode,
            if (privateMode) "mila-private-session" else webNameFor(targetProfile)
        )
        val popup = activeTab ?: return null
        val popupView = obtainWebView(popup.id)
        screen = MilaScreen.BROWSER
        if (!privateMode) persistTabs()
        return GeckoResult.fromValue(popupView.session)
    }

    private fun requestGeckoAndroidPermissions(
        permissions: Array<String>,
        callback: GeckoSession.PermissionDelegate.Callback
    ) {
        val missing = permissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            callback.grant()
        } else {
            pendingAndroidPermissionCallback?.reject()
            pendingAndroidPermissionCallback = callback
            pendingRuntimePermissions = missing.toTypedArray()
            activity.requestPermissions(missing.toTypedArray(), WEB_PERMISSION_REQUEST)
        }
    }

    private fun requestGeckoContentPermission(
        permission: GeckoSession.PermissionDelegate.ContentPermission
    ): GeckoResult<Int>? {
        if (permission.value == GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW) {
            return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
        }
        pendingContentPermissionResult?.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
        val result = GeckoResult<Int>()
        pendingContentPermissionResult = result
        pendingPermissionOrigin = permission.uri
        pendingPermissionDescription = when (permission.permission) {
            GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> "Location"
            GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notifications"
            GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "Storage"
            else -> "Site permission"
        }
        pendingRuntimePermissions = if (permission.permission == GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION) {
            arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        } else emptyArray()
        permission.notifyShown()
        sheet = MilaSheet.SITE_PERMISSION
        return result
    }

    private fun requestGeckoMediaPermission(
        origin: String,
        video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
        audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
        callback: GeckoSession.PermissionDelegate.MediaCallback
    ) {
        pendingMediaPermissionCallback?.reject()
        pendingMediaPermissionCallback = callback
        pendingVideoSource = video?.firstOrNull()
        pendingAudioSource = audio?.firstOrNull()
        pendingPermissionOrigin = origin
        pendingPermissionDescription = when {
            video != null && audio != null -> "Camera and microphone"
            video != null -> "Camera"
            else -> "Microphone"
        }
        pendingRuntimePermissions = buildList {
            if (video != null) add(android.Manifest.permission.CAMERA)
            if (audio != null) add(android.Manifest.permission.RECORD_AUDIO)
        }.toTypedArray()
        sheet = MilaSheet.SITE_PERMISSION
    }

    fun approveSitePermission() {
        val missing = pendingRuntimePermissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            activity.requestPermissions(missing.toTypedArray(), WEB_PERMISSION_REQUEST)
            return
        }
        finishSitePermissionDecision(true)
    }

    fun denySitePermission() = finishSitePermissionDecision(false)

    fun onRuntimePermissionResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode != WEB_PERMISSION_REQUEST) return
        val grantMap = permissions.zip(grantResults.toList()).toMap()
        val granted = pendingRuntimePermissions.all { permission ->
            androidx.core.content.ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED ||
                grantMap[permission] == PackageManager.PERMISSION_GRANTED
        }
        val callback = pendingAndroidPermissionCallback
        pendingAndroidPermissionCallback = null
        if (callback != null) {
            if (granted) callback.grant() else callback.reject()
            pendingRuntimePermissions = emptyArray()
        } else {
            finishSitePermissionDecision(granted)
        }
    }

    private fun finishSitePermissionDecision(granted: Boolean) {
        val value = if (granted) GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
        else GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        pendingContentPermissionResult?.complete(value)
        pendingContentPermissionResult = null
        val media = pendingMediaPermissionCallback
        pendingMediaPermissionCallback = null
        if (media != null) {
            if (granted) media.grant(pendingVideoSource, pendingAudioSource) else media.reject()
        }
        pendingVideoSource = null
        pendingAudioSource = null
        pendingPermissionOrigin = ""
        pendingPermissionDescription = ""
        pendingRuntimePermissions = emptyArray()
        sheet = MilaSheet.NONE
    }

    private companion object {
        const val WEB_PERMISSION_REQUEST = 7419
    }    private companion object {
        const val WEB_PERMISSION_REQUEST = 7419
    }

    fun openExternal(url: String) {
        try {
            CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(activity, url.toUri())
        } catch (_: Throwable) {
            try { activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
            catch (_: Throwable) { toastText = "No app can open this page" }
        }
    }

    private fun clearPrivateBrowsingData(onComplete: () -> Unit) {
        try {
            MilaGeckoRuntime.get(activity).storageController.clearDataForSessionContext("mila-private-session")
        } catch (_: Throwable) { }
        onComplete()
    }

    fun clearCurrentSiteData() {
        val host = activeTab?.url?.let { Uri.parse(it).host }
        if (host.isNullOrBlank()) return
        try {
            MilaGeckoRuntime.get(activity).storageController
                .clearDataFromBaseDomain(host, StorageController.ClearFlags.SITE_DATA)
            toastText = "Site data clear requested"
        } catch (_: Throwable) {
            toastText = "Site-data controls aren't supported by this engine"
        }
    }

    fun findOnPage(query: String) {
        findText = query
        currentWebView?.findInPage(query)
    }

    fun clearFind() {
        currentWebView?.clearFindInPage()
        findText = ""
    }

    private fun recordHistory(url: String, title: String, profileId: String) {
        if (privateMode || url == "about:blank" || !url.startsWith("http")) return
        history.add(0, MilaHistoryItem(UUID.randomUUID().toString(), profileId, title, url, System.currentTimeMillis()))
        while (history.size > 500) history.removeAt(history.lastIndex)
        persistHistory()
    }

    fun notifyToast(message: String) { toastText = message }
    fun consumeToast() { toastText = "" }

    private fun normalizeAddress(input: String): String {
        if (input.startsWith("http://") || input.startsWith("https://") || input.startsWith("about:")) return input
        val hasSpace = input.any { it.isWhitespace() }
        val hasDot = input.contains('.') && !input.startsWith(".")
        if (!hasSpace && hasDot) return "https://" + input
        val query = Uri.encode(input)
        val base = when (searchEngine) {
            "Bing" -> "https://www.bing.com/search?q="
            "DuckDuckGo" -> "https://duckduckgo.com/?q="
            "Brave" -> "https://search.brave.com/search?q="
            else -> "https://www.google.com/search?q="
        }
        return base + query
    }

    private fun originOf(url: String): String = try {
        val uri = Uri.parse(url)
        if ((uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()) {
            uri.scheme + "://" + uri.host + if (uri.port != -1) ":" + uri.port else ""
        } else ""
    } catch (_: Throwable) { "" }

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
        prefs.edit().putString("tabs", array.toString()).apply()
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

    private fun persistScripts() {
        if (privateMode) return
        val array = JSONArray()
        scripts.forEach { s ->
            array.put(JSONObject().put("id", s.id).put("profile", s.profileId).put("name", s.name)
                .put("match", s.matchPattern).put("source", s.source).put("enabled", s.enabled).put("private", s.allowPrivate))
        }
        prefs.edit().putString("scripts", array.toString()).apply()
    }

    private fun loadPrivatePreferences(settings: Bundle?) {
        // Private mode runs in :private. Consume the source process's explicit snapshot
        // instead of trying to read SharedPreferences concurrently across processes.
        searchEngine = settings?.getString("searchEngine") ?: "Google"
        darkMode = settings?.getBoolean("darkMode", false) ?: false
        dynamicPalette = settings?.getBoolean("dynamicPalette", false) ?: false
        animationsEnabled = settings?.getBoolean("animationsEnabled", false) ?: false
        showTabPreviews = settings?.getBoolean("showTabPreviews", true) ?: true
        confirmCloseTabs = settings?.getBoolean("confirmCloseTabs", true) ?: true
        accentStrength = settings?.getString("accentStrength") ?: "Strong"
        paletteIndex = (settings?.getInt("paletteIndex", 0) ?: 0).coerceIn(0, milaPalettes.lastIndex)
        toolbarDensity = settings?.getString("toolbarDensity") ?: "Compact"
        webSurfaceColor = if (darkMode) 0xFF111512.toInt() else 0xFFF8FAF8.toInt()
    }

    private fun loadPreferences() {
        activeProfileId = prefs.getString("activeProfileId", "personal") ?: "personal"
        activeTabId = prefs.getString("activeTabId", "") ?: ""
        searchEngine = prefs.getString("searchEngine", "Google") ?: "Google"
        darkMode = prefs.getBoolean("darkMode", false)
        dynamicPalette = prefs.getBoolean("dynamicPalette", false)
        animationsEnabled = prefs.getBoolean("animationsEnabled", false)
        showTabPreviews = prefs.getBoolean("showTabPreviews", true)
        confirmCloseTabs = prefs.getBoolean("confirmCloseTabs", true)
        accentStrength = prefs.getString("accentStrength", "Strong") ?: "Strong"
        paletteIndex = prefs.getInt("paletteIndex", 0).coerceIn(0, milaPalettes.lastIndex)
        toolbarDensity = prefs.getString("toolbarDensity", "Compact") ?: "Compact"
        webSurfaceColor = if (darkMode) 0xFF111512.toInt() else 0xFFF8FAF8.toInt()
    }

    private fun loadProfiles() {
        try {
            val array = JSONArray(prefs.getString("profiles", "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val id = o.getString("id")
                profiles.add(BrowserProfile(id, o.getString("name"), o.optInt("accent", 0xFF4285F4.toInt()),
                    o.optString("web", "mila_profile_" + id), o.optBoolean("default", false)))
            }
        } catch (_: Throwable) { profiles.clear() }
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
        loadUserScripts()
    }

    private fun loadUserScripts(snapshotPath: String? = null) {
        scripts.clear()
        val serialized = if (snapshotPath != null) {
            // The private process gets a one-shot file snapshot from the owner process;
            // don't read its own potentially stale SharedPreferences cache.
            try {
                File(snapshotPath).readText(Charsets.UTF_8).also { File(snapshotPath).delete() }
            } catch (_: Throwable) {
                ""
            }
        } else {
            prefs.getString("scripts", "[]") ?: "[]"
        }
        try {
            val stored = JSONArray(serialized)
            for (i in 0 until stored.length()) {
                val item = stored.getJSONObject(i)
                scripts.add(
                    MilaUserScript(
                        item.getString("id"),
                        item.getString("profile"),
                        item.getString("name"),
                        item.optString("match", "*://*/*"),
                        item.getString("source"),
                        item.optBoolean("enabled", true),
                        item.optBoolean("private", false)
                    )
                )
            }
        } catch (_: Throwable) {
            scripts.clear()
        }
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
        setWebSurfaceColor(if (value) 0xFF111512.toInt() else 0xFFF8FAF8.toInt())
        persistSetting("darkMode", value)
    }
    fun updateDynamicPalette(value: Boolean) { dynamicPalette = value; persistSetting("dynamicPalette", value) }
    fun setAnimations(value: Boolean) { animationsEnabled = value; persistSetting("animationsEnabled", value) }
    fun setPreviews(value: Boolean) { showTabPreviews = value; persistSetting("showTabPreviews", value) }
    fun setConfirmClose(value: Boolean) { confirmCloseTabs = value; persistSetting("confirmCloseTabs", value) }
    fun updateAccentStrength(value: String) { accentStrength = value; persistSetting("accentStrength", value) }
    fun setPalette(value: Int) { paletteIndex = value.coerceIn(0, milaPalettes.lastIndex); persistSetting("paletteIndex", paletteIndex) }
    fun updateSearchEngine(value: String) { searchEngine = value; persistSetting("searchEngine", value) }
    fun updateToolbarDensity(value: String) { toolbarDensity = value; persistSetting("toolbarDensity", value) }

    fun dispose() {
        ioScope.cancel()
        pendingFilePromptResult?.complete(pendingFilePrompt?.dismiss())
        pendingFilePromptResult = null
        pendingFilePrompt = null
        pendingContentPermissionResult?.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
        pendingContentPermissionResult = null
        pendingAndroidPermissionCallback?.reject()
        pendingAndroidPermissionCallback = null
        pendingMediaPermissionCallback?.reject()
        pendingMediaPermissionCallback = null
        webViews.values.toList().forEach { view ->
            try { view.stopLoading() } catch (_: Throwable) { }
            try { (view.parent as? android.view.ViewGroup)?.removeView(view) } catch (_: Throwable) { }
            view.closeSession()
        }
        webViews.clear()
        webViewTabIds.clear()
        if (privateMode) {
            if (!privateExitStarted) clearPrivateBrowsingData {}
        } else {
            persistTabs()
            persistProfiles()
        }
    }
}
