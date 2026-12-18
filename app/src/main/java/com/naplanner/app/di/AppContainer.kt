package com.naplanner.app.di

import android.content.Context
import androidx.room.Room
import com.naplanner.app.data.local.NaPlannerDatabase
import com.naplanner.app.data.repository.AchievementService
import com.naplanner.app.data.repository.MetaRepository
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.data.settings.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manual dependency container (no DI framework: faster builds, fewer moving
 * parts). One instance lives in NaPlannerApp and is injected into screens.
 */
class AppContainer(context: Context) {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val appContext = context.applicationContext

    val database: NaPlannerDatabase =
        Room.databaseBuilder(appContext, NaPlannerDatabase::class.java, NaPlannerDatabase.NAME).build()

    val taskDao = database.taskDao()
    val metaDao = database.metaDao()

    val settings = SettingsDataStore(appContext)
    val tasksRepository = TasksRepository(taskDao)
    val metaRepository = MetaRepository(metaDao)
    val achievementService = AchievementService(taskDao, metaDao)

    fun onAppStart() {
        appScope.launch {
            metaRepository.ensureSeedCategories()
            tasksRepository.extendRecurringOccurrences(14)
            achievementService.evaluate()
        }
    }
}
