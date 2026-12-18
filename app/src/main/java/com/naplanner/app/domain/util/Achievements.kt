package com.naplanner.app.domain.util

object AchievementKeys {
    const val FIRST_TASK = "first_task"
    const val TASKS_10 = "tasks_10"
    const val TASKS_100 = "tasks_100"
    const val STREAK_7 = "streak_7"
    const val STREAK_30 = "streak_30"
    const val PERFECT_DAY = "perfect_day"
    const val WEEKLY_CHAMPION = "weekly_champion"
    const val MONTHLY_MASTER = "monthly_master"

    val ALL = listOf(
        FIRST_TASK, TASKS_10, TASKS_100, STREAK_7, STREAK_30,
        PERFECT_DAY, WEEKLY_CHAMPION, MONTHLY_MASTER
    )
}
