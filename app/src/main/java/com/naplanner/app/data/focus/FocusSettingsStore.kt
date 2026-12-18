package com.naplanner.app.data.focus

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.naplanner.app.domain.model.FocusSettings
import com.naplanner.app.domain.model.FocusSound
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.focusStore by preferencesDataStore("naplanner_focus_settings")

/** Focus-mode preferences (Pomodoro durations, sounds, behavior). */
class FocusSettingsStore(private val context: Context) {

    private object Keys {
        val FOCUS_MIN = intPreferencesKey("focus_minutes")
        val SHORT_BREAK = intPreferencesKey("short_break")
        val LONG_BREAK = intPreferencesKey("long_break")
        val SESSIONS_BEFORE_LONG = intPreferencesKey("sessions_before_long")
        val AUTO_BREAK = booleanPreferencesKey("auto_start_break")
        val AUTO_NEXT = booleanPreferencesKey("auto_start_next")
        val SOUND = stringPreferencesKey("focus_sound")
        val HAPTIC = booleanPreferencesKey("haptic_feedback")
        val KEEP_SCREEN = booleanPreferencesKey("keep_screen_on")
        val NOTIFY_FINISH = booleanPreferencesKey("notify_on_finish")
        val PAUSE_STARTED_AT = stringPreferencesKey("pause_started_at") // epoch ms, "" when running
        val COMPLETED_COUNT = intPreferencesKey("completed_pomodoros")
    }

    val flow: Flow<FocusSettings> = context.focusStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            FocusSettings(
                focusMinutes = p[Keys.FOCUS_MIN] ?: 25,
                shortBreakMinutes = p[Keys.SHORT_BREAK] ?: 5,
                longBreakMinutes = p[Keys.LONG_BREAK] ?: 15,
                sessionsBeforeLongBreak = p[Keys.SESSIONS_BEFORE_LONG] ?: 4,
                autoStartBreak = p[Keys.AUTO_BREAK] ?: false,
                autoStartNextSession = p[Keys.AUTO_NEXT] ?: false,
                sound = FocusSound.values().firstOrNull { it.name == p[Keys.SOUND] } ?: FocusSound.SILENCE,
                hapticFeedback = p[Keys.HAPTIC] ?: true,
                keepScreenOn = p[Keys.KEEP_SCREEN] ?: false,
                notifyOnFinish = p[Keys.NOTIFY_FINISH] ?: true
            )
        }

    suspend fun current(): FocusSettings = flow.first()

    suspend fun setFocusMinutes(v: Int) = context.focusStore.edit { it[Keys.FOCUS_MIN] = v }
    suspend fun setShortBreak(v: Int) = context.focusStore.edit { it[Keys.SHORT_BREAK] = v }
    suspend fun setLongBreak(v: Int) = context.focusStore.edit { it[Keys.LONG_BREAK] = v }
    suspend fun setSessionsBeforeLong(v: Int) = context.focusStore.edit { it[Keys.SESSIONS_BEFORE_LONG] = v }
    suspend fun setAutoStartBreak(v: Boolean) = context.focusStore.edit { it[Keys.AUTO_BREAK] = v }
    suspend fun setAutoStartNext(v: Boolean) = context.focusStore.edit { it[Keys.AUTO_NEXT] = v }
    suspend fun setSound(v: FocusSound) = context.focusStore.edit { it[Keys.SOUND] = v.name }
    suspend fun setHaptic(v: Boolean) = context.focusStore.edit { it[Keys.HAPTIC] = v }
    suspend fun setKeepScreenOn(v: Boolean) = context.focusStore.edit { it[Keys.KEEP_SCREEN] = v }
    suspend fun setNotifyFinish(v: Boolean) = context.focusStore.edit { it[Keys.NOTIFY_FINISH] = v }

    // ---------- Live pause marker (survives process death) ----------
    /** Epoch-ms when the current pause began; null when running. */
    val pauseStartedAtFlow: Flow<Long?> = context.focusStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            p[Keys.PAUSE_STARTED_AT]?.takeIf { it.isNotBlank() }?.toLongOrNull()
        }

    suspend fun setPauseStartedAt(at: Long?) {
        context.focusStore.edit { it[Keys.PAUSE_STARTED_AT] = at?.toString() ?: "" }
    }

    suspend fun pauseStartedAt(): Long? = pauseStartedAtFlow.first()

    // ---------- Pomodoro cycle counter ----------
    val completedPomodorosFlow: Flow<Int> = context.focusStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p -> p[Keys.COMPLETED_COUNT] ?: 0 }

    suspend fun completedPomodoros(): Int = completedPomodorosFlow.first()

    suspend fun incrementPomodoro() {
        context.focusStore.edit { it[Keys.COMPLETED_COUNT] = (it[Keys.COMPLETED_COUNT] ?: 0) + 1 }
    }

    suspend fun resetPomodoroCount() {
        context.focusStore.edit { it[Keys.COMPLETED_COUNT] = 0 }
    }
}
