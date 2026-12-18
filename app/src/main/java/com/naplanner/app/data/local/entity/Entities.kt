package com.naplanner.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.DailyReview
import com.naplanner.app.domain.model.FocusSession
import com.naplanner.app.domain.model.FocusSessionType
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.model.Goal
import com.naplanner.app.domain.model.GoalStatus
import com.naplanner.app.domain.model.GoalType
import com.naplanner.app.domain.model.IntervalUnit
import com.naplanner.app.domain.model.MonthlyReflection
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.model.RecurrenceType
import com.naplanner.app.domain.model.ReviewItem
import com.naplanner.app.domain.model.Subtask
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.model.TaskStatus
import com.naplanner.app.domain.model.Template
import com.naplanner.app.domain.model.TemplateTask
import com.naplanner.app.domain.model.ExportRecord

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
    val weeklyDaysCsv: String = "",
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

@Entity(
    tableName = "occurrences",
    indices = [Index(value = ["taskId", "epochDay"], unique = true)]
)
data class OccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val epochDay: Long,
    val startMinutes: Int? = null,
    val endMinutes: Int? = null,
    val status: OccurrenceStatus = OccurrenceStatus.PENDING,
    val completedAt: Long? = null,
    val actualMinutes: Int = 0
)

@Entity(tableName = "subtasks")
data class SubtaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val title: String,
    val isDone: Boolean = false,
    val position: Int = 0
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorHex: String = "#2563EB",
    val iconKey: String = "other",
    val isCustom: Boolean = false
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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

@Entity(tableName = "daily_reviews")
data class DailyReviewEntity(
    @PrimaryKey val epochDay: Long,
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

@Entity(tableName = "review_items")
data class ReviewItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reviewEpochDay: Long,
    val occurrenceId: Long,
    val taskTitle: String,
    val reasonIndex: Int = -1,
    val reasonText: String = ""
)

@Entity(tableName = "achievements")
data class AchievementEntity(
    @PrimaryKey val key: String,
    val unlockedAt: Long = 0L
)

@Entity(tableName = "productivity_history")
data class HistoryEntity(
    @PrimaryKey val epochDay: Long,
    val completed: Int,
    val due: Int,
    val minutes: Int,
    val updatedAt: Long = 0L
)

@Entity(tableName = "monthly_reflections", primaryKeys = ["year", "month"])
data class MonthlyReflectionEntity(
    val year: Int,
    val month: Int,
    val wentWell: String = "",
    val toImprove: String = "",
    val biggestAchievement: String = "",
    val biggestChallenge: String = "",
    val nextMonthGoals: String = "",
    val updatedAt: Long = 0L
)

@Entity(tableName = "export_history")
data class ExportHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val format: String,        // CSV | JSON | PDF
    val scope: String,         // tasks | goals | focus | reviews | all | report
    val fileName: String,
    val itemCount: Int,
    val createdAt: Long = 0L
)

@Entity(tableName = "task_templates")
data class TemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
    val createdAt: Long = 0L
)

@Entity(
    tableName = "template_tasks",
    foreignKeys = [ForeignKey(
        entity = TemplateEntity::class,
        parentColumns = ["id"],
        childColumns = ["templateId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("templateId")]
)
data class TemplateTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val templateId: Long,
    val title: String,
    val position: Int = 0,
    val durationMinutes: Int = 30,
    val startMinutes: Int? = null,
    val notes: String = "",
    val subtasksCsv: String = ""
)

@Entity(
    tableName = "focus_sessions",
    indices = [Index("startedAtEpochDay"), Index("taskId")]
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long? = null,
    val taskTitle: String = "",
    val categoryId: Long? = null,
    val plannedMinutes: Int = 25,
    val type: FocusSessionType = FocusSessionType.POMODORO,
    val startedAt: Long = 0L,
    val endedAt: Long? = null,
    /** Pure focus time excluding all pauses, in milliseconds. */
    val focusMillis: Long = 0L,
    val pauseMillis: Long = 0L,
    val status: FocusStatus = FocusStatus.RUNNING,
    val interruptionCount: Int = 0,
    val pomodoroIndex: Int = 0,
    val startedAtEpochDay: Long = 0L,
    val startedAtMinuteOfDay: Int = 0
)

@Entity(
    tableName = "focus_interruptions",
    foreignKeys = [ForeignKey(
        entity = FocusSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("sessionId")]
)
data class FocusInterruptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val reason: String,
    val note: String = "",
    val atMillis: Long = 0L
)

// ---- Query projection rows ----
data class DayCountRow(val epochDay: Long, val completed: Int, val due: Int, val minutes: Int)
data class CategoryCountRow(val categoryId: Long?, val cnt: Int)
data class SubtaskCountRow(val taskId: Long, val total: Int, val done: Int)

/** Occurrence + task title projection used by the home-screen widgets. */
data class WidgetTaskRowEntity(
    val occurrenceId: Long,
    val taskId: Long,
    val epochDay: Long,
    val startMinutes: Int?,
    val status: String,
    val title: String
)

// ---- Mappers ----
fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    description = description,
    categoryId = categoryId,
    colorHex = colorHex,
    priority = priority,
    status = status,
    isRecurring = isRecurring,
    recurrence = recurrence,
    recurrenceInterval = recurrenceInterval,
    recurrenceUnit = recurrenceUnit,
    weeklyDays = weeklyDaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet(),
    dayOfMonth = dayOfMonth,
    monthOfYear = monthOfYear,
    startMinutes = startMinutes,
    endMinutes = endMinutes,
    estimatedMinutes = estimatedMinutes,
    reminderMinutes = reminderMinutes,
    notes = notes,
    anchorEpochDay = anchorEpochDay,
    createdAt = createdAt
)

fun Task.toEntity(): TaskEntity = TaskEntity(
    id = id,
    title = title,
    description = description,
    categoryId = categoryId,
    colorHex = colorHex,
    priority = priority,
    status = status,
    isRecurring = isRecurring,
    recurrence = recurrence,
    recurrenceInterval = recurrenceInterval,
    recurrenceUnit = recurrenceUnit,
    weeklyDaysCsv = weeklyDays.sorted().joinToString(","),
    dayOfMonth = dayOfMonth,
    monthOfYear = monthOfYear,
    startMinutes = startMinutes,
    endMinutes = endMinutes,
    estimatedMinutes = estimatedMinutes,
    reminderMinutes = reminderMinutes,
    notes = notes,
    anchorEpochDay = anchorEpochDay,
    createdAt = createdAt
)

fun OccurrenceEntity.toDomain(): Occurrence = Occurrence(
    id = id, taskId = taskId, epochDay = epochDay, startMinutes = startMinutes,
    endMinutes = endMinutes, status = status, completedAt = completedAt, actualMinutes = actualMinutes
)

fun Occurrence.toEntity(): OccurrenceEntity = OccurrenceEntity(
    id = id, taskId = taskId, epochDay = epochDay, startMinutes = startMinutes,
    endMinutes = endMinutes, status = status, completedAt = completedAt, actualMinutes = actualMinutes
)

fun SubtaskEntity.toDomain(): Subtask = Subtask(id = id, taskId = taskId, title = title, isDone = isDone, position = position)

fun Subtask.toEntity(taskIdIn: Long = this.taskId, positionIn: Int = this.position): SubtaskEntity =
    SubtaskEntity(id = id, taskId = taskIdIn, title = title, isDone = isDone, position = positionIn)

fun CategoryEntity.toDomain(): Category = Category(id = id, name = name, colorHex = colorHex, iconKey = iconKey, isCustom = isCustom)

fun Category.toEntity(): CategoryEntity = CategoryEntity(id = id, name = name, colorHex = colorHex, iconKey = iconKey, isCustom = isCustom)

fun GoalEntity.toDomain(): Goal = Goal(
    id = id, title = title, description = description, type = type, categoryId = categoryId,
    autoCount = autoCount, targetValue = targetValue, manualDelta = manualDelta, unit = unit,
    deadlineEpochDay = deadlineEpochDay, status = status, createdAtEpochDay = createdAtEpochDay
)

fun Goal.toEntity(): GoalEntity = GoalEntity(
    id = id, title = title, description = description, type = type, categoryId = categoryId,
    autoCount = autoCount, targetValue = targetValue, manualDelta = manualDelta, unit = unit,
    deadlineEpochDay = deadlineEpochDay, status = status, createdAtEpochDay = createdAtEpochDay
)

fun DailyReviewEntity.toDomain(): DailyReview = DailyReview(
    epochDay = epochDay, plannedCount = plannedCount, completedCount = completedCount,
    incompleteCount = incompleteCount, postponedCount = postponedCount,
    completionRate = completionRate, plannedMinutes = plannedMinutes, actualMinutes = actualMinutes,
    bestAchievement = bestAchievement, improvementNote = improvementNote, createdAt = createdAt
)

fun DailyReview.toEntity(): DailyReviewEntity = DailyReviewEntity(
    epochDay = epochDay, plannedCount = plannedCount, completedCount = completedCount,
    incompleteCount = incompleteCount, postponedCount = postponedCount,
    completionRate = completionRate, plannedMinutes = plannedMinutes, actualMinutes = actualMinutes,
    bestAchievement = bestAchievement, improvementNote = improvementNote, createdAt = createdAt
)

fun ReviewItemEntity.toDomain(): ReviewItem = ReviewItem(
    id = id, reviewEpochDay = reviewEpochDay, occurrenceId = occurrenceId,
    taskTitle = taskTitle, reasonIndex = reasonIndex, reasonText = reasonText
)

fun ReviewItem.toEntity(): ReviewItemEntity = ReviewItemEntity(
    id = id, reviewEpochDay = reviewEpochDay, occurrenceId = occurrenceId,
    taskTitle = taskTitle, reasonIndex = reasonIndex, reasonText = reasonText
)

fun MonthlyReflectionEntity.toDomain(): MonthlyReflection = MonthlyReflection(
    year = year, month = month, wentWell = wentWell, toImprove = toImprove,
    biggestAchievement = biggestAchievement, biggestChallenge = biggestChallenge,
    nextMonthGoals = nextMonthGoals, updatedAt = updatedAt
)

fun MonthlyReflection.toEntity(): MonthlyReflectionEntity = MonthlyReflectionEntity(
    year = year, month = month, wentWell = wentWell, toImprove = toImprove,
    biggestAchievement = biggestAchievement, biggestChallenge = biggestChallenge,
    nextMonthGoals = nextMonthGoals, updatedAt = updatedAt
)

fun ExportHistoryEntity.toDomain(): ExportRecord = ExportRecord(
    id = id, format = format, scope = scope, fileName = fileName,
    itemCount = itemCount, createdAt = createdAt
)

fun FocusSessionEntity.toDomain(): FocusSession = FocusSession(
    id = id, taskId = taskId, taskTitle = taskTitle, categoryId = categoryId,
    plannedMinutes = plannedMinutes, type = type, startedAt = startedAt,
    endedAt = endedAt, focusMillis = focusMillis, pauseMillis = pauseMillis,
    status = status, interruptionCount = interruptionCount, pomodoroIndex = pomodoroIndex,
    startedAtEpochDay = startedAtEpochDay, startedAtMinuteOfDay = startedAtMinuteOfDay
)

fun TemplateEntity.toDomain(tasks: List<TemplateTaskEntity>): Template = Template(
    id = id, name = name, description = description, iconKey = iconKey,
    categoryKey = categoryKey, priority = priority, colorHex = colorHex,
    isRoutine = isRoutine, isPrebuilt = isPrebuilt, isFavorite = isFavorite,
    lastUsedAt = lastUsedAt, createdAt = createdAt,
    tasks = tasks.map { it.toDomain() }
)

fun Template.toEntity(): TemplateEntity = TemplateEntity(
    id = id, name = name, description = description, iconKey = iconKey,
    categoryKey = categoryKey, priority = priority, colorHex = colorHex,
    isRoutine = isRoutine, isPrebuilt = isPrebuilt, isFavorite = isFavorite,
    lastUsedAt = lastUsedAt, createdAt = createdAt
)

fun TemplateTaskEntity.toDomain(): TemplateTask = TemplateTask(
    id = id, templateId = templateId, title = title, position = position,
    durationMinutes = durationMinutes, startMinutes = startMinutes,
    notes = notes,
    subtasks = subtasksCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }
)

fun TemplateTask.toEntity(): TemplateTaskEntity = TemplateTaskEntity(
    id = id, templateId = templateId, title = title, position = position,
    durationMinutes = durationMinutes, startMinutes = startMinutes,
    notes = notes,
    subtasksCsv = subtasks.joinToString("|") { it.trim() }.trim('|')
)
