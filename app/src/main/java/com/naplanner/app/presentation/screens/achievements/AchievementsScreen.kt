package com.naplanner.app.presentation.screens.achievements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.util.AchievementKeys
import java.text.DateFormat
import java.util.Date

@Composable
fun AchievementsScreen(container: AppContainer) {
    val unlocked by container.metaRepository.observeAchievements()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val unlockedMap = unlocked.associate { it.key to it.unlockedAt }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text(stringResource(R.string.achievements_title), style = MaterialTheme.typography.headlineSmall) }
        items(AchievementKeys.ALL) { key ->
            AchievementCard(key = key, unlockedAt = unlockedMap[key])
        }
    }
}

@Composable
private fun AchievementCard(key: String, unlockedAt: Long?) {
    val unlocked = unlockedAt != null
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (unlocked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                iconFor(key),
                contentDescription = null,
                tint = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(end = 14.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    achievementTitle(key),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    achievementDesc(key),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (unlocked) {
                    Text(
                        stringResource(
                            R.string.unlocked_at,
                            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(unlockedAt))
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (!unlocked) {
                Text(stringResource(R.string.ach_locked), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun iconFor(key: String) = when (key) {
    AchievementKeys.FIRST_TASK -> Icons.Rounded.Star
    AchievementKeys.TASKS_10 -> Icons.Rounded.Bolt
    AchievementKeys.TASKS_100 -> Icons.Rounded.WorkspacePremium
    AchievementKeys.STREAK_7 -> Icons.Rounded.LocalFireDepartment
    AchievementKeys.STREAK_30 -> Icons.Rounded.EmojiEvents
    AchievementKeys.PERFECT_DAY -> Icons.Rounded.CheckCircle
    AchievementKeys.WEEKLY_CHAMPION -> Icons.Rounded.MilitaryTech
    AchievementKeys.MONTHLY_MASTER -> Icons.Rounded.WorkspacePremium
    else -> Icons.Rounded.Star
}

@Composable
private fun achievementTitle(key: String): String = stringResource(
    when (key) {
        AchievementKeys.FIRST_TASK -> R.string.ach_first_task
        AchievementKeys.TASKS_10 -> R.string.ach_tasks_10
        AchievementKeys.TASKS_100 -> R.string.ach_tasks_100
        AchievementKeys.STREAK_7 -> R.string.ach_streak_7
        AchievementKeys.STREAK_30 -> R.string.ach_streak_30
        AchievementKeys.PERFECT_DAY -> R.string.ach_perfect_day
        AchievementKeys.WEEKLY_CHAMPION -> R.string.ach_weekly_champion
        AchievementKeys.MONTHLY_MASTER -> R.string.ach_monthly_master
        else -> R.string.ach_first_task
    }
)

@Composable
private fun achievementDesc(key: String): String = stringResource(
    when (key) {
        AchievementKeys.FIRST_TASK -> R.string.ach_first_task_d
        AchievementKeys.TASKS_10 -> R.string.ach_tasks_10_d
        AchievementKeys.TASKS_100 -> R.string.ach_tasks_100_d
        AchievementKeys.STREAK_7 -> R.string.ach_streak_7_d
        AchievementKeys.STREAK_30 -> R.string.ach_streak_30_d
        AchievementKeys.PERFECT_DAY -> R.string.ach_perfect_day_d
        AchievementKeys.WEEKLY_CHAMPION -> R.string.ach_weekly_champion_d
        AchievementKeys.MONTHLY_MASTER -> R.string.ach_monthly_master_d
        else -> R.string.ach_first_task_d
    }
)
