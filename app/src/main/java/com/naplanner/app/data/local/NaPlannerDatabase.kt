package com.naplanner.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.naplanner.app.data.local.dao.FocusDao
import com.naplanner.app.data.local.dao.MetaDao
import com.naplanner.app.data.local.dao.ReportDao
import com.naplanner.app.data.local.dao.TaskDao
import com.naplanner.app.data.local.dao.TemplateDao
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.local.entity.CategoryEntity
import com.naplanner.app.data.local.entity.DailyReviewEntity
import com.naplanner.app.data.local.entity.ExportHistoryEntity
import com.naplanner.app.data.local.entity.FocusInterruptionEntity
import com.naplanner.app.data.local.entity.FocusSessionEntity
import com.naplanner.app.data.local.entity.GoalEntity
import com.naplanner.app.data.local.entity.HistoryEntity
import com.naplanner.app.data.local.entity.MonthlyReflectionEntity
import com.naplanner.app.data.local.entity.OccurrenceEntity
import com.naplanner.app.data.local.entity.ReviewItemEntity
import com.naplanner.app.data.local.entity.SubtaskEntity
import com.naplanner.app.data.local.entity.TaskEntity
import com.naplanner.app.data.local.entity.TemplateEntity
import com.naplanner.app.data.local.entity.TemplateTaskEntity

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
        HistoryEntity::class,
        MonthlyReflectionEntity::class,
        ExportHistoryEntity::class,
        TemplateEntity::class,
        TemplateTaskEntity::class,
        FocusSessionEntity::class,
        FocusInterruptionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class NaPlannerDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun metaDao(): MetaDao
    abstract fun reportDao(): ReportDao
    abstract fun templateDao(): TemplateDao
    abstract fun focusDao(): FocusDao

    companion object {
        const val NAME = "naplanner.db"

        /** v1 -> v2: monthly reflections, export history, templates, focus tables. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `monthly_reflections` (" +
                        "`year` INTEGER NOT NULL, `month` INTEGER NOT NULL, " +
                        "`wentWell` TEXT NOT NULL, `toImprove` TEXT NOT NULL, " +
                        "`biggestAchievement` TEXT NOT NULL, `biggestChallenge` TEXT NOT NULL, " +
                        "`nextMonthGoals` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`year`, `month`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `export_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`format` TEXT NOT NULL, `scope` TEXT NOT NULL, `fileName` TEXT NOT NULL, " +
                        "`itemCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_templates` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                        "`iconKey` TEXT NOT NULL, `categoryKey` TEXT NOT NULL, " +
                        "`priority` TEXT NOT NULL, `colorHex` TEXT NOT NULL, " +
                        "`isRoutine` INTEGER NOT NULL, `isPrebuilt` INTEGER NOT NULL, " +
                        "`isFavorite` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `template_tasks` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`templateId` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "`position` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, " +
                        "`startMinutes` INTEGER, `notes` TEXT NOT NULL, " +
                        "`subtasksCsv` TEXT NOT NULL, " +
                        "FOREIGN KEY(`templateId`) REFERENCES `task_templates`(`id`) ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `focus_sessions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`taskId` INTEGER, `taskTitle` TEXT NOT NULL, " +
                        "`categoryId` INTEGER, `plannedMinutes` INTEGER NOT NULL, " +
                        "`type` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, " +
                        "`endedAt` INTEGER, `focusMillis` INTEGER NOT NULL, " +
                        "`pauseMillis` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                        "`interruptionCount` INTEGER NOT NULL, `pomodoroIndex` INTEGER NOT NULL, " +
                        "`startedAtEpochDay` INTEGER NOT NULL, `startedAtMinuteOfDay` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `focus_interruptions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`sessionId` INTEGER NOT NULL, `reason` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, `atMillis` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`sessionId`) REFERENCES `focus_sessions`(`id`) ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_focus_sessions_startedAtEpochDay` ON `focus_sessions` (`startedAtEpochDay`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_focus_sessions_taskId` ON `focus_sessions` (`taskId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_focus_interruptions_sessionId` ON `focus_interruptions` (`sessionId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_template_tasks_templateId` ON `template_tasks` (`templateId`)"
                )
            }
        }

        /**
         * v2 -> v3: repairs the schema of early v2 builds before release.
         *  - monthly_reflections got PRIMARY KEY(year, month) (one reflection per
         *    year+month; v2 fresh installs wrongly had PK(year) only, which made
         *    REPLACE deletes clobber all months of the same year).
         *  - focus_interruptions needs the declared index on sessionId.
         *  - focus_sessions indices on startedAtEpochDay/taskId are declared on
         *    the entity and must exist for every v2 user.
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1) Rebuild monthly_reflections with the composite primary key.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `_new_monthly_reflections` (" +
                        "`year` INTEGER NOT NULL, `month` INTEGER NOT NULL, " +
                        "`wentWell` TEXT NOT NULL, `toImprove` TEXT NOT NULL, " +
                        "`biggestAchievement` TEXT NOT NULL, `biggestChallenge` TEXT NOT NULL, " +
                        "`nextMonthGoals` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`year`, `month`))"
                )
                db.execSQL(
                    "INSERT INTO `_new_monthly_reflections` (`year`,`month`,`wentWell`,`toImprove`," +
                        "`biggestAchievement`,`biggestChallenge`,`nextMonthGoals`,`updatedAt`) " +
                        "SELECT `year`,`month`,`wentWell`,`toImprove`,`biggestAchievement`," +
                        "`biggestChallenge`,`nextMonthGoals`,`updatedAt` FROM `monthly_reflections`"
                )
                db.execSQL("DROP TABLE `monthly_reflections`")
                db.execSQL("ALTER TABLE `_new_monthly_reflections` RENAME TO `monthly_reflections`")
                // 2) Indices that the entities declare.
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_focus_interruptions_sessionId` ON `focus_interruptions` (`sessionId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_focus_sessions_startedAtEpochDay` ON `focus_sessions` (`startedAtEpochDay`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_focus_sessions_taskId` ON `focus_sessions` (`taskId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_template_tasks_templateId` ON `template_tasks` (`templateId`)"
                )
            }
        }
    }
}
