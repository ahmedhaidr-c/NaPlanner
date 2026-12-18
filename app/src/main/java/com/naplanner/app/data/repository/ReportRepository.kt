package com.naplanner.app.data.repository

import com.naplanner.app.data.local.dao.FocusDao
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.ReportDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.entity.MonthlyReflectionEntity
import com.naplanner.app.data.local.entity.toDomain
import com.naplanner.app.domain.model.CategoryMonthStat
import com.naplanner.app.domain.model.MonthlyReflection
import com.naplanner.app.domain.model.MonthReport
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.MonthlyReportCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.util.Locale

/**
 * Builds the Monthly Life Report from real DB data and stores monthly
 * reflections. All math lives in MonthlyReportCalculator (pure + tested);
 * this repository only fetches and assembles inputs.
 */
class ReportRepository(
    private val reportDao: ReportDao,
    private val taskDao: TaskDao,
    private val metaDao: MetaDao,
    private val focusDao: FocusDao,
    private val weekStartKey: suspend () -> String = { "sat" }
) {

    // ---------- Reflections ----------
    fun observeReflections(): Flow<List<MonthlyReflection>> =
        reportDao.observeReflections().map { list -> list.map { it.toDomain() } }

    fun observeReflection(year: Int, month: Int): Flow<MonthlyReflection?> =
        reportDao.observeReflection(year, month).map { it?.toDomain() }

    suspend fun saveReflection(r: MonthlyReflection) {
        reportDao.upsertReflection(
            MonthlyReflectionEntity(
                year = r.year, month = r.month, wentWell = r.wentWell, toImprove = r.toImprove,
                biggestAchievement = r.biggestAchievement, biggestChallenge = r.biggestChallenge,
                nextMonthGoals = r.nextMonthGoals, updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun reflection(year: Int, month: Int): MonthlyReflection? =
        reportDao.reflectionFor(year, month)?.toDomain()

    // ---------- Report computation ----------
    suspend fun monthReport(year: Int, month: Int): MonthReport = withContext(Dispatchers.IO) {
        val locale = Locale.getDefault()
        val weekStart = weekStartKey()
        val (from, to) = MonthlyReportCalculator.monthWindow(year, month)

        val occurrences = taskDao.occurrencesBetween(from, to).map { it.toDomain() }
        val today = DateUtils.todayEpochDay()
        val nowMinutes = DateUtils.nowMinutes()

        // Focus minutes per day inside the month (sum FIRST, then divide —
        // dividing per session loses up to 59s of every session).
        val sessions = focusDao.sessionsBetween(from, to)
        val focusByDay = sessions.groupBy { it.startedAtEpochDay }
            .mapValues { (_, list) -> (list.sumOf { it.focusMillis } / 60000L).toInt() }

        // Category stats: completions and focus minutes per category.
        val catById = metaDao.categories().associateBy { it.id }
        val completedByCategory = occurrences
            .filter { it.status == OccurrenceStatus.COMPLETED }
            .groupBy { taskDao.taskById(it.taskId)?.categoryId }
        val focusByCategory = sessions.filter { it.categoryId != null }
            .groupBy { it.categoryId }
        val categoryStats = (catById.keys + completedByCategory.keys + focusByCategory.keys)
            .filterNotNull()
            .distinct()
            .map { id ->
                val c = catById[id]
                CategoryMonthStat(
                    categoryId = id,
                    name = c?.name ?: "",
                    colorHex = c?.colorHex ?: "#2563EB",
                    tasksCompleted = completedByCategory[id]?.size ?: 0,
                    focusMinutes = ((focusByCategory[id]?.sumOf { it.focusMillis } ?: 0L) / 60000L).toInt()
                )
            }

        val completedDays = taskDao.completedDaysList()
        val goals = metaDao.exportGoalsAll()
        val goalsAchieved = goals.count {
            it.status == com.naplanner.app.domain.model.GoalStatus.ACHIEVED && it.createdAtEpochDay in from..to
        }
        val weeklyGoalsAchieved = goals.count {
            it.status == com.naplanner.app.domain.model.GoalStatus.ACHIEVED &&
                it.type == com.naplanner.app.domain.model.GoalType.WEEKLY &&
                it.createdAtEpochDay in from..to
        }

        // Previous month comparison inputs.
        val prev = YearMonth.of(year, month).minusMonths(1)
        val (pFrom, pTo) = MonthlyReportCalculator.monthWindow(prev.year, prev.monthValue)
        val prevOcc = taskDao.occurrencesBetween(pFrom, pTo).map { it.toDomain() }
        val prevCounted = prevOcc.filter {
            it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED
        }
        val prevRate = if (prevCounted.isEmpty()) null
        else prevCounted.count { it.status == OccurrenceStatus.COMPLETED }.toFloat() / prevCounted.size
        val prevCompletedMinutes = prevOcc.filter { it.status == OccurrenceStatus.COMPLETED }
            .map { it.actualMinutes }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

        // Failure reasons from review items in the month.
        val reviewItems = metaDao.exportReviewItemsBetween(from, to)
        val failureCounts = reviewItems.filter { it.reasonIndex >= 0 }
            .groupingBy { it.reasonIndex.toString() }
            .eachCount()

        MonthlyReportCalculator.compute(
            year = year,
            month = month,
            occurrences = occurrences,
            focusMinutesByDay = focusByDay,
            categoryStats = categoryStats,
            completedDays = completedDays,
            goalsAchieved = goalsAchieved,
            weeklyGoalsAchieved = weeklyGoalsAchieved,
            previousMonthRate = prevRate,
            previousAvgCompletionMinutes = prevCompletedMinutes,
            failureReasons = failureCounts,
            today = today,
            nowMinutes = nowMinutes,
            locale = locale,
            weekStartKey = weekStart
        )
    }

    /** Months that have any data (for the "past reports" picker). */
    suspend fun monthsWithData(): List<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val days = taskDao.completedDaysList()
        days.map { DateUtils.localDate(it) }
            .map { it.year to it.monthValue }
            .distinct()
            .sortedByDescending { it.first * 12 + it.second }
    }
}
