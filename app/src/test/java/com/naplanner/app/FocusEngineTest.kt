package com.naplanner.app

import com.naplanner.app.domain.model.FocusSession
import com.naplanner.app.domain.model.FocusSessionType
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.util.FocusEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Timestamp-based timer math. These tests encode the core promises:
 * pause time never counts as focus, remaining never exceeds planned,
 * and a "finished" session is detected purely from wall-clock time.
 */
class FocusEngineTest {

    private fun session(
        startedAt: Long = 0L,
        plannedMinutes: Int = 25,
        focusMillis: Long = 0L,
        pauseMillis: Long = 0L,
        status: FocusStatus = FocusStatus.RUNNING
    ) = FocusSession(
        startedAt = startedAt,
        plannedMinutes = plannedMinutes,
        focusMillis = focusMillis,
        pauseMillis = pauseMillis,
        status = status,
        startedAtEpochDay = 0L
    )

    @Test
    fun `running session accumulates focus from wall clock`() {
        val start = 1_000_000L
        val s = session(startedAt = start)
        val now = start + 5 * 60_000L
        val state = FocusEngine.liveState(s, now, pauseStartedAt = null)
        assertEquals(5 * 60_000L, state.focusElapsedMillis)
        assertEquals(25 * 60_000L - 5 * 60_000L, state.remainingMillis)
        assertFalse(state.isFinished)
        assertEquals(0.2f, state.progress, 0.001f)
    }

    @Test
    fun `paused session stops counting focus`() {
        val start = 1_000_000L
        val pauseStart = start + 5 * 60_000L
        // Session paused at pauseStart; focusMillis was persisted at pause time.
        val s = session(startedAt = start, focusMillis = 5 * 60_000L, status = FocusStatus.PAUSED)
        val now = pauseStart + 10 * 60_000L // 10 more minutes paused
        val state = FocusEngine.liveState(s, now, pauseStartedAt = pauseStart)
        // Focus did NOT grow during the pause.
        assertEquals(5 * 60_000L, state.focusElapsedMillis)
        // Pause time is accumulated separately.
        assertEquals(10 * 60_000L, state.pauseMillis)
    }

    @Test
    fun `resume values fold the pause into pauseMillis and restart the clock`() {
        val s = session(focusMillis = 5 * 60_000L, status = FocusStatus.PAUSED)
        val pauseStart = 50 * 60_000L
        val now = pauseStart + 7 * 60_000L
        val resumed = FocusEngine.resumeValues(s, now, pauseStart)
        assertEquals(7 * 60_000L, resumed.pauseMillis)
        assertEquals(now, resumed.startedAt)
        assertEquals(FocusStatus.RUNNING, resumed.status)
    }

    @Test
    fun `pause values persist focus at pause moment`() {
        val start = 1_000_000L
        val s = session(startedAt = start)
        val now = start + 3 * 60_000L
        val paused = FocusEngine.pauseValues(s, now, pauseStartedAt = null)
        assertEquals(3 * 60_000L, paused.focusMillis)
        assertEquals(FocusStatus.PAUSED, paused.status)
    }

    @Test
    fun `session is finished when focus reaches planned`() {
        val start = 1_000_000L
        val s = session(startedAt = start, plannedMinutes = 1)
        val now = start + 61_000L // just past 1 minute
        val state = FocusEngine.liveState(s, now, pauseStartedAt = null)
        assertTrue(state.isFinished)
        assertEquals(0L, state.remainingMillis)
    }

    @Test
    fun `finish values clamp focus to planned and set status`() {
        val start = 1_000_000L
        val s = session(startedAt = start, plannedMinutes = 25)
        val now = start + 40 * 60_000L // way over
        val finished = FocusEngine.finishValues(s, now, pauseStartedAt = null, completed = true)
        assertEquals(25 * 60_000L, finished.focusMillis)
        assertEquals(FocusStatus.COMPLETED, finished.status)
        assertEquals(now, finished.endedAt)
    }

    @Test
    fun `cancelled finish keeps the actual focus below planned`() {
        val start = 1_000_000L
        val s = session(startedAt = start, plannedMinutes = 25)
        val now = start + 10 * 60_000L
        val cancelled = FocusEngine.finishValues(s, now, pauseStartedAt = null, completed = false)
        assertEquals(10 * 60_000L, cancelled.focusMillis)
        assertEquals(FocusStatus.CANCELLED, cancelled.status)
    }

    @Test
    fun `completed session state never grows again`() {
        val s = session(
            startedAt = 0L, plannedMinutes = 25,
            focusMillis = 25 * 60_000L, status = FocusStatus.COMPLETED
        )
        val state = FocusEngine.liveState(s, now = 10_000_000L, pauseStartedAt = null)
        assertEquals(25 * 60_000L, state.focusElapsedMillis)
        assertFalse(state.isFinished) // not RUNNING, so no auto-finish trigger
    }

    @Test
    fun `pomodoro long break every N sessions`() {
        // After 4 sessions with sessionsBeforeLong=4 -> long break
        val long = FocusEngine.nextBreak(4, shortBreak = 5, longBreak = 15, sessionsBeforeLong = 4)
        assertTrue(long.isLongBreak)
        assertEquals(15, long.minutes)
        // After 1..3 sessions -> short break
        val short = FocusEngine.nextBreak(3, 5, 15, 4)
        assertFalse(short.isLongBreak)
        assertEquals(5, short.minutes)
        // sessionsBeforeLong=1 -> every break is long
        val allLong = FocusEngine.nextBreak(1, 5, 30, 1)
        assertTrue(allLong.isLongBreak)
    }

    @Test
    fun `task time summary computes estimated actual remaining`() {
        val summary = FocusEngine.taskTimeSummary(estimatedMinutes = 60, focusMillisSoFar = 45 * 60_000L)
        assertEquals(60, summary.estimatedMinutes)
        assertEquals(45, summary.actualFocusMinutes)
        assertEquals(15, summary.remainingEstimateMinutes)
        // Never negative
        val over = FocusEngine.taskTimeSummary(60, 70 * 60_000L)
        assertEquals(0, over.remainingEstimateMinutes)
    }

    @Test
    fun `formatting is stable`() {
        assertEquals("25:00", FocusEngine.formatClock(25 * 60_000L))
        assertEquals("00:59", FocusEngine.formatClock(59_000L))
        assertEquals("00:00", FocusEngine.formatClock(0L))
        assertEquals("01:00:00", FocusEngine.formatMillis(3_600_000L))
    }

    @Test
    fun `process death simulation - state recomputes from persisted values`() {
        // The app is killed 10 minutes into a session, then restored.
        val start = 500_000_000L
        val s = session(startedAt = start, plannedMinutes = 25)
        // Nothing was persisted mid-session; on restore the engine recomputes:
        val now = start + 10 * 60_000L
        val state = FocusEngine.liveState(s, now, pauseStartedAt = null)
        assertEquals(10 * 60_000L, state.focusElapsedMillis)
        assertEquals(15 * 60_000L, state.remainingMillis)
    }
}
