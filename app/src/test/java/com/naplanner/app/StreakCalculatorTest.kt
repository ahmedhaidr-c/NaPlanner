package com.naplanner.app

import com.naplanner.app.domain.util.StreakCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class StreakCalculatorTest {

    private val today = 20_000L

    @Test
    fun `current streak ends today`() {
        val info = StreakCalculator.compute(listOf(today - 2, today - 1, today), today)
        assertEquals(3, info.current)
        assertEquals(3, info.longest)
    }

    @Test
    fun `current streak may end yesterday without breaking`() {
        val info = StreakCalculator.compute(listOf(today - 2, today - 1), today)
        assertEquals(2, info.current)
    }

    @Test
    fun `a gap breaks the current streak`() {
        val info = StreakCalculator.compute(listOf(today - 5, today - 4, today - 3, today), today)
        assertEquals(1, info.current)
        assertEquals(3, info.longest)
    }

    @Test
    fun `longest streak is the maximum run in history`() {
        val days = mutableListOf<Long>()
        // run of 4
        (0..3).forEach { days.add(today - 40 + it) }
        // run of 6 (older)
        (0..5).forEach { days.add(today - 80 + it) }
        // single today
        days.add(today)
        val info = StreakCalculator.compute(days, today)
        assertEquals(6, info.longest)
        assertEquals(1, info.current)
    }

    @Test
    fun `empty history gives zero streaks`() {
        val info = StreakCalculator.compute(emptyList(), today)
        assertEquals(0, info.current)
        assertEquals(0, info.longest)
    }
}
