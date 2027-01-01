package com.krono.browser

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.extensions.KronoExtensionManager
import com.krono.browser.core.runtime.KronoForegroundService
import com.krono.browser.core.storage.KronoSettingsRepository
import com.krono.browser.core.storage.KronoStorageRepository
import com.krono.browser.feature.ai.KronoAiManager
import com.krono.browser.feature.izydownloader.IzyDownloaderManager
import java.io.File

/**
 * Multi-process safe Application class for GeckoView.
 *
 * CRITICAL: GeckoView spawns child processes (`:tab0`, `:gpu`, `:socket`, `:media`)
 * and Android invokes Application.onCreate() in EVERY child process.
 * Initializing GeckoRuntime inside a child process crashes/deadlocks all content
 * processes so no web page can ever load.
 *
 * Therefore, we strictly guard initialization to the main process AND initialize
 * engineManager lazily when MainActivity starts.
 */
class KronoApplication : Application() {

    val storageRepository: KronoStorageRepository by lazy {
        KronoStorageRepository(applicationContext)
    }

    val settingsRepository: KronoSettingsRepository by lazy {
        KronoSettingsRepository(applicationContext)
    }

    val engineManager: KronoEngineManager by lazy {
        KronoEngineManager(applicationContext, storageRepository, settingsRepository)
    }

    val updateManager: KronoUpdateManager by lazy {
        KronoUpdateManager(applicationContext)
    }

    val extensionManager: KronoExtensionManager by lazy {
        KronoExtensionManager(engineManager.geckoRuntime)
    }

    val downloadEngine: KronoDownloadEngine by lazy {
        KronoDownloadEngine(
            appContext = applicationContext,
            onActiveDownloadsChanged = { activeTasks ->
                val primary = activeTasks.firstOrNull()
                if (primary != null) {
                    val totalDownloaded = activeTasks.sumOf { it.downloadedBytes }
                    val totalSize = activeTasks.sumOf { it.totalBytes }
                    val totalSpeed = activeTasks.sumOf { it.speedBytesPerSec }
                    val pct = if (totalSize > 0L) {
                        ((totalDownloaded * 100L) / totalSize).toInt().coerceIn(0, 100)
                    } else {
                        (primary.progressFraction * 100f).toInt().coerceIn(0, 100)
                    }
                    val etaSec = if (totalSize > 0L && totalSpeed > 0L) {
                        ((totalSize - totalDownloaded).coerceAtLeast(0L)) / totalSpeed
                    } else {
                        primary.etaSeconds
                    }
                    KronoForegroundService.syncDownloads(
                        context = applicationContext,
                        activeCount = activeTasks.size,
                        primaryFileName = primary.fileName,
                        progressPct = pct,
                        downloadedBytes = totalDownloaded,
                        totalBytes = totalSize,
                        speedBps = totalSpeed,
                        etaSeconds = etaSec,
                    )
                } else {
                    KronoForegroundService.syncDownloads(
                        context = applicationContext,
                        activeCount = 0,
                        primaryFileName = "",
                        progressPct = 0,
                        downloadedBytes = 0L,
                        totalBytes = 0L,
                        speedBps = 0L,
                        etaSeconds = -1L,
                    )
                }
            },
            onDownloadCompleted = { completedTask ->
                KronoForegroundService.notifyDownloadCompleted(
                    context = applicationContext,
                    fileName = completedTask.fileName,
                    sizeBytes = completedTask.totalBytes.coerceAtLeast(completedTask.downloadedBytes),
                )
                updateManager.onDownloadCompleted(completedTask.id, completedTask.outputPath)
            },
            onRefreshStreamUrl = { task ->
                val src = task.sourceUrl ?: return@KronoDownloadEngine null
                val autoBypass = settingsRepository.settings.value.izyAutoBypassEnabled
                val refreshed = izyDownloaderManager.refreshDirectStreamUrl(
                    sourceUrl = src,
                    formatId = task.sourceFormatId,
                    autoBypassEnabled = autoBypass,
                ) ?: return@KronoDownloadEngine null
                com.krono.browser.core.downloader.RefreshedStream(
                    url = refreshed.first,
                    userAgent = refreshed.second,
                )
            },
            maxConcurrentDownloadsProvider = { settingsRepository.settings.value.maxConcurrentDownloads },
            autoRetryEnabledProvider = { settingsRepository.settings.value.autoRetryOnNetworkDrop },
            wifiOnlyProvider = { settingsRepository.settings.value.wifiOnlyDownloads },
        )
    }

    val aiManager: KronoAiManager by lazy {
        KronoAiManager(
            appContext = applicationContext,
            onLog = { level, msg ->
                when (level) {
                    "ERROR" -> com.krono.browser.core.storage.KronoDiagnosticLogger.error("AI", msg)
                    "WARN" -> com.krono.browser.core.storage.KronoDiagnosticLogger.warn("AI", msg)
                    else -> com.krono.browser.core.storage.KronoDiagnosticLogger.info("AI", msg)
                }
            },
            proxyProvider = { settingsRepository.settings.value.resolveJavaNetProxy() },
        )
    }

    val izyDownloaderManager: IzyDownloaderManager by lazy {
        IzyDownloaderManager(
            onLog = { level, msg ->
                when (level) {
                    "ERROR" -> com.krono.browser.core.storage.KronoDiagnosticLogger.error("IZY", msg)
                    "WARN" -> com.krono.browser.core.storage.KronoDiagnosticLogger.warn("IZY", msg)
                    else -> com.krono.browser.core.storage.KronoDiagnosticLogger.info("IZY", msg)
                }
            },
            isVpnActiveProvider = { com.krono.browser.core.storage.KronoDiagnosticLogger.isVpnActive(applicationContext) },
            networkSummaryProvider = { com.krono.browser.core.storage.KronoDiagnosticLogger.detectNetworkSummary(applicationContext) },
        )
    }

    override fun onCreate() {
        super.onCreate()
        // Never run app or GeckoRuntime initialization in Gecko child processes (:tab, :gpu, :socket)
        if (!isMainProcess()) return
        com.krono.browser.core.storage.KronoDiagnosticLogger.init(applicationContext)
    }

    private fun isMainProcess(): Boolean {
        val currentProcess = resolveCurrentProcessName()
        return currentProcess == null || currentProcess == packageName
    }

    private fun resolveCurrentProcessName(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return getProcessName()
        }
        runCatching {
            val cmdline = File("/proc/self/cmdline").readText(Charsets.UTF_8).trim('\u0000', ' ', '\n')
            if (cmdline.isNotBlank()) return cmdline
        }
        val pid = Process.myPid()
        val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
        return am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
    }
}
