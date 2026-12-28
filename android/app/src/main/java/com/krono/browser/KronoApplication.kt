package com.krono.browser

import android.app.Application
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.extensions.KronoExtensionManager
import com.krono.browser.core.storage.KronoStorageRepository
import com.krono.browser.feature.ai.KronoAiManager

class KronoApplication : Application() {

    lateinit var storageRepository: KronoStorageRepository
        private set

    lateinit var engineManager: KronoEngineManager
        private set

    // Lazy-loaded modules: zero RAM/startup cost until explicitly opened by the user
    val extensionManager: KronoExtensionManager by lazy {
        KronoExtensionManager(engineManager.geckoRuntime)
    }

    val downloadEngine: KronoDownloadEngine by lazy {
        KronoDownloadEngine(applicationContext)
    }

    val aiManager: KronoAiManager by lazy {
        KronoAiManager(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        storageRepository = KronoStorageRepository(applicationContext)
        engineManager = KronoEngineManager(applicationContext, storageRepository)
    }
}
