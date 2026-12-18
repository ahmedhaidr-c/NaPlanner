package com.naplanner.app.domain.util

import com.naplanner.app.domain.model.FocusSession
import com.naplanner.app.domain.model.FocusSessionType
import com.naplanner.app.domain.model.FocusStatus

/**
 * Timestamp-based focus timer math. The engine NEVER counts wall-clock time:
 * all remaining/focus/pause values are recomputed from `System.currentTimeMillis()`
 * and the persisted timestamps, so the timer is correct across app kills,
 * screen-off and reboots.
 *
 * Invariants (covered by unit tests):
 *  - focusMillis counts only RUNNING time (pauses are excluded).
 *  - pauseMillis counts only PAUSED time.
 *  - elapsedFocus(session, now) == 0 for a not-yet-started session.
 *  - remaining can never exceed planned; it is clamped at 0.
 */
object FocusEngine {

    const val MILLIS_PER_MINUTE = 60_000L

    data class LiveState(
        val session: FocusSession,
        /** Elapsed focus ms since start, excluding pauses, up to [now]. */
        val focusElapsedMillis: Long,
        /** Total pause ms so far. */
        val pauseMillis: Long,
        /** planned - focusElapsed, clamped to >= 0. */
        val remainingMillis: Long,
        val isRunning: Boolean,
        val isFinished: Boolean,
        /** 0..1 for the progress ring. */
        val progress: Float
    )

    fun plannedMillis(session: FocusSession): Long =
        session.plannedMinutes * MILLIS_PER_MINUTE

    /**
     * Recomputes the live state of a session at [now]. Sessions track a
     * single active pause via `pauseStartedAt`; the repository writes the
     * derived values back when the state changes.
     */
    fun liveState(session: FocusSession, now: Long, pauseStartedAt: Long?): LiveState {
        val planned = plannedMillis(session)
        var focus = session.focusMillis
        var pause = session.pauseMillis

        when (session.status) {
            FocusStatus.RUNNING -> {
                if (pauseStartedAt != null) {
                    // was paused, now resumed: fold the pause into pauseMillis
                    pause += (now - pauseStartedAt).coerceAtLeast(0)
                } else {
                    focus += (now - session.startedAt).coerceAtLeast(0)
                    // subtract any pause that overlapped this running window
                    // (pauseStartedAt == null means the whole window is focus)
                }
            }
            FocusStatus.PAUSED -> {
                if (pauseStartedAt != null) {
                    pause += (now - pauseStartedAt).coerceAtLeast(0)
                }
            }
            else -> { /* COMPLETED / CANCELLED / INTERRUPTED: stored values */ }
        }

        // When paused, focusMs stops growing; the repository persists focus
        // at pause time, so here focus only grows in RUNNING state.
        val focusElapsed = if (session.status == FocusStatus.RUNNING && pauseStartedAt == null) {
            session.focusMillis + (now - session.startedAt).coerceAtLeast(0)
        } else {
            session.focusMillis
        }
        val pauseTotal = if (pauseStartedAt != null) {
            session.pauseMillis + (now - pauseStartedAt).coerceAtLeast(0)
        } else {
            session.pauseMillis
        }
        val remaining = (planned - focusElapsed).coerceAtLeast(0)
        val progress = if (planned <= 0) 0f else (focusElapsed.toFloat() / planned).coerceIn(0f, 1f)
        return LiveState(
            session = session,
            focusElapsedMillis = focusElapsed,
            pauseMillis = pauseTotal,
            remainingMillis = remaining,
            isRunning = session.status == FocusStatus.RUNNING,
            isFinished = focusElapsed >= planned && session.status == FocusStatus.RUNNING,
            progress = progress
        )
    }

    /** Values to persist when the user pauses at [now]. */
    fun pauseValues(session: FocusSession, now: Long, pauseStartedAt: Long?): FocusSession {
        val focus = if (session.status == FocusStatus.RUNNING && pauseStartedAt == null) {
            session.focusMillis + (now - session.startedAt)
        } else session.focusMillis
        return session.copy(status = FocusStatus.PAUSED, focusMillis = focus)
    }

    /** Values to persist when the user resumes at [now]. */
    fun resumeValues(session: FocusSession, now: Long, pauseStartedAt: Long?): FocusSession {
        val pause = if (pauseStartedAt != null) {
            session.pauseMillis + (now - pauseStartedAt).coerceAtLeast(0)
        } else session.pauseMillis
        return session.copy(status = FocusStatus.RUNNING, startedAt = now, pauseMillis = pause)
    }

    /** Values to persist when the session finishes (completed or cancelled). */
    fun finishValues(session: FocusSession, now: Long, pauseStartedAt: Long?, completed: Boolean): FocusSession {
        val focus = if (session.status == FocusStatus.RUNNING && pauseStartedAt == null) {
            session.focusMillis + (now - session.startedAt).coerceAtLeast(0)
        } else session.focusMillis
        val pause = if (pauseStartedAt != null) {
            session.pauseMillis + (now - pauseStartedAt).coerceAtLeast(0)
        } else session.pauseMillis
        return session.copy(
            status = if (completed) FocusStatus.COMPLETED else FocusStatus.CANCELLED,
            endedAt = now,
            focusMillis = focus.coerceAtMost(plannedMillis(session)),
            pauseMillis = pause
        )
    }

    /** Next Pomodoro phase after [completedSessions] focus rounds. */
    data class PomodoroPhase(
        val isBreak: Boolean,
        val minutes: Int,
        val isLongBreak: Boolean
    )

    fun nextBreak(
        completedSessions: Int,
        shortBreak: Int,
        longBreak: Int,
        sessionsBeforeLong: Int
    ): PomodoroPhase {
        val isLong = completedSessions > 0 && completedSessions % sessionsBeforeLong.coerceAtLeast(1) == 0
        return PomodoroPhase(
            isBreak = true,
            minutes = if (isLong) longBreak else shortBreak,
            isLongBreak = isLong
        )
    }

    /** Estimated/actual/remaining labels for the linked task card. */
    data class TaskTimeSummary(
        val estimatedMinutes: Int,
        val actualFocusMinutes: Int,
        val remainingEstimateMinutes: Int
    )

    fun taskTimeSummary(
        estimatedMinutes: Int,
        focusMillisSoFar: Long
    ): TaskTimeSummary = TaskTimeSummary(
        estimatedMinutes = estimatedMinutes,
        actualFocusMinutes = (focusMillisSoFar / MILLIS_PER_MINUTE).toInt(),
        remainingEstimateMinutes = (estimatedMinutes - focusMillisSoFar / MILLIS_PER_MINUTE).toInt().coerceAtLeast(0)
    )

    fun formatMillis(millis: Long): String {
        val totalSec = millis / 1000
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", h, m, s)
    }

    fun formatClock(millis: Long): String {
        val totalSec = (millis / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format(java.util.Locale.ROOT, "%02d:%02d", m, s)
    }
}
