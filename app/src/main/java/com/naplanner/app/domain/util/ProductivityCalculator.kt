package com.naplanner.app.domain.util

import com.naplanner.app.domain.model.DayStats
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.PeriodStats

/**
 * Single source of truth for productivity math. Rules (from the product spec):
 *  - Completion rate = completed / due * 100, where "due" = occurrences that were
 *    actually scheduled in the period, EXCLUDING cancelled and postponed ones.
 *  - Future tasks never count against the current period.
 *  - A completed occurrence counts exactly once.
 *  - A postponed occurrence is excluded; its rescheduled copy counts on the new day.
 *  - An overdue pending occurrence stays "due and not completed" until the user
 *    explicitly confirms completion.
 */
object ProductivityCalculator {

    fun isOverdue(o: Occurrence, today: Long, nowMinutes: Int): Boolean {
        if (o.status != OccurrenceStatus.PENDING) return false
        if (o.epochDay < today) return true
        if (o.epochDay == today) {
            val end = o.endMinutes
            if (end != null && nowMinutes > end) return true
        }
        return false
    }

    fun dayStats(occurrences: List<Occurrence>, day: Long, today: Long, nowMinutes: Int): DayStats {
        val dayOcc = occurrences.filter { it.epochDay == day }
        val completed = dayOcc.count { it.status == OccurrenceStatus.COMPLETED }
        val due = dayOcc.count { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
        val overdue = dayOcc.count { isOverdue(it, today, nowMinutes) }
        val postponed = dayOcc.count { it.status == OccurrenceStatus.POSTPONED }
        val minutes = dayOcc.filter { it.status == OccurrenceStatus.COMPLETED }.sumOf { it.actualMinutes }
        return DayStats(day, completed, due, overdue, postponed, minutes)
    }

    /**
     * Aggregated stats for a window. `to` must be <= today: the caller decides
     * whether the period includes future days (they are excluded on purpose).
     */
    fun periodStats(occurrences: List<Occurrence>, from: Long, to: Long, today: Long, nowMinutes: Int): PeriodStats {
        val scoped = occurrences.filter { it.epochDay in from..to }
        val counted = scoped.filter { it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED }
        val completed = counted.count { it.status == OccurrenceStatus.COMPLETED }
        val overdue = counted.count { isOverdue(it, today, nowMinutes) }
        val postponed = scoped.count { it.status == OccurrenceStatus.POSTPONED }
        val minutes = counted.filter { it.status == OccurrenceStatus.COMPLETED }.sumOf { it.actualMinutes }
        return PeriodStats(completed, counted.size, minutes, overdue, postponed)
    }

    fun seriesByDay(occurrences: List<Occurrence>, from: Long, to: Long, today: Long, nowMinutes: Int): List<DayStats> =
        (from..to).map { dayStats(occurrences, it, today, nowMinutes) }
}
