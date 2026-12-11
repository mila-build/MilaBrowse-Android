package com.milagro.browser

import android.app.Instrumentation
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WebProfileCookieIsolationTest {
    @Test
    fun cookiesDoNotCrossNamedProfiles() {
        assumeTrue(
            "The installed WebView provider does not expose MULTI_PROFILE",
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        )

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val profileAName = "mila_cookie_isolation_test_a"
        val profileBName = "mila_cookie_isolation_test_b"
        val suffix = UUID.randomUUID().toString().replace("-", "")
        val url = "https://example.com/"
        val cookieNameA = "mila_profile_a_$suffix"
        val cookieNameB = "mila_profile_b_$suffix"

        var viewA: WebView? = null
        var viewB: WebView? = null
        var managerA: CookieManager? = null
        var managerB: CookieManager? = null

        try {
            instrumentation.runOnMainSync {
                // ProfileStore and WebView profile assignment are UI-thread APIs.
                val store = ProfileStore.getInstance()
                store.getOrCreateProfile(profileAName)
                store.getOrCreateProfile(profileBName)

                viewA = WebView(context)
                WebViewCompat.setProfile(viewA!!, profileAName)
                viewB = WebView(context)
                WebViewCompat.setProfile(viewB!!, profileBName)

                assertEquals(profileAName, WebViewCompat.getProfile(viewA!!).name)
                assertEquals(profileBName, WebViewCompat.getProfile(viewB!!).name)
                managerA = WebViewCompat.getProfile(viewA!!).cookieManager
                managerB = WebViewCompat.getProfile(viewB!!).cookieManager
                managerA!!.setAcceptCookie(true)
                managerB!!.setAcceptCookie(true)
            }

            val cookiesA = managerA ?: error("Profile A CookieManager wasn't initialized")
            val cookiesB = managerB ?: error("Profile B CookieManager wasn't initialized")

            setCookie(instrumentation, cookiesA, url, "$cookieNameA=alpha; Path=/; Secure; SameSite=Lax")
            assertTrue(readCookie(instrumentation, cookiesA, url).contains("$cookieNameA=alpha"))
            assertFalse(
                "Profile B must not see Profile A cookies",
                readCookie(instrumentation, cookiesB, url).contains(cookieNameA)
            )

            setCookie(instrumentation, cookiesB, url, "$cookieNameB=beta; Path=/; Secure; SameSite=Lax")
            assertTrue(readCookie(instrumentation, cookiesB, url).contains("$cookieNameB=beta"))
            assertFalse(
                "Profile A must not see Profile B cookies",
                readCookie(instrumentation, cookiesA, url).contains(cookieNameB)
            )
        } finally {
            // Leave the two reusable test profiles empty between emulator runs.
            managerA?.let {
                try { setCookie(instrumentation, it, url, "$cookieNameA=; Max-Age=0; Path=/; Secure") } catch (_: Throwable) { }
            }
            managerB?.let {
                try { setCookie(instrumentation, it, url, "$cookieNameB=; Max-Age=0; Path=/; Secure") } catch (_: Throwable) { }
            }
            instrumentation.runOnMainSync {
                try { viewA?.stopLoading(); viewA?.destroy() } catch (_: Throwable) { }
                try { viewB?.stopLoading(); viewB?.destroy() } catch (_: Throwable) { }
            }
        }
    }

    private fun setCookie(
        instrumentation: Instrumentation,
        manager: CookieManager,
        url: String,
        cookie: String
    ) {
        val latch = CountDownLatch(1)
        val accepted = AtomicReference<Boolean>()
        // CookieManager invokes its callback on the calling thread's Looper.
        // Schedule the call on the main Looper, then wait from the instrumentation thread.
        instrumentation.runOnMainSync {
            manager.setCookie(url, cookie) { result ->
                accepted.set(result)
                latch.countDown()
            }
        }
        assertTrue("Timed out setting a profile cookie", latch.await(10, TimeUnit.SECONDS))
        assertEquals("The WebView provider rejected a profile cookie", true, accepted.get())
        instrumentation.runOnMainSync { manager.flush() }
    }

    private fun readCookie(
        instrumentation: Instrumentation,
        manager: CookieManager,
        url: String
    ): String {
        val result = AtomicReference("")
        instrumentation.runOnMainSync { result.set(manager.getCookie(url).orEmpty()) }
        return result.get()
    }
}
