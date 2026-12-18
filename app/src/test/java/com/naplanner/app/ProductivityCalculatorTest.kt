package com.naplanner.app

import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.ProductivityCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifies the productivity rules from the product spec:
 *  - rate = completed / due (cancelled & postponed excluded, future excluded)
 *  - a completed occurrence counts exactly once
 *  - postponed occurrences are excluded; the rescheduled copy counts on the new day
 *  - overdue pending occurrences stay "due and not completed"
 */
class ProductivityCalculatorTest {

    private val today = 20_000L
    private val nowMinutes = 12 * 60

    private fun occ(day: Long, status: OccurrenceStatus, endMinutes: Int? = null, id: Long) =
        Occurrence(id = id, taskId = 1, epochDay = day, status = status, endMinutes = endMinutes)

    @Test
    fun `completion rate follows the spec formula`() {
        val occs = (1L..7L).map { occ(today, OccurrenceStatus.COMPLETED, id = it) } +
            (8L..10L).map { occ(today, OccurrenceStatus.PENDING, id = it) }
        val stats = ProductivityCalculator.dayStats(occs, today, today, nowMinutes)
        assertEquals(7, stats.completed)
        assertEquals(10, stats.due)
        assertEquals(0.70f, stats.rate, 0.001f)
    }

    @Test
    fun `cancelled tasks are excluded from the denominator`() {
        val occs = listOf(
            occ(today, OccurrenceStatus.COMPLETED, id = 1),
            occ(today, OccurrenceStatus.CANCELLED, id = 2),
            occ(today, OccurrenceStatus.CANCELLED, id = 3)
        )
        val stats = ProductivityCalculator.dayStats(occs, today, today, nowMinutes)
        assertEquals(1, stats.completed)
        assertEquals(1, stats.due)
        assertEquals(1.0f, stats.rate, 0.001f)
    }

    @Test
    fun `postponed occurrence is excluded and its copy counts on the new day`() {
        val occs = listOf(
            occ(today - 1, OccurrenceStatus.POSTPONED, id = 1),
            occ(today, OccurrenceStatus.PENDING, id = 2)
        )
        val yesterday = ProductivityCalculator.dayStats(occs, today - 1, today, nowMinutes)
        val todayStats = ProductivityCalculator.dayStats(occs, today, today, nowMinutes)
        assertEquals(0, yesterday.due)
        assertEquals(1, todayStats.due)
    }

    @Test
    fun `future tasks do not count against the current period`() {
        val occs = listOf(
            occ(today, OccurrenceStatus.COMPLETED, id = 1),
            occ(today + 5, OccurrenceStatus.PENDING, id = 2)
        )
        val stats = ProductivityCalculator.periodStats(occs, today - 7, today, today, nowMinutes)
        assertEquals(1, stats.due)
        assertEquals(1.0f, stats.rate, 0.001f)
    }

    @Test
    fun `a completed occurrence counts exactly once`() {
        val occs = listOf(occ(today, OccurrenceStatus.COMPLETED, id = 1))
        val stats = ProductivityCalculator.dayStats(occs, today, today, nowMinutes)
        assertEquals(1, stats.completed)
        assertEquals(1, stats.due)
    }

    @Test
    fun `overdue pending counts as due and uncompleted`() {
        val occs = listOf(occ(today - 3, OccurrenceStatus.PENDING, id = 1))
        val stats = ProductivityCalculator.dayStats(occs, today - 3, today, nowMinutes)
        assertEquals(1, stats.due)
        assertEquals(0, stats.completed)
        assertEquals(1, stats.overdue)
        assertTrue(ProductivityCalculator.isOverdue(occs[0], today, nowMinutes))
    }

    @Test
    fun `today task becomes overdue only after its end time`() {
        val o = occ(today, OccurrenceStatus.PENDING, endMinutes = 600, id = 1)
        assertFalse(ProductivityCalculator.isOverdue(o, today, 500))
        assertTrue(ProductivityCalculator.isOverdue(o, today, 700))
    }

    @Test
    fun `completed tasks are never flagged overdue`() {
        val o = occ(today - 1, OccurrenceStatus.COMPLETED, id = 1)
        assertFalse(ProductivityCalculator.isOverdue(o, today, nowMinutes))
    }
}
