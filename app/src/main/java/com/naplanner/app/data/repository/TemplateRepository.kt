package com.naplanner.app.data.repository

import android.content.Context
import android.net.Uri
import com.naplanner.app.data.local.dao.TemplateDao
import com.naplanner.app.data.local.entity.TemplateEntity
import com.naplanner.app.data.local.entity.toDomain
import com.naplanner.app.data.local.entity.toEntity
import com.naplanner.app.data.local.entity.TemplateTaskEntity
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.model.Subtask
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.model.Template
import com.naplanner.app.domain.model.TemplateTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Template management. Key rule: creating tasks from a template produces
 * independent task rows — later template edits never touch them. The
 * template only stores configuration, not links to created tasks.
 */
class TemplateRepository(
    private val context: Context,
    private val dao: TemplateDao,
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository
) {

    fun observeTemplates(): Flow<List<Template>> =
        dao.observeTemplates().map { list -> list.map { it.toDomain(emptyList()) } }

    suspend fun allTemplates(): List<Template> =
        dao.allTemplates().map { t -> t.toDomain(dao.tasksOf(t.id)) }

    suspend fun templateById(id: Long): Template? =
        dao.templateById(id)?.let { t ->
            t.toDomain(dao.tasksOf(t.id))
        }

    suspend fun tasksOfTemplate(id: Long): List<TemplateTask> =
        dao.tasksOf(id).map { it.toDomain() }

    /** Creates or updates a template. Never affects already-created tasks. */
    suspend fun saveTemplate(template: Template): Long {
        val now = System.currentTimeMillis()
        val entity = template.toEntity().let {
            if (template.id == 0L) it.copy(createdAt = now) else it
        }
        val id = if (template.id == 0L) {
            dao.insertTemplate(entity)
        } else {
            dao.updateTemplate(entity)
            template.id
        }
        dao.deleteTasksOf(id)
        dao.insertTemplateTasks(
            template.tasks.filter { it.title.isNotBlank() }
                .mapIndexed { index, t -> t.toEntity().copy(templateId = id, position = index) }
        )
        return id
    }

    /** Duplicates a template (name gets " 2" suffix when needed).
     * [displayBase] is the localized name to copy so a duplicated prebuilt
     * template does not carry its raw resource key as its name. */
    suspend fun duplicateTemplate(id: Long, displayBase: String? = null): Long? {
        val t = dao.templateById(id) ?: return null
        val tasks = dao.tasksOf(id)
        val newName = uniqueName(displayBase ?: t.name)
        val newId = dao.insertTemplate(
            t.copy(id = 0L, name = newName, isPrebuilt = false, isFavorite = false,
                lastUsedAt = 0L, createdAt = System.currentTimeMillis())
        )
        dao.insertTemplateTasks(tasks.map { it.copy(id = 0L, templateId = newId) })
        return newId
    }

    private suspend fun uniqueName(base: String): String {
        var name = base
        var n = 2
        while (dao.userTemplateCountByName(name) > 0) {
            name = "$base $n"
            n++
        }
        return name
    }

    suspend fun deleteTemplate(id: Long) = dao.deleteTemplate(id)
    suspend fun setFavorite(id: Long, favorite: Boolean) = dao.setFavorite(id, favorite)
    suspend fun markUsed(id: Long) = dao.markUsed(id, System.currentTimeMillis())

    // ============================================================
    // Creating tasks from a template
    // ============================================================

    /**
     * Creates independent tasks on [startDateEpochDay] (routines: same day,
     * times from the template offsets). Returns the number of created tasks.
     * Each task is a brand-new row; nothing links it back except its origin
     * in the user's memory — editing the template later cannot change it.
     */
    suspend fun applyTemplate(
        templateId: Long,
        startDateEpochDay: Long,
        overrides: Map<Int, Pair<String, Int?>> = emptyMap() // position -> (title, startMinutes|null)
    ): Int = withContext(Dispatchers.IO) {
        val entity = dao.templateById(templateId) ?: return@withContext 0
        val tasks = dao.tasksOf(templateId).sortedBy { it.position }
        val categories = metaRepo.categories()
        // categoryKey maps to a default category icon; fall back to "personal".
        val category = categories.firstOrNull { it.iconKey == entity.categoryKey }
            ?: categories.firstOrNull { it.iconKey == "personal" }

        var created = 0
        tasks.forEach { tt ->
            val override = overrides[tt.position]
            val title = override?.first?.takeIf { it.isNotBlank() } ?: tt.title
            val start = override?.second ?: tt.startMinutes
            created += createSingleTask(
                title = title,
                dateEpochDay = startDateEpochDay,
                startMinutes = start,
                durationMinutes = tt.durationMinutes,
                priority = entity.priority,
                colorHex = entity.colorHex,
                categoryId = category?.id,
                notes = tt.notes,
                subtaskTitles = tt.subtasksCsv.split("|").map { s -> s.trim() }.filter { it.isNotBlank() }
            )
        }
        markUsed(templateId)
        created
    }

    private suspend fun createSingleTask(
        title: String,
        dateEpochDay: Long,
        startMinutes: Int?,
        durationMinutes: Int,
        priority: Priority,
        colorHex: String,
        categoryId: Long?,
        notes: String,
        subtaskTitles: List<String>
    ): Int {
        val task = Task(
            title = title,
            description = "",
            categoryId = categoryId,
            colorHex = colorHex,
            priority = priority,
            startMinutes = startMinutes,
            endMinutes = startMinutes?.let { s -> s + durationMinutes },
            estimatedMinutes = durationMinutes.coerceAtLeast(5),
            notes = notes,
            anchorEpochDay = dateEpochDay
        )
        val subtasks = subtaskTitles.map { s -> Subtask(title = s) }
        return try {
            tasksRepo.saveTask(task, subtasks)
            1
        } catch (e: Exception) {
            0
        }
    }

    /** Converts an existing task (with subtasks) into a reusable template. */
    suspend fun templateFromTask(task: Task, subtasks: List<Subtask>): Long {
        val name = uniqueName(task.title)
        val id = dao.insertTemplate(
            TemplateEntity(
                name = name,
                description = task.description.take(120),
                iconKey = "other",
                categoryKey = "personal",
                priority = task.priority,
                colorHex = task.colorHex,
                isRoutine = false,
                isPrebuilt = false,
                createdAt = System.currentTimeMillis()
            )
        )
        dao.insertTemplateTasks(
            listOf(
                TemplateTaskEntity(
                    templateId = id,
                    title = task.title,
                    position = 0,
                    durationMinutes = task.estimatedMinutes,
                    startMinutes = task.startMinutes,
                    notes = task.notes,
                    subtasksCsv = subtasks.joinToString("|") { it.title }
                )
            )
        )
        return id
    }

    // ============================================================
    // Prebuilt templates (17)
    // ============================================================

    suspend fun ensurePrebuiltTemplates() {
        if (dao.prebuiltTemplates().isNotEmpty()) return
        PREBUILT.forEach { (template, tasks) ->
            // PREBUILT already holds entities; map with plain copy().
            val id = dao.insertTemplate(
                template.copy(createdAt = System.currentTimeMillis())
            )
            dao.insertTemplateTasks(
                tasks.mapIndexed { index, t ->
                    t.copy(templateId = id, position = index)
                }
            )
        }
    }

    // ============================================================
    // Template import/export (JSON via SAF)
    // ============================================================

    suspend fun exportTemplate(id: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val t = dao.templateById(id) ?: return@withContext false
            val tasks = dao.tasksOf(id)
            val root = JSONObject().apply {
                put("naplannerTemplate", true)
                put("schemaVersion", 1)
                put("template", t.toJson())
                put("tasks", JSONArray(tasks.map { it.toJson() }))
            }
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } != null
        } catch (e: Exception) {
            false
        }
    }

    suspend fun importTemplate(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: return@withContext false
            val root = JSONObject(text)
            if (!root.optBoolean("naplannerTemplate", false)) return@withContext false
            val tJson = root.getJSONObject("template")
            val name = uniqueName(tJson.optString("name", "Template"))
            val newId = dao.insertTemplate(
                TemplateEntity(
                    name = name,
                    description = tJson.optString("description"),
                    iconKey = tJson.optString("iconKey", "other"),
                    categoryKey = tJson.optString("categoryKey", "personal"),
                    priority = Priority.values().firstOrNull { it.name == tJson.optString("priority") }
                        ?: Priority.MEDIUM,
                    colorHex = tJson.optString("colorHex", "#2563EB"),
                    isRoutine = tJson.optBoolean("isRoutine"),
                    isPrebuilt = false,
                    createdAt = System.currentTimeMillis()
                )
            )
            root.optJSONArray("tasks")?.let { arr ->
                dao.insertTemplateTasks((0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    TemplateTaskEntity(
                        templateId = newId,
                        title = o.optString("title"),
                        position = o.optInt("position", i),
                        durationMinutes = o.optInt("durationMinutes", 30),
                        startMinutes = if (o.isNull("startMinutes")) null else o.optInt("startMinutes"),
                        notes = o.optString("notes", ""),
                        subtasksCsv = o.optString("subtasksCsv", "")
                    )
                })
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun TemplateEntity.toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("description", description); put("iconKey", iconKey)
        put("categoryKey", categoryKey); put("priority", priority.name); put("colorHex", colorHex)
        put("isRoutine", isRoutine)
    }

    private fun TemplateTaskEntity.toJson(): JSONObject = JSONObject().apply {
        put("title", title); put("position", position); put("durationMinutes", durationMinutes)
        put("startMinutes", startMinutes ?: JSONObject.NULL)
        put("notes", notes); put("subtasksCsv", subtasksCsv)
    }

    companion object {
        private fun tt(title: String, minutes: Int, start: Int? = null, subtasks: List<String> = emptyList()) =
            TemplateTaskEntity(templateId = 0L, title = title, durationMinutes = minutes, startMinutes = start,
                subtasksCsv = subtasks.joinToString("|"))

        /** 17 prebuilt templates across study / health / productivity / growth. */
        val PREBUILT: List<Pair<TemplateEntity, List<TemplateTaskEntity>>> = listOf(
            // ===== Study =====
            TemplateEntity(
                name = "tpl_study_daily", description = "tpl_study_daily_d",
                iconKey = "study", categoryKey = "study", colorHex = "#2563EB",
                priority = Priority.HIGH, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_summary", 30, 17 * 60),
                tt("tpl_task_exercises", 45, 18 * 60),
                tt("tpl_task_notes", 20, 19 * 60, listOf("Highlight key ideas", "Write questions"))
            ),
            TemplateEntity(
                name = "tpl_study_exam", description = "tpl_study_exam_d",
                iconKey = "study", categoryKey = "study", colorHex = "#DB2777",
                priority = Priority.URGENT, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_weak_points", 40, 9 * 60),
                tt("tpl_task_summary", 30, 10 * 60),
                tt("tpl_task_mock_exam", 90, 11 * 60),
                tt("tpl_task_exercises", 60, 16 * 60)
            ),
            TemplateEntity(
                name = "tpl_study_lecture", description = "tpl_study_lecture_d",
                iconKey = "study", categoryKey = "study", colorHex = "#0D9488",
                priority = Priority.MEDIUM, isRoutine = false, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_notes", 25, 18 * 60, listOf("Rewrite in own words", "List unclear points")),
                tt("tpl_task_summary", 15, 19 * 60)
            ),
            TemplateEntity(
                name = "tpl_study_revision", description = "tpl_study_revision_d",
                iconKey = "study", categoryKey = "study", colorHex = "#7C3AED",
                priority = Priority.HIGH, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_review_day", 60, 17 * 60, listOf("This week's material", "Old weak points")),
                tt("tpl_task_mock_exam", 45, 19 * 60)
            ),
            // ===== Health =====
            TemplateEntity(
                name = "tpl_health_morning", description = "tpl_health_morning_d",
                iconKey = "fitness", categoryKey = "fitness", colorHex = "#EA580C",
                priority = Priority.HIGH, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_stretch", 10, 6 * 60 + 15),
                tt("tpl_task_exercise", 30, 6 * 60 + 30, listOf("Warm up", "Main set", "Cool down"))
            ),
            TemplateEntity(
                name = "tpl_health_walking", description = "tpl_health_walking_d",
                iconKey = "health", categoryKey = "health", colorHex = "#16A34A",
                priority = Priority.MEDIUM, isRoutine = false, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_walking", 30, 17 * 60, listOf("Listen to a podcast", "Track steps"))
            ),
            TemplateEntity(
                name = "tpl_health_routine", description = "tpl_health_routine_d",
                iconKey = "health", categoryKey = "health", colorHex = "#16A34A",
                priority = Priority.MEDIUM, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_water", 5, 8 * 60),
                tt("tpl_task_stretch", 10, 21 * 60),
                tt("tpl_task_early_sleep", 5, 22 * 60)
            ),
            // ===== Productivity =====
            TemplateEntity(
                name = "tpl_prod_morning", description = "tpl_prod_morning_d",
                iconKey = "personal", categoryKey = "personal", colorHex = "#2563EB",
                priority = Priority.HIGH, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_wake", 5, 6 * 60),
                tt("tpl_task_water", 5, 6 * 60 + 5),
                tt("tpl_task_exercise", 15, 6 * 60 + 15),
                tt("tpl_task_reading", 20, 6 * 60 + 45),
                tt("tpl_task_study", 45, 7 * 60)
            ),
            TemplateEntity(
                name = "tpl_prod_evening", description = "tpl_prod_evening_d",
                iconKey = "personal", categoryKey = "personal", colorHex = "#475569",
                priority = Priority.MEDIUM, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_plan_tomorrow", 15, 21 * 60, listOf("Top 3 priorities", "Check calendar")),
                tt("tpl_task_reading", 20, 21 * 60 + 30),
                tt("tpl_task_early_sleep", 5, 22 * 60 + 30)
            ),
            TemplateEntity(
                name = "tpl_prod_weekly", description = "tpl_prod_weekly_d",
                iconKey = "work", categoryKey = "work", colorHex = "#D97706",
                priority = Priority.HIGH, isRoutine = false, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_review_day", 30, 18 * 60, listOf("Wins", "Misses", "Lessons")),
                tt("tpl_task_plan_tomorrow", 30, 19 * 60)
            ),
            TemplateEntity(
                name = "tpl_prod_review", description = "tpl_prod_review_d",
                iconKey = "personal", categoryKey = "personal", colorHex = "#0D9488",
                priority = Priority.MEDIUM, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_review_day", 15, 21 * 60, listOf("Completed", "What stopped me", "Tomorrow's first task"))
            ),
            // ===== Personal development =====
            TemplateEntity(
                name = "tpl_pd_reading", description = "tpl_pd_reading_d",
                iconKey = "reading", categoryKey = "reading", colorHex = "#0D9488",
                priority = Priority.MEDIUM, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_reading", 30, 20 * 60, listOf("10 pages minimum", "One note"))
            ),
            TemplateEntity(
                name = "tpl_pd_skill", description = "tpl_pd_skill_d",
                iconKey = "business", categoryKey = "business", colorHex = "#D97706",
                priority = Priority.HIGH, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_theory", 30, 18 * 60),
                tt("tpl_task_practice", 60, 19 * 60)
            ),
            TemplateEntity(
                name = "tpl_pd_language", description = "tpl_pd_language_d",
                iconKey = "study", categoryKey = "study", colorHex = "#7C3AED",
                priority = Priority.HIGH, isRoutine = true, isPrebuilt = true
            ) to listOf(
                tt("tpl_task_voc", 15, 7 * 60, listOf("10 new words", "Review yesterday's")),
                tt("tpl_task_listen", 20, 7 * 60 + 30),
                tt("tpl_task_speak", 15, 8 * 60)
            )
        )
    }
}
