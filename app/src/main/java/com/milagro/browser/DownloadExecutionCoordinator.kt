@file:Suppress("UseKtx", "ObsoleteSdkInt")
package com.milagro.browser

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.os.PersistableBundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.milagro.browser.browser.BrowserActivity
import com.milagro.browser.download.AdvancedDownloadManager
import com.milagro.browser.download.DownloadRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps regular-profile Fetch queues attached to an OS-managed execution lifetime.
 *
 * Android 14+ uses a user-initiated data-transfer JobScheduler job. Android 8-13
 * uses a dataSync foreground service. Private Mode never enters this coordinator.
 */
internal object DownloadExecutionCoordinator {
    internal const val PREFS = "mila_download_execution"
    internal const val KEY_ACTIVE_LEGACY_PROFILES = "active_legacy_profiles"
    internal const val KEY_JOB_PAUSED_PREFIX = "job_paused_"
    internal const val EXTRA_PROFILE_ID = "mila.download.profile_id"
    internal const val EXTRA_WIFI_ONLY = "mila.download.wifi_only"
    internal const val EXTRA_OPEN_DOWNLOADS = "mila.open_downloads"
    private const val JOB_ID_BASE = 41_000
    private const val NOTIFICATION_CHANNEL_ID = "mila_download_transfers"
    internal const val NOTIFICATION_CHANNEL = NOTIFICATION_CHANNEL_ID
    internal const val NOTIFICATION_ID_BASE = 52_000
    private val publishedDownloadKeys = ConcurrentHashMap.newKeySet<String>()
    private val publishScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Copy finished downloads to the public Downloads folder so Files can see them. */
    fun publishCompleted(context: Context, records: List<DownloadRecord>) {
        if (records.isEmpty()) return
        val app = context.applicationContext
        records.filter { it.status == "Complete" }.forEach { record ->
            val path = record.filePath?.takeIf { it.isNotBlank() } ?: return@forEach
            if (!publishedDownloadKeys.add(path)) return@forEach
            publishScope.launch {
                runCatching { publishOne(app, record, path) }
                    .onFailure { publishedDownloadKeys.remove(path) }
            }
        }
    }

    private fun publishOne(app: Context, record: DownloadRecord, path: String) {
        val source = File(path)
        if (!source.isFile) return
        val displayName = record.title.ifBlank { source.name.substringAfter("__", source.name) }
        val mimeType = record.mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = app.contentResolver
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val relativePath = Environment.DIRECTORY_DOWNLOADS + "/"
            val projection = arrayOf(MediaStore.Downloads._ID)
            val selection = "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?"
            resolver.query(
                collection,
                projection,
                selection,
                arrayOf(displayName, relativePath),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) return
            }
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri: Uri = resolver.insert(collection, values) ?: return
            resolver.openOutputStream(uri)?.use { out ->
                source.inputStream().use { it.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!directory.exists()) directory.mkdirs()
            val target = File(directory, displayName)
            if (!target.exists()) {
                source.inputStream().use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            MediaScannerConnection.scanFile(
                app,
                arrayOf(target.absolutePath),
                arrayOf(mimeType),
                null
            )
        }
    }

    fun ensureActive(context: Context, profileId: String, wifiOnly: Boolean) {
        if (profileId.isBlank() || profileId == "private") return
        val app = context.applicationContext
        ensureNotificationChannel(app)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val scheduled = runCatching { scheduleUserInitiatedJob(app, profileId, wifiOnly) }
                .getOrDefault(false)
            if (scheduled) return
        }
        ProfileDownloadForegroundService.startProfile(app, profileId)
    }

    fun stopProfile(context: Context, profileId: String) {
        if (profileId.isBlank() || profileId == "private") return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            scheduler?.cancel(jobId(profileId))
            // A detached job notification survives cancellation. Remove it so a
            // stopped queue cannot keep showing the old download progress.
            context.getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID_BASE + jobId(profileId))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_JOB_PAUSED_PREFIX + profileId)
            .apply()
        ProfileDownloadForegroundService.stopProfile(context, profileId)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun scheduleUserInitiatedJob(
        context: Context,
        profileId: String,
        wifiOnly: Boolean
    ): Boolean {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return false
        val info = JobInfo.Builder(
            jobId(profileId),
            ComponentName(context, ProfileDownloadUidtJobService::class.java)
        )
            .setUserInitiated(true)
            .setRequiredNetworkType(
                if (wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
            )
            .setExtras(PersistableBundle().apply {
                putString(EXTRA_PROFILE_ID, profileId)
                putBoolean(EXTRA_WIFI_ONLY, wifiOnly)
            })
            .build()
        return scheduler.schedule(info) == JobScheduler.RESULT_SUCCESS
    }

    private fun jobId(profileId: String): Int =
        JOB_ID_BASE + (profileId.hashCode() and 0x3fffffff) % 900_000

    internal fun pausedTransfers(context: Context, profileId: String): Set<Int> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_JOB_PAUSED_PREFIX + profileId, emptySet())
            .orEmpty()
            .mapNotNull { it.toIntOrNull() }
            .toSet()

    internal fun savePausedTransfers(context: Context, profileId: String, ids: Set<Int>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY_JOB_PAUSED_PREFIX + profileId, ids.map(Int::toString).toSet())
            .apply()
    }

    internal fun clearPausedTransfers(context: Context, profileId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove(KEY_JOB_PAUSED_PREFIX + profileId)
            .apply()
    }

    internal fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "Active downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows downloads that are currently running in Mila Browse."
                    setShowBadge(false)
                }
            )
        }
    }

    internal const val ACTION_PAUSE = "com.milagro.browser.download.action.PAUSE"
    internal const val ACTION_RESUME = "com.milagro.browser.download.action.RESUME"
    internal const val ACTION_CANCEL = "com.milagro.browser.download.action.CANCEL"
    internal const val EXTRA_DOWNLOAD_ID = "mila.download.id"
    internal const val ALL_TRANSFERS = -1
    private val ACTIVE_STATUSES = setOf("Queued", "Downloading")

    private fun statusLine(record: DownloadRecord): String {
        val percent = record.progressPercent
        val base = when (record.status) {
            "Downloading" -> "Downloading"
            "Queued" -> "Queued"
            "Paused" -> "Paused"
            else -> record.status
        }
        if (percent == null) return base
        val speed = record.speedBytesPerSecond.takeIf { it > 0L && record.status == "Downloading" }
            ?.let { " · " + formatNotificationBytes(it) + "/s" }
            .orEmpty()
        return "$base · $percent%$speed"
    }

    private fun formatNotificationBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val units = listOf("KB", "MB", "GB")
        var amount = bytes.toDouble()
        var index = -1
        do {
            amount /= 1024.0
            index++
        } while (amount >= 1024.0 && index < units.lastIndex)
        return String.format(Locale.ROOT, "%.1f %s", amount, units[index])
    }

    private fun actionPendingIntent(
        context: Context,
        profileId: String?,
        downloadId: Int,
        action: String
    ): PendingIntent {
        val intent = Intent(context, DownloadNotificationActionReceiver::class.java)
            .setAction(action)
            .setData(
                Uri.parse("mila-download://action/${profileId.orEmpty()}/$action/$downloadId")
            )
            .putExtra(EXTRA_PROFILE_ID, profileId.orEmpty())
            .putExtra(EXTRA_DOWNLOAD_ID, downloadId)
        val requestCode = (profileId.orEmpty().hashCode() * 31) +
            action.hashCode() + downloadId
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun notification(
        context: Context,
        profileNames: List<String>,
        records: List<DownloadRecord> = emptyList(),
        profileId: String? = null
    ): Notification {
        val openIntent = Intent(context, BrowserActivity::class.java)
            .setData(Uri.parse("mila-download://open"))
            .putExtra(EXTRA_OPEN_DOWNLOADS, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            52_101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val activeRecords = records.filter { it.status in ACTIVE_STATUSES }
        val pausedRecords = records.filter { it.status == "Paused" }
        val first = activeRecords.firstOrNull() ?: pausedRecords.firstOrNull()
        val fallbackLabel = when (profileNames.size) {
            0 -> "Browser downloads"
            1 -> "Downloads · ${profileNames.first()}"
            else -> "${profileNames.size} profile download queues"
        }
        val title = when {
            first == null -> "Mila Browse"
            records.size == 1 -> first.title.ifBlank { "Download" }
            activeRecords.isNotEmpty() ->
                "Downloading ${activeRecords.size} ${if (activeRecords.size == 1) "file" else "files"}"
            else -> "${pausedRecords.size} paused ${if (pausedRecords.size == 1) "download" else "downloads"}"
        }
        val combinedPercent = if (activeRecords.size > 1 &&
            activeRecords.all { it.totalBytes > 0L && it.progressPercent != null }
        ) {
            val total = activeRecords.sumOf { it.totalBytes }.coerceAtLeast(1L)
            val done = activeRecords.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
            ((done.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else null
        val text = when {
            first == null -> fallbackLabel
            records.size == 1 -> statusLine(first)
            combinedPercent != null ->
                first.title.ifBlank { "Download" } + " · $combinedPercent% · +${records.size - 1} more"
            else -> first.title.ifBlank { "Download" } + " · +${records.size - 1} more"
        }
        val builder = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.mila_notification_icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(activeRecords.isNotEmpty())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pendingIntent)
        if (first != null) {
            val percent = combinedPercent ?: first.progressPercent
            when {
                (first.status == "Downloading" || activeRecords.isNotEmpty()) && percent != null ->
                    builder.setProgress(100, percent, false)
                first.status == "Downloading" || activeRecords.isNotEmpty() ->
                    builder.setProgress(0, 0, true)
                percent != null -> builder.setProgress(100, percent, false)
                else -> Unit
            }
            val targetId = if (records.size == 1) first.id.toInt() else ALL_TRANSFERS
            if (activeRecords.isNotEmpty()) {
                builder.addAction(
                    android.R.drawable.ic_media_pause,
                    "Pause",
                    actionPendingIntent(context, profileId, targetId, ACTION_PAUSE)
                )
            } else {
                builder.addAction(
                    android.R.drawable.ic_media_play,
                    "Resume",
                    actionPendingIntent(context, profileId, targetId, ACTION_RESUME)
                )
            }
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                actionPendingIntent(context, profileId, targetId, ACTION_CANCEL)
            )
        }
        return builder.build()
    }
}

/** Handles Pause, Resume and Cancel from Mila's download notification. */
class DownloadNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val requestedProfileId = intent.getStringExtra(DownloadExecutionCoordinator.EXTRA_PROFILE_ID)
            ?.takeIf { it.isNotBlank() && it != "private" }
        val profileIds = if (requestedProfileId != null) {
            setOf(requestedProfileId)
        } else {
            val prefs = context.getSharedPreferences(DownloadExecutionCoordinator.PREFS, Context.MODE_PRIVATE)
            prefs.getStringSet(DownloadExecutionCoordinator.KEY_ACTIVE_LEGACY_PROFILES, emptySet())
                .orEmpty().filter { it.isNotBlank() && it != "private" }.toSet()
        }
        val downloadId = intent.getIntExtra(DownloadExecutionCoordinator.EXTRA_DOWNLOAD_ID, 0)
        val action = intent.action ?: return
        val pendingResult = goAsync()
        // A multi-profile notification can name one transfer while omitting its
        // profile, so every active queue must be offered the action.
        val targetProfileIds = if (downloadId == DownloadExecutionCoordinator.ALL_TRANSFERS ||
            requestedProfileId == null
        ) {
            profileIds
        } else {
            listOf(requestedProfileId)
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val engines = targetProfileIds.map { pid ->
                    pid to AdvancedDownloadManager.obtainForBackground(context, pid)
                }
                when (action) {
                    DownloadExecutionCoordinator.ACTION_PAUSE ->
                        engines.forEach {
                            if (downloadId == DownloadExecutionCoordinator.ALL_TRANSFERS) it.second.pauseAll()
                            else it.second.pause(downloadId)
                        }
                    DownloadExecutionCoordinator.ACTION_RESUME ->
                        engines.forEach { (pid, engine) ->
                            if (downloadId == DownloadExecutionCoordinator.ALL_TRANSFERS) engine.resumeAll()
                            else engine.resume(downloadId)
                            // Resume from a detached notification must also restart
                            // the OS-managed execution lifetime for this queue.
                            runCatching {
                                DownloadExecutionCoordinator.ensureActive(
                                    context,
                                    pid,
                                    wifiOnly = false
                                )
                            }
                        }
                    DownloadExecutionCoordinator.ACTION_CANCEL ->
                        engines.forEach {
                            if (downloadId == DownloadExecutionCoordinator.ALL_TRANSFERS) it.second.cancelAll()
                            else it.second.cancel(downloadId)
                        }
                }
            } catch (_: Throwable) {
                // The queue can disappear if the profile was deleted meanwhile.
            } finally {
                pendingResult.finish()
            }
        }
    }
}

/**
 * Android 14+ user-initiated transfer runner. Each profile receives its own job
 * so profile isolation is retained, and a system stop pauses only the transfers
 * owned by that job before a rescheduled job resumes them.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class ProfileDownloadUidtJobService : JobService() {
    private val handler = Handler(Looper.getMainLooper())
    private val runs = mutableMapOf<Int, Runnable>()
    private val engines = mutableMapOf<Int, ProfileDownloadEngine>()

    override fun onStartJob(params: JobParameters): Boolean {
        val profileId = params.extras.getString(DownloadExecutionCoordinator.EXTRA_PROFILE_ID)
            ?.takeIf { it.isNotBlank() } ?: return false
        DownloadExecutionCoordinator.ensureNotificationChannel(this)
        val notification = DownloadExecutionCoordinator.notification(this, emptyList())
        setNotification(
            params,
            DownloadExecutionCoordinator.NOTIFICATION_ID_BASE + params.jobId,
            notification,
            JobService.JOB_END_NOTIFICATION_POLICY_DETACH
        )

        val engine = ProfileDownloadEngine.obtainForBackground(this, profileId)
        engines[params.jobId] = engine
        val pausedByPreviousSystemStop =
            DownloadExecutionCoordinator.pausedTransfers(this, profileId)
        if (pausedByPreviousSystemStop.isNotEmpty()) {
            engine.resumeRunnerPausedTransfers(pausedByPreviousSystemStop)
            DownloadExecutionCoordinator.clearPausedTransfers(this, profileId)
        }

        lateinit var poll: Runnable
        poll = Runnable {
            if (engines[params.jobId] !== engine) return@Runnable
            engine.pendingTransferRecords { records ->
                if (engines[params.jobId] !== engine) return@pendingTransferRecords
                DownloadExecutionCoordinator.publishCompleted(this, records)
                if (records.isEmpty()) {
                    DownloadExecutionCoordinator.clearPausedTransfers(this, profileId)
                    runs.remove(params.jobId)
                    engines.remove(params.jobId)
                    // The job ended while its notification was detached. Clear it
                    // when no active or paused transfer remains.
                    getSystemService(NotificationManager::class.java)
                        ?.cancel(DownloadExecutionCoordinator.NOTIFICATION_ID_BASE + params.jobId)
                    jobFinished(params, false)
                } else {
                    setNotification(
                        params,
                        DownloadExecutionCoordinator.NOTIFICATION_ID_BASE + params.jobId,
                        DownloadExecutionCoordinator.notification(
                            this,
                            listOf(profileId),
                            records,
                            profileId
                        ),
                        JobService.JOB_END_NOTIFICATION_POLICY_DETACH
                    )
                    val hasActive = records.any {
                        it.status == "Queued" || it.status == "Downloading"
                    }
                    if (hasActive) {
                        handler.postDelayed(poll, POLL_INTERVAL_MS)
                    } else {
                        // Paused transfers do not need an OS execution runner.
                        // Keep the notification (with its Resume action) detached
                        // and let a later Resume schedule the job again.
                        DownloadExecutionCoordinator.clearPausedTransfers(this, profileId)
                        runs.remove(params.jobId)
                        engines.remove(params.jobId)
                        jobFinished(params, false)
                    }
                }
            }
        }
        runs[params.jobId] = poll
        handler.post(poll)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runs.remove(params.jobId)?.let(handler::removeCallbacks)
        val profileId = params.extras.getString(DownloadExecutionCoordinator.EXTRA_PROFILE_ID)
        val engine = engines.remove(params.jobId)
        if (profileId != null && engine != null) {
            val pausedIds = engine.pauseKnownActiveTransfers()
            DownloadExecutionCoordinator.savePausedTransfers(this, profileId, pausedIds)
        }
        // Android's Task Manager stop is an explicit user decision. Never ask
        // JobScheduler to reschedule a UIDT job the user stopped; keep its
        // transfers visibly paused until they choose Resume in Downloads.
        val stoppedByUser = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !shouldRescheduleUserInitiatedDownloadJob(
                params.stopReason,
                JobParameters.STOP_REASON_USER
            )
        return !stoppedByUser
    }

    override fun onDestroy() {
        runs.values.forEach(handler::removeCallbacks)
        runs.clear()
        engines.clear()
        super.onDestroy()
    }

    private companion object {
        const val POLL_INTERVAL_MS = 1_200L
    }
}

/**
 * Android 8-13 fallback. A started foreground service gives the Fetch worker
 * thread a supported execution lifetime while regular downloads are active.
 * Active profile IDs are persisted so START_STICKY can reconstruct queues if
 * Android recreates this service after process pressure.
 */
class ProfileDownloadForegroundService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val engines = mutableMapOf<String, ProfileDownloadEngine>()
    private val pollers = mutableMapOf<String, Runnable>()
    private val profileRecords = mutableMapOf<String, List<DownloadRecord>>()
    private var latestStartId = 0

    override fun onCreate() {
        super.onCreate()
        DownloadExecutionCoordinator.ensureNotificationChannel(this)
        startForegroundCompat()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val requestedProfile = intent?.getStringExtra(EXTRA_PROFILE_ID)
        val storedProfiles = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getStringSet(KEY_ACTIVE_LEGACY_PROFILES, emptySet())
            .orEmpty()
        val activeProfiles = storedProfiles.toMutableSet()
        if (!requestedProfile.isNullOrBlank()) activeProfiles.add(requestedProfile)
        if (intent?.action == ACTION_REMOVE_PROFILE && !requestedProfile.isNullOrBlank()) {
            activeProfiles.remove(requestedProfile)
            // Stop watching the removed profile before the next notification
            // refresh; otherwise its live poller resurrects its records.
            pollers.remove(requestedProfile)?.let(handler::removeCallbacks)
            engines.remove(requestedProfile)
            profileRecords.remove(requestedProfile)
        }
        persistActiveProfiles(activeProfiles)
        activeProfiles.forEach(::watchProfile)
        refreshForegroundNotification(activeProfiles)
        if (activeProfiles.isEmpty()) stopIfIdle(startId)
        return START_STICKY
    }

    private fun watchProfile(profileId: String) {
        if (engines.containsKey(profileId)) return
        val engine = ProfileDownloadEngine.obtainForBackground(this, profileId)
        engines[profileId] = engine
        lateinit var poll: Runnable
        poll = Runnable {
            if (engines[profileId] !== engine) return@Runnable
            engine.pendingTransferRecords { records ->
                if (engines[profileId] !== engine) return@pendingTransferRecords
                DownloadExecutionCoordinator.publishCompleted(this, records)
                if (records.isEmpty()) {
                    removeProfile(profileId)
                } else {
                    profileRecords[profileId] = records
                    val watched = currentProfiles()
                    refreshForegroundNotification(watched)
                    if (shouldDetachForegroundForPausedOnly(watched)) {
                        detachForegroundForPausedOnly()
                    } else {
                        handler.postDelayed(poll, POLL_INTERVAL_MS)
                    }
                }
            }
        }
        pollers[profileId] = poll
        handler.post(poll)
    }

    private fun removeProfile(profileId: String) {
        pollers.remove(profileId)?.let(handler::removeCallbacks)
        engines.remove(profileId)
        profileRecords.remove(profileId)
        val remaining = currentProfiles() - profileId
        persistActiveProfiles(remaining)
        refreshForegroundNotification(remaining)
        if (remaining.isEmpty()) stopIfIdle(latestStartId)
    }

    private fun currentProfiles(): Set<String> =
        engines.keys.toSet()

    private fun persistActiveProfiles(profiles: Set<String>) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putStringSet(KEY_ACTIVE_LEGACY_PROFILES, profiles)
            .apply()
    }

    private fun refreshForegroundNotification(profileIds: Set<String>) {
        val records = profileIds.flatMap { id -> profileRecords[id].orEmpty() }
        val names = profileIds.toList()
        val singleProfileId = if (profileIds.size == 1) {
            profileIds.firstOrNull()
        } else if (records.size == 1) {
            // A multi-profile queue with one remaining transfer must still name
            // its owning profile so notification actions target that queue only.
            profileIds.firstOrNull { profileRecords[it]?.size == 1 }
        } else {
            null
        }
        val notification = DownloadExecutionCoordinator.notification(this, names, records, singleProfileId)
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(LEGACY_NOTIFICATION_ID, notification)
    }

    /** True when every watched profile answered and none has queued or active work. */
    private fun shouldDetachForegroundForPausedOnly(profileIds: Set<String>): Boolean =
        profileIds.isNotEmpty() &&
            profileIds.all { profileRecords.containsKey(it) } &&
            profileIds.none { id ->
                profileRecords[id].orEmpty().any {
                    it.status == "Queued" || it.status == "Downloading"
                }
            }

    /** Paused transfers keep their notification but release the dataSync service. */
    private fun detachForegroundForPausedOnly() {
        pollers.values.forEach(handler::removeCallbacks)
        pollers.clear()
        runCatching { stopForeground(STOP_FOREGROUND_DETACH) }
        stopSelf()
    }

    private fun startForegroundCompat() {
        val notification = DownloadExecutionCoordinator.notification(this, emptyList())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                LEGACY_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(LEGACY_NOTIFICATION_ID, notification)
        }
    }

    private fun stopIfIdle(startId: Int) {
        if (engines.isNotEmpty()) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelfResult(startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep active network transfers alive when the browser task is swiped away.
        super.onTaskRemoved(rootIntent)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15 applies a six-hour/24-hour quota to dataSync services.
        // Stop promptly; the persistent Fetch queue can be resumed from Downloads.
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        pollers.values.forEach(handler::removeCallbacks)
        pollers.clear()
        engines.clear()
        profileRecords.clear()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val PREFS = "mila_download_execution"
        private const val KEY_ACTIVE_LEGACY_PROFILES = "active_legacy_profiles"
        private const val EXTRA_PROFILE_ID = "mila.download.profile_id"
        private const val ACTION_REMOVE_PROFILE = "com.milagro.browser.REMOVE_DOWNLOAD_PROFILE"
        private const val LEGACY_NOTIFICATION_ID = 52_099
        private const val POLL_INTERVAL_MS = 1_200L

        fun startProfile(context: Context, profileId: String) {
            if (profileId.isBlank() || profileId == "private") return
            val intent = Intent(context, ProfileDownloadForegroundService::class.java)
                .putExtra(EXTRA_PROFILE_ID, profileId)
            context.startForegroundService(intent)
        }

        fun stopProfile(context: Context, profileId: String) {
            // Skip starting the service when this profile never owned an active
            // download, so no empty notification flashes on screen.
            val wasActive = context.getSharedPreferences(PREFS, MODE_PRIVATE)
                .getStringSet(KEY_ACTIVE_LEGACY_PROFILES, emptySet())
                .orEmpty().contains(profileId)
            if (!wasActive) return
            // Also stop the dataSync fallback if API 34+ rejected UIDT scheduling.
            val intent = Intent(context, ProfileDownloadForegroundService::class.java)
                .setAction(ACTION_REMOVE_PROFILE)
                .putExtra(EXTRA_PROFILE_ID, profileId)
            runCatching { context.startService(intent) }
        }
    }
}
