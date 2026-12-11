package com.milagro.browser.browser

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.milagro.browser.BrowserController
import com.milagro.browser.MilaBrowseApp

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()
        filePicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            controller?.onFilePickerResult(result.resultCode, result.data)
        }
        val sourceProfileId = intent?.getStringExtra("source_profile_id")
        val preferences = intent?.getBundleExtra("browser_preferences")
        val scriptSnapshotPath = intent?.getStringExtra("script_snapshot_path")
        val browser = BrowserController(
            this,
            privateMode = true,
            requestedPrivateSourceProfileId = sourceProfileId,
            requestedPrivatePreferences = preferences,
            requestedPrivateScriptSnapshotPath = scriptSnapshotPath
        ) { intent ->
            filePicker.launch(intent)
        }
        controller = browser
        val startUrl = intent?.getStringExtra("start_url") ?: intent?.dataString
        if (!startUrl.isNullOrBlank() && startUrl != "about:blank") browser.navigate(startUrl)
        setContent { MilaBrowseApp(controller = browser, activity = this) }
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
