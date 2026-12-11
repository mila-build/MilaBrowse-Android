package com.milagro.browser

import android.app.Application

/**
 * The Gecko runtime is created lazily by MilaGeckoRuntime on the UI thread and
 * shared by normal and private GeckoSessions within this application process.
 */
class MilaApplication : Application()
