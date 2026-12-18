package com.naplanner.app.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.naplanner.app.data.local.NaPlannerDatabase
import com.naplanner.app.data.local.dao.FocusDao
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.ReportDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.dao.TemplateDao
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.local.entity.CategoryEntity
import com.naplanner.app.data.local.entity.DailyReviewEntity
import com.naplanner.app.data.local.entity.FocusInterruptionEntity
import com.naplanner.app.data.local.entity.FocusSessionEntity
import com.naplanner.app.data.local.entity.GoalEntity
import com.naplanner.app.data.local.entity.HistoryEntity
import com.naplanner.app.data.local.entity.MonthlyReflectionEntity
import com.naplanner.app.data.local.entity.OccurrenceEntity
import com.naplanner.app.data.local.entity.ReviewItemEntity
import com.naplanner.app.data.local.entity.SubtaskEntity
import com.naplanner.app.data.local.entity.TaskEntity
import com.naplanner.app.data.local.entity.TemplateEntity
import com.naplanner.app.data.local.entity.TemplateTaskEntity
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full JSON backup/restore of every table, with:
 *  - schemaVersion (1 = old backup, 2 = with templates/focus/reflections)
 *  - a validation pass that refuses invalid or newer files BEFORE touching data
 *  - a summary the UI can show before the user confirms a restore
 *  - full-replace or merge modes (merge keeps existing rows and inserts
 *    only what does not collide on primary keys — no duplicates)
 */
class BackupManager(
    private val context: Context,
    private val database: NaPlannerDatabase,
    private val taskDao: TaskDao,
    private val metaDao: MetaDao,
    private val templateDao: TemplateDao? = null,
    private val focusDao: FocusDao? = null,
    private val reportDao: ReportDao? = null
) {

    companion object {
        const val CURRENT_SCHEMA = 2
    }

    // ============================================================
    // Export
    // ============================================================

    suspend fun exportJson(): JSONObject = JSONObject().apply {
        put("naplannerBackup", true)
        put("schemaVersion", CURRENT_SCHEMA)
        put("exportedAt", System.currentTimeMillis())
        put("timezone", java.util.TimeZone.getDefault().id)
        put("tasks", JSONArray(taskDao.exportTasksAll().map { it.toJson() }))
        put("occurrences", JSONArray(taskDao.exportOccurrencesAll().map { it.toJson() }))
        put("subtasks", JSONArray(taskDao.exportSubtasksAll().map { it.toJson() }))
        put("categories", JSONArray(metaDao.categories().map { it.toJson() }))
        put("goals", JSONArray(metaDao.exportGoalsAll().map { it.toJson() }))
        put("dailyReviews", JSONArray(metaDao.exportReviewsAll().map { it.toJson() }))
        put("reviewItems", JSONArray(metaDao.exportReviewItemsAll().map { it.toJson() }))
        put("achievements", JSONArray(metaDao.achievementsList().map { it.toJson() }))
        put("productivityHistory", JSONArray(metaDao.exportHistoryAll().map { it.toJson() }))
        // v2 tables (absent in old backups)
        put("templates", JSONArray(templateDao?.allTemplates().orEmpty().map { it.toJson() }))
        put("templateTasks", JSONArray(templateDao?.allTemplateTasks().orEmpty().map { it.toJson() }))
        put("focusSessions", JSONArray(focusDao?.allSessions().orEmpty().map { it.toJson() }))
        put("focusInterruptions", JSONArray(focusDao?.allInterruptions().orEmpty().map { it.toJson() }))
        put("monthlyReflections", JSONArray((reportDao?.let { rd ->
            var list: List<MonthlyReflectionEntity> = emptyList()
            // small trick: reuse observe + first
            list = rd.reflectionList()
            list
        } ?: emptyList()).map { it.toJson() }))
    }

    suspend fun exportTo(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val json = exportJson().toString(2)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } != null
        } catch (e: Exception) {
            false
        }
    }

    // ============================================================
    // Validation & summary
    // ============================================================

    /** Parsed preview of a backup file, used by the restore confirmation UI. */
    data class BackupSummary(
        val schemaVersion: Int,
        val tasks: Int,
        val occurrences: Int,
        val categories: Int,
        val goals: Int,
        val reviews: Int,
        val focusSessions: Int,
        val exportedAt: Long
    )

    sealed class Validation {
        data class Ok(val summary: BackupSummary) : Validation()
        object InvalidFile : Validation()
        object NewerSchema : Validation()
    }

    suspend fun validate(uri: Uri): Validation = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return@withContext Validation.InvalidFile
            val root = JSONObject(text)
            if (!root.optBoolean("naplannerBackup", false)) return@withContext Validation.InvalidFile
            val schema = root.optInt("schemaVersion", 1)
            if (schema > CURRENT_SCHEMA) return@withContext Validation.NewerSchema
            if (root.optJSONArray("tasks") == null && root.optJSONArray("occurrences") == null) {
                return@withContext Validation.InvalidFile
            }
            Validation.Ok(
                BackupSummary(
                    schemaVersion = schema,
                    tasks = root.optJSONArray("tasks")?.length() ?: 0,
                    occurrences = root.optJSONArray("occurrences")?.length() ?: 0,
                    categories = root.optJSONArray("categories")?.length() ?: 0,
                    goals = root.optJSONArray("goals")?.length() ?: 0,
                    reviews = root.optJSONArray("dailyReviews")?.length() ?: 0,
                    focusSessions = root.optJSONArray("focusSessions")?.length() ?: 0,
                    exportedAt = root.optLong("exportedAt", 0L)
                )
            )
        } catch (e: Exception) {
            Validation.InvalidFile
        }
    }

    // ============================================================
    // Restore
    // ============================================================

    /** Replace-mode restore: all current data is cleared inside one transaction. */
    suspend fun restoreReplace(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val root = readBackup(uri) ?: return@withContext false
        try {
            database.withTransaction {
                clearAll()
                importAll(root, replace = true)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Merge-mode restore: rows whose primary key already exists are kept as
     * they are; only new rows are inserted, so nothing is duplicated and no
     * existing record is silently overwritten.
     */
    suspend fun restoreMerge(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val root = readBackup(uri) ?: return@withContext false
        try {
            database.withTransaction {
                importAll(root, replace = false)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private suspend fun readBackup(uri: Uri): JSONObject? = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            } ?: return@withContext null
            val root = JSONObject(text)
            if (!root.optBoolean("naplannerBackup", false)) return@withContext null
            if (root.optInt("schemaVersion", 1) > CURRENT_SCHEMA) return@withContext null
            root
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun clearAll() {
        taskDao.clearTasks()
        taskDao.clearOccurrences()
        taskDao.clearSubtasks()
        metaDao.clearCategories()
        metaDao.clearGoals()
        metaDao.clearReviews()
        metaDao.clearReviewItems()
        metaDao.clearAchievements()
        metaDao.clearHistory()
        templateDao?.clearTemplates()
        templateDao?.clearTemplateTasks()
        focusDao?.clearSessions()
        focusDao?.clearInterruptions()
        reportDao?.clearReflections()
    }

    private suspend fun importAll(root: JSONObject, replace: Boolean) {
        val schema = root.optInt("schemaVersion", 1)

        // --- Categories: merge on id (REPLACE keeps import idempotent) ---
        root.optJSONArray("categories")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toCategory() }
            if (replace) metaDao.insertCategories(list)
            else list.forEach { c ->
                if (metaDao.categoryById(c.id) == null) metaDao.insertCategory(c)
            }
        }

        // --- Tasks ---
        root.optJSONArray("tasks")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toTask() }
            if (replace) taskDao.insertTasks(list)
            else list.forEach { t ->
                if (taskDao.taskById(t.id) == null) taskDao.insertTask(t)
            }
        }

        // --- Occurrences: unique index (taskId, epochDay) also guards merges.
        // Merge mode regenerates ids, so we remember old->new to re-point the
        // review items below. ---
        val occurrenceIdMap = HashMap<Long, Long>()
        root.optJSONArray("occurrences")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toOccurrence() }
            if (replace) list.forEach { o ->
                taskDao.insertOccurrence(o)
                occurrenceIdMap[o.id] = o.id
            }
            else list.forEach { o ->
                val existing = taskDao.occurrenceForTaskDay(o.taskId, o.epochDay)
                if (existing != null) {
                    occurrenceIdMap[o.id] = existing.id
                } else {
                    val newId = taskDao.insertOccurrence(o.copy(id = 0L))
                    occurrenceIdMap[o.id] = newId
                }
            }
        }

        // --- Subtasks ---
        root.optJSONArray("subtasks")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toSubtask() }
            if (replace) taskDao.insertSubtasks(list)
            else list.forEach { s ->
                val existing = taskDao.subtasksOf(s.taskId)
                if (existing.none { it.title == s.title && it.position == s.position }) {
                    taskDao.insertSubtask(s.copy(id = 0L))
                }
            }
        }

        // --- Goals ---
        root.optJSONArray("goals")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toGoal() }
            if (replace) metaDao.insertGoals(list)
            else list.forEach { g ->
                if (metaDao.goalById(g.id) == null) metaDao.upsertGoal(g)
            }
        }

        // --- Reviews & items ---
        root.optJSONArray("dailyReviews")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toReview() }
            if (replace) metaDao.insertReviews(list)
            else list.forEach { r ->
                if (metaDao.reviewFor(r.epochDay) == null) metaDao.upsertReview(r)
            }
        }
        root.optJSONArray("reviewItems")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toReviewItem() }
            if (replace) metaDao.insertReviewItems(list)
            else list.forEach { ri ->
                // Re-point the item to the merged occurrence id.
                val mappedOccId = occurrenceIdMap[ri.occurrenceId] ?: ri.occurrenceId
                val existing = metaDao.reviewItemsFor(ri.reviewEpochDay)
                if (existing.none { it.occurrenceId == mappedOccId && it.taskTitle == ri.taskTitle }) {
                    metaDao.insertReviewItem(ri.copy(id = 0L, occurrenceId = mappedOccId))
                }
            }
        }

        // --- Achievements ---
        root.optJSONArray("achievements")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toAchievement() }
            if (replace) metaDao.insertAchievements(list)
            else list.forEach { a ->
                // Insert only achievements the device has NOT unlocked yet;
                // writing the already-present ones was a no-op that silently
                // dropped every newly imported achievement.
                if (!metaDao.unlockedKeys().contains(a.key)) metaDao.upsertAchievement(a)
            }
        }

        // --- Productivity history ---
        root.optJSONArray("productivityHistory")?.let { arr ->
            val list = (0 until arr.length()).map { arr.getJSONObject(it).toHistory() }
            if (replace) metaDao.insertHistoryList(list)
            else list.forEach { h -> metaDao.upsertHistory(h) }
        }

        // --- v2 sections (templates / focus / reflections) ---
        if (schema >= 2) {
            // Templates actually imported (merge): only their tasks are attached.
            val importedTemplateIds = HashSet<Long>()
            root.optJSONArray("templates")?.let { arr ->
                val list = (0 until arr.length()).map { arr.getJSONObject(it).toTemplate() }
                list.forEach { t ->
                    if (replace) {
                        templateDao?.insertTemplate(t)
                        importedTemplateIds.add(t.id)
                    } else if (templateDao?.templateById(t.id) == null) {
                        templateDao?.insertTemplate(t)
                        importedTemplateIds.add(t.id)
                    }
                }
            }
            root.optJSONArray("templateTasks")?.let { arr ->
                val list = (0 until arr.length()).map { arr.getJSONObject(it).toTemplateTask() }
                if (replace) {
                    templateDao?.insertTemplateTasks(list)
                } else list.forEach { tt ->
                    // Skip tasks of templates that were NOT imported here —
                    // attaching them to an unrelated local template with the
                    // same id would silently corrupt both.
                    if (tt.templateId in importedTemplateIds) {
                        val exists = templateDao?.tasksOf(tt.templateId)
                            ?.any { it.title == tt.title && it.position == tt.position } == true
                        if (!exists) templateDao?.insertTemplateTask(tt.copy(id = 0L))
                    }
                }
            }
            // Focus sessions: merge regenerates ids, so interruptions must be
            // re-pointed to the new (or existing) session ids — otherwise the
            // FK on focus_interruptions.sessionId fails the whole restore.
            val sessionIdMap = HashMap<Long, Long>()
            root.optJSONArray("focusSessions")?.let { arr ->
                val list = (0 until arr.length()).map { arr.getJSONObject(it).toFocusSession() }
                list.forEach { s ->
                    if (replace) {
                        focusDao?.insertSession(s)
                        sessionIdMap[s.id] = s.id
                    } else {
                        val existing = focusDao?.sessionById(s.id)
                        if (existing != null) {
                            sessionIdMap[s.id] = existing.id
                        } else {
                            val newId = focusDao?.insertSession(s.copy(id = 0L)) ?: 0L
                            sessionIdMap[s.id] = newId
                        }
                    }
                }
            }
            root.optJSONArray("focusInterruptions")?.let { arr ->
                val list = (0 until arr.length()).map { arr.getJSONObject(it).toFocusInterruption() }
                if (replace) {
                    focusDao?.insertInterruptions(list)
                } else list.forEach { i ->
                    val newSessionId = sessionIdMap[i.sessionId] ?: return@forEach
                    val already = focusDao?.interruptionsOf(newSessionId)
                        ?.any { it.atMillis == i.atMillis && it.reason == i.reason } == true
                    if (!already) {
                        focusDao?.insertInterruption(i.copy(id = 0L, sessionId = newSessionId))
                    }
                }
            }
            root.optJSONArray("monthlyReflections")?.let { arr ->
                val list = (0 until arr.length()).map { arr.getJSONObject(it).toReflection() }
                list.forEach { r ->
                    reportDao?.upsertReflection(r)
                }
            }
        }
    }

    // ============================================================
    // Automatic local backup
    // ============================================================

    private fun autoBackupDir(): File = File(context.filesDir, "backups").apply { mkdirs() }

    /** Keeps the newest [keep] automatic backups inside app storage. */
    suspend fun autoBackup(keep: Int = 4): File? = withContext(Dispatchers.IO) {
        try {
            val json = exportJson().toString(2).toByteArray(Charsets.UTF_8)
            val dir = autoBackupDir()
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.ROOT)
                .format(java.util.Date())
            val file = File(dir, "auto_backup_$stamp.json")
            file.writeBytes(json)
            // prune old files
            dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(keep)?.forEach { it.delete() }
            file
        } catch (e: Exception) {
            null
        }
    }

    fun autoBackupFiles(): List<File> =
        autoBackupDir().listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun lastAutoBackupAt(): Long = autoBackupFiles().firstOrNull()?.lastModified() ?: 0L

    suspend fun restoreFromAutoBackup(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            database.withTransaction {
                clearAll()
                importAll(root, replace = true)
            }
            true
        } catch (e: Exception) {
            false
        }
    }
}

// ================================================================
// JSON mapping
// ================================================================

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

private fun TemplateEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("name", name); put("description", description)
    put("iconKey", iconKey); put("categoryKey", categoryKey); put("priority", priority.name)
    put("colorHex", colorHex); put("isRoutine", isRoutine); put("isPrebuilt", isPrebuilt)
    put("isFavorite", isFavorite); put("lastUsedAt", lastUsedAt); put("createdAt", createdAt)
}

private fun JSONObject.toTemplate(): TemplateEntity = TemplateEntity(
    id = optLong("id"), name = optString("name"), description = optString("description"),
    iconKey = optString("iconKey"), categoryKey = optString("categoryKey"),
    priority = priorityOf(optString("priority")),
    colorHex = optString("colorHex"), isRoutine = optBoolean("isRoutine"),
    isPrebuilt = optBoolean("isPrebuilt"), isFavorite = optBoolean("isFavorite"),
    lastUsedAt = optLong("lastUsedAt"), createdAt = optLong("createdAt")
)

private fun TemplateTaskEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("templateId", templateId); put("title", title); put("position", position)
    put("durationMinutes", durationMinutes); put("startMinutes", startMinutes ?: JSONObject.NULL)
    put("notes", notes); put("subtasksCsv", subtasksCsv)
}

private fun JSONObject.toTemplateTask(): TemplateTaskEntity = TemplateTaskEntity(
    id = optLong("id"), templateId = optLong("templateId"), title = optString("title"),
    position = optInt("position"), durationMinutes = optInt("durationMinutes", 30),
    startMinutes = if (has("startMinutes") && !isNull("startMinutes") && !optString("startMinutes").isBlank()) optInt("startMinutes") else null,
    notes = optString("notes"), subtasksCsv = optString("subtasksCsv")
)

private fun FocusSessionEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("taskId", taskId ?: JSONObject.NULL); put("taskTitle", taskTitle)
    put("categoryId", categoryId ?: JSONObject.NULL)
    put("plannedMinutes", plannedMinutes); put("type", type.name)
    put("startedAt", startedAt); put("endedAt", endedAt ?: JSONObject.NULL)
    put("focusMillis", focusMillis); put("pauseMillis", pauseMillis)
    put("status", status.name); put("interruptionCount", interruptionCount)
    put("pomodoroIndex", pomodoroIndex)
    put("startedAtEpochDay", startedAtEpochDay); put("startedAtMinuteOfDay", startedAtMinuteOfDay)
}

private fun JSONObject.toFocusSession(): FocusSessionEntity = FocusSessionEntity(
    id = optLong("id"),
    taskId = if (has("taskId") && !isNull("taskId") && !optString("taskId").isBlank()) optLong("taskId") else null,
    taskTitle = optString("taskTitle"),
    categoryId = if (has("categoryId") && !isNull("categoryId") && !optString("categoryId").isBlank()) optLong("categoryId") else null,
    plannedMinutes = optInt("plannedMinutes", 25),
    type = focusTypeOf(optString("type")),
    startedAt = optLong("startedAt"),
    endedAt = if (has("endedAt") && !isNull("endedAt") && !optString("endedAt").isBlank()) optLong("endedAt") else null,
    focusMillis = optLong("focusMillis"), pauseMillis = optLong("pauseMillis"),
    status = focusStatusOf(optString("status")),
    interruptionCount = optInt("interruptionCount"), pomodoroIndex = optInt("pomodoroIndex"),
    startedAtEpochDay = optLong("startedAtEpochDay"), startedAtMinuteOfDay = optInt("startedAtMinuteOfDay")
)

private fun FocusInterruptionEntity.toJson(): JSONObject = JSONObject().apply {
    put("id", id); put("sessionId", sessionId); put("reason", reason)
    put("note", note); put("atMillis", atMillis)
}

private fun JSONObject.toFocusInterruption(): FocusInterruptionEntity = FocusInterruptionEntity(
    id = optLong("id"), sessionId = optLong("sessionId"), reason = optString("reason"),
    note = optString("note"), atMillis = optLong("atMillis")
)

private fun MonthlyReflectionEntity.toJson(): JSONObject = JSONObject().apply {
    put("year", year); put("month", month); put("wentWell", wentWell)
    put("toImprove", toImprove); put("biggestAchievement", biggestAchievement)
    put("biggestChallenge", biggestChallenge); put("nextMonthGoals", nextMonthGoals)
    put("updatedAt", updatedAt)
}

private fun JSONObject.toReflection(): MonthlyReflectionEntity = MonthlyReflectionEntity(
    year = optInt("year"), month = optInt("month"), wentWell = optString("wentWell"),
    toImprove = optString("toImprove"), biggestAchievement = optString("biggestAchievement"),
    biggestChallenge = optString("biggestChallenge"), nextMonthGoals = optString("nextMonthGoals"),
    updatedAt = optLong("updatedAt")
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

private fun focusTypeOf(name: String): com.naplanner.app.domain.model.FocusSessionType =
    com.naplanner.app.domain.model.FocusSessionType.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.FocusSessionType.POMODORO

private fun focusStatusOf(name: String): com.naplanner.app.domain.model.FocusStatus =
    com.naplanner.app.domain.model.FocusStatus.values().firstOrNull { it.name == name }
        ?: com.naplanner.app.domain.model.FocusStatus.COMPLETED
