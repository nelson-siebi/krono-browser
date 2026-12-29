package com.krono.browser.core.runtime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * ForegroundService that elevates Krono's process priority while:
 * 1. One or more tabs are pinned in Long-Task Mode, AND/OR
 * 2. One or more IDM / IzyDownloader / Update downloads are actively running.
 *
 * Publishes real-time download progress (native progress bar, speed, and ETA)
 * directly in the Android notification bar so downloads continue reliably
 * even when the user switches apps or turns off the screen.
 */
class KronoForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var startedAtElapsedMs: Long = 0L
    private var initialBatteryPercent: Int? = null
    private var wakeLockRequested: Boolean = false
    private var pinnedTaskCount: Int = 0

    // Live download telemetry for the notification bar
    private var activeDownloadCount: Int = 0
    private var downloadFileName: String = ""
    private var downloadProgressPct: Int = 0
    private var downloadDownloadedBytes: Long = 0L
    private var downloadTotalBytes: Long = 0L
    private var downloadSpeedBps: Long = 0L
    private var downloadEtaSeconds: Long = -1L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                pinnedTaskCount = 0
                if (activeDownloadCount <= 0) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                refreshMetricsAndNotification()
                return START_STICKY
            }
            ACTION_SET_WAKELOCK -> {
                wakeLockRequested = intent.getBooleanExtra(EXTRA_WAKELOCK, false)
                applyWakeLockState()
                refreshMetricsAndNotification()
                return START_STICKY
            }
            ACTION_UPDATE_TASKS -> {
                pinnedTaskCount = intent.getIntExtra(EXTRA_TASK_COUNT, pinnedTaskCount).coerceAtLeast(0)
                if (pinnedTaskCount <= 0 && activeDownloadCount <= 0) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                refreshMetricsAndNotification()
                return START_STICKY
            }
            ACTION_SYNC_DOWNLOADS -> {
                activeDownloadCount = intent.getIntExtra(EXTRA_DL_COUNT, 0).coerceAtLeast(0)
                downloadFileName = intent.getStringExtra(EXTRA_DL_NAME) ?: ""
                downloadProgressPct = intent.getIntExtra(EXTRA_DL_PCT, 0).coerceIn(0, 100)
                downloadDownloadedBytes = intent.getLongExtra(EXTRA_DL_DONE_BYTES, 0L)
                downloadTotalBytes = intent.getLongExtra(EXTRA_DL_TOTAL_BYTES, 0L)
                downloadSpeedBps = intent.getLongExtra(EXTRA_DL_SPEED_BPS, 0L)
                downloadEtaSeconds = intent.getLongExtra(EXTRA_DL_ETA_SEC, -1L)

                if (activeDownloadCount <= 0 && pinnedTaskCount <= 0) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureStartedForeground()
                refreshMetricsAndNotification()
                return START_STICKY
            }
            ACTION_START, null -> {
                wakeLockRequested = intent?.getBooleanExtra(EXTRA_WAKELOCK, wakeLockRequested)
                    ?: wakeLockRequested
                pinnedTaskCount = intent?.getIntExtra(EXTRA_TASK_COUNT, 1)?.coerceAtLeast(0) ?: 1
                ensureStartedForeground()
                applyWakeLockState()
                refreshMetricsAndNotification()
            }
        }
        return START_STICKY
    }

    private fun ensureStartedForeground() {
        if (startedAtElapsedMs == 0L) {
            startedAtElapsedMs = SystemClock.elapsedRealtime()
        }
        val initialMetrics = RuntimeTelemetry.sampleSystemMetrics(
            context = this,
            isServiceRunning = true,
            isWakeLockHeld = wakeLock?.isHeld == true,
            pinnedTaskCount = pinnedTaskCount,
            uptimeSeconds = currentUptimeSeconds(),
            initialBatteryPercent = initialBatteryPercent,
        )
        if (initialBatteryPercent == null && initialMetrics.batteryPercent >= 0) {
            initialBatteryPercent = initialMetrics.batteryPercent
        }
        startForegroundCompat(buildPrimaryNotification(initialMetrics))
        startMonitoringLoop()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        releaseWakeLock()
        RuntimeTelemetry.sampleSystemMetrics(
            context = this,
            isServiceRunning = false,
            isWakeLockHeld = false,
            pinnedTaskCount = 0,
            uptimeSeconds = 0L,
            initialBatteryPercent = null,
        )
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                delay(5_000L)
                refreshMetricsAndNotification()
            }
        }
    }

    private fun refreshMetricsAndNotification() {
        val metrics = RuntimeTelemetry.sampleSystemMetrics(
            context = this,
            isServiceRunning = true,
            isWakeLockHeld = wakeLock?.isHeld == true,
            pinnedTaskCount = pinnedTaskCount,
            uptimeSeconds = currentUptimeSeconds(),
            initialBatteryPercent = initialBatteryPercent,
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildPrimaryNotification(metrics))
    }

    private fun currentUptimeSeconds(): Long {
        return if (startedAtElapsedMs == 0L) 0L
        else (SystemClock.elapsedRealtime() - startedAtElapsedMs) / 1000L
    }

    private fun applyWakeLockState() {
        if (wakeLockRequested) {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "KronoBrowser::SessionKeepAlive",
                ).apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld != true) {
                wakeLock?.acquire(4L * 60L * 60L * 1000L)
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Throwable) {
            // Ignore release races
        }
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val longTaskChannel = NotificationChannel(
            CHANNEL_ID,
            "Krono • Tâches longues & Téléchargements",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Maintient les tâches longues et téléchargements actifs en arrière-plan"
            setShowBadge(false)
        }
        val doneChannel = NotificationChannel(
            CHANNEL_DONE_ID,
            "Krono • Téléchargements terminés",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifications de fin de téléchargement Krono"
        }
        nm.createNotificationChannel(longTaskChannel)
        nm.createNotificationChannel(doneChannel)
    }

    private fun buildPrimaryNotification(metrics: RuntimeMetrics): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                1002,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        // Priority display: live download progress bar + speed + ETA when downloading!
        if (activeDownloadCount > 0) {
            val title = if (activeDownloadCount == 1) {
                "Téléchargement ($downloadProgressPct%) • $downloadFileName"
            } else {
                "$activeDownloadCount téléchargements ($downloadProgressPct%) • $downloadFileName"
            }

            val sizePart = if (downloadTotalBytes > 0L) {
                "${formatBytes(downloadDownloadedBytes)} / ${formatBytes(downloadTotalBytes)}"
            } else {
                formatBytes(downloadDownloadedBytes)
            }
            val speedPart = if (downloadSpeedBps > 0L) "${formatBytes(downloadSpeedBps)}/s" else "Connexion…"
            val etaPart = formatEta(downloadEtaSeconds)
            val extraTasks = if (pinnedTaskCount > 0) " • $pinnedTaskCount tâche(s) ⚡" else ""
            val fileTypeLabel = detectFileCategoryLabel(downloadFileName)
            val contentText = "$fileTypeLabel • $sizePart • $speedPart • $etaPart$extraTasks"

            return NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setLargeIcon(buildFileTypeBadgeBitmap(this, downloadFileName))
                .setContentTitle(title)
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setProgress(100, downloadProgressPct, downloadTotalBytes <= 0L)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(contentPendingIntent)
                .build()
        }

        // Standard Long-Task mode notification
        val stopIntent = Intent(this, KronoForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1001,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val mins = metrics.uptimeSeconds / 60
        val secs = metrics.uptimeSeconds % 60
        val uptimeText = "%02d:%02d".format(mins, secs)
        val taskLabel = if (metrics.pinnedTaskCount > 1) {
            "${metrics.pinnedTaskCount} tâches longues"
        } else {
            "1 tâche longue"
        }
        val wakeText = if (metrics.isWakeLockHeld) "CPU Lock ON" else "CPU Lock OFF"
        val batText = if (metrics.batteryPercent >= 0) {
            "${metrics.batteryPercent}% (-${metrics.batteryDrainPercent}%)"
        } else {
            "N/A"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Krono • $taskLabel • $uptimeText")
            .setContentText("RAM ${metrics.totalPssMb} Mo • Bat $batText • $wakeText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Tout libérer",
                stopPendingIntent,
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "krono_long_task_channel"
        private const val CHANNEL_DONE_ID = "krono_download_done_channel"
        private const val NOTIFICATION_ID = 4201
        private const val DONE_NOTIFICATION_BASE_ID = 4300

        const val ACTION_START = "com.krono.browser.action.START"
        const val ACTION_STOP = "com.krono.browser.action.STOP"
        const val ACTION_SET_WAKELOCK = "com.krono.browser.action.SET_WAKELOCK"
        const val ACTION_UPDATE_TASKS = "com.krono.browser.action.UPDATE_TASKS"
        const val ACTION_SYNC_DOWNLOADS = "com.krono.browser.action.SYNC_DOWNLOADS"

        const val EXTRA_WAKELOCK = "extra_wakelock"
        const val EXTRA_TASK_COUNT = "extra_task_count"
        const val EXTRA_DL_COUNT = "extra_dl_count"
        const val EXTRA_DL_NAME = "extra_dl_name"
        const val EXTRA_DL_PCT = "extra_dl_pct"
        const val EXTRA_DL_DONE_BYTES = "extra_dl_done_bytes"
        const val EXTRA_DL_TOTAL_BYTES = "extra_dl_total_bytes"
        const val EXTRA_DL_SPEED_BPS = "extra_dl_speed_bps"
        const val EXTRA_DL_ETA_SEC = "extra_dl_eta_sec"

        fun sync(context: Context, pinnedTaskCount: Int, enableWakeLock: Boolean) {
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = if (RuntimeTelemetry.metrics.value.isServiceRunning) {
                    ACTION_UPDATE_TASKS
                } else {
                    ACTION_START
                }
                putExtra(EXTRA_TASK_COUNT, pinnedTaskCount)
                putExtra(EXTRA_WAKELOCK, enableWakeLock)
            }
            if (pinnedTaskCount <= 0 && !RuntimeTelemetry.metrics.value.isServiceRunning) {
                return
            }
            runCatching {
                if (RuntimeTelemetry.metrics.value.isServiceRunning) {
                    context.startService(intent)
                } else {
                    ContextCompat.startForegroundService(context, intent)
                }
            }
        }

        fun syncDownloads(
            context: Context,
            activeCount: Int,
            primaryFileName: String,
            progressPct: Int,
            downloadedBytes: Long,
            totalBytes: Long,
            speedBps: Long,
            etaSeconds: Long,
        ) {
            if (activeCount <= 0 && !RuntimeTelemetry.metrics.value.isServiceRunning) {
                return
            }
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = ACTION_SYNC_DOWNLOADS
                putExtra(EXTRA_DL_COUNT, activeCount)
                putExtra(EXTRA_DL_NAME, primaryFileName)
                putExtra(EXTRA_DL_PCT, progressPct)
                putExtra(EXTRA_DL_DONE_BYTES, downloadedBytes)
                putExtra(EXTRA_DL_TOTAL_BYTES, totalBytes)
                putExtra(EXTRA_DL_SPEED_BPS, speedBps)
                putExtra(EXTRA_DL_ETA_SEC, etaSeconds)
            }
            runCatching {
                if (RuntimeTelemetry.metrics.value.isServiceRunning) {
                    context.startService(intent)
                } else if (activeCount > 0) {
                    ContextCompat.startForegroundService(context, intent)
                }
            }
        }

        fun notifyDownloadCompleted(context: Context, fileName: String, sizeBytes: Long) {
            runCatching {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val doneChannel = NotificationChannel(
                    CHANNEL_DONE_ID,
                    "Krono • Téléchargements terminés",
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
                nm.createNotificationChannel(doneChannel)

                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                val pi = launchIntent?.let {
                    PendingIntent.getActivity(
                        context,
                        1003,
                        it,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                }

                val catLabel = detectFileCategoryLabel(fileName)
                val notification = NotificationCompat.Builder(context, CHANNEL_DONE_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setLargeIcon(buildFileTypeBadgeBitmap(context, fileName))
                    .setContentTitle("$catLabel téléchargé")
                    .setContentText("$fileName (${formatBytes(sizeBytes)}) • Enregistré dans Téléchargements/Krono")
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build()

                val notifId = DONE_NOTIFICATION_BASE_ID + (fileName.hashCode() and 0xFF)
                nm.notify(notifId, notification)
            }
        }

        fun setWakeLock(context: Context, enableWakeLock: Boolean) {
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = ACTION_SET_WAKELOCK
                putExtra(EXTRA_WAKELOCK, enableWakeLock)
            }
            runCatching { context.startService(intent) }
        }

        fun stop(context: Context) {
            if (!RuntimeTelemetry.metrics.value.isServiceRunning) return
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        private fun detectFileCategoryLabel(fileName: String): String {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "mp4", "mkv", "webm", "mov", "avi", "m4v" -> "Vidéo"
                "mp3", "m4a", "wav", "ogg", "flac", "aac" -> "Audio"
                "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg" -> "Image"
                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv" -> "Document"
                "apk", "xapk", "apkm" -> "Application APK"
                "zip", "rar", "7z", "tar", "gz" -> "Archive"
                else -> "Fichier"
            }
        }

        private fun buildFileTypeBadgeBitmap(context: Context, fileName: String): android.graphics.Bitmap {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val (bgHex, shortTag) = when (ext) {
                "mp4", "mkv", "webm", "mov", "avi", "m4v" -> 0xFF4F46E5.toInt() to (ext.uppercase().take(4).ifBlank { "VID" })
                "mp3", "m4a", "wav", "ogg", "flac", "aac" -> 0xFF0891B2.toInt() to (ext.uppercase().take(4).ifBlank { "AUD" })
                "jpg", "jpeg", "png", "webp", "gif", "bmp" -> 0xFF059669.toInt() to (ext.uppercase().take(4).ifBlank { "IMG" })
                "pdf" -> 0xFFDC2626.toInt() to "PDF"
                "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv" -> 0xFF2563EB.toInt() to (ext.uppercase().take(4).ifBlank { "DOC" })
                "apk", "xapk", "apkm" -> 0xFF16A34A.toInt() to "APK"
                "zip", "rar", "7z", "tar", "gz" -> 0xFFD97706.toInt() to (ext.uppercase().take(4).ifBlank { "ZIP" })
                else -> 0xFF334155.toInt() to (ext.uppercase().take(4).ifBlank { "FILE" })
            }
            val size = 128
            val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = bgHex
            }
            val rect = android.graphics.RectF(4f, 4f, size - 4f, size - 4f)
            canvas.drawRoundRect(rect, 30f, 30f, bgPaint)

            val accentPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x26FFFFFF
            }
            canvas.drawRoundRect(android.graphics.RectF(16f, 16f, size - 16f, 42f), 10f, 10f, accentPaint)

            val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = if (shortTag.length <= 3) 36f else 29f
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                textAlign = android.graphics.Paint.Align.CENTER
            }
            val yPos = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f) + 6f
            canvas.drawText(shortTag, size / 2f, yPos, textPaint)

            // Draw real Krono app logo medallion in bottom-right corner
            runCatching {
                val appIcon = context.packageManager.getApplicationIcon(context.packageName)
                val badgeSize = 44
                val left = size - badgeSize - 4
                val top = size - badgeSize - 4
                val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFF0B1120.toInt()
                }
                canvas.drawCircle(left + badgeSize / 2f, top + badgeSize / 2f, badgeSize / 2f + 2f, ringPaint)
                appIcon.setBounds(left + 3, top + 3, left + badgeSize - 3, top + badgeSize - 3)
                appIcon.draw(canvas)
            }
            return bmp
        }

        private fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> "%.2f Go".format(bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> "%.1f Mo".format(bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> "%d Ko".format(bytes / 1024L)
                else -> "$bytes o"
            }
        }

        private fun formatEta(seconds: Long): String {
            if (seconds < 0L) return "Calcul du temps…"
            if (seconds < 60L) return "~${seconds}s restantes"
            val mins = seconds / 60L
            val secs = seconds % 60L
            return if (mins < 60L) {
                "~${mins}m ${secs}s restantes"
            } else {
                val hours = mins / 60L
                val remMins = mins % 60L
                "~${hours}h ${remMins}m restantes"
            }
        }
    }
}
