package com.naplanner.app.di

import android.content.Context
import androidx.room.Room
import com.naplanner.app.data.backup.BackupManager
import com.naplanner.app.data.export.CsvExporter
import com.naplanner.app.data.export.PdfExporter
import com.naplanner.app.data.focus.FocusRepository
import com.naplanner.app.data.focus.FocusSettingsStore
import com.naplanner.app.data.local.NaPlannerDatabase
import com.naplanner.app.data.notification.AlarmScheduler
import com.naplanner.app.data.notification.NotificationHelper
import com.naplanner.app.data.repository.AchievementService
import com.naplanner.app.data.repository.MetaRepository
import com.naplanner.app.data.repository.ReportRepository
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.data.repository.TemplateRepository
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.data.widget.WidgetRefreshWorker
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
        Room.databaseBuilder(appContext, NaPlannerDatabase::class.java, NaPlannerDatabase.NAME)
            .addMigrations(NaPlannerDatabase.MIGRATION_1_2, NaPlannerDatabase.MIGRATION_2_3)
            .build()

    val taskDao = database.taskDao()
    val metaDao = database.metaDao()
    val reportDao = database.reportDao()
    val templateDao = database.templateDao()
    val focusDao = database.focusDao()

    val settings = SettingsDataStore(appContext)
    val tasksRepository = TasksRepository(taskDao, database)
    val metaRepository = MetaRepository(metaDao, database)
    val achievementService = AchievementService(taskDao, metaDao) {
        settings.current().weekStart
    }
    val alarmScheduler = AlarmScheduler(appContext, taskDao, settings)
    val notificationHelper = NotificationHelper(appContext)
    val backupManager = BackupManager(appContext, database, taskDao, metaDao, templateDao, focusDao, reportDao)
    val csvExporter = CsvExporter(appContext, taskDao, metaDao, focusDao, reportDao)
    val pdfExporter = PdfExporter(appContext, reportDao)
    val reportRepository = ReportRepository(reportDao, taskDao, metaDao, focusDao) {
        settings.current().weekStart
    }
    val templateRepository = TemplateRepository(appContext, templateDao, tasksRepository, metaRepository)
    val focusSettings = FocusSettingsStore(appContext)
    val focusRepository = FocusRepository(focusDao, metaDao, focusSettings)
    val widgetUpdater = com.naplanner.app.data.widget.WidgetUpdater(appContext)

    fun onAppStart() {
        appScope.launch {
            // Binder call — create channels once, off the main thread (the
            // no-op-if-exists semantics make this safe on every process start).
            notificationHelper.ensureChannels()
            metaRepository.ensureSeedCategories()
            templateRepository.ensurePrebuiltTemplates()
            tasksRepository.extendRecurringOccurrences(14)
            alarmScheduler.rescheduleAll()
            val newKeys = achievementService.evaluate()
            val settingsNow = settings.current()
            if (newKeys.isNotEmpty() && settingsNow.achievementsNotifications) {
                notificationHelper.ensureChannels()
                newKeys.forEach { notificationHelper.achievement(it) }
            }
            // Periodic widget refresh + automatic local backup (battery-safe: one 6h job).
            WidgetRefreshWorker.enqueue(appContext)
        }
    }
}
