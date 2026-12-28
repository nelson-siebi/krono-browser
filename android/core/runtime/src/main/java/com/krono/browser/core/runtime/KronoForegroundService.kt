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
 * ForegroundService that elevates the browser process priority while Long-Task Mode
 * is active, optionally holds a CPU partial WakeLock for screen-off tests, and
 * publishes live RAM & battery telemetry to both the notification and UI.
 */
class KronoForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var startedAtElapsedMs: Long = 0L
    private var initialBatteryPercent: Int? = null
    private var wakeLockRequested: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SET_WAKELOCK -> {
                wakeLockRequested = intent.getBooleanExtra(EXTRA_WAKELOCK, false)
                applyWakeLockState()
                refreshMetricsAndNotification()
                return START_STICKY
            }
            ACTION_START, null -> {
                wakeLockRequested = intent?.getBooleanExtra(EXTRA_WAKELOCK, wakeLockRequested)
                    ?: wakeLockRequested
                if (startedAtElapsedMs == 0L) {
                    startedAtElapsedMs = SystemClock.elapsedRealtime()
                }
                applyWakeLockState()
                val initialMetrics = RuntimeTelemetry.sampleSystemMetrics(
                    context = this,
                    isServiceRunning = true,
                    isWakeLockHeld = wakeLock?.isHeld == true,
                    uptimeSeconds = currentUptimeSeconds(),
                    initialBatteryPercent = initialBatteryPercent,
                )
                if (initialBatteryPercent == null && initialMetrics.batteryPercent >= 0) {
                    initialBatteryPercent = initialMetrics.batteryPercent
                }
                startForegroundCompat(buildNotification(initialMetrics))
                startMonitoringLoop()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        releaseWakeLock()
        RuntimeTelemetry.sampleSystemMetrics(
            context = this,
            isServiceRunning = false,
            isWakeLockHeld = false,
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
            uptimeSeconds = currentUptimeSeconds(),
            initialBatteryPercent = initialBatteryPercent,
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(metrics))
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
                // 4-hour safety timeout so a forgotten PoC test cannot drain a phone forever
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

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Tâches longues actives",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Maintient les onglets GeckoView épinglés actifs en arrière-plan"
            setShowBadge(false)
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(metrics: RuntimeMetrics): Notification {
        val stopIntent = Intent(this, KronoForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1001,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val contentPendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                1002,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val mins = metrics.uptimeSeconds / 60
        val secs = metrics.uptimeSeconds % 60
        val uptimeText = "%02d:%02d".format(mins, secs)
        val wakeText = if (metrics.isWakeLockHeld) "WakeLock ON" else "WakeLock OFF"
        val batText = if (metrics.batteryPercent >= 0) {
            "${metrics.batteryPercent}% (-${metrics.batteryDrainPercent}%)"
        } else {
            "N/A"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("Mode Tâche Longue actif • $uptimeText")
            .setContentText("RAM: ${metrics.totalPssMb} Mo • Bat: $batText • $wakeText")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Arrêter",
                stopPendingIntent,
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "krono_long_task_channel"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.krono.browser.action.START"
        const val ACTION_STOP = "com.krono.browser.action.STOP"
        const val ACTION_SET_WAKELOCK = "com.krono.browser.action.SET_WAKELOCK"
        const val EXTRA_WAKELOCK = "extra_wakelock"

        fun start(context: Context, enableWakeLock: Boolean) {
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_WAKELOCK, enableWakeLock)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun setWakeLock(context: Context, enableWakeLock: Boolean) {
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = ACTION_SET_WAKELOCK
                putExtra(EXTRA_WAKELOCK, enableWakeLock)
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KronoForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
