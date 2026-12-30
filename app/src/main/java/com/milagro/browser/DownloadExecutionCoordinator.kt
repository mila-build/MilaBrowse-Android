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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.PersistableBundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.milagro.browser.browser.BrowserActivity
import java.util.concurrent.ConcurrentHashMap

/**
 * Keeps regular-profile Fetch queues attached to an OS-managed execution lifetime.
 *
 * Android 14+ uses a user-initiated data-transfer JobScheduler job. Android 8-13
 * uses a dataSync foreground service. Private Mode never enters this coordinator.
 */
internal object DownloadExecutionCoordinator {
    private const val PREFS = "mila_download_execution"
    internal const val KEY_ACTIVE_LEGACY_PROFILES = "active_legacy_profiles"
    internal const val KEY_JOB_PAUSED_PREFIX = "job_paused_"
    internal const val EXTRA_PROFILE_ID = "mila.download.profile_id"
    internal const val EXTRA_WIFI_ONLY = "mila.download.wifi_only"
    private const val JOB_ID_BASE = 41_000
    private const val NOTIFICATION_CHANNEL_ID = "mila_download_transfers"
    internal const val NOTIFICATION_CHANNEL = NOTIFICATION_CHANNEL_ID
    internal const val NOTIFICATION_ID_BASE = 52_000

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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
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

    internal fun notification(context: Context, profileNames: List<String>): Notification {
        val openIntent = Intent(context, BrowserActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            52_101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = when (profileNames.size) {
            0 -> "Browser downloads"
            1 -> "Downloads · ${profileNames.first()}"
            else -> "${profileNames.size} profile download queues"
        }
        val builder = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Mila Browse")
            .setContentText(label)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
        return builder.build()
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
        val notification = DownloadExecutionCoordinator.notification(this, listOf(profileId))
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
            engine.activeTransferIds { activeIds ->
                if (engines[params.jobId] !== engine) return@activeTransferIds
                if (activeIds.isEmpty()) {
                    DownloadExecutionCoordinator.clearPausedTransfers(this, profileId)
                    runs.remove(params.jobId)
                    engines.remove(params.jobId)
                    jobFinished(params, false)
                } else {
                    handler.postDelayed(poll, POLL_INTERVAL_MS)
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
            engine.activeTransferIds { activeIds ->
                if (engines[profileId] !== engine) return@activeTransferIds
                if (activeIds.isEmpty()) {
                    removeProfile(profileId)
                } else {
                    refreshForegroundNotification(currentProfiles())
                    handler.postDelayed(poll, POLL_INTERVAL_MS)
                }
            }
        }
        pollers[profileId] = poll
        handler.post(poll)
    }

    private fun removeProfile(profileId: String) {
        pollers.remove(profileId)?.let(handler::removeCallbacks)
        engines.remove(profileId)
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
        val names = profileIds.mapNotNull { id ->
            val name = engines[id]?.profileId?.takeIf { it.isNotBlank() }
            name ?: id.takeIf { it.isNotBlank() }
        }
        val notification = DownloadExecutionCoordinator.notification(this, names)
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(LEGACY_NOTIFICATION_ID, notification)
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopProfile(context: Context, profileId: String) {
            // Also stop the dataSync fallback if API 34+ rejected UIDT scheduling.
            val intent = Intent(context, ProfileDownloadForegroundService::class.java)
                .setAction(ACTION_REMOVE_PROFILE)
                .putExtra(EXTRA_PROFILE_ID, profileId)
            runCatching { context.startService(intent) }
        }
    }
}
