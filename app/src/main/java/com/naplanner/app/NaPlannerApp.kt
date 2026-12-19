package com.naplanner.app

import android.app.Application
import com.naplanner.app.data.work.WorkScheduler
import com.naplanner.app.di.AppContainer

class NaPlannerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Keep the main thread doing UI work only: channel registration is a
        // binder call and every DB/seed/notification task waits in onAppStart.
        container = AppContainer(this)
        container.onAppStart()
        WorkScheduler.enqueue(this)
    }
}
