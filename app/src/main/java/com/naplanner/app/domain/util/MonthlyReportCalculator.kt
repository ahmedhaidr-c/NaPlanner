package com.naplanner.app.domain.util

import com.naplanner.app.domain.model.CategoryMonthStat
import com.naplanner.app.domain.model.MonthHighlight
import com.naplanner.app.domain.model.MonthInsights
import com.naplanner.app.domain.model.MonthReport
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Pure monthly-report math. All inputs are fetched by the caller (repository);
 * this object never touches the DB so every rule is unit-testable.
 *
 * Rules:
 *  - "Due" excludes CANCELLED and POSTPONED occurrences (same rule as the
 *    ProductivityCalculator, so month numbers match the analytics screens).
 *  - Overdue = PENDING occurrences whose day/time already passed at the end
 *    of the month window.
 *  - Insights are only produced when the data actually supports them; every
 *    unsupported insight stays null and the UI hides it.
 *  - A day is "active" when at least one occurrence was completed on it.
 */
object MonthlyReportCalculator {

    const val MIN_TASKS_FOR_DAY_INSIGHT = 5
    const val DAILY_GOAL_RATE = 0.8f

    fun monthWindow(year: Int, month: Int): Pair<Long, Long> {
        val ym = YearMonth.of(year, month)
        return ym.atDay(1).toEpochDay() to ym.atEndOfMonth().toEpochDay()
    }

    fun monthLength(year: Int, month: Int): Int = YearMonth.of(year, month).lengthOfMonth()

    /**
     * @param occurrences all occurrences overlapping the month (caller fetches
     *        a small buffer around the window for streak context if desired).
     * @param focusMinutesByDay focus minutes keyed by epochDay.
     * @param categoryStats pre-computed per-category stats for the month.
     * @param completedDays days (epochDay) with at least one completion, for streaks.
     */
    fun compute(
        year: Int,
        month: Int,
        occurrences: List<Occurrence>,
        focusMinutesByDay: Map<Long, Int>,
        categoryStats: List<CategoryMonthStat>,
        completedDays: List<Long>,
        goalsAchieved: Int,
        weeklyGoalsAchieved: Int,
        previousMonthRate: Float?,
        previousAvgCompletionMinutes: Float?,
        failureReasons: Map<String, Int>,
        today: Long,
        nowMinutes: Int,
        locale: Locale,
        weekStartKey: String
    ): MonthReport {
        val (from, to) = monthWindow(year, month)
        val monthEndAsToday = minOf(today, to)
        val inMonth = occurrences.filter { it.epochDay in from..to }
        val counted = inMonth.filter { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
        val completed = counted.filter { it.status == OccurrenceStatus.COMPLETED }
        val incomplete = counted.count { it.status != OccurrenceStatus.COMPLETED }
        val overdue = counted.count { ProductivityCalculator.isOverdue(it, monthEndAsToday, nowMinutes) }
        val postponed = inMonth.count { it.status == OccurrenceStatus.POSTPONED }

        // Daily series: one entry per calendar day of the month (also future
        // days, with rate 0 — the caller decides how to display them).
        val daily = (from..to).map { day ->
            val dayOcc = inMonth.filter { it.epochDay == day }
            val due = dayOcc.count { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
            val done = dayOcc.count { it.status == OccurrenceStatus.COMPLETED }
            val rate = if (due == 0) 0f else done.toFloat() / due
            day to rate
        }

        val activeDays = completed.map { it.epochDay }.distinct().count()

        // Average of daily rates over days that actually had tasks.
        val ratesWithDue = (from..to).mapNotNull { day ->
            val dayOcc = inMonth.filter { it.epochDay == day }
            val due = dayOcc.count { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
            if (due == 0) null
            else {
                val done = dayOcc.count { it.status == OccurrenceStatus.COMPLETED }
                done.toFloat() / due
            }
        }
        val avgDaily = if (ratesWithDue.isEmpty()) 0f else ratesWithDue.average().toFloat()

        // Weekly buckets aligned to the user's week start: the first bucket
        // begins at the week-start day on or before the 1st of the month, so
        // bucket boundaries match real calendar weeks (not arbitrary 7-day
        // chunks starting at the 1st).
        val weekStartDow = DateUtils.weekStartDow(weekStartKey)
        val weekly = mutableListOf<Pair<String, Float>>()
        val weeklyDue = mutableListOf<Int>()
        var cursor = LocalDate.ofEpochDay(from)
        while (cursor.dayOfWeek != weekStartDow) cursor = cursor.minusDays(1)
        var weekIndex = 1
        while (cursor.toEpochDay() <= to) {
            val wFrom = maxOf(cursor.toEpochDay(), from)
            val wTo = minOf(cursor.plusDays(6).toEpochDay(), to)
            val wOcc = inMonth.filter { it.epochDay in wFrom..wTo }
            val wDue = wOcc.count { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
            val wDone = wOcc.count { it.status == OccurrenceStatus.COMPLETED }
            weekly.add(String.format(locale, "%d", weekIndex) to (if (wDue == 0) 0f else wDone.toFloat() / wDue))
            weeklyDue.add(wDue)
            weekIndex++
            cursor = cursor.plusDays(7)
        }

        val statusDist = OccurrenceStatus.values().associateWith { s ->
            inMonth.count { it.status == s }
        }.filterValues { it > 0 }

        val focusMinutes = focusMinutesByDay.values.sum()

        // Streak over the full completion history restricted to <= month end.
        val cappedDays = completedDays.filter { it <= to }
        // The month report anchors the "current" run at the month's last
        // completed day — the streak as it stood at the end of the month's
        // activity — not at the calendar month end.
        val streakAnchor = cappedDays.maxOrNull() ?: monthEndAsToday
        val streak = StreakCalculator.compute(cappedDays, streakAnchor)

        // ===== Insights (only where data supports them) =====
        val eligible = (from..to).mapNotNull { day ->
            val dayOcc = inMonth.filter { it.epochDay == day }
            val due = dayOcc.count { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
            if (due < MIN_TASKS_FOR_DAY_INSIGHT) null
            else Triple(day, due, dayOcc.count { it.status == OccurrenceStatus.COMPLETED })
        }
        val mostProductive = eligible.maxByOrNull { (_, due, done) -> done.toFloat() / due }
        val leastProductive = eligible.minByOrNull { (_, due, done) -> done.toFloat() / due }

        val bestWeek = weekly.indices.filter { weeklyDue[it] >= MIN_TASKS_FOR_DAY_INSIGHT }
            .maxByOrNull { weekly[it].second }

        val topCategoryByTasks = categoryStats.maxByOrNull { it.tasksCompleted }?.takeIf { it.tasksCompleted > 0 }?.name
        val topCategoryByFocus = categoryStats.maxByOrNull { it.focusMinutes }?.takeIf { it.focusMinutes > 0 }?.name

        val goalDays = ratesWithDue.count { it >= DAILY_GOAL_RATE }

        val vsPrev = previousMonthRate?.let { prev ->
            val cur = if (counted.isEmpty()) 0f else completed.size.toFloat() / counted.size
            (cur - prev) * 100f
        }

        val topReason = failureReasons.maxByOrNull { it.value }?.key?.takeIf { failureReasons.values.sum() > 0 }

        val avgCompletion = if (completed.isEmpty()) null else completed.map { it.actualMinutes }.average().toFloat()
        // Trend = (current - previous) / previous — a positive value means
        // the average completion time got longer.
        val avgTrend = if (previousAvgCompletionMinutes != null && previousAvgCompletionMinutes > 0f && avgCompletion != null) {
            (avgCompletion - previousAvgCompletionMinutes) / previousAvgCompletionMinutes * 100f
        } else null

        // ===== Highlights =====
        val perfectDays = daily.count { (day, rate) ->
            val dayOcc = inMonth.filter { it.epochDay == day }
            val due = dayOcc.count { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
            due >= 5 && rate >= 0.999f
        }
        val highlight = MonthHighlight(
            completedTasks = completed.size,
            focusMinutes = focusMinutes,
            weeklyGoalsAchieved = weeklyGoalsAchieved,
            longestStreak = streak.longest,
            perfectDays = perfectDays,
            bestDayRate = eligible.maxOfOrNull { (_, due, done) -> done.toFloat() / due } ?: 0f
        )

        return MonthReport(
            year = year,
            month = month,
            totalTasks = counted.size,
            completedTasks = completed.size,
            incompleteTasks = incomplete,
            overdueTasks = overdue,
            postponedTasks = postponed,
            completionRate = if (counted.isEmpty()) 0f else completed.size.toFloat() / counted.size,
            avgDailyProductivity = avgDaily,
            focusMinutes = focusMinutes,
            goalsAchieved = goalsAchieved,
            currentStreak = streak.current,
            longestStreak = streak.longest,
            dailyRates = daily,
            weeklyRates = weekly,
            statusDistribution = statusDist,
            categoryStats = categoryStats,
            activeDays = activeDays,
            goalDaysCount = goalDays,
            insights = MonthInsights(
                mostProductiveDay = mostProductive?.first,
                leastProductiveDay = leastProductive?.first,
                bestWeekLabel = bestWeek?.let { (it + 1).toString() },
                topCategoryByTasks = topCategoryByTasks,
                topCategoryByFocus = topCategoryByFocus,
                goalTargetDays = if (ratesWithDue.isEmpty()) null else goalDays,
                vsPreviousMonthDelta = vsPrev,
                topFailureReason = topReason,
                avgCompletionMinutesTrend = avgTrend
            ),
            monthHighlight = highlight
        )
    }
}
