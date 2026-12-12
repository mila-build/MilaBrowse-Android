package com.milagro.browser.browser

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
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
import android.webkit.WebStorage
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature

class BrowserActivity : ComponentActivity() {
    private var controller: BrowserController? = null
    private lateinit var filePicker: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            controller?.onFilePickerResult(result.resultCode, result.data)
        }
        val browser = BrowserController(this, privateMode = false) { intent ->
            filePicker.launch(intent)
        }
        controller = browser
        intent?.let { applyIncomingIntent(it, browser) }
        setContent { MilaBrowseApp(controller = browser, activity = this) }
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

    private fun configureWindow() {
        val darkMode = getSharedPreferences("mila_browser_v1", MODE_PRIVATE).getBoolean("darkMode", false)
        val windowColor = if (darkMode) AndroidColor.rgb(17, 21, 18) else AndroidColor.rgb(248, 250, 248)
        window.setBackgroundDrawable(ColorDrawable(windowColor))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
    }

    override fun onDestroy() {
        if (isFinishing) controller?.dispose()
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
        configureWindow()
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            controller?.onFilePickerResult(result.resultCode, result.data)
        }

        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.P ||
            !WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)
        ) {
            showPrivateModeUnavailable()
            return
        }

        showPrivateSessionStartup()
        // The :private process has its own WebView data-directory suffix. Clear every
        // website storage subsystem before creating the first WebView for this session.
        // Never create a WebView unless this callback confirms that cleanup completed.
        privateStartupHandler.postDelayed(privateStartupTimeout, 10_000)
        try {
            WebStorageCompat.deleteBrowsingData(WebStorage.getInstance()) {
                runOnUiThread { completePrivateStartup() }
            }
        } catch (_: Throwable) {
            failPrivateStartup("Private website data could not be cleared. Close this screen and update Android System WebView before trying again.")
        }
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
        val startUrl = intent?.getStringExtra("start_url") ?: intent?.dataString
        if (!startUrl.isNullOrBlank() && startUrl != "about:blank") browser.navigate(startUrl)
        setContent { MilaBrowseApp(controller = browser, activity = this) }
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

    private fun configureWindow() {
        val darkMode = getSharedPreferences("mila_browser_v1", MODE_PRIVATE).getBoolean("darkMode", false)
        val windowColor = if (darkMode) AndroidColor.rgb(17, 21, 18) else AndroidColor.rgb(248, 250, 248)
        window.setBackgroundDrawable(ColorDrawable(windowColor))
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
    }

    override fun onDestroy() {
        privateStartupHandler.removeCallbacks(privateStartupTimeout)
        if (isFinishing) controller?.dispose()
        controller = null
        super.onDestroy()
    }
}
