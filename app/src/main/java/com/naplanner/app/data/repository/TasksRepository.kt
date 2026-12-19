package com.naplanner.app.data.repository

import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.entity.CategoryCountRow
import com.naplanner.app.data.local.entity.DayCountRow
import com.naplanner.app.data.local.entity.OccurrenceEntity
import com.naplanner.app.data.local.entity.SubtaskCountRow
import com.naplanner.app.data.local.entity.toDomain
import com.naplanner.app.data.local.entity.toEntity
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.model.Subtask
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import com.naplanner.app.domain.util.RecurrenceEngine
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * All task CRUD + occurrence lifecycle logic. Never deletes past occurrences
 * when editing a task: history is the source of truth for analytics.
 */
class TasksRepository(
    private val dao: TaskDao,
    private val db: androidx.room.RoomDatabase? = null
) {

    /** Runs [block] inside one Room transaction when the DB is available. */
    private suspend fun <R> inTransaction(block: suspend () -> R): R {
        val database = db ?: return block()
        return database.withTransaction { block() }
    }

    fun observeTasks(): Flow<List<Task>> = dao.observeTasks().map { list -> list.map { it.toDomain() } }

    fun observeOccurrences(from: Long, to: Long): Flow<List<Occurrence>> =
        dao.observeOccurrencesBetween(from, to).map { list -> list.map { it.toDomain() } }

    fun observeSubtasks(taskId: Long): Flow<List<Subtask>> =
        dao.observeSubtasks(taskId).map { list -> list.map { it.toDomain() } }

    fun observeSubtaskCounts(): Flow<List<SubtaskCountRow>> = dao.observeSubtaskCounts()

    fun observeCompletedDays(): Flow<List<Long>> = dao.observeCompletedDays()

    fun observeTotalCompleted(): Flow<Int> = dao.observeTotalCompleted()

    suspend fun taskById(id: Long): Task? = dao.taskById(id)?.toDomain()

    suspend fun subtasksOf(taskId: Long): List<Subtask> = dao.subtasksOf(taskId).map { it.toDomain() }

    suspend fun occurrenceById(id: Long): Occurrence? = dao.occurrenceById(id)?.toDomain()

    suspend fun occurrencesBetween(from: Long, to: Long): List<Occurrence> =
        dao.occurrencesBetween(from, to).map { it.toDomain() }

    suspend fun completedDays(): List<Long> = dao.completedDaysList()

    suspend fun totalCompleted(): Int = dao.totalCompletedCount()

    suspend fun dayCountRows(from: Long, to: Long): List<DayCountRow> = dao.dayCountRows(from, to)

    suspend fun categoryCounts(since: Long): List<CategoryCountRow> = dao.categoryCompletedCounts(since)

    suspend fun completedInCategorySince(categoryId: Long, since: Long): Int =
        dao.completedInCategorySince(categoryId, since)

    suspend fun recurringTasks(): List<Task> =
        dao.recurringTasks().map { it.toDomain() }

    /**
     * Creates or updates a task and regenerates its future occurrences.
     * Past occurrences (completed / missed / postponed) are never touched.
     */
    suspend fun saveTask(task: Task, subtasks: List<Subtask>): Long = inTransaction {
        val now = System.currentTimeMillis()
        val entity = task.toEntity().let { if (task.id == 0L) it.copy(createdAt = now) else it }
        val id: Long = if (task.id == 0L) {
            dao.insertTask(entity)
        } else {
            dao.updateTask(entity)
            task.id
        }
        dao.deleteSubtasksOf(id)
        subtasks.filter { it.title.isNotBlank() }.forEachIndexed { index, s ->
            dao.insertSubtask(s.toEntity(taskIdIn = id, positionIn = index))
        }

        val today = DateUtils.todayEpochDay()
        if (task.isRecurring && task.recurrence != com.naplanner.app.domain.model.RecurrenceType.NONE) {
            dao.deleteFuturePending(id, today)
            val dates = RecurrenceEngine.datesFor(task.copy(id = id), today, today + 90)
            if (dates.isNotEmpty()) {
                dao.insertOccurrences(dates.map {
                    OccurrenceEntity(taskId = id, epochDay = it, startMinutes = task.startMinutes, endMinutes = task.endMinutes)
                })
            }
        } else {
            dao.deletePendingOf(id)
            val existing = dao.occurrenceForTaskDay(id, task.anchorEpochDay)
            if (existing == null) {
                dao.insertOccurrence(
                    OccurrenceEntity(taskId = id, epochDay = task.anchorEpochDay, startMinutes = task.startMinutes, endMinutes = task.endMinutes)
                )
            }
        }
        id
    }

    /**
     * Marks an occurrence completed. Returns false when the occurrence is
     * overdue-pending and `late` was not confirmed — the UI must then ask the
     * user for explicit confirmation before retrying with late = true.
     */
    suspend fun completeOccurrence(id: Long, late: Boolean): Boolean {
        val occ = dao.occurrenceById(id) ?: return false
        val overdue = ProductivityCalculator.isOverdue(occ.toDomain(), DateUtils.todayEpochDay(), DateUtils.nowMinutes())
        if (overdue && !late) return false
        val s = occ.startMinutes
        val e = occ.endMinutes
        val span = if (s != null && e != null) e - s else 0
        val task = dao.taskById(occ.taskId)
        val actual = if (span > 0) span else (task?.estimatedMinutes ?: 30).coerceAtLeast(1)
        dao.updateOccurrence(
            occ.copy(status = OccurrenceStatus.COMPLETED, completedAt = System.currentTimeMillis(), actualMinutes = actual)
        )
        return true
    }

    suspend fun uncompleteOccurrence(id: Long) {
        val occ = dao.occurrenceById(id) ?: return
        dao.updateOccurrence(occ.copy(status = OccurrenceStatus.PENDING, completedAt = null, actualMinutes = 0))
    }

    /**
     * Postpones: the old occurrence becomes POSTPONED (kept in history, excluded
     * from stats) and a new pending occurrence is created at the new date.
     */
    suspend fun postponeOccurrence(id: Long, newDay: Long, newStart: Int?, newEnd: Int?): Boolean {
        val occ = dao.occurrenceById(id) ?: return false
        if (occ.status == OccurrenceStatus.COMPLETED) return false
        dao.updateOccurrence(occ.copy(status = OccurrenceStatus.POSTPONED))
        val start = newStart ?: occ.startMinutes
        val end = newEnd ?: occ.endMinutes
        val existing = dao.occurrenceForTaskDay(occ.taskId, newDay)
        return if (existing == null) {
            dao.insertOccurrence(
                OccurrenceEntity(taskId = occ.taskId, epochDay = newDay, startMinutes = start, endMinutes = end)
            ) >= 0
        } else if (existing.status == OccurrenceStatus.PENDING) {
            dao.updateOccurrence(existing.copy(startMinutes = start, endMinutes = end))
            true
        } else {
            true // already completed that day; nothing else to schedule
        }
    }

    suspend fun updateOccurrenceTime(id: Long, start: Int?, end: Int?) {
        val occ = dao.occurrenceById(id) ?: return
        dao.updateOccurrence(occ.copy(startMinutes = start, endMinutes = end))
    }

    suspend fun setPriority(taskId: Long, priority: Priority) {
        val t = dao.taskById(taskId) ?: return
        dao.updateTask(t.copy(priority = priority))
    }

    suspend fun deleteTask(taskId: Long) = inTransaction {
        dao.taskById(taskId)?.let { dao.deleteTask(it) }
        dao.deleteOccurrencesOf(taskId)
        dao.deleteSubtasksOf(taskId)
        Unit
    }

    /**
     * Restores a task deleted moments ago (the delete-undo flow).
     * insertTask uses REPLACE, so re-inserting with the ORIGINAL id brings
     * the same task back (occurrences/subtasks were cascade-deleted and are
     * re-created here). Must run in the same transaction to keep the undo
     * atomic.
     */
    suspend fun restoreTask(task: Task, subtasks: List<Subtask>) = inTransaction {
        dao.insertTask(task.toEntity())
        dao.deleteSubtasksOf(task.id)
        subtasks.filter { it.title.isNotBlank() }.forEachIndexed { index, s ->
            dao.insertSubtask(s.toEntity(taskIdIn = task.id, positionIn = index))
        }
        if (task.isRecurring && task.recurrence != com.naplanner.app.domain.model.RecurrenceType.NONE) {
            val today = DateUtils.todayEpochDay()
            val dates = RecurrenceEngine.datesFor(task, today, today + 90)
            if (dates.isNotEmpty()) {
                dao.insertOccurrences(dates.map {
                    OccurrenceEntity(taskId = task.id, epochDay = it, startMinutes = task.startMinutes, endMinutes = task.endMinutes)
                })
            }
        } else {
            if (dao.occurrenceForTaskDay(task.id, task.anchorEpochDay) == null) {
                dao.insertOccurrence(
                    OccurrenceEntity(
                        taskId = task.id,
                        epochDay = task.anchorEpochDay,
                        startMinutes = task.startMinutes,
                        endMinutes = task.endMinutes
                    )
                )
            }
        }
        Unit
    }

    suspend fun markMissedBefore(today: Long): Int = dao.markMissedBefore(today)

    /** Creates upcoming occurrences for recurring tasks within [days] ahead. */
    suspend fun extendRecurringOccurrences(days: Int) {
        val today = DateUtils.todayEpochDay()
        val tasks = dao.recurringTasks().map { it.toDomain() }
        for (t in tasks) {
            val dates = RecurrenceEngine.datesFor(t, today, today + days)
            if (dates.isNotEmpty()) {
                dao.insertOccurrences(dates.map {
                    OccurrenceEntity(taskId = t.id, epochDay = it, startMinutes = t.startMinutes, endMinutes = t.endMinutes)
                })
            }
        }
    }
}
