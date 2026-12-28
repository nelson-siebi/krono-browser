package com.krono.browser

import android.app.Application
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.extensions.KronoExtensionManager
import com.krono.browser.core.runtime.KronoForegroundService
import com.krono.browser.core.storage.KronoSettingsRepository
import com.krono.browser.core.storage.KronoStorageRepository
import com.krono.browser.feature.ai.KronoAiManager
import com.krono.browser.feature.izydownloader.IzyDownloaderManager

class KronoApplication : Application() {

    lateinit var storageRepository: KronoStorageRepository
        private set

    lateinit var settingsRepository: KronoSettingsRepository
        private set

    lateinit var engineManager: KronoEngineManager
        private set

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
        )
    }

    val aiManager: KronoAiManager by lazy {
        KronoAiManager(applicationContext)
    }

    val izyDownloaderManager: IzyDownloaderManager by lazy {
        IzyDownloaderManager()
    }

    override fun onCreate() {
        super.onCreate()
        storageRepository = KronoStorageRepository(applicationContext)
        settingsRepository = KronoSettingsRepository(applicationContext)
        engineManager = KronoEngineManager(applicationContext, storageRepository, settingsRepository)
    }
}
