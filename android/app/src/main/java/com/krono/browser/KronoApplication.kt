package com.krono.browser

import android.app.Application
import com.krono.browser.core.downloader.KronoDownloadEngine
import com.krono.browser.core.engine.KronoEngineManager
import com.krono.browser.core.extensions.KronoExtensionManager

class KronoApplication : Application() {

    lateinit var engineManager: KronoEngineManager
        private set

    // Lazy-loaded modules: zero RAM/startup cost until the user opens Extensions or Downloads
    val extensionManager: KronoExtensionManager by lazy {
        KronoExtensionManager(engineManager.geckoRuntime)
    }

    val downloadEngine: KronoDownloadEngine by lazy {
        KronoDownloadEngine(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        engineManager = KronoEngineManager(applicationContext)
    }
}
