package com.naplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.naplanner.app.data.local.entity.ExportHistoryEntity
import com.naplanner.app.data.local.entity.MonthlyReflectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReportDao {

    // ---------- Monthly reflections ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReflection(r: MonthlyReflectionEntity)

    @Query("SELECT * FROM monthly_reflections WHERE year = :year AND month = :month")
    suspend fun reflectionFor(year: Int, month: Int): MonthlyReflectionEntity?

    @Query("SELECT * FROM monthly_reflections ORDER BY year DESC, month DESC")
    fun observeReflections(): Flow<List<MonthlyReflectionEntity>>

    @Query("SELECT * FROM monthly_reflections ORDER BY year DESC, month DESC")
    suspend fun reflectionList(): List<MonthlyReflectionEntity>

    @Query("SELECT * FROM monthly_reflections WHERE year = :year AND month = :month")
    fun observeReflection(year: Int, month: Int): Flow<MonthlyReflectionEntity?>

    @Query("DELETE FROM monthly_reflections WHERE year = :year AND month = :month")
    suspend fun deleteReflection(year: Int, month: Int)

    @Query("DELETE FROM monthly_reflections")
    suspend fun clearReflections()

    // ---------- Export history ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExport(e: ExportHistoryEntity): Long

    @Query("SELECT * FROM export_history ORDER BY createdAt DESC LIMIT 50")
    fun observeExports(): Flow<List<ExportHistoryEntity>>

    @Query("SELECT * FROM export_history WHERE id = :id")
    suspend fun exportById(id: Long): ExportHistoryEntity?

    @Query("DELETE FROM export_history WHERE id = :id")
    suspend fun deleteExport(id: Long)

    @Query("DELETE FROM export_history")
    suspend fun clearExports()
}
