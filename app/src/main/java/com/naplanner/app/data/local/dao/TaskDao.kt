package com.naplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.naplanner.app.data.local.entity.CategoryCountRow
import com.naplanner.app.data.local.entity.DayCountRow
import com.naplanner.app.data.local.entity.OccurrenceEntity
import com.naplanner.app.data.local.entity.SubtaskCountRow
import com.naplanner.app.data.local.entity.SubtaskEntity
import com.naplanner.app.data.local.entity.TaskEntity
import com.naplanner.app.data.local.entity.WidgetTaskRowEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {

    // ---------- Tasks ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(t: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(list: List<TaskEntity>)

    @Update
    suspend fun updateTask(t: TaskEntity)

    @Delete
    suspend fun deleteTask(t: TaskEntity)

    @Query("SELECT * FROM tasks ORDER BY createdAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun taskById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE isRecurring = 1 AND recurrence != 'NONE'")
    suspend fun recurringTasks(): List<TaskEntity>

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    // ---------- Occurrences ----------
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOccurrences(list: List<OccurrenceEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOccurrence(o: OccurrenceEntity): Long

    @Update
    suspend fun updateOccurrence(o: OccurrenceEntity)

    @Query("SELECT * FROM occurrences WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, startMinutes")
    fun observeOccurrencesBetween(from: Long, to: Long): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM occurrences WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay, startMinutes")
    suspend fun occurrencesBetween(from: Long, to: Long): List<OccurrenceEntity>

    @Query("SELECT * FROM occurrences WHERE id = :id")
    suspend fun occurrenceById(id: Long): OccurrenceEntity?

    @Query("SELECT * FROM occurrences WHERE taskId = :taskId AND epochDay = :day LIMIT 1")
    suspend fun occurrenceForTaskDay(taskId: Long, day: Long): OccurrenceEntity?

    @Query("DELETE FROM occurrences WHERE taskId = :taskId")
    suspend fun deleteOccurrencesOf(taskId: Long)

    @Query("DELETE FROM occurrences WHERE taskId = :taskId AND status = 'PENDING'")
    suspend fun deletePendingOf(taskId: Long)

    @Query("DELETE FROM occurrences WHERE taskId = :taskId AND epochDay >= :from AND status = 'PENDING'")
    suspend fun deleteFuturePending(taskId: Long, from: Long)

    @Query("DELETE FROM occurrences")
    suspend fun clearOccurrences()

    // ---------- Statistics ----------
    @Query("SELECT DISTINCT epochDay FROM occurrences WHERE status = 'COMPLETED' ORDER BY epochDay")
    fun observeCompletedDays(): Flow<List<Long>>

    @Query("SELECT DISTINCT epochDay FROM occurrences WHERE status = 'COMPLETED' ORDER BY epochDay")
    suspend fun completedDaysList(): List<Long>

    @Query("SELECT COUNT(*) FROM occurrences WHERE status = 'COMPLETED'")
    fun observeTotalCompleted(): Flow<Int>

    @Query("SELECT COUNT(*) FROM occurrences WHERE status = 'COMPLETED'")
    suspend fun totalCompletedCount(): Int

    @Query("UPDATE occurrences SET status = 'MISSED' WHERE status = 'PENDING' AND epochDay < :beforeDay")
    suspend fun markMissedBefore(beforeDay: Long): Int

    @Query("SELECT epochDay AS epochDay, " +
        "SUM(CASE WHEN status = 'COMPLETED' THEN 1 ELSE 0 END) AS completed, " +
        "SUM(CASE WHEN status IN ('CANCELLED', 'POSTPONED') THEN 0 ELSE 1 END) AS due, " +
        "SUM(CASE WHEN status = 'COMPLETED' THEN actualMinutes ELSE 0 END) AS minutes " +
        "FROM occurrences WHERE epochDay BETWEEN :from AND :to GROUP BY epochDay")
    suspend fun dayCountRows(from: Long, to: Long): List<DayCountRow>

    @Query("SELECT t.categoryId AS categoryId, COUNT(*) AS cnt FROM occurrences o JOIN tasks t ON t.id = o.taskId " +
        "WHERE o.status = 'COMPLETED' AND o.epochDay >= :since GROUP BY t.categoryId")
    suspend fun categoryCompletedCounts(since: Long): List<CategoryCountRow>

    @Query("SELECT COUNT(*) FROM occurrences o JOIN tasks t ON t.id = o.taskId " +
        "WHERE o.status = 'COMPLETED' AND o.epochDay >= :since AND t.categoryId = :categoryId")
    suspend fun completedInCategorySince(categoryId: Long, since: Long): Int

    // ---------- Subtasks ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtask(s: SubtaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtasks(list: List<SubtaskEntity>)

    @Update
    suspend fun updateSubtask(s: SubtaskEntity)

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY position")
    fun observeSubtasks(taskId: Long): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY position")
    suspend fun subtasksOf(taskId: Long): List<SubtaskEntity>

    @Query("SELECT * FROM tasks")
    suspend fun exportTasksAll(): List<TaskEntity>

    @Query("SELECT * FROM occurrences")
    suspend fun exportOccurrencesAll(): List<OccurrenceEntity>

    @Query("SELECT * FROM subtasks")
    suspend fun exportSubtasksAll(): List<SubtaskEntity>

    @Query("SELECT taskId AS taskId, COUNT(*) AS total, " +
        "SUM(CASE WHEN isDone THEN 1 ELSE 0 END) AS done FROM subtasks GROUP BY taskId")
    fun observeSubtaskCounts(): Flow<List<SubtaskCountRow>>

    // ---------- Widget projections ----------
    @Query(
        "SELECT o.id AS occurrenceId, o.taskId AS taskId, o.epochDay AS epochDay, " +
            "o.startMinutes AS startMinutes, o.status AS status, t.title AS title " +
            "FROM occurrences o JOIN tasks t ON t.id = o.taskId " +
            "WHERE o.epochDay BETWEEN :from AND :to ORDER BY o.startMinutes"
    )
    suspend fun occurrenceTitleRows(from: Long, to: Long): List<WidgetTaskRowEntity>

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasksOf(taskId: Long)

    @Query("DELETE FROM subtasks")
    suspend fun clearSubtasks()

    // ---------- Date-range exports ----------
    @Query(
        "SELECT o.* FROM occurrences o WHERE o.epochDay BETWEEN :from AND :to ORDER BY o.epochDay, o.startMinutes"
    )
    suspend fun exportOccurrencesBetween(from: Long, to: Long): List<OccurrenceEntity>

    @Query(
        "SELECT * FROM tasks WHERE anchorEpochDay BETWEEN :from AND :to OR isRecurring = 1 ORDER BY createdAt"
    )
    suspend fun exportTasksBetween(from: Long, to: Long): List<TaskEntity>
}
