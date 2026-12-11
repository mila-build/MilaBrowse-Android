package com.milagro.browser

import android.content.Context
import org.mozilla.geckoview.GeckoRuntime

/**
 * GeckoRuntime is process-scoped. Every normal/private tab gets its own
 * GeckoSession while sharing this engine instance.
 */
internal object MilaGeckoRuntime {
    @Volatile
    private var instance: GeckoRuntime? = null

    fun get(context: Context): GeckoRuntime {
        instance?.let { return it }
        return synchronized(this) {
            instance ?: GeckoRuntime.create(context.applicationContext).also { instance = it }
        }
    }
}
