package com.naplanner.app.data.repository

import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.local.entity.CategoryEntity
import com.naplanner.app.data.local.entity.DailyReviewEntity
import com.naplanner.app.data.local.entity.HistoryEntity
import com.naplanner.app.data.local.entity.toDomain
import com.naplanner.app.data.local.entity.toEntity
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.DailyReview
import com.naplanner.app.domain.model.Goal
import com.naplanner.app.domain.model.ReviewItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.room.withTransaction

/** Default categories are stored once; display names are localized via iconKey. */
val DEFAULT_CATEGORIES = listOf(
    Category(name = "Study", colorHex = "#2563EB", iconKey = "study"),
    Category(name = "Work", colorHex = "#475569", iconKey = "work"),
    Category(name = "Health", colorHex = "#16A34A", iconKey = "health"),
    Category(name = "Fitness", colorHex = "#EA580C", iconKey = "fitness"),
    Category(name = "Personal", colorHex = "#7C3AED", iconKey = "personal"),
    Category(name = "Reading", colorHex = "#0D9488", iconKey = "reading"),
    Category(name = "Business", colorHex = "#D97706", iconKey = "business"),
    Category(name = "Other", colorHex = "#64748B", iconKey = "other")
)

class MetaRepository(
    private val dao: MetaDao,
    private val db: androidx.room.RoomDatabase? = null
) {

    private suspend fun <R> inTransaction(block: suspend () -> R): R {
        val database = db ?: return block()
        return database.withTransaction { block() }
    }

    // ---------- Categories ----------
    fun observeCategories(): Flow<List<Category>> =
        dao.observeCategories().map { list -> list.map { it.toDomain() } }

    suspend fun categories(): List<Category> = dao.categories().map { it.toDomain() }

    suspend fun ensureSeedCategories() {
        if (dao.categoryCount() == 0) {
            dao.insertCategories(DEFAULT_CATEGORIES.map { it.toEntity() })
        }
    }

    suspend fun addCategory(name: String, colorHex: String, iconKey: String): Long =
        dao.insertCategory(CategoryEntity(name = name, colorHex = colorHex, iconKey = iconKey, isCustom = true))

    suspend fun categoryById(id: Long): Category? = dao.categoryById(id)?.toDomain()

    // ---------- Goals ----------
    fun observeGoals(): Flow<List<Goal>> =
        dao.observeGoals().map { list -> list.map { it.toDomain() } }

    suspend fun saveGoal(goal: Goal): Long = dao.upsertGoal(goal.toEntity())

    /** Atomic in-DB increment — safe against rapid double taps. */
    suspend fun incrementGoalDelta(id: Long, delta: Double) {
        dao.incrementGoalDelta(id, delta)
    }

    suspend fun deleteGoal(id: Long) {
        dao.goalById(id)?.let { dao.deleteGoal(it) }
    }

    // ---------- Daily reviews ----------
    fun observeReviews(): Flow<List<DailyReview>> =
        dao.observeReviews().map { list -> list.map { it.toDomain() } }

    suspend fun reviewFor(day: Long): DailyReview? = dao.reviewFor(day)?.toDomain()

    suspend fun saveReview(review: DailyReview, items: List<ReviewItem>) = inTransaction {
        dao.upsertReview(review.toEntity())
        dao.deleteReviewItems(review.epochDay)
        dao.insertReviewItems(items.map { it.toEntity() })
        dao.upsertHistory(
            HistoryEntity(
                epochDay = review.epochDay,
                completed = review.completedCount,
                due = review.plannedCount,
                minutes = review.actualMinutes,
                updatedAt = System.currentTimeMillis()
            )
        )
        Unit
    }

    suspend fun reviewItemsFor(day: Long): List<ReviewItem> =
        dao.reviewItemsFor(day).map { it.toDomain() }

    // ---------- Achievements ----------
    fun observeAchievements(): Flow<List<AchievementEntity>> = dao.observeAchievements()

    suspend fun unlockedKeys(): List<String> = dao.unlockedKeys()

    suspend fun unlock(key: String): AchievementEntity {
        val entity = AchievementEntity(key = key, unlockedAt = System.currentTimeMillis())
        dao.upsertAchievement(entity)
        return entity
    }

    // ---------- History ----------
    suspend fun historyBetween(from: Long, to: Long): List<HistoryEntity> = dao.historyBetween(from, to)

    fun observeHistory(): Flow<List<HistoryEntity>> = dao.observeHistory()
}
