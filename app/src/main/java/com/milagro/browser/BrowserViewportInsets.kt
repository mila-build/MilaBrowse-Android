package com.milagro.browser

import android.util.Log
import android.webkit.WebView
import androidx.compose.foundation.layout.WindowInsets
import android.widget.FrameLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * The browser window has one native viewport owner: MilaBrowseApp's
 * WindowInsets.safeDrawing padding. It resizes the shared browser surface for
 * IME/system bars/cutouts so old WebView providers work as well as new ones.
 *
 * The WebView provider owns IME visual-viewport resizing starting at M139.
 * Older providers need the native Compose viewport to resize instead.
 *
 * Every page lives in one FrameLayout, so clear the native-owned dimensions once
 * at that shared boundary before Android dispatches insets to any WebView. Never
 * consume the insets: WebView must receive every state transition, including hide.
 */
internal object BrowserViewportInsets {
    private const val LOG_TAG = "MilaBrowseInsets"
    private const val WEBVIEW_IME_RESIZE_MILESTONE = 139

    fun supportsNativeImeViewport(versionName: String?): Boolean {
        val majorVersion = versionName
            ?.substringBefore('.')
            ?.toIntOrNull()
            ?: return false
        return majorVersion >= WEBVIEW_IME_RESIZE_MILESTONE
    }

    fun rootInsets(webViewOwnsImeViewport: Boolean): WindowInsets {
        return if (webViewOwnsImeViewport) {
            WindowInsets.systemBars.union(WindowInsets.displayCutout)
        } else {
            // Compatibility fallback for providers older than WebView M139.
            // safeDrawing includes IME and is applied exactly once at the root.
            WindowInsets.safeDrawing
        }
    }

    fun installOnHost(
        host: FrameLayout,
        debugLogging: Boolean,
        webViewOwnsImeViewport: Boolean
    ) {
        val nativeOwnedTypes = WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            if (webViewOwnsImeViewport) 0 else WindowInsetsCompat.Type.ime()

        ViewCompat.setOnApplyWindowInsetsListener(host) { view, received ->
            val delivered = WindowInsetsCompat.Builder(received)
                .setInsets(nativeOwnedTypes, Insets.NONE)
                .build()

            if (debugLogging) {
                val ime = WindowInsetsCompat.Type.ime()
                Log.d(
                    LOG_TAG,
                    "host strategy=${if (webViewOwnsImeViewport) "webview" else "native-fallback"} " +
                        "imeVisible=${received.isVisible(ime)} " +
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
