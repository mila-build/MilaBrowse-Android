package com.milagro.browser

import android.app.Application
import android.os.Build
import android.webkit.WebView

class MilaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val processName = Application.getProcessName()
            if (processName.endsWith(":private")) {
                // The private browser runs in its own Android process and gets its own
                // WebView cookie, storage, cache and service-worker data directory.
                WebView.setDataDirectorySuffix("mila_private")
            }
        }
    }
}
