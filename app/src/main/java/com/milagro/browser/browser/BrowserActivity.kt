package com.milagro.browser.browser
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.view.WindowManager
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.milagro.browser.BrowserController
import com.milagro.browser.MilaBrowseApp
import com.milagro.browser.WebViewImeInsetsMode
import com.milagro.browser.resolveWebViewImeInsetsMode
import android.webkit.WebStorage
import android.webkit.WebViewDatabase
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature

/**
 * Activity-owned fallback for browser navigation. Compose editors and the
 * Material bottom sheet register their more-specific Back handlers after this
 * callback, so they retain priority. When they do not consume Back, the single
 * browser controller resolves sheet, app-screen, WebView-history and root exits.
 */
private fun ComponentActivity.installBrowserBackHandling(browser: BrowserController): OnBackPressedCallback {
    val callback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (browser.handleBack()) return

            // State can change between Compose frames. If the browser has no
            // internal destination, disable this callback and let Android run
            // its normal root-task / predictive Back behavior.
            isEnabled = false
            this@installBrowserBackHandling.onBackPressedDispatcher.onBackPressed()
        }
    }
    onBackPressedDispatcher.addCallback(this, callback)
    return callback
}

private fun configureMilaWindow(activity: ComponentActivity) {
    val darkMode = activity.getSharedPreferences("mila_browser_v1", Context.MODE_PRIVATE)
        .getBoolean("darkMode", false)
    val window = activity.window
    val providerVersionName = WebView.getCurrentWebViewPackage()?.versionName
    val imeMode = resolveWebViewImeInsetsMode(providerVersionName)
    // Keep the WebView/layout viewport full-size on legacy providers and let
    // Android pan the window only enough to reveal the focused HTML editor.
    // M139+ WebView handles IME insets internally by resizing its visual viewport
    // only, so do not ask Android to resize or pan the Activity window.
    val (softInputAdjustment, adjustmentLabel) = when (imeMode) {
        WebViewImeInsetsMode.LEGACY_WINDOW_PAN ->
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN to "ADJUST_PAN"
        WebViewImeInsetsMode.NATIVE_VISUAL_VIEWPORT ->
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING to "ADJUST_NOTHING"
    }
    window.setSoftInputMode(softInputAdjustment)
    android.util.Log.d(
        "MilaBrowseIme",
        "WINDOW_IME_POLICY provider=${providerVersionName ?: "unknown"} mode=$imeMode adjustment=$adjustmentLabel"
    )
    // Older WebView cannot report keyboard occlusion to its visual viewport.
    // Let Android own system-bar fitting as well as adjustPan in that legacy mode;
    // otherwise an edge-to-edge root may defeat the platform's focus-window pan.
    // M139+ handles IME visibility in WebView itself and keeps edge-to-edge layout.
    WindowCompat.setDecorFitsSystemWindows(
        window,
        imeMode == WebViewImeInsetsMode.LEGACY_WINDOW_PAN
    )
    // Preserve the recovered launcher splash/window background until Compose paints
    // the app's opaque surface; replacing it here would hide the centred Mila mark.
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
        val backCallback = installBrowserBackHandling(browser)
        intent?.let { applyIncomingIntent(it, browser) }
        setContent { MilaBrowseApp(controller = browser, activity = this, backCallback = backCallback) }
    }

    override fun onResume() {
        super.onResume()
        controller?.onActivityResumed()
    }

    override fun onPause() {
        controller?.onActivityPaused()
        super.onPause()
    }

    override fun onStop() {
        controller?.onActivityStopped()
        super.onStop()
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
        // The controller owns Activity-scoped WebViews. Always release them
        // when this Activity instance is destroyed; onStop() saves the bounded
        // per-tab navigation Bundle before a possible process reclamation.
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
    private val privateStartupHandler = Handler(Looper.getMainLooper())
    private val privateStartupTimeout = Runnable {
        failPrivateStartup("Private website-data cleanup did not finish. Close this screen and try Private Mode again.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureMilaWindow(this)
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            controller?.onFilePickerResult(result.resultCode, result.data)
        }

        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P) {
            showPrivateModeUnavailable("Private browsing requires Android 9 or newer for an isolated WebView data directory.")
            return
        }

        showPrivateSessionStartup()
        // The :private process has its own WebView data-directory suffix. Require the
        // comprehensive AndroidX deletion API before creating the first WebView;
        // providers that cannot clear all site data, including service workers, fail closed.
        privateStartupHandler.postDelayed(privateStartupTimeout, 15_000)
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)) {
            // Legacy WebStorage deletion does not guarantee removal of installed
            // service workers. Fail closed rather than reuse a dirty private store.
            failPrivateStartup(
                "Private browsing requires an updated Android System WebView with complete website-data clearing support, including service workers. Update Android System WebView and try again."
            )
            return
        }
        try {
            WebStorageCompat.deleteBrowsingData(WebStorage.getInstance()) {
                runOnUiThread {
                    try {
                        clearPrivateLegacyAuthenticationData()
                        completePrivateStartup()
                    } catch (_: Throwable) {
                        failPrivateStartup(
                            "Private website authentication data could not be cleared. Update Android System WebView and try again."
                        )
                    }
                }
            }
        } catch (_: Throwable) {
            // An advertised comprehensive deletion API that fails at runtime is
            // not safe to replace with the incomplete legacy deletion APIs.
            failPrivateStartup(
                "Complete private website-data cleanup could not be verified. Update Android System WebView and try again."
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

    private fun completePrivateStartup() {
        if (privateStartupCompleted || isFinishing || isDestroyed || initializationStarted) return
        privateStartupCompleted = true
        initializationStarted = true
        privateStartupHandler.removeCallbacks(privateStartupTimeout)
        try {
            startPrivateBrowser()
        } catch (_: Throwable) {
            showPrivateModeUnavailable("Private browsing could not start safely. Close this screen and try again.")
        }
    }

    private fun failPrivateStartup(message: String) {
        if (privateStartupCompleted || isFinishing || isDestroyed) return
        privateStartupCompleted = true
        privateStartupHandler.removeCallbacks(privateStartupTimeout)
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
        val backCallback = installBrowserBackHandling(browser)
        val startUrl = intent?.getStringExtra("start_url") ?: intent?.dataString
        if (!startUrl.isNullOrBlank() && startUrl != "about:blank") browser.navigate(startUrl)
        setContent { MilaBrowseApp(controller = browser, activity = this, backCallback = backCallback) }
    }

    private fun showPrivateSessionStartup() {
        val darkMode = getSharedPreferences("mila_browser_v1", MODE_PRIVATE).getBoolean("darkMode", false)
        val surfaceColor = if (darkMode) AndroidColor.rgb(17, 21, 18) else AndroidColor.rgb(248, 250, 248)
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
                privateStartupHandler.removeCallbacks(privateStartupTimeout)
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

    private fun showPrivateModeUnavailable(
        reason: String = "Private browsing needs a newer Android System WebView with complete website-data clearing support. Update Android System WebView and try again."
    ) {
        val darkMode = getSharedPreferences("mila_browser_v1", MODE_PRIVATE).getBoolean("darkMode", false)
        val surfaceColor = if (darkMode) AndroidColor.rgb(17, 21, 18) else AndroidColor.rgb(248, 250, 248)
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

    override fun onResume() {
        super.onResume()
        controller?.onActivityResumed()
    }

    override fun onPause() {
        controller?.onActivityPaused()
        super.onPause()
    }

    override fun onStop() {
        controller?.onActivityStopped()
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        controller?.onActivityWindowFocusChanged(hasFocus)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val url = intent.getStringExtra("start_url") ?: intent.dataString
        if (!url.isNullOrBlank()) controller?.navigate(url)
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
        privateStartupHandler.removeCallbacks(privateStartupTimeout)
        // The controller owns Activity-scoped WebViews. Always release them
        // when this Activity instance is destroyed; onStop() saves the bounded
        // per-tab navigation Bundle before a possible process reclamation.
        controller?.dispose()
        controller = null
        super.onDestroy()
    }
}
