package com.naplanner.app.di

import android.content.Context
import androidx.room.Room
import com.naplanner.app.data.backup.BackupManager
import com.naplanner.app.data.local.NaPlannerDatabase
import com.naplanner.app.data.notification.AlarmScheduler
import com.naplanner.app.data.notification.NotificationHelper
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

    val appContext: Context = context.applicationContext

    val database: NaPlannerDatabase =
        Room.databaseBuilder(appContext, NaPlannerDatabase::class.java, NaPlannerDatabase.NAME).build()

    val taskDao = database.taskDao()
    val metaDao = database.metaDao()

    val settings = SettingsDataStore(appContext)
    val tasksRepository = TasksRepository(taskDao)
    val metaRepository = MetaRepository(metaDao)
    val achievementService = AchievementService(taskDao, metaDao)
    val alarmScheduler = AlarmScheduler(appContext, taskDao, settings)
    val notificationHelper = NotificationHelper(appContext)
    val backupManager = BackupManager(appContext, database, taskDao, metaDao)

    fun onAppStart() {
        appScope.launch {
            metaRepository.ensureSeedCategories()
            tasksRepository.extendRecurringOccurrences(14)
            alarmScheduler.rescheduleAll()
            val newKeys = achievementService.evaluate()
            val settingsNow = settings.current()
            if (newKeys.isNotEmpty() && settingsNow.achievementsNotifications) {
                notificationHelper.ensureChannels()
                newKeys.forEach { notificationHelper.achievement(it) }
            }
        }
    }
}
