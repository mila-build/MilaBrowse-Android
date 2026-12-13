package com.milagro.browser

import android.util.Log
import android.widget.FrameLayout
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * One coordinated policy chooses one IME viewport owner per installed provider.
 * WebView M139+ handles the page visual viewport from IME insets; older providers
 * use the root Compose safeDrawing fallback. System bars and cutouts remain native.
 *
 * Every page lives in one FrameLayout, so clear the native-owned dimensions once
 * at that shared boundary before Android dispatches insets to any WebView. Never
 * consume the insets: WebView must receive every state transition, including hide.
 */
internal object BrowserViewportInsets {
    private const val LOG_TAG = "MilaBrowseInsets"
    private const val WEBVIEW_IME_RESIZE_MILESTONE = 139

    fun supportsNativeImeViewport(versionName: String?): Boolean {
        val providerVersion = versionName?.trim()
            ?.takeIf { it.contains('.') }
            ?: return false
        val majorVersion = providerVersion.substringBefore('.').toIntOrNull()
            ?: return false
        return majorVersion >= WEBVIEW_IME_RESIZE_MILESTONE
    }

    @Composable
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
        val imeOwnedByNative = if (webViewOwnsImeViewport) {
            0
        } else {
            WindowInsetsCompat.Type.ime()
        }
        val nativeOwnedTypes = WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            imeOwnedByNative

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
