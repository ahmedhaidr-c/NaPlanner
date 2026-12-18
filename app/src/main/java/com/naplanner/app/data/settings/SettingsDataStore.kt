package com.naplanner.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.naplanner.app.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.naplannerStore by preferencesDataStore("naplanner_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val AVATAR = stringPreferencesKey("avatar_path")
        val THEME = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val REMINDERS = booleanPreferencesKey("reminders_enabled")
        val DAILY_REPORT = booleanPreferencesKey("daily_report_enabled")
        val ACH_NOTIF = booleanPreferencesKey("achievement_notifications")
        val REPORT_MINUTES = intPreferencesKey("daily_report_minutes")
        val WEEK_START = stringPreferencesKey("week_start")
        val CALENDAR = stringPreferencesKey("calendar_system")
    }

    val flow: Flow<AppSettings> = context.naplannerStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            AppSettings(
                userName = p[Keys.USER_NAME] ?: "",
                avatarPath = p[Keys.AVATAR] ?: "",
                themeMode = p[Keys.THEME] ?: "system",
                language = p[Keys.LANGUAGE] ?: "system",
                remindersEnabled = p[Keys.REMINDERS] ?: true,
                dailyReportEnabled = p[Keys.DAILY_REPORT] ?: true,
                achievementsNotifications = p[Keys.ACH_NOTIF] ?: true,
                dailyReportMinutes = p[Keys.REPORT_MINUTES] ?: 1260,
                weekStart = p[Keys.WEEK_START] ?: "sat",
                calendarSystem = p[Keys.CALENDAR] ?: "gregorian"
            )
        }

    suspend fun current(): AppSettings = flow.first()

    suspend fun setUserName(value: String) {
        context.naplannerStore.edit { it[Keys.USER_NAME] = value }
    }

    suspend fun setAvatar(path: String) {
        context.naplannerStore.edit { it[Keys.AVATAR] = path }
    }

    suspend fun setThemeMode(value: String) {
        context.naplannerStore.edit { it[Keys.THEME] = value }
    }

    suspend fun setLanguage(value: String) {
        context.naplannerStore.edit { it[Keys.LANGUAGE] = value }
    }

    suspend fun setRemindersEnabled(value: Boolean) {
        context.naplannerStore.edit { it[Keys.REMINDERS] = value }
    }

    suspend fun setDailyReportEnabled(value: Boolean) {
        context.naplannerStore.edit { it[Keys.DAILY_REPORT] = value }
    }

    suspend fun setAchievementsNotifications(value: Boolean) {
        context.naplannerStore.edit { it[Keys.ACH_NOTIF] = value }
    }

    suspend fun setDailyReportMinutes(value: Int) {
        context.naplannerStore.edit { it[Keys.REPORT_MINUTES] = value }
    }

    suspend fun setWeekStart(value: String) {
        context.naplannerStore.edit { it[Keys.WEEK_START] = value }
    }

    suspend fun setCalendarSystem(value: String) {
        context.naplannerStore.edit { it[Keys.CALENDAR] = value }
    }
}
