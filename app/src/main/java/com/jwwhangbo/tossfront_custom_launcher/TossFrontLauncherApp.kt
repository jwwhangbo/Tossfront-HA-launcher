package com.jwwhangbo.tossfront_custom_launcher

import android.app.Application

class TossFrontLauncherApp : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(applicationContext)
        appContainer.haConnectionManager.initialize()
    }
}
