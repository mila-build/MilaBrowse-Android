package com.milagro.browser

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
        val suffix = UUID.randomUUID().toString().replace("-", "")
        val profileAName = "mila_cookie_test_a_$suffix"
        val profileBName = "mila_cookie_test_b_$suffix"
        val url = "https://example.com/"
        val cookieNameA = "mila_profile_a_$suffix"
        val cookieNameB = "mila_profile_b_$suffix"

        var viewA: WebView? = null
        var viewB: WebView? = null
        lateinit var managerA: CookieManager
        lateinit var managerB: CookieManager
        val store = ProfileStore.getInstance()

        try {
            instrumentation.runOnMainSync {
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
                managerA.setAcceptCookie(true)
                managerB.setAcceptCookie(true)
            }

            setCookie(managerA, url, "$cookieNameA=alpha; Path=/; Secure; SameSite=Lax")
            assertTrue(managerA.getCookie(url).orEmpty().contains("$cookieNameA=alpha"))
            assertFalse(
                "Profile B must not see Profile A cookies",
                managerB.getCookie(url).orEmpty().contains(cookieNameA)
            )

            setCookie(managerB, url, "$cookieNameB=beta; Path=/; Secure; SameSite=Lax")
            assertTrue(managerB.getCookie(url).orEmpty().contains("$cookieNameB=beta"))
            assertFalse(
                "Profile A must not see Profile B cookies",
                managerA.getCookie(url).orEmpty().contains(cookieNameB)
            )
        } finally {
            instrumentation.runOnMainSync {
                try { viewA?.stopLoading(); viewA?.destroy() } catch (_: Throwable) { }
                try { viewB?.stopLoading(); viewB?.destroy() } catch (_: Throwable) { }
                try { store.deleteProfile(profileAName) } catch (_: Throwable) { }
                try { store.deleteProfile(profileBName) } catch (_: Throwable) { }
            }
        }
    }

    private fun setCookie(manager: CookieManager, url: String, cookie: String) {
        val latch = CountDownLatch(1)
        val accepted = AtomicReference<Boolean>()
        manager.setCookie(url, cookie) { result ->
            accepted.set(result)
            latch.countDown()
        }
        assertTrue("Timed out setting a profile cookie", latch.await(10, TimeUnit.SECONDS))
        assertEquals("The WebView provider rejected a profile cookie", true, accepted.get())
        manager.flush()
    }
}
