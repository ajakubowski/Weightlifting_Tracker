package com.codex.weightliftingtracker

import android.app.Application
import com.codex.weightliftingtracker.di.AppContainer

class TrackerApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
