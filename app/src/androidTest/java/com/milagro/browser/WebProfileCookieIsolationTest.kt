package com.milagro.browser

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

@RunWith(AndroidJUnit4::class)
class WebProfileCookieIsolationTest {
    @Test
    fun cookiesDoNotCrossGeckoProfileContexts() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context: Context = instrumentation.targetContext
        val suffix = UUID.randomUUID().toString().replace("-", "")
        val contextA = "mila_cookie_profile_a_$suffix"
        val contextB = "mila_cookie_profile_b_$suffix"
        val cookieName = "mila_profile_cookie_$suffix"
        val observedCookies = ConcurrentHashMap<String, String>()
        val requestsHandled = AtomicInteger(0)
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val baseUrl = "http://127.0.0.1:${server.localPort}"
        val serverThread = Thread {
            try {
                while (!server.isClosed && requestsHandled.get() < 3) {
                    server.accept().use { socket ->
                        handleRequest(socket, cookieName, observedCookies, requestsHandled)
                    }
                }
            } catch (_: Throwable) {
                // Socket close is the expected way to stop the local test server.
            }
        }.apply {
            name = "Mila Gecko profile cookie test server"
            isDaemon = true
            start()
        }

        val runtimeRef = AtomicReference<org.mozilla.geckoview.GeckoRuntime>()
        instrumentation.runOnMainSync { runtimeRef.set(MilaGeckoRuntime.get(context)) }
        val runtime = runtimeRef.get()
        var sessionA: GeckoSession? = null
        var sessionB: GeckoSession? = null
        try {
            val aReady = CountDownLatch(1)
            val bReady = CountDownLatch(1)
            val aCheckReady = CountDownLatch(1)

            instrumentation.runOnMainSync {
                sessionA = createSession(runtime, contextA, aReady)
                sessionB = createSession(runtime, contextB, bReady)
            }

            instrumentation.runOnMainSync {
                sessionA!!.loadUri("$baseUrl/set?step=setA")
            }
            assertTrue("Profile A did not finish setting its cookie", aReady.await(20, TimeUnit.SECONDS))

            instrumentation.runOnMainSync {
                sessionB!!.loadUri("$baseUrl/check?step=checkB")
            }
            assertTrue("Profile B cookie check did not finish", bReady.await(20, TimeUnit.SECONDS))

            instrumentation.runOnMainSync {
                sessionA!!.setProgressDelegate(object : GeckoSession.ProgressDelegate {
                    override fun onPageStop(session: GeckoSession, success: Boolean) {
                        aCheckReady.countDown()
                    }
                })
                sessionA!!.loadUri("$baseUrl/check?step=checkA")
            }
            assertTrue("Profile A cookie re-check did not finish", aCheckReady.await(20, TimeUnit.SECONDS))

            val cookieSeenByB = observedCookies["checkB"].orEmpty()
            val cookieSeenByA = observedCookies["checkA"].orEmpty()
            assertFalse(
                "A cookie set in profile A must not be sent from profile B",
                cookieSeenByB.contains("$cookieName=alpha")
            )
            assertTrue(
                "Profile A must retain its own cookie between page loads",
                cookieSeenByA.contains("$cookieName=alpha")
            )
        } finally {
            instrumentation.runOnMainSync {
                try { sessionA?.stop(); sessionA?.close() } catch (_: Throwable) { }
                try { sessionB?.stop(); sessionB?.close() } catch (_: Throwable) { }
            }
            instrumentation.runOnMainSync {
                try { runtime.storageController.clearDataForSessionContext(contextA) } catch (_: Throwable) { }
                try { runtime.storageController.clearDataForSessionContext(contextB) } catch (_: Throwable) { }
            }
            try { server.close() } catch (_: Throwable) { }
            try { serverThread.join(2_000) } catch (_: Throwable) { }
        }
    }

    private fun createSession(
        runtime: org.mozilla.geckoview.GeckoRuntime,
        contextId: String,
        latch: CountDownLatch
    ): GeckoSession {
        val session = GeckoSession(
            GeckoSessionSettings.Builder()
                .contextId(contextId)
                .allowJavascript(true)
                .build()
        )
        session.setProgressDelegate(object : GeckoSession.ProgressDelegate {
            override fun onPageStop(session: GeckoSession, success: Boolean) {
                latch.countDown()
            }
        })
        session.open(runtime)
        return session
    }

    private fun handleRequest(
        socket: Socket,
        cookieName: String,
        observedCookies: MutableMap<String, String>,
        requestsHandled: AtomicInteger
    ) {
        socket.soTimeout = 5_000
        val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
        val firstLine = reader.readLine().orEmpty()
        var cookieHeader = ""
        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break
            if (line.startsWith("Cookie:", ignoreCase = true)) {
                cookieHeader = line.substringAfter(':').trim()
            }
        }

        val requestTarget = firstLine.split(' ').getOrNull(1).orEmpty()
        val step = requestTarget.substringAfter("step=", "").substringBefore('&')
        val setCookie = if (step == "setA") "$cookieName=alpha; Path=/; Max-Age=3600; HttpOnly" else null
        if (step == "checkA" || step == "checkB") {
            observedCookies[step] = cookieHeader
        }
        if (step == "setA" || step == "checkA" || step == "checkB") {
            requestsHandled.incrementAndGet()
        }

        val body = "<!doctype html><title>Mila profile cookie check</title><p>OK</p>".toByteArray(Charsets.UTF_8)
        socket.getOutputStream().buffered().use { output ->
            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/html; charset=utf-8\r\n")
                append("Content-Length: ${body.size}\r\n")
                append("Connection: close\r\n")
                if (setCookie != null) append("Set-Cookie: $setCookie\r\n")
                append("\r\n")
            }
            output.write(headers.toByteArray(Charsets.UTF_8))
            output.write(body)
            output.flush()
        }
    }
}
