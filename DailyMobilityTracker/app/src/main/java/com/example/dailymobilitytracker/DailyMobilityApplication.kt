package com.example.dailymobilitytracker

import android.app.Application
import com.example.dailymobilitytracker.core.AppContainer

class DailyMobilityApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }

    fun recreateContainer() {
        runCatching { container.release() }
        container = AppContainer(applicationContext)
    }
}
