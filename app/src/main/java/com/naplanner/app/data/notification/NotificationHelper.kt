package com.naplanner.app.data.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.naplanner.app.MainActivity
import com.naplanner.app.R
import com.naplanner.app.domain.util.AchievementKeys
import com.naplanner.app.domain.util.DateUtils

/** Central place for building and posting every notification in the app. */
class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_TASKS = "task_reminders"
        const val CHANNEL_DAILY = "daily_report"
        const val CHANNEL_ACHIEVEMENTS = "achievements"
        const val CHANNEL_BACKUP = "backup"
    }

    fun ensureChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channels = listOf(
            NotificationChannel(CHANNEL_TASKS, context.getString(R.string.channel_tasks), NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CHANNEL_DAILY, context.getString(R.string.channel_daily), NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(CHANNEL_ACHIEVEMENTS, context.getString(R.string.channel_achievements), NotificationManager.IMPORTANCE_DEFAULT)
        )
        channels.forEach { manager.createNotificationChannel(it) }
    }

    private fun canNotify() = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun post(id: Int, notification: android.app.Notification) {
        if (!canNotify()) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Permission revoked between check and notify — safe to ignore.
        }
    }

    private fun appIntent(): PendingIntent = PendingIntent.getActivity(
        context, 100, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun viewIntent(uri: String): PendingIntent = PendingIntent.getActivity(
        context, 101, Intent(Intent.ACTION_VIEW, Uri.parse(uri)),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun completeIntent(occurrenceId: Long): PendingIntent {
        val intent = Intent(AlarmReceiver.ACTION_COMPLETE).apply {
            data = Uri.parse("naplanner://complete/$occurrenceId")
            setClass(context, AlarmReceiver::class.java)
        }
        return PendingIntent.getBroadcast(
            context, (occurrenceId * 4 + 2).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** kind: 0 = reminder before, 1 = due now, 2 = overdue */
    fun taskNotification(taskTitle: String, occurrenceId: Long, startTime: String?, kind: Int) {
        val (titleRes, body) = when (kind) {
            0 -> R.string.notif_reminder_title to context.getString(
                R.string.notif_reminder_body, startTime ?: "--:--"
            )
            1 -> R.string.notif_due_title to context.getString(R.string.notif_due_body)
            else -> R.string.notif_overdue_title to context.getString(R.string.notif_overdue_body)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_TASKS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(titleRes, taskTitle))
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(appIntent())
            .addAction(0, context.getString(R.string.notif_action_done), completeIntent(occurrenceId))
            .build()
        post((occurrenceId * 4 + kind).toInt(), notification)
    }

    fun dailyReport(completed: Int, incomplete: Int, rate: Int) {
        val summary = context.getString(R.string.notif_summary, completed, incomplete, rate)
        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_daily_title))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary + "\n" + context.getString(R.string.keep_improving)))
            .setAutoCancel(true)
            .setContentIntent(viewIntent("naplanner://review"))
            .build()
        post(99901, notification)
    }

    fun achievement(key: String) {
        val title = when (key) {
            AchievementKeys.FIRST_TASK -> context.getString(R.string.ach_first_task)
            AchievementKeys.TASKS_10 -> context.getString(R.string.ach_tasks_10)
            AchievementKeys.TASKS_100 -> context.getString(R.string.ach_tasks_100)
            AchievementKeys.STREAK_7 -> context.getString(R.string.ach_streak_7)
            AchievementKeys.STREAK_30 -> context.getString(R.string.ach_streak_30)
            AchievementKeys.PERFECT_DAY -> context.getString(R.string.ach_perfect_day)
            AchievementKeys.WEEKLY_CHAMPION -> context.getString(R.string.ach_weekly_champion)
            AchievementKeys.MONTHLY_MASTER -> context.getString(R.string.ach_monthly_master)
            else -> key
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ACHIEVEMENTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notif_achievement_title))
            .setContentText(context.getString(R.string.notif_achievement_body, title))
            .setAutoCancel(true)
            .setContentIntent(appIntent())
            .build()
        post(key.hashCode() / 2 + 100000, notification)
    }

    /** Quiet notification after the automatic local backup (low priority). */
    fun autoBackupSaved(file: java.io.File) {
        val channel = NotificationChannel(
            CHANNEL_BACKUP, context.getString(R.string.backup_section),
            NotificationManager.IMPORTANCE_MIN
        )
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(context, CHANNEL_BACKUP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.backup_auto_done))
            .setContentText(file.name)
            .setAutoCancel(true)
            .build()
        post(99905, notification)
    }
}
