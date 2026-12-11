package com.milagro.browser

import android.content.Context
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension

/**
 * GeckoRuntime is shared by every normal and private tab in the application
 * process. Profile separation is provided by GeckoSessionSettings.contextId.
 */
internal object MilaGeckoRuntime {
    const val SCRIPT_EXTENSION_ID = "mila-scripts@milagro.browser"
    const val SCRIPT_NATIVE_APP = "milaBrowseScripts"
    private const val SCRIPT_EXTENSION_LOCATION = "resource://android/assets/mila-scripts/"

    @Volatile
    private var instance: GeckoRuntime? = null

    @Volatile
    private var scriptsExtension: GeckoResult<WebExtension>? = null

    fun get(context: Context): GeckoRuntime {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: GeckoRuntime.create(context.applicationContext).also { instance = it }
        }
    }

    fun ensureScriptsExtension(context: Context): GeckoResult<WebExtension> {
        scriptsExtension?.let { return it }
        return synchronized(this) {
            scriptsExtension ?: get(context).webExtensionController
                .ensureBuiltIn(SCRIPT_EXTENSION_LOCATION, SCRIPT_EXTENSION_ID)
                .also { scriptsExtension = it }
        }
    }
}
