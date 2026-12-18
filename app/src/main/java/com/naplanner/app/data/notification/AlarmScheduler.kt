package com.naplanner.app.data.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.domain.util.DateUtils
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Schedules exact alarms:
 *  - per-occurrence "reminder before" and "due" alarms for the next ~2 days
 *  - the user-configured daily report time
 * Handles the Android 12+ exact-alarm permission fallback gracefully.
 */
class AlarmScheduler(
    private val context: Context,
    private val taskDao: TaskDao,
    private val settings: SettingsDataStore
) {

    companion object {
        const val DAILY_REQUEST_CODE = 99901
    }

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun rescheduleAll() {
        val settingsNow = settings.current()
        if (settingsNow.remindersEnabled) {
            val today = DateUtils.todayEpochDay()
            val occurrences = taskDao.occurrencesBetween(today, today + 2)
            for (occ in occurrences) {
                if (occ.status != com.naplanner.app.domain.model.OccurrenceStatus.PENDING) continue
                val task = taskDao.taskById(occ.taskId) ?: continue
                val startMinutes = occ.startMinutes ?: 9 * 60
                val startMillis = LocalDate.ofEpochDay(occ.epochDay)
                    .atTime(startMinutes / 60, startMinutes % 60)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

                // "due" alarm at start time
                if (startMillis > System.currentTimeMillis()) {
                    setAlarm(startMillis, taskAlarmPendingIntent(occ.id, kind = 1))
                }
                // "reminder" alarm before start
                if (task.reminderMinutes > 0) {
                    val remindAt = startMillis - task.reminderMinutes * 60_000L
                    if (remindAt > System.currentTimeMillis()) {
                        setAlarm(remindAt, taskAlarmPendingIntent(occ.id, kind = 0))
                    }
                }
            }
        } else {
            // Kill any alarms scheduled before the user turned reminders off.
            cancelTaskAlarms()
        }
        scheduleDailyReport(settingsNow.dailyReportMinutes)
    }

    /** Cancels every pending task alarm built by [rescheduleAll]. */
    suspend fun cancelTaskAlarms() {
        val today = DateUtils.todayEpochDay()
        // Alarms are only ever scheduled for today..today+2, plus a small
        // margin in case the clock/date changed since they were armed.
        val occurrences = taskDao.occurrencesBetween(today - 1, today + 3)
        for (occ in occurrences) {
            alarmManager.cancel(taskAlarmPendingIntent(occ.id, kind = 0))
            alarmManager.cancel(taskAlarmPendingIntent(occ.id, kind = 1))
        }
    }

    suspend fun scheduleDailyReport(minutesOfDay: Int) {
        val now = LocalDateTime.now()
        var target = now.toLocalDate().atTime(minutesOfDay / 60, minutesOfDay % 60)
        if (!target.isAfter(now)) target = target.plusDays(1)
        val millis = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val intent = Intent(AlarmReceiver.ACTION_DAILY_REPORT).apply {
            setClass(context, AlarmReceiver::class.java)
        }
        val pending = PendingIntent.getBroadcast(
            context, DAILY_REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        setAlarm(millis, pending)
    }

    private fun taskAlarmPendingIntent(occurrenceId: Long, kind: Int): PendingIntent {
        val intent = Intent(AlarmReceiver.ACTION_TASK_ALARM).apply {
            data = Uri.parse("naplanner://alarm/$occurrenceId?type=$kind")
            setClass(context, AlarmReceiver::class.java)
        }
        return PendingIntent.getBroadcast(
            context, (occurrenceId * 2 + kind).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun setAlarm(millis: Long, pendingIntent: PendingIntent) {
        val canExact = Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent)
        }
    }
}
