package com.milagro.browser

import android.content.Context
import android.graphics.Color
import android.widget.FrameLayout
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse
import org.mozilla.geckoview.WebExtension
import org.json.JSONArray
import org.json.JSONObject

/**
 * Browser tab surface backed by GeckoView. A tab owns one GeckoSession; the
 * contextId is stable per Mila profile and partitions cookies/local storage.
 */
internal class MilaGeckoTabView(
    context: Context,
    runtime: GeckoRuntime,
    contextId: String,
    privateMode: Boolean,
    openSession: Boolean = true,
    private val onLocationChanged: (String) -> Unit,
    private val onTitleChanged: (String) -> Unit,
    private val onProgressChanged: (Int) -> Unit,
    private val onPageStopped: (Boolean) -> Unit,
    private val onNavigationChanged: (Boolean, Boolean) -> Unit,
    private val onExternalNavigation: (String) -> Unit,
    private val onExternalResponse: (WebResponse) -> Unit,
    private val onRendererCrashed: () -> Unit,
    private val onNewSession: (String) -> GeckoResult<GeckoSession>?,
    private val onContentPermissionRequest: (GeckoSession.PermissionDelegate.ContentPermission) -> GeckoResult<Int>?,
    private val onAndroidPermissionsRequest: (Array<String>, GeckoSession.PermissionDelegate.Callback) -> Unit,
    private val onMediaPermissionRequest: (String, Array<GeckoSession.PermissionDelegate.MediaSource>?, Array<GeckoSession.PermissionDelegate.MediaSource>?, GeckoSession.PermissionDelegate.MediaCallback) -> Unit,
    private val onFilePrompt: (GeckoSession.PromptDelegate.FilePrompt) -> GeckoResult<GeckoSession.PromptDelegate.PromptResponse>?,
    private val getUserScripts: (String) -> JSONArray
) : FrameLayout(context) {
    private val geckoView = GeckoView(context)
    val session: GeckoSession = GeckoSession(
        GeckoSessionSettings.Builder()
            .contextId(contextId)
            .usePrivateMode(privateMode)
            .useTrackingProtection(true)
            .allowJavascript(true)
            .build()
    )

    var currentUrl: String = "about:blank"
        private set
    var canGoBack: Boolean = false
        private set
    var canGoForward: Boolean = false
        private set
    var lastProgress: Int = 0
        private set

    init {
        setBackgroundColor(Color.WHITE)
        addView(
            geckoView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )

        session.setNavigationDelegate(object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val uri = request.uri
                val scheme = android.net.Uri.parse(uri).scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "data" || scheme == "blob") {
                    return null
                }
                onExternalNavigation(uri)
                return GeckoResult.deny()
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    onLocationChanged(url)
                }
            }

            override fun onCanGoBack(session: GeckoSession, value: Boolean) {
                canGoBack = value
                onNavigationChanged(canGoBack, canGoForward)
            }

            override fun onCanGoForward(session: GeckoSession, value: Boolean) {
                canGoForward = value
                onNavigationChanged(canGoBack, canGoForward)
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? =
                onNewSession(uri)
        })

        session.setPermissionDelegate(object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) = onAndroidPermissionsRequest(permissions.orEmpty().toTypedArray(), callback)

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? = onContentPermissionRequest(perm)

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) = onMediaPermissionRequest(uri, video, audio, callback)
        })

        session.setPromptDelegate(object : GeckoSession.PromptDelegate {
            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse>? = onFilePrompt(prompt)
        })

        MilaGeckoRuntime.ensureScriptsExtension(context).accept(
            { maybeExtension ->
                val extension = maybeExtension ?: return@accept
                try {
                    if (privateMode) {
                        runtime.webExtensionController.setAllowedInPrivateBrowsing(extension, true)
                    }
                    session.getWebExtensionController().setMessageDelegate(
                        extension,
                        object : WebExtension.MessageDelegate {
                            override fun onMessage(
                                nativeApp: String,
                                message: Any,
                                sender: WebExtension.MessageSender
                            ): GeckoResult<Any>? {
                                if (nativeApp != MilaGeckoRuntime.SCRIPT_NATIVE_APP) return GeckoResult.fromValue(JSONArray())
                                val request = message as? JSONObject ?: return GeckoResult.fromValue(JSONArray())
                                val requestedUrl = request.optString("url")
                                if (requestedUrl != currentUrl) return GeckoResult.fromValue(JSONArray())
                                return GeckoResult.fromValue(getUserScripts(currentUrl))
                            }
                        },
                        MilaGeckoRuntime.SCRIPT_NATIVE_APP
                    )
                } catch (_: Throwable) { }
            },
            { _ -> }
        )

        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                currentUrl = url
                lastProgress = 5
                onProgressChanged(lastProgress)
                onLocationChanged(url)
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                lastProgress = progress.coerceIn(0, 100)
                onProgressChanged(lastProgress)
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                lastProgress = if (success) 100 else 0
                onProgressChanged(lastProgress)
                onPageStopped(success)
            }
        })

        session.setContentDelegate(object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) onTitleChanged(title)
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                onExternalResponse(response)
            }

            override fun onCrash(session: GeckoSession) {
                onRendererCrashed()
            }

            override fun onKill(session: GeckoSession) {
                onRendererCrashed()
            }
        })

        // Attach the view before opening. Popup sessions are returned unopened
        // from NavigationDelegate.onNewSession; Gecko opens them itself in the
        // initiating tab's runtime/window while this view is already attached.
        geckoView.setSession(session)
        if (openSession) session.open(runtime)
    }

    fun loadUrl(url: String) {
        session.loadUri(url)
    }

    fun reloadPage() {
        session.reload()
    }

    fun stopLoading() {
        session.stop()
    }

    fun goBackInPage(): Boolean {
        if (!canGoBack) return false
        session.goBack()
        return true
    }

    fun goForwardInPage(): Boolean {
        if (!canGoForward) return false
        session.goForward()
        return true
    }

    fun findInPage(query: String) {
        session.getFinder().find(query, 0)
    }

    fun clearFindInPage() {
        session.getFinder().clear()
    }

    fun closeSession() {
        try {
            geckoView.releaseSession()
        } catch (_: Throwable) { }
        try {
            session.close()
        } catch (_: Throwable) { }
    }

    fun updateSurfaceColor(color: Int) {
        setBackgroundColor(color)
        geckoView.setBackgroundColor(color)
    }
}
