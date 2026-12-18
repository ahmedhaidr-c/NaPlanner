package com.naplanner.app

import android.app.Application
import com.naplanner.app.data.notification.NotificationHelper
import com.naplanner.app.data.work.WorkScheduler
import com.naplanner.app.di.AppContainer

class NaPlannerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureChannels()
        container.onAppStart()
        WorkScheduler.enqueue(this)
    }
}
