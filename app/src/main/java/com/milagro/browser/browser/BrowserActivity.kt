@file:Suppress("RequiresFeature")
package com.milagro.browser.browser
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.milagro.browser.BrowserController
import com.milagro.browser.MilaBrowseApp
import com.milagro.browser.initialMilaThemeMode
import com.milagro.browser.resolveMilaDarkMode
import com.milagro.browser.resolveMilaSurfaceColor
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature

/** Reads the same theme selection and surface color that Compose uses, including AMOLED. */
private fun resolvedMilaWindowAppearance(context: Context): Pair<Boolean, Int> {
    val prefs = context.getSharedPreferences("mila_browser_v1", Context.MODE_PRIVATE)
    val legacyDarkMode = prefs.getBoolean("darkMode", false).takeIf { prefs.contains("darkMode") }
    val themeMode = initialMilaThemeMode(prefs.getString("themeMode", null), legacyDarkMode)
    val systemIsDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    return resolveMilaDarkMode(themeMode, systemIsDark) to
        resolveMilaSurfaceColor(themeMode, systemIsDark)
}

private fun configureMilaWindow(activity: ComponentActivity) {
    val (darkMode, _) = resolvedMilaWindowAppearance(activity)
    val window = activity.window
    // Preserve the recovered launcher splash/window background until Compose paints
    // the app's opaque surface; replacing it here would hide the centred Mila mark.
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.statusBarColor = AndroidColor.TRANSPARENT
    window.navigationBarColor = AndroidColor.TRANSPARENT
    WindowInsetsControllerCompat(window, window.decorView).apply {
        isAppearanceLightStatusBars = !darkMode
        isAppearanceLightNavigationBars = !darkMode
    }
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
    }
}

class BrowserActivity : ComponentActivity() {
    private var controller: BrowserController? = null
    private lateinit var filePicker: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureMilaWindow(this)
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            controller?.onFilePickerResult(result.resultCode, result.data)
        }
        val browser = BrowserController(this, privateMode = false) { intent ->
            filePicker.launch(intent)
        }
        controller = browser
        if (savedInstanceState != null) {
            browser.restoreWebViewStates(savedInstanceState)
        } else {
            intent?.let { applyIncomingIntent(it, browser) }
        }
        setContent { MilaBrowseApp(controller = browser, activity = this) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.updateSystemThemeIfNeeded()
        configureMilaWindow(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        controller?.saveWebViewStates(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        controller?.onActivityResumed()
        configureMilaWindow(this)
    }

    override fun onPause() {
        controller?.onActivityPaused()
        super.onPause()
    }

    override fun onUserLeaveHint() {
        controller?.enterPictureInPictureIfPlaying()
        super.onUserLeaveHint()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        controller?.onActivityWindowFocusChanged(hasFocus)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        controller?.let { applyIncomingIntent(intent, it) }
    }

    private fun applyIncomingIntent(intent: Intent, browser: BrowserController) {
        val sharedText = if (intent.action == Intent.ACTION_SEND) {
            intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        } else null
        val externalUrl = intent.dataString ?: sharedText
        if (!externalUrl.isNullOrBlank()) browser.openIntentUrl(externalUrl)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        controller?.onRuntimePermissionResult(requestCode, permissions, grantResults)
    }



    override fun onDestroy() {
        // A destroyed Activity will not hand its controller to the replacement
        // instance. Dispose on every teardown, including system-driven recreation,
        // so old WebViews cannot remain attached to a dead Activity.
        controller?.dispose()
        controller = null
        super.onDestroy()
    }
}

class PrivateBrowserActivity : ComponentActivity() {
    private var controller: BrowserController? = null
    private lateinit var filePicker: ActivityResultLauncher<Intent>
    private var initializationStarted = false
    private var privateStartupCompleted = false
    private var privateStartupGeneration = 0L
    private var privateStartupTimeout: Runnable? = null
    private val privateStartupHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureMilaWindow(this)
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            controller?.onFilePickerResult(result.resultCode, result.data)
        }
        beginFreshPrivateSession()
    }

    /**
     * A singleTask Activity can receive a new private-launch Intent without being
     * recreated. Treat every launch as a new session: dispose the old in-memory
     * controller, clear this process's isolated WebView store, and only then
     * construct a new controller/WebView.
     */
    private fun beginFreshPrivateSession() {
        val generation = ++privateStartupGeneration
        privateStartupCompleted = false
        initializationStarted = false
        privateStartupHandler.removeCallbacksAndMessages(null)
        privateStartupTimeout = null

        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
            failPrivateStartup(
                "Private browsing requires Android 9 or newer for an isolated WebView data directory.",
                generation
            )
            return
        }

        showPrivateSessionStartup()
        val timeout = Runnable {
            if (generation == privateStartupGeneration) {
                failPrivateStartup(
                    "Private website-data cleanup did not finish. Close this screen and try Private Mode again.",
                    generation
                )
            }
        }
        privateStartupTimeout = timeout
        privateStartupHandler.postDelayed(timeout, 15_000)

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            // Legacy WebStorage deletion does not guarantee removal of installed
            // service workers. Fail closed rather than reuse a dirty private store.
            failPrivateStartup(
                "Private browsing requires an updated Android System WebView with complete website-data clearing support, including service workers. Update Android System WebView and try again.",
                generation
            )
            return
        }

        try {
            WebStorageCompat.deleteBrowsingData(WebStorage.getInstance()) {
                runOnUiThread {
                    // A later singleTask launch supersedes this callback. It must
                    // never start a controller using data from an older cleanup.
                    if (generation != privateStartupGeneration || isFinishing || isDestroyed) {
                        return@runOnUiThread
                    }
                    try {
                        clearPrivateLegacyAuthenticationData()
                        completePrivateStartup(generation)
                    } catch (_: Throwable) {
                        failPrivateStartup(
                            "Private website authentication data could not be cleared. Update Android System WebView and try again.",
                            generation
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // An advertised comprehensive deletion API that fails at runtime is
            // not safe to replace with the incomplete legacy deletion APIs.
            failPrivateStartup(
                "Complete private website-data cleanup could not be verified. Update Android System WebView and try again.",
                generation
            )
        }
    }

    private fun clearPrivateLegacyAuthenticationData() {
        val database = WebViewDatabase.getInstance(this)
        database.clearHttpAuthUsernamePassword()
        database.clearFormData()
        database.clearUsernamePassword()
        android.webkit.GeolocationPermissions.getInstance().clearAll()
    }

    private fun completePrivateStartup(generation: Long) {
        if (generation != privateStartupGeneration ||
            privateStartupCompleted || isFinishing || isDestroyed || initializationStarted
        ) return
        privateStartupCompleted = true
        initializationStarted = true
        privateStartupTimeout?.let(privateStartupHandler::removeCallbacks)
        privateStartupTimeout = null
        try {
            startPrivateBrowser()
        } catch (_: Throwable) {
            showPrivateModeUnavailable("Private browsing could not start safely. Close this screen and try again.")
        }
    }

    private fun failPrivateStartup(message: String, generation: Long) {
        if (generation != privateStartupGeneration ||
            privateStartupCompleted || isFinishing || isDestroyed
        ) return
        privateStartupCompleted = true
        privateStartupTimeout?.let(privateStartupHandler::removeCallbacks)
        privateStartupTimeout = null
        showPrivateModeUnavailable(message)
    }

    private fun startPrivateBrowser() {
        val browser = BrowserController(
            this,
            privateMode = true,
            privateScriptsJson = intent?.getStringExtra("private_scripts")
        ) { pickerIntent ->
            filePicker.launch(pickerIntent)
        }
        controller = browser
        val startUrl = intent?.getStringExtra("start_url") ?: intent?.dataString
        if (!startUrl.isNullOrBlank() && startUrl != "about:blank") browser.navigate(startUrl)
        setContent { MilaBrowseApp(controller = browser, activity = this) }
    }

    @android.annotation.SuppressLint("SetTextI18n")
    private fun showPrivateSessionStartup() {
        val (darkMode, surfaceColor) = resolvedMilaWindowAppearance(this)
        val textColor = if (darkMode) AndroidColor.rgb(234, 240, 236) else AndroidColor.rgb(35, 37, 43)
        val message = TextView(this).apply {
            text = "Starting a clean private session…"
            textSize = 17f
            gravity = android.view.Gravity.CENTER
            setTextColor(textColor)
            setPadding(32, 32, 32, 32)
        }
        val close = Button(this).apply {
            text = "Close private mode"
            setOnClickListener {
                ++privateStartupGeneration
                privateStartupTimeout?.let(privateStartupHandler::removeCallbacks)
                privateStartupTimeout = null
                finish()
            }
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setBackgroundColor(surfaceColor)
                setPadding(24, 24, 24, 24)
                addView(message, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                ))
                addView(close, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = android.view.Gravity.CENTER_HORIZONTAL })
            }
        )
    }

    @android.annotation.SuppressLint("SetTextI18n")
    private fun showPrivateModeUnavailable(
        reason: String = "Private browsing needs a newer Android System WebView with complete website-data clearing support. Update Android System WebView and try again."
    ) {
        val (darkMode, surfaceColor) = resolvedMilaWindowAppearance(this)
        val textColor = if (darkMode) AndroidColor.rgb(234, 240, 236) else AndroidColor.rgb(35, 37, 43)
        val message = TextView(this).apply {
            text = reason
            textSize = 16f
            gravity = android.view.Gravity.CENTER
            setTextColor(textColor)
            setPadding(24, 24, 24, 24)
        }
        val close = Button(this).apply {
            text = "Close"
            setOnClickListener { finish() }
        }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setBackgroundColor(surfaceColor)
                setPadding(24, 24, 24, 24)
                addView(message, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ))
                addView(close, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = android.view.Gravity.CENTER_HORIZONTAL
                    topMargin = 20
                })
            }
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller?.updateSystemThemeIfNeeded()
        configureMilaWindow(this)
    }

    override fun onResume() {
        super.onResume()
        controller?.onActivityResumed()
        configureMilaWindow(this)
    }

    override fun onPause() {
        controller?.onActivityPaused()
        super.onPause()
    }

    override fun onUserLeaveHint() {
        controller?.enterPictureInPictureIfPlaying()
        super.onUserLeaveHint()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        controller?.onActivityWindowFocusChanged(hasFocus)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        // launchMode=singleTask may reuse this Activity for a second Private Mode
        // launch. Do not navigate the old controller: it owns the previous session.
        // Dispose it and pass the new launch through the same complete-clear gate
        // that protects a cold Activity start.
        controller?.dispose()
        controller = null
        beginFreshPrivateSession()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        controller?.onRuntimePermissionResult(requestCode, permissions, grantResults)
    }



    override fun onDestroy() {
        ++privateStartupGeneration
        privateStartupTimeout?.let(privateStartupHandler::removeCallbacks)
        privateStartupTimeout = null
        privateStartupHandler.removeCallbacksAndMessages(null)
        controller?.dispose()
        controller = null
        super.onDestroy()
    }
}
