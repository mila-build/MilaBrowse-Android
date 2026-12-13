package com.milagro.browser

import android.util.Log
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * The browser window has one native viewport owner: MilaBrowseApp's
 * WindowInsets.safeDrawing padding. It resizes the shared browser surface for
 * IME/system bars/cutouts so old WebView providers work as well as new ones.
 *
 * Every page lives in one FrameLayout, so clear those already-handled insets
 * once at that shared boundary before Android dispatches them to any WebView.
 * Never consume the insets: the IME hide transition must reach every child.
 */
internal object BrowserViewportInsets {
    private const val LOG_TAG = "MilaBrowseInsets"

    private val nativeOwnedTypes =
        WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            WindowInsetsCompat.Type.ime()

    fun installOnHost(host: FrameLayout, debugLogging: Boolean) {
        ViewCompat.setOnApplyWindowInsetsListener(host) { view, received ->
            val delivered = WindowInsetsCompat.Builder(received)
                .setInsets(nativeOwnedTypes, Insets.NONE)
                .build()

            if (debugLogging) {
                val ime = WindowInsetsCompat.Type.ime()
                Log.d(
                    LOG_TAG,
                    "host imeVisible=${received.isVisible(ime)} " +
                        "imeReceived=${received.getInsets(ime).bottom}px " +
                        "imeDelivered=${delivered.getInsets(ime).bottom}px " +
                        "viewport=${view.width}x${view.height} " +
                        "attached=${view.isAttachedToWindow}"
                )
            }
            delivered
        }
        ViewCompat.requestApplyInsets(host)
    }
}
