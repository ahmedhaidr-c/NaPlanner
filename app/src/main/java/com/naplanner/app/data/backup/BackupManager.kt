package com.naplanner.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.naplanner.app.data.local.NaPlannerDatabase
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.local.entity.CategoryEntity
import com.naplanner.app.data.local.entity.DailyReviewEntity
import com.naplanner.app.data.local.entity.GoalEntity
import com.naplanner.app.data.local.entity.HistoryEntity
import com.naplanner.app.data.local.entity.OccurrenceEntity
import com.naplanner.app.data.local.entity.ReviewItemEntity
import com.naplanner.app.data.local.entity.SubtaskEntity
import com.naplanner.app.data.local.entity.TaskEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Full JSON export/import of every table. Import replaces all data inside one
 * transaction, so the database is never left half-written.
 */
class BackupManager(
    private val context: Context,
    private val database: NaPlannerDatabase,
    private val taskDao: TaskDao,
    private val metaDao: MetaDao
) {

    suspend fun exportJson(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("tasks", JSONArray(taskDao.exportTasksAll().map { it.toJson() }))
        put("occurrences", JSONArray(taskDao.exportOccurrencesAll().map { it.toJson() }))
        put("subtasks", JSONArray(taskDao.exportSubtasksAll().map { it.toJson() }))
        put("categories", JSONArray(metaDao.categories().map { it.toJson() }))
        put("goals", JSONArray(exportGoals().map { it.toJson() }))
        put("dailyReviews", JSONArray(exportReviews().map { it.toJson() }))
        put("reviewItems", JSONArray(exportReviewItems().map { it.toJson() }))
        put("achievements", JSONArray(metaDao.achievementsList().map { it.toJson() }))
        put("productivityHistory", JSONArray(exportHistory().map { it.toJson() }))
    }

    suspend fun exportTo(uri: Uri): Boolean {
        return try {
            val json = exportJson().toString(2)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } != null
        } catch (e: Exception) {
            false
        }
    }

    suspend fun importFrom(uri: Uri): Boolean {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return false
            val root = JSONObject(text)
            database.withTransaction {
                taskDao.clearTasks()
                taskDao.clearOccurrences()
                taskDao.clearSubtasks()
                metaDao.clearCategories()
                metaDao.clearGoals()
                metaDao.clearReviews()
                metaDao.clearReviewItems()
                metaDao.clearAchievements()
                metaDao.clearHistory()

                root.optJSONArray("tasks")?.let { arr ->
                    taskDao.insertTasks((0 until arr.length()).map { arr.getJSONObject(it).toTask() })
                }
                root.optJSONArray("occurrences")?.let { arr ->
                    (0 until arr.length()).forEach {
                        val o = arr.getJSONObject(it)
                        taskDao.insertOccurrence(o.toOccurrence())
                    }
                }
                root.optJSONArray("subtasks")?.let { arr ->
                    taskDao.insertSubtasks((0 until arr.length()).map { arr.getJSONObject(it).toSubtask() })
                }
                root.optJSONArray("categories")?.let { arr ->
                    metaDao.insertCategories((0 until arr.length()).map { arr.getJSONObject(it).toCategory() })
                }
                root.optJSONArray("goals")?.let { arr ->
                    metaDao.insertGoals((0 until arr.length()).map { arr.getJSONObject(it).toGoal() })
                }
                root.optJSONArray("dailyReviews")?.let { arr ->
                    metaDao.insertReviews((0 until arr.length()).map { arr.getJSONObject(it).toReview() })
                }
                root.optJSONArray("reviewItems")?.let { arr ->
                    metaDao.insertReviewItems((0 until arr.length()).map { arr.getJSONObject(it).toReviewItem() })
                }
                root.optJSONArray("achievements")?.let { arr ->
                    metaDao.insertAchievements((0 until arr.length()).map { arr.getJSONObject(it).toAchievement() })
                }
                root.optJSONArray("productivityHistory")?.let { arr ->
                    metaDao.insertHistoryList((0 until arr.length()).map { arr.getJSONObject(it).toHistory() })
                }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun exportGoals(): List<GoalEntity> = metaDao.exportGoalsAll()
    private suspend fun exportReviews(): List<DailyReviewEntity> = metaDao.exportReviewsAll()
    private suspend fun exportReviewItems(): List<ReviewItemEntity> = metaDao.exportReviewItemsAll()
    private suspend fun exportHistory(): List<HistoryEntity> = metaDao.exportHistoryAll()
}

// ---------- JSON mapping ----------

private fun TaskEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("title", title); put("description", description)
    put("categoryId", categoryId ?: JSONObject.NULL)
    put("colorHex", colorHex); put("priority", priority.name); put("status", status.name)
    put("isRecurring", isRecurring); put("recurrence", recurrence.name)
    put("recurrenceInterval", recurrenceInterval); put("recurrenceUnit", recurrenceUnit.name)
    put("weeklyDaysCsv", weeklyDaysCsv); put("dayOfMonth", dayOfMonth); put("monthOfYear", monthOfYear)
    put("startMinutes", startMinutes ?: JSONObject.NULL)
    put("endMinutes", endMinutes ?: JSONObject.NULL)
    put("estimatedMinutes", estimatedMinutes); put("reminderMinutes", reminderMinutes)
    put("notes", notes); put("anchorEpochDay", anchorEpochDay); put("createdAt", createdAt)
}

private fun JSONObject.toTask(): TaskEntity = TaskEntity(
    id = optLong("id"), title = optString("title"), description = optString("description"),
    categoryId = if (has("categoryId") && !isNull("categoryId")) optLong("categoryId") else null,
    colorHex = optString("colorHex"),
    priority = priorityOf(optString("priority")),
    status = taskStatusOf(optString("status")),
    isRecurring = optBoolean("isRecurring"),
    recurrence = recurrenceOf(optString("recurrence")),
    recurrenceInterval = optInt("recurrenceInterval", 1),
    recurrenceUnit = intervalUnitOf(optString("recurrenceUnit")),
    weeklyDaysCsv = optString("weeklyDaysCsv"),
    dayOfMonth = optInt("dayOfMonth", 1), monthOfYear = optInt("monthOfYear", 1),
    startMinutes = if (has("startMinutes") && !isNull("startMinutes") && !optString("startMinutes").isBlank()) optInt("startMinutes") else null,
    endMinutes = if (has("endMinutes") && !isNull("endMinutes") && !optString("endMinutes").isBlank()) optInt("endMinutes") else null,
    estimatedMinutes = optInt("estimatedMinutes", 30), reminderMinutes = optInt("reminderMinutes", 15),
    notes = optString("notes"), anchorEpochDay = optLong("anchorEpochDay"), createdAt = optLong("createdAt")
)

private fun OccurrenceEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("taskId", taskId); put("epochDay", epochDay)
    put("startMinutes", startMinutes ?: JSONObject.NULL)
    put("endMinutes", endMinutes ?: JSONObject.NULL)
    put("status", status.name); put("completedAt", completedAt ?: JSONObject.NULL)
    put("actualMinutes", actualMinutes)
}

private fun JSONObject.toOccurrence(): OccurrenceEntity = OccurrenceEntity(
    id = optLong("id"), taskId = optLong("taskId"), epochDay = optLong("epochDay"),
    startMinutes = if (has("startMinutes") && !isNull("startMinutes") && !optString("startMinutes").isBlank()) optInt("startMinutes") else null,
    endMinutes = if (has("endMinutes") && !isNull("endMinutes") && !optString("endMinutes").isBlank()) optInt("endMinutes") else null,
    status = occurrenceStatusOf(optString("status")),
    completedAt = if (has("completedAt") && !isNull("completedAt") && !optString("completedAt").isBlank()) optLong("completedAt") else null,
    actualMinutes = optInt("actualMinutes", 0)
)

private fun SubtaskEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("taskId", taskId); put("title", title)
    put("isDone", isDone); put("position", position)
}

private fun JSONObject.toSubtask(): SubtaskEntity = SubtaskEntity(
    id = optLong("id"), taskId = optLong("taskId"), title = optString("title"),
    isDone = optBoolean("isDone"), position = optInt("position")
)

private fun CategoryEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("name", name); put("colorHex", colorHex)
    put("iconKey", iconKey); put("isCustom", isCustom)
}

private fun JSONObject.toCategory(): CategoryEntity = CategoryEntity(
    id = optLong("id"), name = optString("name"), colorHex = optString("colorHex"),
    iconKey = optString("iconKey"), isCustom = optBoolean("isCustom")
)

private fun GoalEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("title", title); put("description", description)
    put("type", type.name)
    put("categoryId", categoryId ?: JSONObject.NULL)
    put("autoCount", autoCount); put("targetValue", targetValue); put("manualDelta", manualDelta)
    put("unit", unit)
    put("deadlineEpochDay", deadlineEpochDay ?: JSONObject.NULL)
    put("status", status.name); put("createdAtEpochDay", createdAtEpochDay)
}

private fun JSONObject.toGoal(): GoalEntity = GoalEntity(
    id = optLong("id"), title = optString("title"), description = optString("description"),
    type = goalTypeOf(optString("type")),
    categoryId = if (has("categoryId") && !isNull("categoryId") && !optString("categoryId").isBlank()) optLong("categoryId") else null,
    autoCount = optBoolean("autoCount"),
    targetValue = optDouble("targetValue", 1.0), manualDelta = optDouble("manualDelta", 0.0),
    unit = optString("unit"),
    deadlineEpochDay = if (has("deadlineEpochDay") && !isNull("deadlineEpochDay") && !optString("deadlineEpochDay").isBlank()) optLong("deadlineEpochDay") else null,
    status = goalStatusOf(optString("status")),
    createdAtEpochDay = optLong("createdAtEpochDay")
)

private fun DailyReviewEntity.toJson(): JSONObject = JSONObject().apply {
    put("epochDay", epochDay); put("plannedCount", plannedCount); put("completedCount", completedCount)
    put("incompleteCount", incompleteCount); put("postponedCount", postponedCount)
    put("completionRate", completionRate.toDouble())
    put("plannedMinutes", plannedMinutes); put("actualMinutes", actualMinutes)
    put("bestAchievement", bestAchievement); put("improvementNote", improvementNote)
    put("createdAt", createdAt)
}

private fun JSONObject.toReview(): DailyReviewEntity = DailyReviewEntity(
    epochDay = optLong("epochDay"), plannedCount = optInt("plannedCount"),
    completedCount = optInt("completedCount"), incompleteCount = optInt("incompleteCount"),
    postponedCount = optInt("postponedCount"), completionRate = optDouble("completionRate").toFloat(),
    plannedMinutes = optInt("plannedMinutes"), actualMinutes = optInt("actualMinutes"),
    bestAchievement = optString("bestAchievement"), improvementNote = optString("improvementNote"),
    createdAt = optLong("createdAt")
)

private fun ReviewItemEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("reviewEpochDay", reviewEpochDay); put("occurrenceId", occurrenceId)
    put("taskTitle", taskTitle); put("reasonIndex", reasonIndex); put("reasonText", reasonText)
}

private fun JSONObject.toReviewItem(): ReviewItemEntity = ReviewItemEntity(
    id = optLong("id"), reviewEpochDay = optLong("reviewEpochDay"), occurrenceId = optLong("occurrenceId"),
    taskTitle = optString("taskTitle"), reasonIndex = optInt("reasonIndex", -1), reasonText = optString("reasonText")
)

private fun AchievementEntity.toJson(): JSONObject = JSONObject().apply {
    put("key", key); put("unlockedAt", unlockedAt)
}

private fun JSONObject.toAchievement(): AchievementEntity =
    AchievementEntity(key = optString("key"), unlockedAt = optLong("unlockedAt"))

private fun HistoryEntity.toJson(): JSONObject = JSONObject().apply {
    put("epochDay", epochDay); put("completed", completed); put("due", due)
    put("minutes", minutes); put("updatedAt", updatedAt)
}

private fun JSONObject.toHistory(): HistoryEntity = HistoryEntity(
    epochDay = optLong("epochDay"), completed = optInt("completed"), due = optInt("due"),
    minutes = optInt("minutes"), updatedAt = optLong("updatedAt")
)

private fun priorityOf(name: String): com.naplanner.app.domain.model.Priority =
    com.naplanner.app.domain.model.Priority.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.Priority.MEDIUM

private fun taskStatusOf(name: String): com.naplanner.app.domain.model.TaskStatus =
    com.naplanner.app.domain.model.TaskStatus.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.TaskStatus.ACTIVE

private fun recurrenceOf(name: String): com.naplanner.app.domain.model.RecurrenceType =
    com.naplanner.app.domain.model.RecurrenceType.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.RecurrenceType.NONE

private fun intervalUnitOf(name: String): com.naplanner.app.domain.model.IntervalUnit =
    com.naplanner.app.domain.model.IntervalUnit.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.IntervalUnit.DAY

private fun occurrenceStatusOf(name: String): com.naplanner.app.domain.model.OccurrenceStatus =
    com.naplanner.app.domain.model.OccurrenceStatus.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.OccurrenceStatus.PENDING

private fun goalTypeOf(name: String): com.naplanner.app.domain.model.GoalType =
    com.naplanner.app.domain.model.GoalType.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.GoalType.LONG_TERM

private fun goalStatusOf(name: String): com.naplanner.app.domain.model.GoalStatus =
    com.naplanner.app.domain.model.GoalStatus.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.GoalStatus.ACTIVE
