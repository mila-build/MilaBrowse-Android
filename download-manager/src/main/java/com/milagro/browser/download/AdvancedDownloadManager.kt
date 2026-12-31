package com.milagro.browser.download

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.tonyodev.fetch2.AbstractFetchListener
import com.tonyodev.fetch2.DefaultFetchNotificationManager
import com.tonyodev.fetch2.HttpUrlConnectionDownloader
import com.tonyodev.fetch2.Download
import com.tonyodev.fetch2.Fetch
import com.tonyodev.fetch2.FetchConfiguration
import com.tonyodev.fetch2.NetworkType
import com.tonyodev.fetch2.Priority
import com.tonyodev.fetch2core.Extras
import com.tonyodev.fetch2core.Downloader
import com.tonyodev.fetch2.Request
import com.tonyodev.fetch2.Status
import java.io.File
import java.net.URLConnection

const val MILA_DOWNLOAD_MAX_PARALLEL_PARTS = 16
const val MILA_DOWNLOAD_TARGET_PART_BYTES = 64L * 1024L

/** Keep each slice around 64 KiB where possible, capped at 16 parallel parts. */
fun milaDownloadParallelPartCount(contentLength: Long): Int {
    val safeLength = contentLength.coerceAtLeast(1L)
    val recommendedParts = 1L + (safeLength - 1L) / MILA_DOWNLOAD_TARGET_PART_BYTES
    return recommendedParts.coerceAtMost(MILA_DOWNLOAD_MAX_PARALLEL_PARTS.toLong()).toInt()
}

/**
 * Fetch's built-in parallel HTTP downloader with an explicit 16-part ceiling.
 * Fetch still falls back to one sequential slice when a server refuses byte
 * ranges, so this does not force segmented downloads onto incompatible URLs.
 */
internal class MilaParallelHttpDownloader :
    HttpUrlConnectionDownloader(Downloader.FileDownloaderType.PARALLEL) {
    override fun getFileSlicingCount(
        request: Downloader.ServerRequest,
        contentLength: Long
    ): Int? = milaDownloadParallelPartCount(contentLength)
}

/**
 * Persistent, profile-isolated transfer queue.
 *
 * Each browser profile receives a different Fetch namespace/database. Private Mode
 * deliberately does not construct this class; private transfers remain ephemeral.
 */
class AdvancedDownloadManager(
    context: Context,
    val profileId: String,
    private val concurrentLimit: Int = DEFAULT_DOWNLOAD_CONCURRENCY,
    onDownloadsChanged: (String, List<DownloadRecord>) -> Unit,
    onError: (String) -> Unit
) {
    private var downloadsCallback: ((String, List<DownloadRecord>) -> Unit)? = onDownloadsChanged
    private var errorCallback: ((String) -> Unit)? = onError
    private val mainHandler = Handler(Looper.getMainLooper())
    private val appContext = context.applicationContext
    private val namespace = "mila-profile-" +
        profileId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)
    private val notificationManager = object : DefaultFetchNotificationManager(appContext) {
        override fun getFetchInstanceForNamespace(namespace: String): Fetch =
            resolveFetch(namespace)
                ?: throw IllegalStateException("No active Mila download queue for this profile")

        // Mila posts one clear transfer notification from its execution
        // coordinator. Fetch must not post a second one with the stored
        // UUID-prefixed file name.
        override fun postDownloadUpdate(download: Download): Boolean = true
        override fun notify(groupId: Int) = Unit
        override fun cancelNotification(id: Int) = Unit
        override fun cancelOngoingNotifications() = Unit
        override fun registerBroadcastReceiver() = Unit
        override fun unregisterBroadcastReceiver() = Unit
    }
    private lateinit var fetch: Fetch
        private set

    private fun fetchIfReady(): Fetch? =
        if (::fetch.isInitialized) fetch else null
    private var detached = false
    private var refreshPosted = false
    private val refreshRunnable = Runnable {
        refreshPosted = false
        refresh()
    }

    private val listener = object : AbstractFetchListener() {
        override fun onAdded(download: Download) = scheduleRefresh()
        override fun onQueued(download: Download, waitingOnNetwork: Boolean) = scheduleRefresh()
        override fun onWaitingNetwork(download: Download) = scheduleRefresh()
        override fun onStarted(download: Download, downloadBlocks: List<com.tonyodev.fetch2core.DownloadBlock>, totalBlocks: Int) =
            scheduleRefresh()
        override fun onProgress(download: Download, etaInMilliSeconds: Long, downloadedBytesPerSecond: Long) =
            scheduleRefresh()
        override fun onPaused(download: Download) = scheduleRefresh()
        override fun onResumed(download: Download) = scheduleRefresh()
        override fun onCancelled(download: Download) = scheduleRefresh()
        override fun onCompleted(download: Download) = scheduleRefresh()
        override fun onError(download: Download, error: com.tonyodev.fetch2.Error, throwable: Throwable?) =
            scheduleRefresh()
    }

    init {
        // Register this namespace before Fetch can post a notification. The
        // notification action callback may resolve the manager while Fetch is
        // initializing, and must find this exact profile's queue instance.
        synchronized(sharedInstances) {
            sharedInstances[namespace] = this
        }
        try {
            fetch = Fetch.getInstance(
                FetchConfiguration.Builder(appContext)
                    .setNamespace(namespace)
                    .setDownloadConcurrentLimit(concurrentLimit.coerceIn(1, 8))
                    .setHttpDownloader(MilaParallelHttpDownloader())
                    .setNotificationManager(notificationManager)
                    .enableLogging(false)
                    .build()
            )
            fetch.addListener(listener, true)
            refresh()
        } catch (error: Throwable) {
            synchronized(sharedInstances) {
                if (sharedInstances[namespace] === this) {
                    sharedInstances.remove(namespace)
                }
            }
            throw error
        }
    }

    fun enqueue(
        url: String,
        destination: File,
        userAgent: String?,
        cookies: String?,
        mimeType: String?,
        wifiOnly: Boolean
    ) {
        val request = Request(url, destination.absolutePath).apply {
            autoRetryMaxAttempts = 2
            networkType = if (wifiOnly) NetworkType.WIFI_ONLY else NetworkType.ALL
            if (!userAgent.isNullOrBlank()) addHeader("User-Agent", userAgent)
            if (!cookies.isNullOrBlank()) addHeader("Cookie", cookies)
            extras = Extras(buildMap {
                put("mila.displayName", destination.name.substringAfter("__", destination.name))
                mimeType?.takeIf { it.isNotBlank() }?.let { put("mila.mimeType", it) }
            })
        }
        fetch.enqueue(
            request,
            { scheduleRefresh() },
            { error ->
                mainHandler.post { if (!detached) errorCallback?.invoke(error.toString()) }
            }
        )
    }

    fun pause(id: Int) {
        fetch.pause(id)
        scheduleRefresh()
    }

    fun resume(id: Int) {
        fetch.resume(id)
        scheduleRefresh()
    }

    fun retry(id: Int) {
        fetch.retry(id)
        scheduleRefresh()
    }

    fun cancel(id: Int) {
        fetch.cancel(id)
        scheduleRefresh()
    }

    /** Remove the queue entry and its partial/completed file. */
    fun delete(id: Int) {
        fetch.delete(id)
        scheduleRefresh()
    }

    fun setConcurrentLimit(limit: Int) {
        fetch.setDownloadConcurrentLimit(limit.coerceIn(1, 8))
    }

    fun setPriority(id: Int, priority: Priority) {
        fetch.getDownload(id) { download ->
            val request = download?.request ?: return@getDownload
            request.priority = priority
            fetch.updateRequest(id, request, func = { _ -> scheduleRefresh() })
        }
    }

    private var lastKnownActiveIds: Set<Int> = emptySet()

    /** Active and paused transfers for one profile, shown in the transfer notification. */
    fun pendingTransferRecords(callback: (List<DownloadRecord>) -> Unit) {
        fetch.getDownloads { items ->
            val activeIds = items
                .filter { it.status == Status.ADDED || it.status == Status.QUEUED || it.status == Status.DOWNLOADING }
                .map { it.id }
                .toSet()
            lastKnownActiveIds = activeIds
            val mapped = items
                .filter {
                    it.status == Status.ADDED || it.status == Status.QUEUED ||
                        it.status == Status.DOWNLOADING || it.status == Status.PAUSED
                }
                .sortedWith(
                    compareBy<Download>(
                        { it.status != Status.DOWNLOADING },
                        { it.status == Status.PAUSED },
                        { -it.created }
                    )
                )
                .map { it.toMilaDownload(profileId) }
            mainHandler.post { callback(mapped) }
        }
    }

    fun pauseAll() {
        fetch.getDownloads { items ->
            items.filter {
                it.status == Status.ADDED || it.status == Status.QUEUED || it.status == Status.DOWNLOADING
            }.forEach { fetch.pause(it.id) }
            scheduleRefresh()
        }
    }

    fun resumeAll() {
        fetch.getDownloads { items ->
            items.filter { it.status == Status.PAUSED }.forEach { fetch.resume(it.id) }
            scheduleRefresh()
        }
    }

    fun cancelAll() {
        fetch.getDownloads { items ->
            items.filter {
                it.status == Status.ADDED || it.status == Status.QUEUED ||
                    it.status == Status.DOWNLOADING || it.status == Status.PAUSED
            }.forEach { fetch.cancel(it.id) }
            scheduleRefresh()
        }
    }

    fun activeTransferIds(callback: (Set<Int>) -> Unit) {
        fetch.getDownloads { items ->
            val activeIds = items
                .filter { it.status == Status.ADDED || it.status == Status.QUEUED || it.status == Status.DOWNLOADING }
                .map { it.id }
                .toSet()
            lastKnownActiveIds = activeIds
            mainHandler.post { callback(activeIds) }
        }
    }

    /** Pause only transfers known to be active when Android stops the runner. */
    fun pauseKnownActiveTransfers(): Set<Int> {
        val ids = lastKnownActiveIds
        ids.forEach(fetch::pause)
        return ids
    }

    /** Resume only the ids saved by the runner as paused due to an OS stop. */
    fun resumeRunnerPausedTransfers(ids: Set<Int>) {
        ids.forEach(fetch::resume)
    }

    fun refresh() {
        if (detached) return
        fetch.getDownloads { items ->
            lastKnownActiveIds = items
                .filter { it.status == Status.ADDED || it.status == Status.QUEUED || it.status == Status.DOWNLOADING }
                .map { it.id }
                .toSet()
            val mapped = items
                .sortedByDescending { it.created }
                .map { it.toMilaDownload(profileId) }
            mainHandler.post {
                if (!detached) downloadsCallback?.invoke(profileId, mapped)
            }
        }
    }

    private fun scheduleRefresh() {
        if (detached) return
        mainHandler.removeCallbacks(refreshRunnable)
        refreshPosted = true
        mainHandler.postDelayed(refreshRunnable, 180L)
    }

    /** Detach the Activity/Compose callback while the process-level queue keeps running. */
    fun detach() {
        downloadsCallback = null
        errorCallback = null
    }

    fun attach(
        onDownloadsChanged: (String, List<DownloadRecord>) -> Unit,
        onError: (String) -> Unit
    ) {
        if (detached) return
        downloadsCallback = onDownloadsChanged
        errorCallback = onError
        refresh()
    }

    /** Delete all downloads owned by a profile and release this namespace. */
    fun clearAndClose() {
        if (detached) return
        detached = true
        mainHandler.removeCallbacks(refreshRunnable)
        downloadsCallback = null
        errorCallback = null
        runCatching { fetch.removeListener(listener) }
        synchronized(sharedInstances) { sharedInstances.remove(namespace) }
        runCatching {
            fetch.deleteAll(
                { fetch.close() },
                { fetch.close() }
            )
        }.onFailure { runCatching { fetch.close() } }
    }

    private fun Download.toMilaDownload(ownerProfileId: String): DownloadRecord {
        val parsedPath = runCatching {
            val parsed = Uri.parse(file)
            parsed.path?.takeIf { parsed.scheme == "file" } ?: file
        }.getOrDefault(file)
        val localFile = File(parsedPath)
        val statusText = when (status) {
            Status.ADDED, Status.QUEUED -> "Queued"
            Status.DOWNLOADING -> "Downloading"
            Status.PAUSED -> "Paused"
            Status.COMPLETED -> "Complete"
            Status.CANCELLED -> "Cancelled"
            Status.FAILED -> "Failed"
            Status.REMOVED, Status.DELETED -> "Removed"
            else -> "Queued"
        }
        return DownloadRecord(
            id = id.toLong(),
            title = downloadDisplayName(
                storedFileName = localFile.name,
                suppliedDisplayName = extras.map["mila.displayName"]
            ).ifBlank { Uri.parse(url).lastPathSegment ?: "Download" },
            url = url,
            status = statusText,
            profileId = ownerProfileId,
            downloadedBytes = downloaded,
            totalBytes = total,
            mimeType = extras.map["mila.mimeType"] ?: URLConnection.guessContentTypeFromName(localFile.name),
            source = "fetch",
            filePath = parsedPath,
            speedBytesPerSecond = downloadedBytesPerSecond,
            etaMillis = etaInMilliSeconds,
            errorMessage = error.takeIf { status == Status.FAILED }?.toString()
        )
    }

    companion object {
        const val DEFAULT_DOWNLOAD_CONCURRENCY = 5
        private val sharedInstances = mutableMapOf<String, AdvancedDownloadManager>()

        private fun namespaceFor(profileId: String): String =
            "mila-profile-" + profileId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)

        @Synchronized
        private fun resolveFetch(namespace: String): Fetch? =
            sharedInstances[namespace]?.fetchIfReady()

        /** Obtain a persistent queue without replacing any foreground UI observer. */
        @Synchronized
        fun obtainForBackground(
            context: Context,
            profileId: String,
            concurrentLimit: Int = DEFAULT_DOWNLOAD_CONCURRENCY
        ): AdvancedDownloadManager {
            val key = namespaceFor(profileId)
            sharedInstances[key]?.let { if (!it.detached) return it }
            return AdvancedDownloadManager(
                context = context,
                profileId = profileId,
                concurrentLimit = concurrentLimit,
                onDownloadsChanged = { _, _ -> },
                onError = { }
            )
        }

        @Synchronized
        fun obtain(
            context: Context,
            profileId: String,
            concurrentLimit: Int = DEFAULT_DOWNLOAD_CONCURRENCY,
            onDownloadsChanged: (String, List<DownloadRecord>) -> Unit,
            onError: (String) -> Unit
        ): AdvancedDownloadManager {
            val key = namespaceFor(profileId)
            val existing = sharedInstances[key]
            if (existing != null && !existing.detached) {
                existing.attach(onDownloadsChanged, onError)
                return existing
            }
            return AdvancedDownloadManager(
                context = context,
                profileId = profileId,
                concurrentLimit = concurrentLimit,
                onDownloadsChanged = onDownloadsChanged,
                onError = onError
            )
        }
    }
}
