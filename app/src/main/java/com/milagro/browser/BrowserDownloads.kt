package com.milagro.browser

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Parcel
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.ValueCallback
import android.webkit.PermissionRequest
import android.webkit.GeolocationPermissions
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.content.FileProvider
import android.util.Log
import androidx.activity.ComponentActivity
import com.milagro.browser.browser.PrivateBrowserActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebStorageCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.ByteArrayInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.util.concurrent.ConcurrentHashMap
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// Download handling is isolated here so BrowserController can focus on browser state.
internal fun BrowserController.cookieManagerForTab(tabId: String): CookieManager? {
    if (privateMode) return CookieManager.getInstance()
    val tab = tabs.firstOrNull { it.id == tabId } ?: return null
    val view = webViews[tabId] ?: return null
    val isDefaultProfile = tab.profileId == "personal" ||
        profiles.any { it.id == tab.profileId && it.isDefault }
    if (!profileIsolationAvailable) {
        // Only the default Personal store may use WebView's global CookieManager.
        // A secondary profile is never allowed to borrow those credentials.
        return if (isDefaultProfile) CookieManager.getInstance() else null
    }
    return try {
        WebViewCompat.getProfile(view).getCookieManager()
    } catch (_: Throwable) {
        if (isDefaultProfile) CookieManager.getInstance() else null
    }
}

internal fun BrowserController.profileDownloadEngine(profileId: String): ProfileDownloadEngine? {
    if (privateMode || profiles.none { it.id == profileId }) return null
    return profileDownloadEngines.getOrPut(profileId) {
        ProfileDownloadEngine.obtain(
            context = activity,
            profileId = profileId,
            concurrentLimit = downloadConcurrency,
            onDownloadsChanged = { ownerProfileId, snapshot ->
                // Fetch callbacks are already marshalled to the main thread.
                downloads.removeAll {
                    it.profileId == ownerProfileId && it.source == "fetch"
                }
                downloads.addAll(0, snapshot)
            },
            onError = { message -> toastText = message }
        )
    }
}

/** Detach UI listeners without closing Fetch: background profile transfers continue. */
fun BrowserController.detachDownloadObservers() {
    profileDownloadEngines.values.forEach { it.detach() }
    profileDownloadEngines.clear()
}

internal fun BrowserController.closeProfileDownloadEngine(profileId: String) {
    DownloadExecutionCoordinator.stopProfile(activity, profileId)
    profileDownloadEngines.remove(profileId)?.clearAndClose()
}

internal fun BrowserController.requestDownloadNotificationPermissionIfNeeded() {
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) return
    val permission = android.Manifest.permission.POST_NOTIFICATIONS
    if (activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return

    val alreadyPrompted = prefs.getBoolean("downloadNotificationPrompted", false)
    if (alreadyPrompted) {
        toastText = "Download notifications are disabled. Enable them in Android app settings."
        return
    }
    prefs.edit().putBoolean("downloadNotificationPrompted", true).apply()
    activity.requestPermissions(arrayOf(permission), DOWNLOAD_NOTIFICATION_REQUEST)
}

internal fun BrowserController.startDownload(
    tabId: String,
    url: String,
    userAgent: String?,
    disposition: String?,
    mimeType: String?
) {
    if (privateMode) {
        startPrivateDownload(url, userAgent, mimeType, disposition)
        return
    }
    val sourceTab = tabs.firstOrNull { it.id == tabId } ?: return
    requestDownloadNotificationPermissionIfNeeded()
    val cookies = cookieManagerForTab(tabId)?.getCookie(url)
    enqueueProfileDownload(sourceTab.profileId, url, userAgent, disposition, mimeType, cookies)
}

internal fun BrowserController.enqueueProfileDownload(
    profileId: String,
    url: String,
    userAgent: String?,
    disposition: String?,
    mimeType: String?,
    cookies: String?
) {
    if (privateMode || profiles.none { it.id == profileId } || !isHttpOrHttpsUrl(url)) return
    try {
        val name = safeDownloadFileName(
            downloadFileNameFromDisposition(disposition, Uri.parse(url).lastPathSegment)
        )
        val storedFileName = UUID.randomUUID().toString() + "__" + name
        val downloadsRoot = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: throw IllegalStateException("Download storage is unavailable")
        val profileFolderName = "profile-" + profileId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val profileFolder = File(downloadsRoot, profileFolderName)
        if (!profileFolder.exists() && !profileFolder.mkdirs()) {
            throw IllegalStateException("Profile download storage is unavailable")
        }
        val destination = File(profileFolder, storedFileName)
        val engine = profileDownloadEngine(profileId)
            ?: throw IllegalStateException("The profile download engine is unavailable")
        engine.enqueue(url, destination, userAgent, cookies, mimeType, wifiOnlyDownloads)
        DownloadExecutionCoordinator.ensureActive(activity, profileId, wifiOnlyDownloads)
        screen = MilaScreen.DOWNLOADS
    } catch (_: Throwable) {
        toastText = "Download couldn't start"
    }
}

internal fun BrowserController.privateDownloadDirectory(): File =
    File(activity.cacheDir, "mila-private-downloads")

/** Removes session-only downloads and aborts any in-flight private transfer. */
internal fun BrowserController.clearPrivateDownloadStorage() {
    privateDownloadJobs.values.toList().forEach { it.cancel() }
    privateDownloadJobs.clear()
    privateDownloadPauseRequests.clear()
    privateDownloadQueue.clear()
    privateDownloadUserAgents.clear()
    privateDownloadRequestedMimeTypes.clear()
    privateDownloadConnections.values.toList().forEach { connection ->
        try { connection.disconnect() } catch (_: Throwable) { }
    }
    privateDownloadConnections.clear()
    privateDownloadFiles.clear()
    privateDownloadMimeTypes.clear()
    privateDownloadDirectory().deleteRecursively()
}

internal fun BrowserController.startPrivateDownload(
    url: String,
    userAgent: String?,
    mimeType: String?,
    disposition: String? = null
) {
    if (!isHttpOrHttpsUrl(url)) {
        toastText = "Private downloads support HTTP and HTTPS links only"
        return
    }
    val name = safeDownloadFileName(
        downloadFileNameFromDisposition(disposition, Uri.parse(url).lastPathSegment)
    )
    val directory = privateDownloadDirectory()
    if (!directory.exists() && !directory.mkdirs()) {
        toastText = "Private download storage is unavailable"
        return
    }
    val id = nextPrivateDownloadId--
    val destination = File(directory, UUID.randomUUID().toString() + "-" + name)
    privateDownloadFiles[id] = destination
    downloads.add(0, MilaDownload(
        id = id,
        title = name,
        url = url,
        status = "Queued",
        profileId = "private",
        mimeType = mimeType,
        source = "private"
    ))
    privateDownloadUserAgents[id] = userAgent
    privateDownloadRequestedMimeTypes[id] = mimeType
    privateDownloadQueue.add(id)
    screen = MilaScreen.DOWNLOADS
    pumpPrivateDownloadQueue()
}

internal fun BrowserController.pumpPrivateDownloadQueue() {
    while (privateDownloadJobs.values.count { it.isActive } < MAX_PRIVATE_DOWNLOAD_CONCURRENCY &&
        privateDownloadQueue.isNotEmpty()
    ) {
        val id = privateDownloadQueue.removeAt(0)
        val item = downloads.firstOrNull { it.id == id } ?: continue
        if (item.status != "Queued") continue
        val destination = privateDownloadFiles[id] ?: continue
        launchPrivateDownloadTransfer(
            id = id,
            url = item.url,
            userAgent = privateDownloadUserAgents[id],
            mimeType = privateDownloadRequestedMimeTypes[id],
            destination = destination
        )
    }
}

internal fun BrowserController.queuePrivateDownload(id: Long) {
    val item = downloads.firstOrNull { it.id == id } ?: return
    if (item.status == "Downloading" || privateDownloadQueue.contains(id)) return
    if (!privateDownloadQueue.contains(id)) privateDownloadQueue.add(id)
    val index = downloads.indexOfFirst { it.id == id }
    if (index >= 0) downloads[index] = downloads[index].copy(status = "Queued")
    pumpPrivateDownloadQueue()
}

internal fun BrowserController.launchPrivateDownloadTransfer(
    id: Long,
    url: String,
    userAgent: String?,
    mimeType: String?,
    destination: File
) {
    if (privateDownloadJobs[id]?.isActive == true) return
    privateDownloadPauseRequests.remove(id)
    val rowIndex = downloads.indexOfFirst { it.id == id }
    if (rowIndex >= 0) downloads[rowIndex] = downloads[rowIndex].copy(status = "Downloading")
    privateDownloadJobs[id] = ioScope.launch {
        try {
            val resolvedMimeType = downloadPrivateFile(
                id = id,
                url = url,
                userAgent = userAgent,
                fallbackMimeType = mimeType,
                destination = destination
            )
            withContext(Dispatchers.Main) {
                privateDownloadJobs.remove(id)
                privateDownloadMimeTypes[id] = resolvedMimeType
                val index = downloads.indexOfFirst { it.id == id }
                if (index >= 0) {
                    downloads[index] = downloads[index].copy(
                        status = "Complete",
                        downloadedBytes = destination.length(),
                        totalBytes = destination.length(),
                        mimeType = resolvedMimeType
                    )
                } else {
                    privateDownloadFiles.remove(id)?.delete()
                    partialDownloadFile(destination).delete()
                }
                privateDownloadUserAgents.remove(id)
                privateDownloadRequestedMimeTypes.remove(id)
                pumpPrivateDownloadQueue()
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.Main) {
                privateDownloadJobs.remove(id)
                val index = downloads.indexOfFirst { it.id == id }
                val wasPaused = privateDownloadPauseRequests.remove(id)
                if (index >= 0 && wasPaused) {
                    val partial = partialDownloadFile(destination)
                    downloads[index] = downloads[index].copy(
                        status = "Paused",
                        downloadedBytes = partial.length()
                    )
                }
                pumpPrivateDownloadQueue()
            }
            throw cancelled
        } catch (error: Throwable) {
            val pausedByDisconnect = privateDownloadPauseRequests.remove(id)
            withContext(NonCancellable + Dispatchers.Main) {
                privateDownloadJobs.remove(id)
                val index = downloads.indexOfFirst { it.id == id }
                if (index >= 0) {
                    val bytes = partialDownloadFile(destination).length()
                    downloads[index] = downloads[index].copy(
                        status = if (pausedByDisconnect) "Paused" else "Failed",
                        downloadedBytes = bytes
                    )
                }
                if (!pausedByDisconnect) toastText = "Private download failed"
                pumpPrivateDownloadQueue()
            }
        }
    }
}

internal fun BrowserController.partialDownloadFile(destination: File): File =
    File(destination.parentFile, destination.name + ".part")

/**
 * Private downloads stay in the :private process and cache. Range requests
 * resume a paused partial file; redirects are followed manually so cookies
 * are obtained for the destination URL rather than forwarded across origins.
 */
internal suspend fun BrowserController.downloadPrivateFile(
    id: Long,
    url: String,
    userAgent: String?,
    fallbackMimeType: String?,
    destination: File,
    forceRestart: Boolean = false
): String {
    var currentUrl = URL(url)
    val partial = partialDownloadFile(destination)
    if (forceRestart) partial.delete()
    for (redirectCount in 0..5) {
        val scheme = currentUrl.protocol.lowercase()
        if (scheme != "http" && scheme != "https") {
            throw IOException("Unsupported private download redirect")
        }
        val connection = currentUrl.openConnection() as? HttpURLConnection
            ?: throw IOException("Unsupported download connection")
        privateDownloadConnections[id] = connection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Accept", "*/*")
            if (!userAgent.isNullOrBlank()) {
                connection.setRequestProperty("User-Agent", userAgent)
            }
            val offset = partial.length()
            if (offset > 0L && !forceRestart) {
                connection.setRequestProperty("Range", "bytes=$offset-")
            }
            val cookies = CookieManager.getInstance().getCookie(currentUrl.toExternalForm())
            if (!cookies.isNullOrBlank()) {
                connection.setRequestProperty("Cookie", cookies)
            }

            val responseCode = connection.responseCode
            if (responseCode in 300..399) {
                val location = connection.getHeaderField("Location")
                    ?: throw IOException("Private download redirect has no destination")
                currentUrl = URL(currentUrl, location)
                continue
            }
            if (responseCode == 416 && offset > 0L && !forceRestart) {
                partial.delete()
                connection.disconnect()
                return downloadPrivateFile(
                    id, url, userAgent, fallbackMimeType, destination, forceRestart = true
                )
            }
            if (responseCode !in 200..299) {
                throw IOException("Private download server returned HTTP $responseCode")
            }

            val rangeHeader = connection.getHeaderField("Content-Range")
            val rangeStart = contentRangeStart(rangeHeader, offset)
            if (responseCode == 206 && offset > 0L && rangeStart != offset) {
                partial.delete()
                throw IOException("Download server returned an invalid byte range")
            }
            val append = responseCode == 206 && offset > 0L && rangeStart == offset
            val actualOffset = if (append) offset else 0L
            val contentLength = connection.contentLengthLong
            val totalBytes = connection.getHeaderField("Content-Range")
                ?.substringAfterLast('/')
                ?.toLongOrNull()
                ?: if (contentLength >= 0L) actualOffset + contentLength else -1L
            val responseMimeType = connection.contentType
                ?.substringBefore(';')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            var bytesWritten = actualOffset
            var lastUpdateAt = android.os.SystemClock.elapsedRealtime()
            var lastUpdateBytes = bytesWritten
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        bytesWritten += read
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (bytesWritten - lastUpdateBytes >= 128 * 1024L || now - lastUpdateAt >= 300L) {
                            withContext(Dispatchers.Main) {
                                val index = downloads.indexOfFirst { it.id == id }
                                if (index >= 0) {
                                    downloads[index] = downloads[index].copy(
                                        status = "Downloading",
                                        downloadedBytes = bytesWritten,
                                        totalBytes = totalBytes,
                                        mimeType = responseMimeType ?: fallbackMimeType
                                    )
                                }
                            }
                            lastUpdateAt = now
                            lastUpdateBytes = bytesWritten
                        }
                    }
                }
            }
            destination.parentFile?.mkdirs()
            if (destination.exists() && !destination.delete()) {
                throw IOException("Couldn't replace the existing download file")
            }
            if (!partial.renameTo(destination)) {
                partial.copyTo(destination, overwrite = true)
                partial.delete()
            }
            return responseMimeType
                ?: fallbackMimeType?.takeIf { it.isNotBlank() }
                ?: URLConnection.guessContentTypeFromName(destination.name)
                ?: "*/*"
        } finally {
            privateDownloadConnections.remove(id, connection)
            connection.disconnect()
        }
    }
    throw IOException("Private download exceeded the redirect limit")
}

fun BrowserController.updateDownloadConcurrency(value: Int) {
    val normalized = value.coerceIn(1, 8)
    if (downloadConcurrency == normalized) return
    downloadConcurrency = normalized
    profileDownloadEngines.values.forEach { it.setConcurrentLimit(normalized) }
    persistSetting("downloadConcurrency", normalized)
}

fun BrowserController.updateWifiOnlyDownloads(enabled: Boolean) {
    wifiOnlyDownloads = enabled
    persistSetting("wifiOnlyDownloads", enabled)
}

fun BrowserController.updateDownloadPriority(item: MilaDownload, priorityName: String) {
    if (item.source != "fetch" || privateMode) return
    val priority = when (priorityName) {
        "High" -> com.tonyodev.fetch2.Priority.HIGH
        "Low" -> com.tonyodev.fetch2.Priority.LOW
        else -> com.tonyodev.fetch2.Priority.NORMAL
    }
    profileDownloadEngine(item.profileId)?.setPriority(item.id.toInt(), priority)
}

fun BrowserController.canPauseDownload(item: MilaDownload): Boolean =
    if (privateMode) {
        item.source == "private" && item.id < 0L && item.status in setOf("Downloading", "Queued")
    } else {
        item.source == "fetch" && item.status in setOf("Downloading", "Queued")
    }

fun BrowserController.canResumeDownload(item: MilaDownload): Boolean =
    if (privateMode) {
        item.source == "private" && item.id < 0L && item.status == "Paused"
    } else {
        item.source == "fetch" && item.status == "Paused"
    }

fun BrowserController.pauseDownload(item: MilaDownload) {
    if (!privateMode && item.source == "fetch") {
        profileDownloadEngine(item.profileId)?.pause(item.id.toInt())
        return
    }
    if (!privateMode) {
        toastText = "This older system-managed download cannot be paused in Mila"
        return
    }
    if (!canPauseDownload(item)) return
    if (privateDownloadQueue.remove(item.id)) {
        val index = downloads.indexOfFirst { it.id == item.id }
        if (index >= 0) downloads[index] = downloads[index].copy(status = "Paused")
        return
    }
    privateDownloadPauseRequests.add(item.id)
    privateDownloadConnections.remove(item.id)?.let { connection ->
        runCatching { connection.disconnect() }
    }
    privateDownloadJobs[item.id]?.cancel(CancellationException("Paused by user"))
}

fun BrowserController.resumeDownload(item: MilaDownload) {
    if (!privateMode && item.source == "fetch" && canResumeDownload(item)) {
        profileDownloadEngine(item.profileId)?.resume(item.id.toInt())
        DownloadExecutionCoordinator.ensureActive(activity, item.profileId, wifiOnlyDownloads)
        return
    }
    if (!privateMode || !canResumeDownload(item)) return
    if (privateDownloadFiles[item.id] == null) return
    privateDownloadUserAgents.putIfAbsent(item.id, null)
    privateDownloadRequestedMimeTypes.putIfAbsent(item.id, item.mimeType)
    queuePrivateDownload(item.id)
}

fun BrowserController.canCancelDownload(item: MilaDownload): Boolean =
    if (privateMode) {
        item.source == "private" && item.status in setOf("Downloading", "Queued", "Paused")
    } else {
        item.source == "fetch" && item.status in setOf("Downloading", "Queued", "Paused")
    }

fun BrowserController.cancelDownload(item: MilaDownload) {
    if (privateMode) {
        removeDownload(item)
    } else if (item.source == "fetch") {
        profileDownloadEngine(item.profileId)?.cancel(item.id.toInt())
    } else {
        toastText = "This older system-managed download cannot be cancelled here"
    }
}

fun BrowserController.retryDownload(item: MilaDownload) {
    if (item.status !in setOf("Failed", "Cancelled")) return
    if (privateMode) {
        val destination = privateDownloadFiles[item.id]
        if (destination != null) {
            privateDownloadRequestedMimeTypes[item.id] = item.mimeType
            queuePrivateDownload(item.id)
        } else {
            startPrivateDownload(item.url, null, item.mimeType)
        }
        return
    }
    if (profiles.none { it.id == item.profileId }) {
        toastText = "The original download profile no longer exists"
        return
    }
    if (item.source == "fetch") {
        profileDownloadEngine(item.profileId)?.retry(item.id.toInt())
        DownloadExecutionCoordinator.ensureActive(activity, item.profileId, wifiOnlyDownloads)
        return
    }
    val sourceTab = tabs.firstOrNull { it.profileId == item.profileId }
    val userAgent = sourceTab?.let { webViews[it.id]?.settings?.userAgentString }
    val cookies = sourceTab?.let { cookieManagerForTab(it.id)?.getCookie(item.url) }
    // Remove the failed row/file before queuing its replacement so retry does
    // not leave duplicate Failed and Queued records in the profile manager.
    removeDownload(item)
    enqueueProfileDownload(item.profileId, item.url, userAgent, null, item.mimeType, cookies)
}

fun BrowserController.openDownload(item: MilaDownload) {
    if (privateMode) {
        val file = privateDownloadFiles[item.id]
        if (item.status != "Complete" || file == null || !file.isFile) {
            toastText = "Private download isn't complete yet"
            return
        }
        try {
            val fileUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.private-downloads",
                file
            )
            val mimeType = privateDownloadMimeTypes[item.id]
                ?: URLConnection.guessContentTypeFromName(file.name)
                ?: "*/*"
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(fileUri, mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (_: ActivityNotFoundException) {
            toastText = "No app can open this file"
        } catch (_: Throwable) {
            toastText = "This private download couldn't be opened"
        }
        return
    }
    if (item.source == "fetch") {
        val file = item.filePath?.let(::File)
        if (item.status != "Complete" || file == null || !file.isFile) {
            toastText = "Download isn't complete yet"
            return
        }
        try {
            val contentUri = FileProvider.getUriForFile(
                activity,
                "${activity.packageName}.upload-capture",
                file
            )
            val mimeType = item.mimeType
                ?: URLConnection.guessContentTypeFromName(file.name)
                ?: "*/*"
            activity.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(contentUri, mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (_: ActivityNotFoundException) {
            toastText = "No app can open this file"
        } catch (_: Throwable) {
            toastText = "This downloaded file couldn't be opened"
        }
        return
    }
    try {
        val manager = downloadManager
        val fileUri = manager.getUriForDownloadedFile(item.id)
        if (fileUri == null) {
            refreshDownloadsFromSystem()
            toastText = "Download isn't complete yet"
            return
        }
        val mimeType = manager.getMimeTypeForDownloadedFile(item.id) ?: "*/*"
        val openIntent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(fileUri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(openIntent)
    } catch (_: ActivityNotFoundException) {
        toastText = "No app can open this file"
    } catch (_: Throwable) {
        toastText = "This downloaded file couldn't be opened"
    }
}

fun BrowserController.removeDownload(item: MilaDownload) {
    if (privateMode) {
        privateDownloadQueue.remove(item.id)
        privateDownloadPauseRequests.remove(item.id)
        privateDownloadUserAgents.remove(item.id)
        privateDownloadRequestedMimeTypes.remove(item.id)
        privateDownloadJobs.remove(item.id)?.cancel()
        privateDownloadConnections.remove(item.id)?.let {
            try { it.disconnect() } catch (_: Throwable) { }
        }
        privateDownloadFiles.remove(item.id)?.let { destination ->
            destination.delete()
            partialDownloadFile(destination).delete()
        }
        privateDownloadMimeTypes.remove(item.id)
        downloads.removeAll { it.id == item.id }
        pumpPrivateDownloadQueue()
        toastText = "Private download removed"
        return
    }
    if (item.source == "fetch") {
        profileDownloadEngine(item.profileId)?.delete(item.id.toInt())
        return
    }
    try {
        downloadManager.remove(item.id)
        downloadProfileIds.remove(item.id)
        persistDownloadProfileIds()
        refreshDownloadsFromSystem()
        toastText = "Download removed"
    } catch (_: Throwable) {
        toastText = "This download couldn't be removed"
    }
}

