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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.naplanner.app.R
import com.naplanner.app.data.local.entity.AchievementEntity
import com.naplanner.app.data.repository.MetaRepository
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.util.AchievementKeys
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.StreakCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.text.DateFormat
import java.util.Date

class AchievementsViewModel(
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository
) : ViewModel() {

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val unlocked: Map<String, Long> = emptyMap(),
        val longestStreak: Int = 0,
        val currentStreak: Int = 0,
        val totalCompleted: Int = 0,
        val bestDayRate: Float = 0f,
        val progressFirstTask: Int = 0,
        val progressTasks10: Int = 0,
        val progressTasks100: Int = 0,
        val progressStreak7: Int = 0,
        val progressStreak30: Int = 0,
        val loaded: Boolean = false
    )

    val uiState = combine(
        metaRepo.observeAchievements(),
        tasksRepo.observeCompletedDays(),
        tasksRepo.observeTotalCompleted(),
        metaRepo.observeHistory()
    ) { achievements: List<AchievementEntity>, completedDays: List<Long>, total: Int, history: List<com.naplanner.app.data.local.entity.HistoryEntity> ->
        val today = DateUtils.todayEpochDay()
        val streaks = StreakCalculator.compute(completedDays, today)
        val bestDayRate = history
            .filter { it.due > 0 }
            .maxOfOrNull { it.completed.toFloat() / it.due } ?: 0f
        UiState(
            unlocked = achievements.associate { it.key to it.unlockedAt },
            longestStreak = streaks.longest,
            currentStreak = streaks.current,
            totalCompleted = total,
            bestDayRate = bestDayRate,
            progressFirstTask = total.coerceAtMost(1),
            progressTasks10 = total.coerceAtMost(10),
            progressTasks100 = total.coerceAtMost(100),
            progressStreak7 = streaks.longest.coerceAtMost(7),
            progressStreak30 = streaks.longest.coerceAtMost(30),
            loaded = true
        )
        // Achievement/streak evaluation loops run off the main thread.
        .flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())
}

@Composable
fun AchievementsScreen(container: AppContainer) {
    val vm: AchievementsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AchievementsViewModel(container.tasksRepository, container.metaRepository) }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text(stringResource(R.string.achievements_title), style = MaterialTheme.typography.headlineSmall) }

        // ---- Personal records ----
        item {
            Surface(
                shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(com.naplanner.app.presentation.theme.NaDimens.CardPadding),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    RecordCell(
                        label = stringResource(R.string.current_streak),
                        value = stringResource(R.string.streak_days, state.currentStreak)
                    )
                    RecordCell(
                        label = stringResource(R.string.longest_streak_label),
                        value = stringResource(R.string.streak_days, state.longestStreak)
                    )
                    RecordCell(
                        label = stringResource(R.string.total_completed),
                        value = "${state.totalCompleted}"
                    )
                    RecordCell(
                        label = stringResource(R.string.best_day_rate_label),
                        value = stringResource(R.string.percent_fmt, (state.bestDayRate * 100).toInt())
                    )
                }
            }
        }

        // ---- Badges ----
        items(AchievementKeys.ALL) { key ->
            val unlockedAt = state.unlocked[key]
            AchievementCard(
                key = key,
                unlockedAt = unlockedAt,
                progress = when (key) {
                    AchievementKeys.FIRST_TASK -> state.progressFirstTask
                    AchievementKeys.TASKS_10 -> state.progressTasks10
                    AchievementKeys.TASKS_100 -> state.progressTasks100
                    AchievementKeys.STREAK_7 -> state.progressStreak7
                    AchievementKeys.STREAK_30 -> state.progressStreak30
                    else -> if (unlockedAt != null) 1 else 0
                },
                target = when (key) {
                    AchievementKeys.FIRST_TASK -> 1
                    AchievementKeys.TASKS_10 -> 10
                    AchievementKeys.TASKS_100 -> 100
                    AchievementKeys.STREAK_7 -> 7
                    AchievementKeys.STREAK_30 -> 30
                    else -> 1
                }
            )
        }
    }
}

@Composable
private fun RecordCell(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun AchievementCard(key: String, unlockedAt: Long?, progress: Int, target: Int) {
    val unlocked = unlockedAt != null
    Surface(
        shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
        color = if (unlocked) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(com.naplanner.app.presentation.theme.NaDimens.CardPadding),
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
                } else {
                    LinearProgressIndicator(
                        progress = { if (target > 0) progress.toFloat() / target else 0f },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                    Text(
                        stringResource(R.string.ach_progress_fmt, progress, target),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
