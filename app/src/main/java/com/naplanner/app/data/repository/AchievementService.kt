package com.naplanner.app.data.repository

import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.domain.util.AchievementKeys
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.StreakCalculator
import java.time.LocalDate

/**
 * Evaluates achievement rules against real data and persists newly unlocked
 * keys. Returns the keys unlocked by THIS evaluation so callers can notify.
 */
class AchievementService(
    private val taskDao: TaskDao,
    private val metaDao: MetaDao,
    private val weekStartKey: suspend () -> String = { "sat" }
) {

    suspend fun evaluate(): List<String> {
        val today = DateUtils.todayEpochDay()
        val unlocked = metaDao.unlockedKeys().toHashSet()
        val newKeys = mutableListOf<String>()

        val totalCompleted = taskDao.totalCompletedCount()
        val streaks = StreakCalculator.compute(taskDao.completedDaysList(), today)
        val rows = taskDao.dayCountRows(0L, today)

        suspend fun unlock(key: String, condition: Boolean) {
            if (condition && !unlocked.contains(key)) {
                metaDao.upsertAchievement(
                    com.naplanner.app.data.local.entity.AchievementEntity(key = key, unlockedAt = System.currentTimeMillis())
                )
                newKeys.add(key)
            }
        }

        unlock(AchievementKeys.FIRST_TASK, totalCompleted >= 1)
        unlock(AchievementKeys.TASKS_10, totalCompleted >= 10)
        unlock(AchievementKeys.TASKS_100, totalCompleted >= 100)
        unlock(AchievementKeys.STREAK_7, streaks.longest >= 7)
        unlock(AchievementKeys.STREAK_30, streaks.longest >= 30)
        unlock(AchievementKeys.PERFECT_DAY, rows.any { it.due >= 5 && it.completed == it.due })

        // Group rows into REAL weeks (starting at the user's week-start day)
        // instead of arbitrary 7-day chunks from the epoch (which began on a
        // Thursday and ignored the weekStart setting).
        val ws = DateUtils.weekStartDow(weekStartKey())
        fun weekStartOf(epochDay: Long): Long {
            var d = LocalDate.ofEpochDay(epochDay)
            while (d.dayOfWeek != ws) d = d.minusDays(1)
            return d.toEpochDay()
        }
        val weekChampion = rows.groupBy { weekStartOf(it.epochDay) }.values.any { week ->
            val completed = week.sumOf { it.completed }
            val due = week.sumOf { it.due }
            due >= 10 && completed >= 10 && completed.toFloat() / due >= 0.9f
        }
        unlock(AchievementKeys.WEEKLY_CHAMPION, weekChampion)

        val monthChampion = rows.groupBy { LocalDate.ofEpochDay(it.epochDay).let { d -> d.year * 12 + d.monthValue } }
            .values.any { month ->
                val completed = month.sumOf { it.completed }
                val due = month.sumOf { it.due }
                due >= 25 && completed >= 25 && completed.toFloat() / due >= 0.85f
            }
        unlock(AchievementKeys.MONTHLY_MASTER, monthChampion)

        return newKeys
    }
}
