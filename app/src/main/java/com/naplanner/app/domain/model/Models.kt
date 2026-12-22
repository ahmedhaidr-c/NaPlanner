package com.naplanner.app.domain.model

import androidx.compose.runtime.Immutable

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
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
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
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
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

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class Subtask(
    val id: Long = 0L,
    val taskId: Long = 0L,
    val title: String,
    val isDone: Boolean = false,
    val position: Int = 0
)

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class Category(
    val id: Long = 0L,
    val name: String,
    val colorHex: String = "#2563EB",
    val iconKey: String = "other",
    val isCustom: Boolean = false
)

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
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

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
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

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class ReviewItem(
    val id: Long = 0L,
    val reviewEpochDay: Long,
    val occurrenceId: Long,
    val taskTitle: String,
    val reasonIndex: Int = -1,
    val reasonText: String = ""
)

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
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

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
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

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class PeriodStats(
    val completed: Int = 0,
    val due: Int = 0,
    val minutes: Int = 0,
    val overdue: Int = 0,
    val postponed: Int = 0
) {
    val rate: Float get() = if (due == 0) 0f else completed.toFloat() / due
}

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class StreakInfo(val current: Int = 0, val longest: Int = 0)

/** A display row: a task joined with one of its occurrences. */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class TaskItem(val task: Task, val occurrence: Occurrence)

// ==================== Monthly report ====================

/** Personal reflection answers for one month, stored in the DB. */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class MonthlyReflection(
    val year: Int,
    val month: Int,
    val wentWell: String = "",
    val toImprove: String = "",
    val biggestAchievement: String = "",
    val biggestChallenge: String = "",
    val nextMonthGoals: String = "",
    val updatedAt: Long = 0L
)

/** One month of computed statistics for the Monthly Life Report. */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class MonthReport(
    val year: Int,
    val month: Int,
    val totalTasks: Int = 0,
    val completedTasks: Int = 0,
    val incompleteTasks: Int = 0,
    val overdueTasks: Int = 0,
    val postponedTasks: Int = 0,
    val completionRate: Float = 0f,
    val avgDailyProductivity: Float = 0f,
    val focusMinutes: Int = 0,
    val goalsAchieved: Int = 0,
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val dailyRates: List<Pair<Long, Float>> = emptyList(),   // epochDay -> rate
    val weeklyRates: List<Pair<String, Float>> = emptyList(), // label -> rate
    val statusDistribution: Map<OccurrenceStatus, Int> = emptyMap(),
    val categoryStats: List<CategoryMonthStat> = emptyList(),
    val activeDays: Int = 0,
    val goalDaysCount: Int = 0,
    val insights: MonthInsights = MonthInsights(),
    val monthHighlight: MonthHighlight = MonthHighlight()
)

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class CategoryMonthStat(
    val categoryId: Long?,
    val name: String,
    val colorHex: String,
    val tasksCompleted: Int,
    val focusMinutes: Int
)

/** Data-derived insights. Every field is null when the data cannot support it. */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class MonthInsights(
    val mostProductiveDay: Long? = null,        // epochDay with best rate (5+ due)
    val leastProductiveDay: Long? = null,       // epochDay with worst rate (5+ due)
    val bestWeekLabel: String? = null,
    val topCategoryByTasks: String? = null,
    val topCategoryByFocus: String? = null,
    val goalTargetDays: Int? = null,            // days meeting the daily goal rate
    val vsPreviousMonthDelta: Float? = null,    // percentage points
    val topFailureReason: String? = null,       // from review items
    val avgCompletionMinutesTrend: Float? = null // avg actual minutes vs previous month
)

/** Numeric highlights shown on the achievements section of the report. */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class MonthHighlight(
    val completedTasks: Int = 0,
    val focusMinutes: Int = 0,
    val weeklyGoalsAchieved: Int = 0,
    val longestStreak: Int = 0,
    val perfectDays: Int = 0,
    val bestDayRate: Float = 0f
)

// ==================== Templates ====================

/** A reusable task or routine (a group of tasks under one name). */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class Template(
    val id: Long = 0L,
    val name: String,
    val description: String = "",
    val iconKey: String = "other",
    val categoryKey: String = "personal",
    val priority: Priority = Priority.MEDIUM,
    val colorHex: String = "#2563EB",
    val isRoutine: Boolean = false,
    val isPrebuilt: Boolean = false,
    val isFavorite: Boolean = false,
    val lastUsedAt: Long = 0L,
    val createdAt: Long = 0L,
    val tasks: List<TemplateTask> = emptyList()
)

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class TemplateTask(
    val id: Long = 0L,
    val templateId: Long = 0L,
    val title: String,
    val position: Int = 0,
    val durationMinutes: Int = 30,
    val startMinutes: Int? = null,
    val notes: String = "",
    val subtasks: List<String> = emptyList()
)

/** A task ready to be created from a template (after user adjustments). */
/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class PendingTemplateTask(
    val templateTask: TemplateTask,
    val title: String,
    val dateEpochDay: Long,
    val startMinutes: Int?,
    val durationMinutes: Int,
    val include: Boolean = true
)

// ==================== Focus mode ====================

enum class FocusSessionType { POMODORO, CUSTOM, BREAK }

enum class FocusStatus { RUNNING, PAUSED, COMPLETED, CANCELLED, INTERRUPTED }

enum class DistractionReason { PHONE, SOCIAL_MEDIA, NOTIFICATIONS, EXTERNAL, THOUGHTS, OTHER }

enum class FocusSound { SILENCE, RAIN, WHITE_NOISE, NATURE, FIREPLACE }

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class FocusSession(
    val id: Long = 0L,
    val taskId: Long? = null,
    val taskTitle: String = "",
    val categoryId: Long? = null,
    val plannedMinutes: Int = 25,
    val type: FocusSessionType = FocusSessionType.POMODORO,
    val startedAt: Long = 0L,
    val endedAt: Long? = null,
    val focusMillis: Long = 0L,
    val pauseMillis: Long = 0L,
    val status: FocusStatus = FocusStatus.RUNNING,
    val interruptionCount: Int = 0,
    val pomodoroIndex: Int = 0,
    val startedAtEpochDay: Long = 0L,
    val startedAtMinuteOfDay: Int = 0
) {
    val focusMinutes: Float get() = focusMillis / 60000f
}

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class FocusStats(
    val totalFocusMillis: Long = 0L,
    val dailyFocusMillis: Long = 0L,
    val weeklyFocusMillis: Long = 0L,
    val monthlyFocusMillis: Long = 0L,
    val avgSessionMinutes: Float = 0f,
    val completedSessions: Int = 0,
    val interruptedSessions: Int = 0,
    val longestSessionMinutes: Int = 0,
    val mostProductiveHour: Int? = null,
    val byCategory: List<Pair<String, Long>> = emptyList(),
    val dailySeries: List<Pair<Long, Float>> = emptyList()
)

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class FocusSettings(
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val sessionsBeforeLongBreak: Int = 4,
    val autoStartBreak: Boolean = false,
    val autoStartNextSession: Boolean = false,
    val sound: FocusSound = FocusSound.SILENCE,
    val hapticFeedback: Boolean = true,
    val keepScreenOn: Boolean = false,
    val notifyOnFinish: Boolean = true
)

// ==================== Export history ====================

/** Immutable value type — lets the Compose compiler skip recompositions. */
@Immutable
data class ExportRecord(
    val id: Long = 0L,
    val format: String,
    val scope: String,
    val fileName: String,
    val itemCount: Int,
    val createdAt: Long = 0L
)
