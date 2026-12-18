package com.naplanner.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.local.entity.CategoryEntity
import com.naplanner.app.data.local.entity.DailyReviewEntity
import com.naplanner.app.data.local.entity.GoalEntity
import com.naplanner.app.data.local.entity.HistoryEntity
import com.naplanner.app.data.local.entity.ReviewItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MetaDao {

    // ---------- Categories ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(c: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(list: List<CategoryEntity>)

    @Query("SELECT * FROM categories ORDER BY id")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id")
    suspend fun categories(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun categoryById(id: Long): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun categoryCount(): Int

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    // ---------- Goals ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGoal(g: GoalEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoals(list: List<GoalEntity>)

    @Delete
    suspend fun deleteGoal(g: GoalEntity)

    @Query("SELECT * FROM goals ORDER BY createdAtEpochDay DESC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("UPDATE goals SET manualDelta = manualDelta + :delta WHERE id = :id")
    suspend fun incrementGoalDelta(id: Long, delta: Double)

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun goalById(id: Long): GoalEntity?

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    // ---------- Daily reviews ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReview(r: DailyReviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviews(list: List<DailyReviewEntity>)

    @Query("SELECT * FROM daily_reviews ORDER BY epochDay DESC")
    fun observeReviews(): Flow<List<DailyReviewEntity>>

    @Query("SELECT * FROM daily_reviews WHERE epochDay = :day")
    suspend fun reviewFor(day: Long): DailyReviewEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviewItems(list: List<ReviewItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviewItem(item: ReviewItemEntity)

    @Query("SELECT * FROM review_items WHERE reviewEpochDay = :day")
    suspend fun reviewItemsFor(day: Long): List<ReviewItemEntity>

    @Query("DELETE FROM review_items WHERE reviewEpochDay = :day")
    suspend fun deleteReviewItems(day: Long)

    @Query("DELETE FROM daily_reviews")
    suspend fun clearReviews()

    @Query("DELETE FROM review_items")
    suspend fun clearReviewItems()

    // ---------- Achievements ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAchievement(a: AchievementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAchievements(list: List<AchievementEntity>)

    @Query("SELECT * FROM achievements")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements")
    suspend fun achievementsList(): List<AchievementEntity>

    @Query("SELECT key FROM achievements")
    suspend fun unlockedKeys(): List<String>

    @Query("DELETE FROM achievements")
    suspend fun clearAchievements()

    // ---------- Productivity history ----------
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(h: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistoryList(list: List<HistoryEntity>)

    @Query("SELECT * FROM productivity_history WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay")
    suspend fun historyBetween(from: Long, to: Long): List<HistoryEntity>

    @Query("SELECT * FROM productivity_history ORDER BY epochDay DESC")
    fun observeHistory(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM goals")
    suspend fun exportGoalsAll(): List<GoalEntity>

    @Query("SELECT * FROM daily_reviews")
    suspend fun exportReviewsAll(): List<DailyReviewEntity>

    @Query("SELECT * FROM review_items")
    suspend fun exportReviewItemsAll(): List<ReviewItemEntity>

    @Query("SELECT * FROM productivity_history")
    suspend fun exportHistoryAll(): List<HistoryEntity>

    @Query("SELECT * FROM daily_reviews WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay")
    suspend fun exportReviewsBetween(from: Long, to: Long): List<DailyReviewEntity>

    @Query("SELECT * FROM review_items WHERE reviewEpochDay BETWEEN :from AND :to")
    suspend fun exportReviewItemsBetween(from: Long, to: Long): List<ReviewItemEntity>

    @Query("SELECT * FROM goals WHERE createdAtEpochDay BETWEEN :from AND :to")
    suspend fun exportGoalsBetween(from: Long, to: Long): List<GoalEntity>

    @Query("SELECT * FROM productivity_history WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay")
    suspend fun exportHistoryBetween(from: Long, to: Long): List<HistoryEntity>

    @Query("DELETE FROM productivity_history")
    suspend fun clearHistory()
}
