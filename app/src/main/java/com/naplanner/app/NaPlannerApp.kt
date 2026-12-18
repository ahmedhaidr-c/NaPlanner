package com.naplanner.app

import android.app.Application
import com.naplanner.app.di.AppContainer

class NaPlannerApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.onAppStart()
    }
}
