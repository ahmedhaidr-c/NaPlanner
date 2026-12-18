package com.naplanner.app.domain.model

enum class Priority { LOW, MEDIUM, HIGH, URGENT }

enum class TaskStatus { ACTIVE, UPCOMING, IN_PROGRESS, COMPLETED, MISSED, POSTPONED, CANCELLED }

enum class OccurrenceStatus { PENDING, COMPLETED, MISSED, POSTPONED, CANCELLED }

enum class RecurrenceType { NONE, DAILY, WEEKLY, MONTHLY, YEARLY, CUSTOM }

enum class IntervalUnit { DAY, WEEK, MONTH }

enum class GoalType { DAILY, WEEKLY, MONTHLY, YEARLY, LONG_TERM }

enum class GoalStatus { ACTIVE, PAUSED, ACHIEVED }

/**
 * The recurring task definition. Occurrences are the real execution records.
 * Editing a task never touches past occurrences, so history is preserved.
 */
data class Task(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val categoryId: Long? = null,
    val colorHex: String = "#2563EB",
    val priority: Priority = Priority.MEDIUM,
    val status: TaskStatus = TaskStatus.ACTIVE,
    val isRecurring: Boolean = false,
    val recurrence: RecurrenceType = RecurrenceType.NONE,
    val recurrenceInterval: Int = 1,
    val recurrenceUnit: IntervalUnit = IntervalUnit.DAY,
    val weeklyDays: Set<Int> = emptySet(),
    val dayOfMonth: Int = 1,
    val monthOfYear: Int = 1,
    val startMinutes: Int? = null,
    val endMinutes: Int? = null,
    val estimatedMinutes: Int = 30,
    val reminderMinutes: Int = 15,
    val notes: String = "",
    val anchorEpochDay: Long = 0L,
    val createdAt: Long = 0L
)

/** One dated execution record of a task. Each completion is logged here exactly once. */
data class Occurrence(
    val id: Long = 0L,
    val taskId: Long,
    val epochDay: Long,
    val startMinutes: Int? = null,
    val endMinutes: Int? = null,
    val status: OccurrenceStatus = OccurrenceStatus.PENDING,
    val completedAt: Long? = null,
    val actualMinutes: Int = 0
)

data class Subtask(
    val id: Long = 0L,
    val taskId: Long = 0L,
    val title: String,
    val isDone: Boolean = false,
    val position: Int = 0
)

data class Category(
    val id: Long = 0L,
    val name: String,
    val colorHex: String = "#2563EB",
    val iconKey: String = "other",
    val isCustom: Boolean = false
)

data class Goal(
    val id: Long = 0L,
    val title: String,
    val description: String = "",
    val type: GoalType = GoalType.LONG_TERM,
    val categoryId: Long? = null,
    val autoCount: Boolean = false,
    val targetValue: Double = 1.0,
    val manualDelta: Double = 0.0,
    val unit: String = "",
    val deadlineEpochDay: Long? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val createdAtEpochDay: Long = 0L
)

data class DailyReview(
    val epochDay: Long,
    val plannedCount: Int,
    val completedCount: Int,
    val incompleteCount: Int,
    val postponedCount: Int,
    val completionRate: Float,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val bestAchievement: String = "",
    val improvementNote: String = "",
    val createdAt: Long = 0L
)

data class ReviewItem(
    val id: Long = 0L,
    val reviewEpochDay: Long,
    val occurrenceId: Long,
    val taskTitle: String,
    val reasonIndex: Int = -1,
    val reasonText: String = ""
)

data class AppSettings(
    val userName: String = "",
    val avatarPath: String = "",
    val themeMode: String = "system",
    val language: String = "system",
    val remindersEnabled: Boolean = true,
    val dailyReportEnabled: Boolean = true,
    val achievementsNotifications: Boolean = true,
    val dailyReportMinutes: Int = 1260,
    val weekStart: String = "sat",
    val calendarSystem: String = "gregorian"
)

data class DayStats(
    val epochDay: Long,
    val completed: Int,
    val due: Int,
    val overdue: Int,
    val postponed: Int,
    val minutes: Int
) {
    val rate: Float get() = if (due == 0) 0f else completed.toFloat() / due
    val hasData: Boolean get() = due > 0
}

data class PeriodStats(
    val completed: Int = 0,
    val due: Int = 0,
    val minutes: Int = 0,
    val overdue: Int = 0,
    val postponed: Int = 0
) {
    val rate: Float get() = if (due == 0) 0f else completed.toFloat() / due
}

data class StreakInfo(val current: Int = 0, val longest: Int = 0)

/** A display row: a task joined with one of its occurrences. */
data class TaskItem(val task: Task, val occurrence: Occurrence)
