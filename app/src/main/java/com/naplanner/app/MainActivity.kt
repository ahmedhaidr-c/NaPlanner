package com.naplanner.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.naplanner.app.presentation.navigation.NaPlannerRoot
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as NaPlannerApp
        // Apply stored language before the UI is composed (per-app locales API).
        val language = runBlocking { app.container.settings.current().language }
        if (language != "system") {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language))
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NaPlannerRoot(app.container)
        }
        app.container.appScope.launch { app.container.tasksRepository.extendRecurringOccurrences(7) }
    }
}
