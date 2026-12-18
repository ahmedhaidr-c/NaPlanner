package com.naplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.naplanner.app.data.local.entity.TemplateEntity
import com.naplanner.app.data.local.entity.TemplateTaskEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TemplateDao {

    // ---------- Templates ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(t: TemplateEntity): Long

    @Update
    suspend fun updateTemplate(t: TemplateEntity)

    @Query("SELECT * FROM task_templates ORDER BY createdAt DESC")
    fun observeTemplates(): Flow<List<TemplateEntity>>

    @Query("SELECT * FROM task_templates ORDER BY createdAt DESC")
    suspend fun allTemplates(): List<TemplateEntity>

    @Query("SELECT * FROM task_templates WHERE id = :id")
    suspend fun templateById(id: Long): TemplateEntity?

    @Query("SELECT COUNT(*) FROM task_templates WHERE isPrebuilt = 0 AND name = :name")
    suspend fun userTemplateCountByName(name: String): Int

    @Query("UPDATE task_templates SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE task_templates SET lastUsedAt = :at WHERE id = :id")
    suspend fun markUsed(id: Long, at: Long)

    @Query("SELECT * FROM task_templates WHERE isPrebuilt = 1")
    suspend fun prebuiltTemplates(): List<TemplateEntity>

    @Query("DELETE FROM task_templates WHERE id = :id")
    suspend fun deleteTemplate(id: Long)

    @Query("DELETE FROM task_templates")
    suspend fun clearTemplates()

    // ---------- Template tasks ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateTask(t: TemplateTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateTasks(list: List<TemplateTaskEntity>)

    @Query("SELECT * FROM template_tasks WHERE templateId = :templateId ORDER BY position")
    fun observeTemplateTasks(templateId: Long): Flow<List<TemplateTaskEntity>>

    @Query("SELECT * FROM template_tasks WHERE templateId = :templateId ORDER BY position")
    suspend fun tasksOf(templateId: Long): List<TemplateTaskEntity>

    @Query("SELECT * FROM template_tasks ORDER BY templateId, position")
    suspend fun allTemplateTasks(): List<TemplateTaskEntity>

    @Query("DELETE FROM template_tasks WHERE templateId = :templateId")
    suspend fun deleteTasksOf(templateId: Long)

    @Query("DELETE FROM template_tasks")
    suspend fun clearTemplateTasks()
}
