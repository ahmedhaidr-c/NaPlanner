package com.naplanner.app.domain.util

import com.naplanner.app.domain.model.IntervalUnit
import com.naplanner.app.domain.model.RecurrenceType
import com.naplanner.app.domain.model.Task
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Pure recurrence rule engine. Given a task (with its anchor date = the first
 * planned date) and a window [from..until], returns the epoch days on which the
 * task must have an occurrence. Occurrences are only ever INSERTED (never
 * overwritten), so history of previous periods is kept intact.
 */
object RecurrenceEngine {

    fun isRecurring(task: Task): Boolean =
        task.isRecurring && task.recurrence != RecurrenceType.NONE

    fun datesFor(task: Task, from: Long, until: Long): List<Long> {
        if (!isRecurring(task)) return emptyList()
        val anchor = LocalDate.ofEpochDay(task.anchorEpochDay)
        var d = LocalDate.ofEpochDay(maxOf(task.anchorEpochDay, from))
        val end = LocalDate.ofEpochDay(until)
        val out = mutableListOf<Long>()
        while (!d.isAfter(end)) {
            if (matches(task, anchor, d)) out.add(d.toEpochDay())
            d = d.plusDays(1)
        }
        return out
    }

    private fun matches(task: Task, anchor: LocalDate, d: LocalDate): Boolean {
        val interval = task.recurrenceInterval.coerceAtLeast(1)
        return when (task.recurrence) {
            RecurrenceType.DAILY -> daysBetween(anchor, d) % interval == 0L
            RecurrenceType.WEEKLY -> {
                val weeks = weeksBetween(anchor, d)
                if (weeks % interval != 0L) false
                else if (task.weeklyDays.isEmpty()) d.dayOfWeek == anchor.dayOfWeek
                else d.dayOfWeek.value in task.weeklyDays
            }
            RecurrenceType.MONTHLY -> {
                val months = monthsBetween(anchor, d)
                months % interval == 0L && d.dayOfMonth == clampDay(task.dayOfMonth, d)
            }
            RecurrenceType.YEARLY ->
                d.monthValue == task.monthOfYear && d.dayOfMonth == clampDay(task.dayOfMonth, d)
            RecurrenceType.CUSTOM -> when (task.recurrenceUnit) {
                IntervalUnit.DAY -> daysBetween(anchor, d) % interval == 0L
                IntervalUnit.WEEK ->
                    weeksBetween(anchor, d) % interval == 0L && d.dayOfWeek == anchor.dayOfWeek
                IntervalUnit.MONTH ->
                    monthsBetween(anchor, d) % interval == 0L && d.dayOfMonth == clampDay(anchor.dayOfMonth, d)
            }
            RecurrenceType.NONE -> false
        }
    }

    private fun clampDay(day: Int, d: LocalDate): Int =
        if (day < 1) 1 else minOf(day, d.lengthOfMonth())

    private fun daysBetween(a: LocalDate, b: LocalDate): Long = ChronoUnit.DAYS.between(a, b)
    private fun weeksBetween(a: LocalDate, b: LocalDate): Long = ChronoUnit.WEEKS.between(a, b)
    private fun monthsBetween(a: LocalDate, b: LocalDate): Long = ChronoUnit.MONTHS.between(a, b)
}
