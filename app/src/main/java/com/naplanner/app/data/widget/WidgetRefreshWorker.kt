package com.naplanner.app.data.widget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.naplanner.app.NaPlannerApp
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.domain.util.DateUtils
import java.util.concurrent.TimeUnit

/**
 * One periodic job for all widgets (and the automatic local backup):
 * runs every 6 hours, refreshes widget state from the DB, keeps a rolling
 * auto-backup in app storage (every 3 days) and re-arms itself. This is
 * deliberately the ONLY periodic producer — widgets also refresh on every
 * data change through WidgetUpdater, so 6h is just a safety net.
 */
class WidgetRefreshWorker(context: Context, params: androidx.work.WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NaPlannerApp ?: return Result.failure()
        val container = app.container
        return try {
            container.widgetUpdater.updateAll()

            // Automatic local backup every 3 days (rolling, keeps 4 files).
            val last = container.backupManager.lastAutoBackupAt()
            val threeDaysMs = 3L * 24 * 60 * 60 * 1000
            if (last == 0L || System.currentTimeMillis() - last >= threeDaysMs) {
                val file = container.backupManager.autoBackup()
                if (file != null) {
                    container.notificationHelper.autoBackupSaved(file)
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "naplanner_widgets_backup"

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
