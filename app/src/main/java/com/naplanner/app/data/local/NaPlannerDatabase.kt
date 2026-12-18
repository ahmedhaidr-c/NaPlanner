package com.naplanner.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.local.entity.CategoryEntity
import com.naplanner.app.data.local.entity.DailyReviewEntity
import com.naplanner.app.data.local.entity.GoalEntity
import com.naplanner.app.data.local.entity.HistoryEntity
import com.naplanner.app.data.local.entity.OccurrenceEntity
import com.naplanner.app.data.local.entity.ReviewItemEntity
import com.naplanner.app.data.local.entity.SubtaskEntity
import com.naplanner.app.data.local.entity.TaskEntity

@Database(
    entities = [
        TaskEntity::class,
        OccurrenceEntity::class,
        SubtaskEntity::class,
        CategoryEntity::class,
        GoalEntity::class,
        DailyReviewEntity::class,
        ReviewItemEntity::class,
        AchievementEntity::class,
        HistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NaPlannerDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun metaDao(): MetaDao

    companion object {
        const val NAME = "naplanner.db"
    }
}
