package com.naplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.naplanner.app.data.local.entity.FocusInterruptionEntity
import com.naplanner.app.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusDao {

    // ---------- Sessions ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(s: FocusSessionEntity): Long

    @Update
    suspend fun updateSession(s: FocusSessionEntity)

    @Query("SELECT * FROM focus_sessions WHERE id = :id")
    suspend fun sessionById(id: Long): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions WHERE status = 'RUNNING' LIMIT 1")
    suspend fun runningSession(): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions WHERE status IN ('RUNNING','PAUSED') ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeSession(): FocusSessionEntity?

    @Query("SELECT * FROM focus_sessions WHERE status IN ('RUNNING','PAUSED') ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC LIMIT 100")
    fun observeRecentSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE id = :id")
    fun observeSession(id: Long): Flow<FocusSessionEntity?>

    @Query("SELECT * FROM focus_sessions WHERE startedAtEpochDay BETWEEN :from AND :to")
    suspend fun sessionsBetween(from: Long, to: Long): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions WHERE startedAtEpochDay BETWEEN :from AND :to")
    fun observeSessionsBetween(from: Long, to: Long): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE taskId = :taskId ORDER BY startedAt DESC")
    suspend fun sessionsOfTask(taskId: Long): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions")
    suspend fun allSessions(): List<FocusSessionEntity>

    @Query(
        "UPDATE focus_sessions SET status = 'CANCELLED', endedAt = :now " +
            "WHERE status IN ('RUNNING','PAUSED')"
    )
    suspend fun cancelActiveSessions(now: Long)

    @Query("DELETE FROM focus_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM focus_sessions")
    suspend fun clearSessions()

    // ---------- Interruptions ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInterruption(i: FocusInterruptionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInterruptions(list: List<FocusInterruptionEntity>)

    @Query("SELECT * FROM focus_interruptions WHERE sessionId = :sessionId ORDER BY atMillis")
    suspend fun interruptionsOf(sessionId: Long): List<FocusInterruptionEntity>

    @Query("SELECT * FROM focus_interruptions WHERE sessionId = :sessionId ORDER BY atMillis")
    fun observeInterruptions(sessionId: Long): Flow<List<FocusInterruptionEntity>>

    @Query("SELECT * FROM focus_interruptions")
    suspend fun allInterruptions(): List<FocusInterruptionEntity>

    @Query("DELETE FROM focus_interruptions")
    suspend fun clearInterruptions()
}
