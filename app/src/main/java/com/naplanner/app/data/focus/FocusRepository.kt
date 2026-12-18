package com.naplanner.app.data.focus

import com.naplanner.app.data.local.dao.FocusDao
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.entity.FocusInterruptionEntity
import com.naplanner.app.data.local.entity.FocusSessionEntity
import com.naplanner.app.data.local.entity.toDomain
import com.naplanner.app.domain.model.DistractionReason
import com.naplanner.app.domain.model.FocusSession
import com.naplanner.app.domain.model.FocusSessionType
import com.naplanner.app.domain.model.FocusSettings
import com.naplanner.app.domain.model.FocusStats
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.FocusEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Coordinates focus sessions with the DB and the pause marker in DataStore.
 * The source of truth for elapsed time is ALWAYS System.currentTimeMillis();
 * UI tickers only re-render. That keeps the timer correct after app kills,
 * screen-off and reboots.
 */
class FocusRepository(
    private val dao: FocusDao,
    private val metaDao: MetaDao? = null,
    private val settingsStore: FocusSettingsStore? = null
) {

    // ============================================================
    // Session lifecycle
    // ============================================================

    /** Starts a new session; refuses while another one is active. */
    suspend fun startSession(
        taskId: Long?,
        taskTitle: String,
        categoryId: Long?,
        plannedMinutes: Int,
        type: FocusSessionType
    ): FocusSession? {
        if (dao.activeSession() != null) return null
        val now = System.currentTimeMillis()
        val day = DateUtils.todayEpochDay()
        val minuteOfDay = DateUtils.nowMinutes()
        val entity = FocusSessionEntity(
            taskId = taskId,
            taskTitle = taskTitle,
            categoryId = categoryId,
            plannedMinutes = plannedMinutes,
            type = type,
            startedAt = now,
            status = FocusStatus.RUNNING,
            startedAtEpochDay = day,
            startedAtMinuteOfDay = minuteOfDay
        )
        val id = dao.insertSession(entity)
        settingsStore?.setPauseStartedAt(null)
        return dao.sessionById(id)?.toDomain()
    }

    suspend fun activeSession(): FocusSession? = dao.activeSession()?.toDomain()

    fun observeActiveSession(): Flow<FocusSession?> =
        dao.observeActiveSession().map { it?.toDomain() }

    fun observeSession(id: Long): Flow<FocusSession?> =
        dao.observeSession(id).map { it?.toDomain() }

    fun observeRecentSessions(): Flow<List<FocusSession>> =
        dao.observeRecentSessions().map { list -> list.map { it.toDomain() } }

    suspend fun sessionById(id: Long): FocusSession? = dao.sessionById(id)?.toDomain()

    suspend fun pause(sessionId: Long): FocusSession? {
        val s = dao.sessionById(sessionId) ?: return null
        if (s.status != FocusStatus.RUNNING) return s.toDomain()
        val now = System.currentTimeMillis()
        val updated = FocusEngine.pauseValues(s.toDomain(), now, null).let {
            it.toEntity()
        }
        dao.updateSession(updated)
        settingsStore?.setPauseStartedAt(now)
        return dao.sessionById(sessionId)?.toDomain()
    }

    suspend fun resume(sessionId: Long): FocusSession? {
        val s = dao.sessionById(sessionId) ?: return null
        if (s.status != FocusStatus.PAUSED) return s.toDomain()
        val pauseStart = settingsStore?.pauseStartedAt()
        val now = System.currentTimeMillis()
        val updated = FocusEngine.resumeValues(s.toDomain(), now, pauseStart).toEntity()
        dao.updateSession(updated)
        settingsStore?.setPauseStartedAt(null)
        return dao.sessionById(sessionId)?.toDomain()
    }

    /** Ends the session. [completed]=true marks it COMPLETED, else CANCELLED.
     * Idempotent: a session that is already finished is returned untouched so
     * a double tap (or the service racing the UI) cannot increment the
     * pomodoro counter twice or rewrite endedAt. */
    suspend fun finishSession(sessionId: Long, completed: Boolean): FocusSession? {
        val s = dao.sessionById(sessionId) ?: return null
        if (s.status != FocusStatus.RUNNING && s.status != FocusStatus.PAUSED) {
            return s.toDomain()
        }
        val pauseStart = settingsStore?.pauseStartedAt()
        val now = System.currentTimeMillis()
        val updated = FocusEngine.finishValues(s.toDomain(), now, pauseStart, completed).toEntity()
        dao.updateSession(updated)
        settingsStore?.setPauseStartedAt(null)
        if (completed && s.type == FocusSessionType.POMODORO) {
            settingsStore?.incrementPomodoro()
        }
        return dao.sessionById(sessionId)?.toDomain()
    }

    /** True when the session hit its planned focus time (used to auto-complete). */
    suspend fun isTimeUp(sessionId: Long): Boolean {
        val s = dao.sessionById(sessionId) ?: return false
        val pauseStart = settingsStore?.pauseStartedAt()
        val state = FocusEngine.liveState(s.toDomain(), System.currentTimeMillis(), pauseStart)
        return state.isFinished
    }

    // ============================================================
    // Distractions
    // ============================================================

    suspend fun logInterruption(sessionId: Long, reason: DistractionReason, note: String): Boolean {
        val s = dao.sessionById(sessionId) ?: return false
        dao.insertInterruption(
            FocusInterruptionEntity(
                sessionId = sessionId,
                reason = reason.name,
                note = note,
                atMillis = System.currentTimeMillis()
            )
        )
        dao.updateSession(s.copy(interruptionCount = s.interruptionCount + 1))
        return true
    }

    suspend fun interruptionsOf(sessionId: Long): List<FocusInterruptionEntity> =
        dao.interruptionsOf(sessionId)

    // ============================================================
    // Analytics
    // ============================================================

    suspend fun stats(settings: FocusSettings, weekStartKey: String): FocusStats {
        val today = DateUtils.todayEpochDay()

        val all = dao.allSessions()
        val completedOnly = all.filter { it.status == FocusStatus.COMPLETED }

        val totalMs = completedOnly.sumOf { it.focusMillis }
        val dailyMs = completedOnly.filter { it.startedAtEpochDay == today }.sumOf { it.focusMillis }

        val (ws, _) = com.naplanner.app.domain.util.DateUtils.weekRange(LocalDate.now(), weekStartKey)
        val weeklyMs = completedOnly.filter { it.startedAtEpochDay >= ws.toEpochDay() }.sumOf { it.focusMillis }
        val monthlyMs = completedOnly.filter {
            LocalDate.ofEpochDay(it.startedAtEpochDay).monthValue == LocalDate.now().monthValue &&
                LocalDate.ofEpochDay(it.startedAtEpochDay).year == LocalDate.now().year
        }.sumOf { it.focusMillis }

        val avgMin = if (completedOnly.isEmpty()) 0f
        else completedOnly.map { it.focusMillis / 60000f }.average().toFloat()
        val longestMin = completedOnly.maxOfOrNull { (it.focusMillis / 60000L).toInt() } ?: 0

        val interrupted = all.count { it.status == FocusStatus.CANCELLED || it.interruptionCount > 0 }

        // Most productive hour: bucket session starts by hour of day.
        val peakHour = completedOnly
            .groupBy { it.startedAtMinuteOfDay / 60 }
            .maxByOrNull { (_, list) -> list.sumOf { it.focusMillis } }
            ?.key

        val catNames: Map<Long, String> = metaDao?.categories().orEmpty()
            .associate { it.id to it.name }
        val byCategory = completedOnly.filter { it.categoryId != null }
            .groupBy { it.categoryId }
            .map { (cat, list) -> (catNames[cat ?: 0L] ?: "#$cat") to list.sumOf { it.focusMillis } }
            .sortedByDescending { it.second }

        // Last 14 days series for the chart.
        val series = (today - 13..today).map { day ->
            day to completedOnly.filter { it.startedAtEpochDay == day }
                .sumOf { it.focusMillis } / 60000f
        }

        return FocusStats(
            totalFocusMillis = totalMs,
            dailyFocusMillis = dailyMs,
            weeklyFocusMillis = weeklyMs,
            monthlyFocusMillis = monthlyMs,
            avgSessionMinutes = avgMin,
            completedSessions = completedOnly.size,
            interruptedSessions = interrupted,
            longestSessionMinutes = longestMin,
            mostProductiveHour = peakHour,
            byCategory = byCategory,
            dailySeries = series
        )
    }

    suspend fun sessionsBetween(from: Long, to: Long): List<FocusSession> =
        dao.sessionsBetween(from, to).map { it.toDomain() }

    suspend fun sessionsOfTask(taskId: Long): List<FocusSession> =
        dao.sessionsOfTask(taskId).map { it.toDomain() }

    // ---------- helpers ----------

    private fun FocusSession.toEntity(): FocusSessionEntity = FocusSessionEntity(
        id = id, taskId = taskId, taskTitle = taskTitle, categoryId = categoryId,
        plannedMinutes = plannedMinutes, type = type, startedAt = startedAt,
        endedAt = endedAt, focusMillis = focusMillis, pauseMillis = pauseMillis,
        status = status, interruptionCount = interruptionCount, pomodoroIndex = pomodoroIndex,
        startedAtEpochDay = startedAtEpochDay, startedAtMinuteOfDay = startedAtMinuteOfDay
    )

    /** Formats epoch ms as a readable local time, e.g. "14:30".
     * Locale.ROOT keeps Latin digits — matching FocusEngine.formatClock. */
    fun formatStartAt(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
            .let { String.format(java.util.Locale.ROOT, "%02d:%02d", it.hour, it.minute) }
}
