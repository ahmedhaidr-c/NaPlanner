package com.naplanner.app.data.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.naplanner.app.NaPlannerApp
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Handles: task reminder/due alarms, "mark done" notification actions and the
 * daily report alarm. Uses goAsync so the process lives long enough for the
 * database write, then finishes the broadcast.
 */
class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TASK_ALARM = "com.naplanner.app.ACTION_TASK_ALARM"
        const val ACTION_DAILY_REPORT = "com.naplanner.app.ACTION_DAILY_REPORT"
        const val ACTION_COMPLETE = "com.naplanner.app.ACTION_COMPLETE_TASK"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext as? NaPlannerApp
        if (app == null) {
            pending.finish()
            return
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                val helper = NotificationHelper(context)
                when (intent.action) {
                    ACTION_TASK_ALARM -> handleTaskAlarm(context, container, helper, intent.data)
                    ACTION_COMPLETE -> handleComplete(context, container, intent.data)
                    ACTION_DAILY_REPORT -> handleDailyReport(context, container, helper)
                }
            } catch (e: Exception) {
                // Never crash from a broadcast; alarms reschedule themselves.
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handleTaskAlarm(
        context: Context,
        container: com.naplanner.app.di.AppContainer,
        helper: NotificationHelper,
        uri: Uri?
    ) {
        // Honor the master reminder switch: alarms armed before the user
        // disabled reminders must not keep firing.
        if (!container.settings.current().remindersEnabled) return
        val id = uri?.lastPathSegment?.toLongOrNull() ?: return
        val kind = uri.getQueryParameter("type")?.toIntOrNull() ?: 1
        val occ = container.tasksRepository.occurrenceById(id) ?: return
        if (occ.status != OccurrenceStatus.PENDING) return
        val task = container.tasksRepository.taskById(occ.taskId) ?: return
        helper.ensureChannels()
        helper.taskNotification(
            taskTitle = task.title,
            occurrenceId = id,
            startTime = occ.startMinutes?.let { DateUtils.formatTime(it) },
            kind = kind
        )
    }

    private suspend fun handleComplete(
        context: Context,
        container: com.naplanner.app.di.AppContainer,
        uri: Uri?
    ) {
        val id = uri?.lastPathSegment?.toLongOrNull() ?: return
        container.tasksRepository.completeOccurrence(id, late = true)
        container.achievementService.evaluate()
    }

    private suspend fun handleDailyReport(
        context: Context,
        container: com.naplanner.app.di.AppContainer,
        helper: NotificationHelper
    ) {
        val settings = container.settings.current()
        // Reschedule tomorrow's report regardless, then notify if enabled.
        container.alarmScheduler.scheduleDailyReport(settings.dailyReportMinutes)
        if (!settings.dailyReportEnabled) return
        val today = DateUtils.todayEpochDay()
        val occurrences = container.tasksRepository.occurrencesBetween(today, today)
        val stats = ProductivityCalculator.dayStats(occurrences, today, today, DateUtils.nowMinutes())
        helper.ensureChannels()
        helper.dailyReport(stats.completed, stats.due - stats.completed, (stats.rate * 100).toInt())
    }
}
