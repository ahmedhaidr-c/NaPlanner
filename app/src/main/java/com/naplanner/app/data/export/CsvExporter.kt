package com.naplanner.app.data.export

import android.content.Context
import android.net.Uri
import com.naplanner.app.data.local.dao.FocusDao
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.ReportDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.entity.ExportHistoryEntity
import com.naplanner.app.domain.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.time.LocalDate

/**
 * CSV export for every data set. Files are written with a UTF-8 BOM so
 * Arabic text opens correctly in Excel, and every field is escaped by
 * doubling quotes (RFC 4180).
 */

/** Pure CSV escaping logic, shared with the unit tests. */
object CsvEscaper {
    fun escape(v: Any?): String {
        // Values pass through verbatim (booleans as true/false); only the
        // RFC 4180 quoting rules are applied so Arabic text stays intact.
        val s = v?.toString() ?: ""
        return "\"" + s.replace("\"", "\"\"") + "\""
    }

    fun row(vararg cells: Any?): String = cells.joinToString(",") { escape(it) }
}

class CsvExporter(
    private val context: Context,
    private val taskDao: TaskDao,
    private val metaDao: MetaDao,
    private val focusDao: FocusDao,
    private val reportDao: ReportDao
) {

    data class Result(val rows: Int)

    private fun row(vararg cells: Any?): String = CsvEscaper.row(*cells)

    private fun write(uri: Uri, rows: Sequence<String>): Int {
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IllegalStateException("Cannot open output")
        var count = 0
        out.use { stream ->
            val writer = OutputStreamWriter(stream, Charsets.UTF_8)
            writer.write("\uFEFF") // BOM so Arabic shows correctly in Excel
            rows.forEach { line ->
                writer.write(line)
                writer.write("\r\n")
                count++
            }
            writer.flush()
        }
        return count - 1 // exclude the header row
    }

    private suspend fun logExport(format: String, scope: String, file: String, items: Int) {
        reportDao.insertExport(
            ExportHistoryEntity(
                format = format, scope = scope, fileName = file,
                itemCount = items, createdAt = System.currentTimeMillis()
            )
        )
    }

    fun dayLabel(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).toString()

    // ---------- Tasks ----------
    suspend fun exportTasks(uri: Uri, from: Long? = null, to: Long? = null): Result =
        withContext(Dispatchers.IO) {
            val tasks = if (from != null && to != null) taskDao.exportTasksBetween(from, to)
            else taskDao.exportTasksAll()
            val cats = metaDao.categories().associateBy { it.id }
            val rows = sequence {
                yield(
                    row("id", "title", "description", "category", "priority", "status",
                        "isRecurring", "recurrence", "date", "startTime", "endTime",
                        "estimatedMinutes", "notes", "createdAt")
                )
                tasks.forEach { t ->
                    yield(
                        row(
                            t.id, t.title, t.description,
                            cats[t.categoryId]?.name ?: "",
                            t.priority.name, t.status.name,
                            t.isRecurring, t.recurrence.name,
                            dayLabel(t.anchorEpochDay),
                            t.startMinutes?.let { DateUtils.formatTime(it) } ?: "",
                            t.endMinutes?.let { DateUtils.formatTime(it) } ?: "",
                            t.estimatedMinutes, t.notes, t.createdAt
                        )
                    )
                }
            }
            val n = write(uri, rows)
            logExport("CSV", "tasks", fileNameOf(uri), n)
            Result(n)
        }

    // ---------- Task history (occurrences) ----------
    suspend fun exportOccurrences(uri: Uri, from: Long? = null, to: Long? = null): Result =
        withContext(Dispatchers.IO) {
            val occs = if (from != null && to != null) taskDao.exportOccurrencesBetween(from, to)
            else taskDao.exportOccurrencesAll()
            val tasks = taskDao.exportTasksAll().associateBy { it.id }
            val rows = sequence {
                yield(
                    row("id", "taskTitle", "date", "startTime", "endTime",
                        "status", "completedAt", "actualMinutes")
                )
                occs.forEach { o ->
                    yield(
                        row(
                            o.id, tasks[o.taskId]?.title ?: "", dayLabel(o.epochDay),
                            o.startMinutes?.let { DateUtils.formatTime(it) } ?: "",
                            o.endMinutes?.let { DateUtils.formatTime(it) } ?: "",
                            o.status.name,
                            o.completedAt ?: "",
                            o.actualMinutes
                        )
                    )
                }
            }
            val n = write(uri, rows)
            logExport("CSV", "history", fileNameOf(uri), n)
            Result(n)
        }

    // ---------- Subtasks ----------
    suspend fun exportSubtasks(uri: Uri): Result = withContext(Dispatchers.IO) {
        val subs = taskDao.exportSubtasksAll()
        val tasks = taskDao.exportTasksAll().associateBy { it.id }
        val rows = sequence {
            yield(row("id", "taskTitle", "title", "isDone", "position"))
            subs.forEach { s ->
                yield(row(s.id, tasks[s.taskId]?.title ?: "", s.title, s.isDone, s.position))
            }
        }
        val n = write(uri, rows)
        logExport("CSV", "subtasks", fileNameOf(uri), n)
        Result(n)
    }

    // ---------- Categories ----------
    suspend fun exportCategories(uri: Uri): Result = withContext(Dispatchers.IO) {
        val cats = metaDao.categories()
        val rows = sequence {
            yield(row("id", "name", "colorHex", "iconKey", "isCustom"))
            cats.forEach { c -> yield(row(c.id, c.name, c.colorHex, c.iconKey, c.isCustom)) }
        }
        val n = write(uri, rows)
        logExport("CSV", "categories", fileNameOf(uri), n)
        Result(n)
    }

    // ---------- Goals ----------
    suspend fun exportGoals(uri: Uri, from: Long? = null, to: Long? = null): Result =
        withContext(Dispatchers.IO) {
            val goals = if (from != null && to != null) metaDao.exportGoalsBetween(from, to)
            else metaDao.exportGoalsAll()
            val cats = metaDao.categories().associateBy { it.id }
            val rows = sequence {
                yield(row("id", "title", "type", "category", "targetValue", "unit",
                    "autoCount", "manualDelta", "deadline", "status", "created"))
                goals.forEach { g ->
                    yield(
                        row(
                            g.id, g.title, g.type.name, cats[g.categoryId]?.name ?: "",
                            g.targetValue, g.unit, g.autoCount, g.manualDelta,
                            g.deadlineEpochDay?.let { dayLabel(it) } ?: "",
                            g.status.name, dayLabel(g.createdAtEpochDay)
                        )
                    )
                }
            }
            val n = write(uri, rows)
            logExport("CSV", "goals", fileNameOf(uri), n)
            Result(n)
        }

    // ---------- Focus sessions ----------
    suspend fun exportFocus(uri: Uri, from: Long? = null, to: Long? = null): Result =
        withContext(Dispatchers.IO) {
            val sessions = if (from != null && to != null) {
                focusDao.sessionsBetween(from, to)
            } else focusDao.allSessions()
            val cats = metaDao.categories().associateBy { it.id }
            val rows = sequence {
                yield(row("id", "taskTitle", "category", "type", "plannedMinutes",
                    "startedAt", "endedAt", "focusMinutes", "pauseMinutes",
                    "status", "interruptionCount"))
                sessions.forEach { s ->
                    yield(
                        row(
                            s.id, s.taskTitle, cats[s.categoryId]?.name ?: "", s.type.name,
                            s.plannedMinutes,
                            java.time.Instant.ofEpochMilli(s.startedAt).toString(),
                            s.endedAt?.let { java.time.Instant.ofEpochMilli(it).toString() } ?: "",
                            s.focusMillis / 60000.0, s.pauseMillis / 60000.0,
                            s.status.name, s.interruptionCount
                        )
                    )
                }
            }
            val n = write(uri, rows)
            logExport("CSV", "focus", fileNameOf(uri), n)
            Result(n)
        }

    // ---------- Daily reviews ----------
    suspend fun exportReviews(uri: Uri, from: Long? = null, to: Long? = null): Result =
        withContext(Dispatchers.IO) {
            val reviews = if (from != null && to != null) metaDao.exportReviewsBetween(from, to)
            else metaDao.exportReviewsAll()
            val rows = sequence {
                yield(row("date", "plannedCount", "completedCount", "incompleteCount",
                    "postponedCount", "completionRate", "plannedMinutes", "actualMinutes",
                    "bestAchievement", "improvementNote"))
                reviews.forEach { r ->
                    yield(
                        row(
                            dayLabel(r.epochDay), r.plannedCount, r.completedCount,
                            r.incompleteCount, r.postponedCount,
                            "%.0f%%".format(java.util.Locale.ROOT, r.completionRate * 100),
                            r.plannedMinutes, r.actualMinutes,
                            r.bestAchievement, r.improvementNote
                        )
                    )
                }
            }
            val n = write(uri, rows)
            logExport("CSV", "reviews", fileNameOf(uri), n)
            Result(n)
        }

    // ---------- Productivity history ----------
    suspend fun exportHistory(uri: Uri, from: Long? = null, to: Long? = null): Result =
        withContext(Dispatchers.IO) {
            val hist = if (from != null && to != null) metaDao.exportHistoryBetween(from, to)
            else metaDao.exportHistoryAll()
            val rows = sequence {
                yield(row("date", "completed", "due", "minutes", "rate"))
                hist.forEach { h ->
                    // Locale.ROOT: keep ASCII digits in CSVs on Arabic-locale
                    // devices so parsers (and spreadsheets) read stable numbers.
                    val rate = if (h.due == 0) "0%" else "%.0f%%".format(java.util.Locale.ROOT, h.completed.toFloat() / h.due * 100)
                    yield(row(dayLabel(h.epochDay), h.completed, h.due, h.minutes, rate))
                }
            }
            val n = write(uri, rows)
            logExport("CSV", "history", fileNameOf(uri), n)
            Result(n)
        }

    private fun fileNameOf(uri: Uri): String =
        uri.lastPathSegment?.substringAfterLast('/') ?: "export.csv"
}
