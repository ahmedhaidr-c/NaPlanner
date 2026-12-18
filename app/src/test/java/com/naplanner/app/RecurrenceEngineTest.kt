package com.naplanner.app

import com.naplanner.app.domain.model.IntervalUnit
import com.naplanner.app.domain.model.RecurrenceType
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.RecurrenceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Verifies that recurrence generates independent occurrences per period and
 * never depends on previous execution state (history stays intact).
 */
class RecurrenceEngineTest {

    private fun recurringTask(
        recurrence: RecurrenceType,
        anchor: LocalDate,
        interval: Int = 1,
        unit: IntervalUnit = IntervalUnit.DAY,
        weeklyDays: Set<Int> = emptySet(),
        dayOfMonth: Int = 1,
        monthOfYear: Int = 1
    ) = Task(
        id = 1,
        title = "t",
        isRecurring = true,
        recurrence = recurrence,
        recurrenceInterval = interval,
        recurrenceUnit = unit,
        weeklyDays = weeklyDays,
        dayOfMonth = dayOfMonth,
        monthOfYear = monthOfYear,
        anchorEpochDay = anchor.toEpochDay()
    )

    @Test
    fun `daily recurrence generates every day`() {
        val anchor = LocalDate.of(2026, 1, 1)
        val task = recurringTask(RecurrenceType.DAILY, anchor)
        val dates = RecurrenceEngine.datesFor(task, anchor.toEpochDay(), anchor.toEpochDay() + 6)
        assertEquals(7, dates.size)
        assertEquals(dates, (0..6).map { anchor.toEpochDay() + it })
    }

    @Test
    fun `daily with interval 2 skips odd days`() {
        val anchor = LocalDate.of(2026, 1, 1)
        val task = recurringTask(RecurrenceType.DAILY, anchor, interval = 2)
        val dates = RecurrenceEngine.datesFor(task, anchor.toEpochDay(), anchor.toEpochDay() + 6)
        assertEquals(
            listOf(0L, 2L, 4L, 6L).map { anchor.toEpochDay() + it },
            dates
        )
    }

    @Test
    fun `weekly recurrence hits selected weekdays only`() {
        // 2026-01-05 is a Monday.
        val anchor = LocalDate.of(2026, 1, 5)
        val task = recurringTask(RecurrenceType.WEEKLY, anchor, weeklyDays = setOf(1, 3))
        val dates = RecurrenceEngine.datesFor(task, anchor.toEpochDay(), anchor.toEpochDay() + 13)
        val localDates = dates.map { LocalDate.ofEpochDay(it) }
        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 7),
                LocalDate.of(2026, 1, 12), LocalDate.of(2026, 1, 14)
            ),
            localDates
        )
    }

    @Test
    fun `monthly day 31 clamps to February length`() {
        val anchor = LocalDate.of(2026, 1, 1)
        val task = recurringTask(RecurrenceType.MONTHLY, anchor, dayOfMonth = 31)
        val dates = RecurrenceEngine.datesFor(task, anchor.toEpochDay(), anchor.toEpochDay() + 100)
        val localDates = dates.map { LocalDate.ofEpochDay(it) }
        assertTrue(localDates.contains(LocalDate.of(2026, 1, 31)))
        assertTrue(localDates.contains(LocalDate.of(2026, 2, 28)))  // 2026 is not a leap year
        assertTrue(localDates.contains(LocalDate.of(2026, 3, 31)))
    }

    @Test
    fun `yearly recurrence hits the same month and day`() {
        val anchor = LocalDate.of(2026, 1, 1)
        val task = recurringTask(RecurrenceType.YEARLY, anchor, monthOfYear = 3, dayOfMonth = 15)
        val dates = RecurrenceEngine.datesFor(task, anchor.toEpochDay(), anchor.toEpochDay() + 810)
        val localDates = dates.map { LocalDate.ofEpochDay(it) }
        assertEquals(
            listOf(LocalDate.of(2026, 3, 15), LocalDate.of(2027, 3, 15), LocalDate.of(2028, 3, 15)),
            localDates
        )
    }

    @Test
    fun `custom recurrence every 3 days`() {
        val anchor = LocalDate.of(2026, 1, 1)
        val task = recurringTask(
            RecurrenceType.CUSTOM, anchor, interval = 3, unit = IntervalUnit.DAY
        )
        val dates = RecurrenceEngine.datesFor(task, anchor.toEpochDay(), anchor.toEpochDay() + 9)
        assertEquals(4, dates.size)
    }

    @Test
    fun `non recurring tasks produce no dates`() {
        val task = Task(id = 1, title = "t", isRecurring = false, anchorEpochDay = 100)
        assertTrue(RecurrenceEngine.datesFor(task, 0, 1000).isEmpty())
        assertTrue(!RecurrenceEngine.isRecurring(task))
    }

    @Test
    fun `dates before the anchor are never generated`() {
        val anchor = LocalDate.of(2026, 3, 10)
        val task = recurringTask(RecurrenceType.DAILY, anchor)
        val dates = RecurrenceEngine.datesFor(task, 0, anchor.toEpochDay() + 5)
        assertTrue(dates.min()!! >= anchor.toEpochDay())
    }
}
