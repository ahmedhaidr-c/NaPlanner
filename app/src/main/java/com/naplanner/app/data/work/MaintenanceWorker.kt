package com.naplanner.app.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.naplanner.app.NaPlannerApp
import com.naplanner.app.data.notification.NotificationHelper
import com.naplanner.app.domain.util.DateUtils
import java.util.concurrent.TimeUnit

/** Periodic maintenance: mark missed, extend occurrences, evaluate achievements, re-arm alarms. */
class MaintenanceWorker(context: Context, params: androidx.work.WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? NaPlannerApp ?: return Result.failure()
        val container = app.container
        try {
            val today = DateUtils.todayEpochDay()
            // Yesterday's still-pending occurrences become MISSED (visible in review).
            container.tasksRepository.markMissedBefore(today)
            // Keep upcoming occurrences of recurring tasks materialized.
            container.tasksRepository.extendRecurringOccurrences(14)
            // Unlock any achievements the data now satisfies.
            val newKeys = container.achievementService.evaluate()
            val settings = container.settings.current()
            if (newKeys.isNotEmpty() && settings.achievementsNotifications) {
                val helper = NotificationHelper(applicationContext)
                helper.ensureChannels()
                newKeys.forEach { helper.achievement(it) }
            }
            // Re-arm alarms (covers missed alarm windows while the device was off).
            container.alarmScheduler.rescheduleAll()
        } catch (e: Exception) {
            return Result.retry()
        }
        return Result.success()
    }
}

object WorkScheduler {
    private const val UNIQUE_NAME = "naplanner_maintenance"

    fun enqueue(context: Context) {
        val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
