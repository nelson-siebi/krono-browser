package com.krono.browser

import android.app.Application
import com.krono.browser.core.engine.KronoEngineManager

class KronoApplication : Application() {

    lateinit var engineManager: KronoEngineManager
        private set

    override fun onCreate() {
        super.onCreate()
        engineManager = KronoEngineManager(applicationContext)
    }
}
