package com.naplanner.app

import com.naplanner.app.domain.model.CategoryMonthStat
import com.naplanner.app.domain.model.MonthReport
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.MonthlyReportCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/**
 * Monthly report math. Covers: month lengths (28/29/30/31), rate rules
 * (cancelled/postponed excluded), insights presence/absence, empty months
 * and comparisons with the previous month.
 */
class MonthlyReportCalculatorTest {

    private val locale = Locale.ENGLISH

    private fun occ(taskId: Long, day: Long, status: OccurrenceStatus, minutes: Int = 30) =
        Occurrence(id = taskId * 1000 + day, taskId = taskId, epochDay = day, status = status, actualMinutes = if (status == OccurrenceStatus.COMPLETED) minutes else 0)

    private fun report(
        year: Int,
        month: Int,
        occurrences: List<Occurrence>,
        focus: Map<Long, Int> = emptyMap(),
        categories: List<CategoryMonthStat> = listOf(
            CategoryMonthStat(1L, "Study", "#2563EB", 5, 120),
            CategoryMonthStat(2L, "Work", "#475569", 3, 60)
        ),
        prevRate: Float? = null,
        today: Long? = null
    ): MonthReport {
        val (from, to) = MonthlyReportCalculator.monthWindow(year, month)
        val todayEpoch = today ?: to // pretend the month just ended
        return MonthlyReportCalculator.compute(
            year = year, month = month,
            occurrences = occurrences,
            focusMinutesByDay = focus,
            categoryStats = categories,
            completedDays = occurrences.filter { it.status == OccurrenceStatus.COMPLETED }.map { it.epochDay },
            goalsAchieved = 2, weeklyGoalsAchieved = 1,
            previousMonthRate = prevRate,
            previousAvgCompletionMinutes = 30f,
            failureReasons = mapOf("3" to 4, "1" to 2),
            today = todayEpoch, nowMinutes = 12 * 60,
            locale = locale, weekStartKey = "sat"
        )
    }

    // ---------- Month windows ----------

    @Test
    fun `month window covers full month`() {
        val (from, to) = MonthlyReportCalculator.monthWindow(2026, 2)
        assertEquals(YearMonth.of(2026, 2).lengthOfMonth(), (to - from + 1).toInt())
        MonthlyReportCalculator.monthWindow(2024, 2).let { (f, t) ->
            assertEquals(29, (t - f + 1).toInt()) // leap year
        }
        MonthlyReportCalculator.monthWindow(2026, 4).let { (f, t) ->
            assertEquals(30, (t - f + 1).toInt())
        }
        MonthlyReportCalculator.monthWindow(2026, 12).let { (f, t) ->
            assertEquals(31, (t - f + 1).toInt())
        }
    }

    @Test
    fun `daily rates list has one entry per day of month`() {
        val r = report(2026, 2, emptyList())
        assertEquals(28, r.dailyRates.size)
        val r31 = report(2026, 12, emptyList())
        assertEquals(31, r31.dailyRates.size)
    }

    // ---------- Counting rules ----------

    @Test
    fun `cancelled and postponed are excluded from due`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 5)
        val occs = listOf(
            occ(1, from, OccurrenceStatus.COMPLETED),
            occ(2, from, OccurrenceStatus.CANCELLED),
            occ(3, from, OccurrenceStatus.POSTPONED),
            occ(4, from, OccurrenceStatus.PENDING)
        )
        val r = report(2026, 5, occs)
        assertEquals(2, r.totalTasks)          // completed + pending
        assertEquals(1, r.completedTasks)
        assertEquals(1, r.incompleteTasks)
        assertEquals(1, r.postponedTasks)
    }

    @Test
    fun `completion rate is completed over due`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 6)
        val occs = listOf(
            occ(1, from, OccurrenceStatus.COMPLETED),
            occ(2, from, OccurrenceStatus.COMPLETED),
            occ(3, from, OccurrenceStatus.PENDING),
            occ(4, from + 1, OccurrenceStatus.CANCELLED)
        )
        val r = report(2026, 6, occs)
        assertEquals(2f / 3f, r.completionRate, 0.0001f)
    }

    // ---------- Insights ----------

    @Test
    fun `most productive day needs at least 5 tasks`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 7)
        // Day 1: 3/3 done but only 3 tasks -> not eligible
        val few = listOf(
            occ(1, from, OccurrenceStatus.COMPLETED),
            occ(2, from, OccurrenceStatus.COMPLETED),
            occ(3, from, OccurrenceStatus.COMPLETED)
        )
        val rFew = report(2026, 7, few)
        assertNull(rFew.insights.mostProductiveDay)

        // Day 2: 5 tasks, 4 done -> eligible
        val many = few + listOf(
            occ(4, from + 1, OccurrenceStatus.COMPLETED),
            occ(5, from + 1, OccurrenceStatus.COMPLETED),
            occ(6, from + 1, OccurrenceStatus.COMPLETED),
            occ(7, from + 1, OccurrenceStatus.COMPLETED),
            occ(8, from + 1, OccurrenceStatus.PENDING)
        )
        val rMany = report(2026, 7, many)
        assertNotNull(rMany.insights.mostProductiveDay)
        assertEquals(from + 1, rMany.insights.mostProductiveDay)
    }

    @Test
    fun `vs previous month delta is percentage points`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 8)
        val occs = listOf(
            occ(1, from, OccurrenceStatus.COMPLETED),
            occ(2, from, OccurrenceStatus.COMPLETED)
        )
        val r = report(2026, 8, occs, prevRate = 0.5f)
        // current = 1.0, previous = 0.5 -> +50 points
        assertEquals(50f, r.insights.vsPreviousMonthDelta!!, 0.001f)
    }

    @Test
    fun `top failure reason is the most frequent one`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 9)
        val r = report(2026, 9, listOf(occ(1, from, OccurrenceStatus.COMPLETED)))
        // failureReasons = {3: 4, 1: 2} -> "3" wins
        assertEquals("3", r.insights.topFailureReason)
    }

    // ---------- Empty months ----------

    @Test
    fun `empty month produces zeros and no insights`() {
        val r = report(2026, 3, emptyList(), categories = emptyList())
        assertEquals(0, r.totalTasks)
        assertEquals(0f, r.completionRate, 0f)
        assertEquals(0, r.focusMinutes)
        assertNull(r.insights.mostProductiveDay)
        assertNull(r.insights.topCategoryByTasks)
        assertNull(r.insights.vsPreviousMonthDelta) // no prev data either
    }

    // ---------- Focus and categories ----------

    @Test
    fun `focus minutes are summed per day`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 10)
        val r = report(2026, 10, emptyList(), focus = mapOf(from to 60, from + 1 to 45))
        assertEquals(105, r.focusMinutes)
    }

    @Test
    fun `category insights prefer real completions`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 11)
        val r = report(2026, 11, emptyList())
        // categoryStats passed in report(): Study 5 tasks / 120 min, Work 3 / 60
        assertEquals("Study", r.insights.topCategoryByTasks)
        assertEquals("Study", r.insights.topCategoryByFocus)
    }

    // ---------- Streak ----------

    @Test
    fun `streak counts only completed days up to month end`() {
        val (from, _) = MonthlyReportCalculator.monthWindow(2026, 1)
        val occs = (0..4).map { occ(it + 1L, from + it, OccurrenceStatus.COMPLETED) }
        val r = report(2026, 1, occs)
        assertTrue(r.longestStreak >= 5)
        assertEquals(5, r.currentStreak)
    }
}
