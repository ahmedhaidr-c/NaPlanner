package com.naplanner.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.naplanner.app.presentation.navigation.NaPlannerRoot
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private var langApplied = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as NaPlannerApp
        // Apply stored language before the UI is composed (per-app locales API).
        // Runs once per process — AppCompatDelegate already persists the
        // locale across configuration changes, so re-reading DataStore on
        // every rotation (runBlocking on the main thread) was pure jank.
        if (!langApplied) {
            langApplied = true
            val language = kotlinx.coroutines.runBlocking { app.container.settings.current().language }
            if (language != "system") {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
            }
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NaPlannerRoot(app.container)
        }
        // Recurring extensions already run in onAppStart (14 days ahead);
        // re-running on every rotation only hammered the DB.
    }
}
