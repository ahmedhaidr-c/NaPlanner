package com.naplanner.app.presentation.screens.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.naplanner.app.R
import com.naplanner.app.data.notification.NotificationHelper
import com.naplanner.app.data.repository.AchievementService
import com.naplanner.app.data.repository.MetaRepository
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.DayStats
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.PeriodStats
import com.naplanner.app.domain.model.StreakInfo
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import com.naplanner.app.domain.util.StreakCalculator
import com.naplanner.app.presentation.components.AnimatedCheckbox
import com.naplanner.app.presentation.components.AnimatedNumber
import com.naplanner.app.presentation.components.CircularProgressRing
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.StatCard
import com.naplanner.app.presentation.components.hexColor
import com.naplanner.app.presentation.components.minutesLabel
import com.naplanner.app.presentation.theme.NaDimens
import com.naplanner.app.presentation.theme.NaMotion
import com.naplanner.app.presentation.theme.extended
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository,
    private val settings: SettingsDataStore,
    private val achievements: AchievementService,
    private val notifier: NotificationHelper,
    private val widgetUpdater: com.naplanner.app.data.widget.WidgetUpdater? = null
) : ViewModel() {

    data class TaskRow(val task: Task, val occurrence: Occurrence, val category: Category?)

    data class UiState(
        val today: Long = com.naplanner.app.domain.util.DateUtils.todayEpochDay(),
        val rows: List<TaskRow> = emptyList(),
        val upcoming: List<TaskRow> = emptyList(),
        val stats: DayStats? = null,
        val weekStats: PeriodStats = PeriodStats(),
        val streak: StreakInfo = StreakInfo(),
        val userName: String = "",
        val loaded: Boolean = false
    )

    // Re-emits when the calendar day changes so the "today" window is
    // never frozen at ViewModel creation (screens left open across midnight
    // would otherwise show yesterday's rows with today's header).
    private val dayTick = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(DateUtils.todayEpochDay())
            kotlinx.coroutines.delay(30 * 60_000L)
        }
    }

    val uiState = dayTick.distinctUntilChanged().flatMapLatest { day ->
        combine(
            tasksRepo.observeOccurrences(day - 13, day + 8),
            tasksRepo.observeTasks(),
            metaRepo.observeCategories(),
            settings.flow,
            tasksRepo.observeCompletedDays()
        ) { occs, tasks, categories, s, completedDays ->
            val today = day
            val nowMin = DateUtils.nowMinutes()
            val taskById = tasks.associateBy { it.id }
            val catById = categories.associateBy { it.id }
            val todayRows = occs.filter { it.epochDay == today && it.status != OccurrenceStatus.CANCELLED }
                .mapNotNull { o ->
                    taskById[o.taskId]?.let { t ->
                        TaskRow(t, o, t.categoryId?.let { catById[it] })
                    }
                }
                .sortedBy { it.occurrence.startMinutes ?: 24 * 60 }
            // Next 3 scheduled tasks after today — feeds the "Coming up"
            // section without a second DB query (same 21-day window).
            val upcomingRows = occs.filter { it.epochDay > today && it.status == OccurrenceStatus.PENDING }
                .mapNotNull { o -> taskById[o.taskId]?.let { t -> TaskRow(t, o, t.categoryId?.let { catById[it] }) } }
                .sortedWith(compareBy({ it.occurrence.epochDay }, { it.occurrence.startMinutes ?: 24 * 60 }))
                .take(3)
            val stats = ProductivityCalculator.dayStats(occs, today, today, nowMin)
            val (ws, _) = DateUtils.weekRange(LocalDate.now(), s.weekStart)
            val weekStats = ProductivityCalculator.periodStats(occs, ws.toEpochDay(), today, today, nowMin)
            val streak = StreakCalculator.compute(completedDays, today)
            UiState(
                today = today,
                rows = todayRows,
                upcoming = upcomingRows,
                stats = stats,
                weekStats = weekStats,
                streak = streak,
                userName = s.userName,
                loaded = true
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    fun completeOccurrence(id: Long, late: Boolean) {
        viewModelScope.launch {
            if (tasksRepo.completeOccurrence(id, late)) {
                widgetUpdater?.updateAll()
                val newKeys = achievements.evaluate()
                if (newKeys.isNotEmpty()) {
                    val s = settings.current()
                    if (s.achievementsNotifications) {
                        notifier.ensureChannels()
                        newKeys.forEach { notifier.achievement(it) }
                    }
                }
            }
        }
    }

    fun uncompleteOccurrence(id: Long) {
        viewModelScope.launch {
            tasksRepo.uncompleteOccurrence(id)
            widgetUpdater?.updateAll()
        }
    }

    fun postpone(id: Long, newDay: Long) {
        viewModelScope.launch {
            tasksRepo.postponeOccurrence(id, newDay, null, null)
            widgetUpdater?.updateAll()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    container: AppContainer,
    onOpenEditor: (Long) -> Unit,
    onOpenTasks: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenFocus: () -> Unit = {},
    onOpenTemplates: () -> Unit = {},
    onOpenReport: () -> Unit = {}
) {
    val vm: DashboardViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                DashboardViewModel(
                    container.tasksRepository,
                    container.metaRepository,
                    container.settings,
                    container.achievementService,
                    container.notificationHelper,
                    container.widgetUpdater
                )
            }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var lateConfirm by remember { mutableStateOf<Occurrence?>(null) }

    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> stringResource(R.string.good_morning)
        hour < 17 -> stringResource(R.string.good_afternoon)
        hour < 21 -> stringResource(R.string.good_evening)
        else -> stringResource(R.string.good_night)
    }
    val quotes = stringArrayResource(R.array.motivational_quotes)
    // Selection is pure computation — remember it so recompositions of
    // unrelated state (dialogs, chips) don't redo it.
    val quote = remember(state.today, quotes) {
        quotes[(state.today % quotes.size).toInt()]
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(NaDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(NaDimens.CardInnerSpacing)
    ) {
        // ---- Header: greeting + current date ----
        item(key = "header") {
            Column {
                Text(
                    if (state.userName.isBlank()) greeting
                    else stringResource(R.string.greeting_name, state.userName),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    DateUtils.formatFullDate(state.today, Locale.getDefault()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ---- Hero: circular completion indicator + animated counter ----
        item(key = "hero") {
            val stats = state.stats
            val rate = stats?.rate ?: 0f
            val primary = MaterialTheme.colorScheme.primary
            val tertiary = MaterialTheme.colorScheme.tertiary
            val ringBrush = remember(primary, tertiary) {
                Brush.sweepGradient(
                    listOf(primary, tertiary, primary)
                )
            }
            Surface(
                shape = RoundedCornerShape(NaDimens.RadiusXL),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(NaDimens.CardPadding),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressRing(
                        progress = rate,
                        modifier = Modifier.size(120.dp),
                        progressBrush = ringBrush,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AnimatedNumber(
                                target = (rate * 100).toInt(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                suffix = "%"
                            )
                            Text(
                                stringResource(R.string.completion_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(NaDimens.SpacingXL))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.today_progress),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (stats != null) stringResource(R.string.of_tasks, stats.completed, stats.due)
                            else stringResource(R.string.no_tasks_today),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(NaDimens.SpacingMD))
                        Button(onClick = onOpenTasks) {
                            Text(stringResource(R.string.today_tasks))
                        }
                    }
                }
            }
        }

        // ---- Today's tasks (most important block: act in seconds) ----
        item(key = "today_header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.today_tasks),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onOpenEditor(-1L) }) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_task))
                }
            }
        }

        if (state.rows.isEmpty()) {
            item(key = "today_empty") {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = stringResource(R.string.no_tasks_today),
                    subtitle = stringResource(R.string.no_tasks_today_sub),
                    actionLabel = stringResource(R.string.add_task),
                    onAction = { onOpenEditor(-1L) }
                )
            }
        } else {
            items(state.rows, key = { it.occurrence.id }) { row ->
                DashTaskRow(
                    row = row,
                    modifier = Modifier.animateItemPlacement(),
                    onComplete = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val occ = row.occurrence
                        val overdue = ProductivityCalculator.isOverdue(
                            occ, state.today, DateUtils.nowMinutes()
                        )
                        if (overdue) lateConfirm = occ else vm.completeOccurrence(occ.id, late = false)
                    },
                    onUncomplete = { vm.uncompleteOccurrence(row.occurrence.id) },
                    onPostponeTomorrow = { vm.postpone(row.occurrence.id, state.today + 1) }
                )
            }
            item(key = "review_link") {
                TextButton(onClick = onOpenReview) {
                    Text(stringResource(R.string.daily_review))
                }
            }
        }

        // ---- Upcoming preview (next 3 scheduled) ----
        if (state.upcoming.isNotEmpty()) {
            item(key = "upcoming_header") {
                Text(
                    stringResource(R.string.upcoming_preview),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            items(state.upcoming, key = { "up_${it.occurrence.id}" }) { row ->
                UpcomingRow(
                    row = row,
                    today = state.today,
                    modifier = Modifier.animateItemPlacement(),
                    onClick = { onOpenEditor(row.task.id) }
                )
            }
            item(key = "upcoming_more") {
                TextButton(onClick = onOpenTasks) {
                    Text(stringResource(R.string.view_all))
                }
            }
        }

        // ---- Productivity statistics (semantic, dark-mode safe tints) ----
        item(key = "stats") {
            val stats = state.stats
            Row(
                horizontalArrangement = Arrangement.spacedBy(NaDimens.SpacingSM),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatCard(
                    label = stringResource(R.string.tasks_total),
                    value = "${stats?.due ?: 0}",
                    icon = Icons.Rounded.CheckCircle,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = stringResource(R.string.tasks_completed),
                    value = "${stats?.completed ?: 0}",
                    icon = Icons.Rounded.CheckCircle,
                    tint = MaterialTheme.extended.success,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = stringResource(R.string.tasks_remaining),
                    value = "${(stats?.due ?: 0) - (stats?.completed ?: 0)}",
                    icon = Icons.Rounded.Add,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = stringResource(R.string.tasks_overdue),
                    value = "${stats?.overdue ?: 0}",
                    icon = Icons.Rounded.TrendingUp,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // ---- Quick actions: Focus / Templates / Monthly Report ----
        item(key = "quick_actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NaDimens.SpacingSM),
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickAction(
                    label = stringResource(R.string.more_focus),
                    icon = Icons.Rounded.Bolt,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenFocus
                )
                QuickAction(
                    label = stringResource(R.string.more_templates),
                    icon = Icons.Rounded.Dashboard,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTemplates
                )
                QuickAction(
                    label = stringResource(R.string.more_monthly_report),
                    icon = Icons.Rounded.Timeline,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenReport
                )
            }
        }

        // ---- Weekly overview: score + streak + animated bar ----
        item(key = "week_overview") {
            val weekRate = state.weekStats.rate
            val animatedWeekRate by animateFloatAsState(
                targetValue = weekRate,
                animationSpec = tween(NaMotion.RingFill),
                label = "weekBar"
            )
            Surface(
                shape = RoundedCornerShape(NaDimens.RadiusLG),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Column(Modifier.fillMaxWidth().padding(NaDimens.CardPadding)) {
                    Text(
                        stringResource(R.string.performance_summary),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(NaDimens.SpacingSM))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.productivity_score),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AnimatedNumber(
                                target = ((state.stats?.rate ?: 0f) * 100).toInt(),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.extended.success
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(NaDimens.RadiusMD),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = NaDimens.SpacingMD, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = MaterialTheme.extended.warning
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    stringResource(R.string.streak_days, state.streak.current),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(NaDimens.SpacingMD))
                    Text(
                        stringResource(R.string.weekly_progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { animatedWeekRate },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // ---- Quote of the day ----
        item(key = "quote") {
            Surface(
                shape = RoundedCornerShape(NaDimens.RadiusLG),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(NaDimens.CardPadding)) {
                    Text(
                        stringResource(R.string.quote_of_day),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(NaDimens.SpacingXS))
                    Text(quote, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    lateConfirm?.let { occ ->
        AlertDialog(
            onDismissRequest = { lateConfirm = null },
            title = { Text(stringResource(R.string.complete_late_title)) },
            text = { Text(stringResource(R.string.complete_late_msg)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.completeOccurrence(occ.id, late = true)
                    lateConfirm = null
                }) { Text(stringResource(R.string.done)) }
            },
            dismissButton = {
                TextButton(onClick = { lateConfirm = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DashTaskRow(
    row: DashboardViewModel.TaskRow,
    modifier: Modifier = Modifier,
    onComplete: () -> Unit,
    onUncomplete: () -> Unit,
    onPostponeTomorrow: () -> Unit
) {
    val done = row.occurrence.status == OccurrenceStatus.COMPLETED
    Surface(
        shape = RoundedCornerShape(NaDimens.RadiusMD),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = NaDimens.ElevationCard,
        border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(NaDimens.SpacingMD),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedCheckbox(
                checked = done,
                onToggle = { if (done) onUncomplete() else onComplete() },
                contentDescription = stringResource(R.string.mark_done)
            )
            Spacer(Modifier.width(NaDimens.SpacingSM))
            Box(
                Modifier
                    .width(NaDimens.ColorBarWidth)
                    .height(44.dp)
                    .background(hexColor(row.task.colorHex), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(NaDimens.SpacingMD))
            Column(Modifier.weight(1f)) {
                Text(
                    row.task.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val start = row.occurrence.startMinutes
                    if (start != null) {
                        Text(
                            minutesLabel(start),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(NaDimens.SpacingSM))
                    }
                    row.category?.let {
                        Text(
                            it.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = hexColor(it.colorHex)
                        )
                    }
                }
            }
            if (row.occurrence.status == OccurrenceStatus.PENDING) {
                IconButton(onClick = onPostponeTomorrow) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = stringResource(R.string.postpone_label),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UpcomingRow(
    row: DashboardViewModel.TaskRow,
    today: Long,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val inDays = row.occurrence.epochDay - today
    Surface(
        shape = RoundedCornerShape(NaDimens.RadiusMD),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = NaDimens.SpacingMD, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Event,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(NaDimens.SpacingMD))
            Column(Modifier.weight(1f)) {
                Text(
                    row.task.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    DateUtils.formatMediumDate(row.occurrence.epochDay, Locale.getDefault()) +
                        (row.occurrence.startMinutes?.let { " • ${minutesLabel(it)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                if (inDays == 1L) stringResource(R.string.tomorrow_word)
                else stringResource(R.string.in_days, inDays.toInt()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun QuickAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(NaDimens.RadiusLG),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(NaDimens.SpacingXS))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
