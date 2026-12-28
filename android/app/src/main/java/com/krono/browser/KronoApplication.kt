package com.krono.browser

import android.app.Application
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.extensions.KronoExtensionManager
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

    val extensionManager: KronoExtensionManager by lazy {
        KronoExtensionManager(engineManager.geckoRuntime)
    }

    val downloadEngine: KronoDownloadEngine by lazy {
        KronoDownloadEngine(applicationContext)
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
