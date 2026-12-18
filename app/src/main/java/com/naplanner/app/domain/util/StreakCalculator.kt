package com.naplanner.app.domain.util

import com.naplanner.app.domain.model.StreakInfo

/**
 * A day "counts" toward a streak when at least one occurrence was completed on
 * it. The current streak is allowed to end yesterday (the user may not have
 * completed anything yet today) without being broken.
 */
object StreakCalculator {

    fun compute(completedDays: List<Long>, today: Long): StreakInfo {
        val set = completedDays.toSortedSet()

        var longest = 0
        var run = 0
        var prev: Long? = null
        for (d in set) {
            run = if (prev != null && d == prev + 1L) run + 1 else 1
            if (run > longest) longest = run
            prev = d
        }

        var current = 0
        var cursor = today
        if (!set.contains(today)) cursor = today - 1
        while (set.contains(cursor)) {
            current++
            cursor--
        }
        return StreakInfo(current, longest)
    }
}
