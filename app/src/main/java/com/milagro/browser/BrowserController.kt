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
import androidx.activity.ComponentActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BrowserController(
    val activity: ComponentActivity,
    val privateMode: Boolean = false,
    private val requestedPrivateSourceProfileId: String? = null,
    private val openFilePicker: (Intent) -> Unit = {}
) {
    private val prefs = activity.getSharedPreferences("mila_browser_v1", Context.MODE_PRIVATE)
    private val webViews = LinkedHashMap<String, WebView>()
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
    var addressText by mutableStateOf("")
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
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var pendingPermissionRequest: PermissionRequest? = null
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null
    var pendingPermissionOrigin by mutableStateOf("")
        private set
    var pendingPermissionDescription by mutableStateOf("")
        private set
    private var pendingPermissionResources: Array<String> = emptyArray()
    private var pendingRuntimePermissions: Array<String> = emptyArray()
    var webSurfaceColor: Int = 0xFFF8FAF8.toInt()
        private set

    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId }

    val activeProfile: BrowserProfile?
        get() = profiles.firstOrNull { it.id == activeProfileId }

    val currentWebView: WebView?
        get() = activeTab?.let { webViews[it.id] }

    init {
        profileIsolationAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        if (privateMode) {
            // Share appearance/search preferences and explicitly permitted user scripts,
            // but never load the personal browsing collections or tab list in private mode.
            loadPreferences()
            privateSourceProfileId = requestedPrivateSourceProfileId
                ?.takeIf { it.isNotBlank() }
                ?: activeProfileId
            loadUserScripts()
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
            addressText = activeTab?.url?.takeUnless { it == "about:blank" }.orEmpty()
        }
    }

    fun tabsForCurrentProfile(): List<BrowserTab> =
        tabs.filter { it.profileId == activeProfileId && it.isPrivate == privateMode }

    fun navigateToScreen(target: MilaScreen) {
        screen = target
        if (target == MilaScreen.BROWSER) {
            addressText = activeTab?.url?.takeUnless { it == "about:blank" }.orEmpty()
        }
    }

    fun openSiteInformation() {
        siteInfoOrigin = activeTab?.url?.let(::originOf).orEmpty()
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
                .putExtra("source_profile_id", activeProfileId)
        )
    }

    fun exitPrivateMode() {
        if (!privateMode || privateExitStarted) return
        privateExitStarted = true

        // Destroy every private WebView before clearing the private process data store.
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

        try {
            WebStorage.getInstance().deleteAllData()
            val cookies = CookieManager.getInstance()
            // removeAllCookies is asynchronous. Finish only after the callback and flush,
            // otherwise Android may tear down the private process before deletion completes.
            cookies.removeAllCookies {
                try { cookies.flush() } catch (_: Throwable) { }
                activity.runOnUiThread { activity.finish() }
            }
        } catch (_: Throwable) {
            activity.finish()
        }
    }

    fun createTab(url: String = "about:blank", profileId: String = activeProfileId) {
        createTabInternal(
            if (privateMode) "private" else profileId,
            url,
            privateMode,
            if (privateMode) "private" else webNameFor(profileId)
        )
        screen = MilaScreen.BROWSER
        addressText = url.takeUnless { it == "about:blank" }.orEmpty()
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
        activeTabId = tab.id
        activeProfileId = tab.profileId
        screen = MilaScreen.BROWSER
        addressText = tab.url.takeUnless { it == "about:blank" }.orEmpty()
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
                addressText = next.url.takeUnless { it == "about:blank" }.orEmpty()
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
        if (!profileIsolationAvailable) {
            toastText = "Update Android System WebView to enable isolated browser profiles"
            return
        }
        val id = UUID.randomUUID().toString()
        profiles.add(BrowserProfile(id, name.ifBlank { "Profile " + (profiles.size + 1) }, accent, "mila_profile_" + id))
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
        if (profileIsolationAvailable) {
            try { ProfileStore.getInstance().deleteProfile(profile.webProfileName) } catch (_: Throwable) { }
        }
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
        addressText = target
        val existingView = webViews[tab.id]
        if (existingView != null) existingView.loadUrl(target) else obtainWebView(tab.id)
        screen = MilaScreen.BROWSER
    }

    fun reload() {
        val tab = activeTab ?: return
        val view = webViews[tab.id]
        if (view != null) {
            view.reload()
            return
        }

        // A renderer-terminated WebView cannot be reused. Bump the generation so
        // AndroidView releases the dead instance and obtains a fresh WebView.
        updateTab(tab.id) {
            it.copy(
                loading = true,
                progress = 0,
                errorMessage = null,
                rendererGeneration = it.rendererGeneration + 1
            )
        }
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
        if (privateMode) {
            if (goBack()) return true
            exitPrivateMode()
            return true
        }
        return goBack()
    }

    fun obtainWebView(tabId: String): WebView {
        webViews[tabId]?.let {
            (it.parent as? android.view.ViewGroup)?.removeView(it)
            return it
        }
        val tab = tabs.firstOrNull { it.id == tabId } ?: error("Tab no longer exists")
        val view = WebView(activity)
        view.setBackgroundColor(webSurfaceColor)
        var isolatedProfileReady = true
        if (!privateMode && tab.profileId != "personal") {
            val supported = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
            profileIsolationAvailable = supported
            if (supported) {
                try {
                    // Profile must be selected before settings, clients or loadUrl.
                    WebViewCompat.setProfile(view, tab.webProfileName)
                } catch (_: Throwable) {
                    profileIsolationAvailable = false
                    isolatedProfileReady = false
                }
            } else {
                // Never silently load a non-personal profile in the shared default store.
                isolatedProfileReady = false
            }
        } else if (!privateMode) {
            profileIsolationAvailable = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
            if (profileIsolationAvailable) {
                try { WebViewCompat.setProfile(view, tab.webProfileName) } catch (_: Throwable) { profileIsolationAvailable = false }
            }
        }
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase().orEmpty()
                val host = uri.host?.lowercase().orEmpty()
                // Only hand off a top-level OAuth navigation. Embedded frames and
                // resource requests must stay in the page and must not trigger a modal.
                if (!request.isForMainFrame) return false
                if ((scheme == "http" || scheme == "https") &&
                    (host == "accounts.google.com" || host.endsWith(".accounts.google.com"))) {
                    // Google blocks OAuth inside embedded WebViews. Hand the initiating
                    // site to a browser Custom Tab directly; never cover the page with
                    // a modal that can obscure the authentication surface or keyboard.
                    val initiatingPage = view.url?.takeIf {
                        it.startsWith("https://") || it.startsWith("http://")
                    } ?: uri.toString()
                    openExternal(initiatingPage)
                    toastText = "Google sign-in opened in your browser"
                    return true
                }
                if (scheme == "http" || scheme == "https") return false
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
                val current = url ?: return
                updateTab(tabId) { it.copy(url = current, loading = true, progress = 5, errorMessage = null) }
                if (activeTabId == tabId) addressText = current
            }

            override fun onPageCommitVisible(view: WebView, url: String?) {
                updateTab(tabId) { it.copy(loading = false, progress = 100, errorMessage = null) }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                val current = url ?: view.url ?: return
                val title = view.title?.takeIf { it.isNotBlank() } ?: current
                updateTab(tabId) {
                    it.copy(url = current, title = title, loading = false, progress = 100, canGoBack = view.canGoBack(), canGoForward = view.canGoForward())
                }
                if (!privateMode) recordHistory(current, title, tab.profileId)
                applyScripts(view, current, tab.profileId)
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    updateTab(tabId) { it.copy(loading = false, progress = 0, errorMessage = error.description?.toString() ?: "Page couldn't load") }
                }
            }

            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                // A terminated renderer's WebView is unusable. Detach and destroy it,
                // clear our reference, and let the user explicitly retry the last URL.
                webViews.remove(tabId)
                try {
                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                    view.destroy()
                } catch (_: Throwable) { }
                updateTab(tabId) {
                    it.copy(
                        loading = false,
                        progress = 0,
                        errorMessage = "The page renderer stopped. Reload this tab to restore it."
                    )
                }
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                updateTab(tabId) { it.copy(progress = newProgress.coerceIn(0, 100), loading = newProgress < 100) }
            }
            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) updateTab(tabId) { it.copy(title = title) }
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                handleWebPermissionRequest(request)
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                handleGeolocationPermissionRequest(origin, callback)
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams
            ): Boolean {
                return showAndroidFilePicker(filePathCallback, fileChooserParams)
            }
        }
        view.setDownloadListener(DownloadListener { url, userAgent, disposition, mimeType, _ ->
            startDownload(url, userAgent, disposition, mimeType)
        })
        view.setFindListener { _, numberOfMatches, done ->
            if (done) toastText = "$numberOfMatches matches"
        }
        webViews[tabId] = view
        if (!isolatedProfileReady) {
            updateTab(tabId) {
                it.copy(
                    loading = false,
                    progress = 0,
                    errorMessage = "This WebView could not initialize isolated storage for this profile. Switch to Personal or update Android System WebView."
                )
            }
            trimWebViewCache()
            return view
        }
        if (tab.url != "about:blank") view.loadUrl(tab.url)
        trimWebViewCache()
        return view
    }

    fun captureTabPreview(tabId: String, view: WebView) {
        val tab = tabs.firstOrNull { it.id == tabId } ?: return
        if (showTabPreviews && !privateMode) capturePreview(view, tab)
    }

    fun setWebSurfaceColor(color: Int) {
        webSurfaceColor = color
        webViews.values.forEach { it.setBackgroundColor(color) }
    }

    private fun trimWebViewCache() {
        while (webViews.size > 4) {
            val inactive = webViews.keys.firstOrNull { it != activeTabId } ?: break
            destroyWebView(inactive, true)
        }
    }

    fun destroyWebView(tabId: String, capturePreview: Boolean) {
        val view = webViews.remove(tabId) ?: return
        val tab = tabs.firstOrNull { it.id == tabId }
        if (capturePreview && tab != null && showTabPreviews && !privateMode) capturePreview(view, tab)
        try {
            view.stopLoading()
            view.onPause()
            (view.parent as? android.view.ViewGroup)?.removeView(view)
            view.destroy()
        } catch (_: Throwable) { }
    }

    private fun capturePreview(view: WebView, tab: BrowserTab) {
        // WebView drawing must stay on the UI thread; JPEG encoding and file I/O do not.
        if (view.width <= 0 || view.height <= 0) return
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

    private fun applyScripts(view: WebView, url: String, profileId: String) {
        val host = Uri.parse(url).host?.lowercase().orEmpty()
        if (host == "accounts.google.com" || host.endsWith(".accounts.google.com")) return

        val effectiveProfileId = if (privateMode) privateSourceProfileId else profileId
        scripts.filter {
            it.enabled &&
                (it.profileId == effectiveProfileId || it.profileId == "global") &&
                (!privateMode || it.allowPrivate) &&
                UserScriptMatcher.matches(it.matchPattern, url)
        }.forEach { script ->
            // evaluateJavascript accepts source text directly. Use actual line breaks;
            // escaped backslash-n tokens in the previous wrapper produced invalid JS.
            val wrapped = "(function(){try{\n" + script.source +
                "\n}catch(error){console.error('Mila user script',error);}})();"
            view.evaluateJavascript(wrapped, null)
        }
    }

    private fun showAndroidFilePicker(
        callback: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams
    ): Boolean {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = callback
        return try {
            openFilePicker(params.createIntent())
            true
        } catch (_: Throwable) {
            fileChooserCallback = null
            callback.onReceiveValue(null)
            toastText = "Android couldn't open the file picker"
            false
        }
    }

    fun onFilePickerResult(resultCode: Int, data: Intent?) {
        val callback = fileChooserCallback ?: return
        fileChooserCallback = null
        val result = if (resultCode == android.app.Activity.RESULT_OK) {
            WebChromeClient.FileChooserParams.parseResult(resultCode, data)
        } else null
        callback.onReceiveValue(result)
    }

    private fun handleWebPermissionRequest(request: PermissionRequest) {
        val requested = request.resources.filter {
            it == PermissionRequest.RESOURCE_AUDIO_CAPTURE ||
                it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
        }.toTypedArray()
        if (requested.isEmpty()) {
            request.deny()
            return
        }
        pendingPermissionRequest?.deny()
        pendingGeoCallback = null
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
        origin: String,
        callback: GeolocationPermissions.Callback
    ) {
        pendingPermissionRequest?.deny()
        pendingPermissionRequest = null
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

    fun approveSitePermission() {
        if (pendingRuntimePermissions.isEmpty()) {
            denySitePermission()
            return
        }
        val missing = pendingRuntimePermissions.filter {
            androidx.core.content.ContextCompat.checkSelfPermission(activity, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            finishSitePermissionDecision(true)
        } else {
            activity.requestPermissions(missing.toTypedArray(), WEB_PERMISSION_REQUEST)
        }
    }

    fun denySitePermission() {
        pendingPermissionRequest?.deny()
        pendingPermissionRequest = null
        pendingGeoCallback?.invoke(pendingGeoOrigin ?: "", false, false)
        clearPendingSitePermission()
    }

    fun onRuntimePermissionResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        if (requestCode != WEB_PERMISSION_REQUEST) return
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
        if (granted) {
            pendingPermissionRequest?.grant(pendingPermissionResources)
            pendingGeoCallback?.invoke(pendingGeoOrigin ?: "", true, false)
        } else {
            pendingPermissionRequest?.deny()
            pendingGeoCallback?.invoke(pendingGeoOrigin ?: "", false, false)
        }
        clearPendingSitePermission()
    }

    private fun clearPendingSitePermission() {
        pendingPermissionRequest = null
        pendingGeoCallback = null
        pendingGeoOrigin = null
        pendingPermissionOrigin = ""
        pendingPermissionDescription = ""
        pendingPermissionResources = emptyArray()
        pendingRuntimePermissions = emptyArray()
        sheet = MilaSheet.NONE
    }

    private companion object {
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

    fun clearCurrentSiteData() {
        val tab = activeTab ?: return
        val origin = originOf(tab.url)
        if (origin.isBlank()) return
        try {
            if (!privateMode && profileIsolationAvailable) {
                val profile = ProfileStore.getInstance().getOrCreateProfile(tab.webProfileName)
                profile.cookieManager.removeAllCookies(null)
                profile.cookieManager.flush()
                profile.webStorage.deleteOrigin(origin)
            } else {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteOrigin(origin)
            }
            toastText = "Site data cleared"
        } catch (_: Throwable) {
            toastText = "Site-data controls aren't supported by this WebView"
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

    private fun startDownload(url: String, userAgent: String?, disposition: String?, mimeType: String?) {
        try {
            val name = Uri.parse(url).lastPathSegment?.takeIf { it.isNotBlank() } ?: "download"
            val request = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mimeType)
                .addRequestHeader("User-Agent", userAgent.orEmpty())
                .setTitle(name)
                .setDescription("Downloading with Mila Browse")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(activity, Environment.DIRECTORY_DOWNLOADS, name)
            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(request)
            downloads.add(0, MilaDownload(id, name, url, "Queued"))
            screen = MilaScreen.DOWNLOADS
        } catch (_: Throwable) { toastText = "Download couldn't start" }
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

    private fun loadUserScripts() {
        scripts.clear()
        try {
            val stored = JSONArray(prefs.getString("scripts", "[]"))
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
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null
        pendingPermissionRequest?.deny()
        pendingGeoCallback?.invoke(pendingGeoOrigin ?: "", false, false)
        pendingPermissionRequest = null
        pendingGeoCallback = null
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
            if (!privateExitStarted) {
                try {
                    WebStorage.getInstance().deleteAllData()
                    val cookies = CookieManager.getInstance()
                    cookies.removeAllCookies { try { cookies.flush() } catch (_: Throwable) { } }
                } catch (_: Throwable) { }
            }
        } else {
            persistTabs()
            persistProfiles()
        }
    }
}
)
        }
        return Regex(regex, RegexOption.IGNORE_CASE).matches(value)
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
            val s = JSONArray(prefs.getString("scripts", "[]"))
            for (i in 0 until s.length()) {
                val o = s.getJSONObject(i)
                scripts.add(MilaUserScript(o.getString("id"), o.getString("profile"), o.getString("name"),
                    o.optString("match", "*://*/*"), o.getString("source"), o.optBoolean("enabled", true), o.optBoolean("private", false)))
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

    fun updateDarkMode(value: Boolean) { darkMode = value; persistSetting("darkMode", value) }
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
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null
        pendingPermissionRequest?.deny()
        pendingGeoCallback?.invoke(pendingGeoOrigin ?: "", false, false)
        pendingPermissionRequest = null
        pendingGeoCallback = null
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
            if (!privateExitStarted) {
                try {
                    WebStorage.getInstance().deleteAllData()
                    val cookies = CookieManager.getInstance()
                    cookies.removeAllCookies { try { cookies.flush() } catch (_: Throwable) { } }
                } catch (_: Throwable) { }
            }
        } else {
            persistTabs()
            persistProfiles()
        }
    }
}
