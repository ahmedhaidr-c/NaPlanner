package com.naplanner.app.data.focus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.naplanner.app.MainActivity
import com.naplanner.app.NaPlannerApp
import com.naplanner.app.R
import com.naplanner.app.domain.model.FocusSound
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.model.FocusSessionType
import com.naplanner.app.domain.util.FocusEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service for the running focus session.
 *
 * Why a service at all: the session must keep counting with the screen off
 * and the app swiped away, and optional ambient sounds need a process that
 * outlives the activity. The timer itself is NOT driven by this service:
 * FocusEngine recomputes remaining time from persisted timestamps, so even
 * if this service is killed the session state in Room/DataStore is correct.
 * The service only (a) shows the live notification, (b) finishes the
 * session automatically when time is up, (b) plays the ambient sound.
 */
class FocusService : Service() {

    companion object {
        const val CHANNEL_ID = "focus_service"
        const val NOTIFICATION_ID = 40001
        const val ACTION_START = "com.naplanner.app.focus.START"
        const val ACTION_STOP = "com.naplanner.app.focus.STOP"
        const val ACTION_PAUSE = "com.naplanner.app.focus.PAUSE"
        const val ACTION_RESUME = "com.naplanner.app.focus.RESUME"

        fun start(context: Context) {
            val intent = Intent(context, FocusService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            try {
                context.startService(Intent(context, FocusService::class.java).setAction(ACTION_STOP))
            } catch (_: IllegalStateException) {
                // Background start not allowed — nothing is running anyway.
            }
        }

        fun sendAction(context: Context, action: String) {
            try {
                context.startService(Intent(context, FocusService::class.java).setAction(action))
            } catch (_: IllegalStateException) {
                // Background start not allowed — the ticker reads the new state
                // from the repository anyway, so dropping the intent is safe.
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var ticker: Job? = null
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? NaPlannerApp ?: return START_NOT_STICKY
        when (intent?.action) {
            ACTION_START -> startForegroundLoop(app)
            ACTION_PAUSE, ACTION_RESUME -> { /* the ticker picks the new state up */ }
            ACTION_STOP -> {
                stopForegroundCompat()
                stopSelf()
            }
            else -> {
                // START_STICKY restart with a null intent after a process kill:
                // we MUST enter the foreground immediately (or the system kills
                // us with "did not call startForeground"), then decide whether a
                // session still exists before continuing the ticker.
                ensureChannel()
                startForeground(NOTIFICATION_ID, baseNotification())
                scope.launch {
                    val active = app.container.focusRepository.activeSession()
                    if (active != null) startForegroundLoop(app)
                    else {
                        stopForegroundCompat()
                        stopSelf()
                    }
                }
            }
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.focus_title),
                NotificationManager.IMPORTANCE_LOW
            )
        )
    }

    private fun startForegroundLoop(app: NaPlannerApp) {
        ensureChannel()
        val notification = baseNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        // Ambient sound (best effort — no asset bundled, silence on failure).
        scope.launch {
            val settings = app.container.focusSettings.current()
            if (settings.sound != FocusSound.SILENCE) startSound(settings.sound)
        }

        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val repo = app.container.focusRepository
                val session = repo.activeSession() ?: break
                val pauseStart = app.container.focusSettings.pauseStartedAt()
                val state = FocusEngine.liveState(session, System.currentTimeMillis(), pauseStart)

                if (state.isFinished && session.status == FocusStatus.RUNNING) {
                    // Auto-complete the session and notify.
                    repo.finishSession(session.id, completed = true)
                    val settings = app.container.focusSettings.current()
                    if (settings.notifyOnFinish) {
                        notifyDone(app, session.taskTitle, state.focusElapsedMillis)
                    }
                    val autoChain = when (session.type) {
                        FocusSessionType.POMODORO -> settings.autoStartBreak
                        FocusSessionType.BREAK -> settings.autoStartNextSession
                        else -> false
                    }
                    if (autoChain) {
                        val isAfterPomodoro = session.type == FocusSessionType.POMODORO
                        val nextMinutes = if (isAfterPomodoro) {
                            val completed = app.container.focusSettings.completedPomodoros()
                            FocusEngine.nextBreak(
                                completed,
                                settings.shortBreakMinutes,
                                settings.longBreakMinutes,
                                settings.sessionsBeforeLongBreak
                            ).minutes
                        } else {
                            settings.focusMinutes
                        }
                        repo.startSession(
                            taskId = null,
                            taskTitle = getString(
                                if (isAfterPomodoro) R.string.focus_break
                                else R.string.focus_no_task
                            ),
                            categoryId = null,
                            plannedMinutes = nextMinutes,
                            type = if (isAfterPomodoro) FocusSessionType.BREAK
                                   else FocusSessionType.POMODORO
                        )
                    } else {
                        stopForegroundCompat()
                        stopSelf()
                        break
                    }
                } else {
                    updateNotification(state.session.taskTitle, state.remainingMillis)
                    val sec = state.remainingMillis / 1000
                    // Focus widget every tick; the other widgets only once a
                    // minute — updating all of them each second was a battery drain.
                    if (sec % 60 == 0L) {
                        app.container.widgetUpdater.updateAll()
                    } else {
                        app.container.widgetUpdater.updateFocusWidget()
                    }
                }
                delay(1000)
            }
        }
    }

    private fun baseNotification(): android.app.Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.focus_notif_title))
            .setContentText(getString(R.string.focus_active_banner))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 200, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun updateNotification(taskTitle: String, remaining: Long) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val body = getString(R.string.focus_notif_body, taskTitle, FocusEngine.formatClock(remaining))
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.focus_notif_title))
                .setContentText(body)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this, 200, Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .build()
        )
    }

    private fun notifyDone(app: NaPlannerApp, taskTitle: String, focusMillis: Long) {
        val helper = com.naplanner.app.data.notification.NotificationHelper(applicationContext)
        helper.ensureChannels()
        val minutes = (focusMillis / 60000L).toInt()
        val body = getString(R.string.focus_notif_done_body, "${minutes}min")
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(
            41001,
            NotificationCompat.Builder(this, "focus_service")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.focus_notif_done_title))
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this, 200, Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .build()
        )
    }

    private fun startSound(sound: FocusSound) {
        try {
            stopSound()
            // Ambient sounds are optional; without bundled assets this is a
            // no-op so the session still runs in silence.
            val resId = when (sound) {
                FocusSound.RAIN -> 0
                FocusSound.WHITE_NOISE -> 0
                FocusSound.NATURE -> 0
                FocusSound.FIREPLACE -> 0
                FocusSound.SILENCE -> 0
            }
            if (resId == 0) return
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                setDataSource(applicationContext, Uri.parse("android.resource://${packageName}/$resId"))
                prepare()
                start()
            }
        } catch (e: Exception) {
            // Sound is a nice-to-have; never fail the session because of it.
        }
    }

    private fun stopSound() {
        player?.let {
            try {
                if (it.isPlaying) it.stop()
            } catch (e: Exception) {
            }
            it.release()
        }
        player = null
    }

    private fun stopForegroundCompat() {
        stopSound()
        ticker?.cancel()
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
    }

    override fun onDestroy() {
        stopSound()
        ticker?.cancel()
        super.onDestroy()
    }
}
