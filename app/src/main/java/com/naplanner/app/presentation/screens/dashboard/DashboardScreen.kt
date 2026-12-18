package com.naplanner.app.presentation.screens.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.LocalFireDepartment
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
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
import com.naplanner.app.presentation.components.CircularProgressRing
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.StatCard
import com.naplanner.app.presentation.components.hexColor
import com.naplanner.app.presentation.components.minutesLabel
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
            tasksRepo.observeOccurrences(day - 13, day + 1),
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
            val stats = ProductivityCalculator.dayStats(occs, today, today, nowMin)
            val (ws, _) = DateUtils.weekRange(LocalDate.now(), s.weekStart)
            val weekStats = ProductivityCalculator.periodStats(occs, ws.toEpochDay(), today, today, nowMin)
            val streak = StreakCalculator.compute(completedDays, today)
            UiState(
                today = today,
                rows = todayRows,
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
    val quote = quotes[(state.today % quotes.size).toInt()]

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Greeting + date
        item {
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

        // Animated daily ring
        item {
            val stats = state.stats
            val rate = stats?.rate ?: 0f
            val animatedRate by animateFloatAsState(targetValue = rate, animationSpec = tween(900))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressRing(
                        progress = rate,
                        modifier = Modifier.size(120.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                stringResource(R.string.percent_fmt, (animatedRate * 100).toInt()),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                stringResource(R.string.completion_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(20.dp))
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
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onOpenTasks) {
                            Text(stringResource(R.string.today_tasks))
                        }
                    }
                }
            }
        }

        // Stat cards
        item {
            val stats = state.stats
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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
                    icon = Icons.Rounded.Check,
                    tint = androidx.compose.ui.graphics.Color(0xFF16A34A),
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
                    tint = androidx.compose.ui.graphics.Color(0xFFDC2626),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick actions: Focus / Templates / Monthly Report
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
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

        // Performance summary
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        stringResource(R.string.performance_summary),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.productivity_score),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                stringResource(R.string.percent_fmt, ((state.stats?.rate ?: 0f) * 100).toInt()),
                                style = MaterialTheme.typography.headlineSmall
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = androidx.compose.ui.graphics.Color(0xFFEA580C)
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
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.weekly_progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = { state.weekStats.rate },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Quote
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        stringResource(R.string.quote_of_day),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(quote, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }

        // Today's tasks
        item {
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
            item {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = stringResource(R.string.no_tasks_today),
                    subtitle = stringResource(R.string.no_tasks_today_sub)
                )
            }
        } else {
            items(state.rows, key = { it.occurrence.id }) { row ->
                DashTaskRow(
                    row = row,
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
            item {
                TextButton(onClick = onOpenReview) {
                    Text(stringResource(R.string.daily_review))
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

@Composable
private fun DashTaskRow(
    row: DashboardViewModel.TaskRow,
    onComplete: () -> Unit,
    onUncomplete: () -> Unit,
    onPostponeTomorrow: () -> Unit
) {
    val done = row.occurrence.status == OccurrenceStatus.COMPLETED
    val scale by animateFloatAsState(
        targetValue = if (done) 1.2f else 1f,
        animationSpec = tween(300)
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .border(
                        2.dp,
                        if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        CircleShape
                    )
                    .let { m ->
                        if (done) m.background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            CircleShape
                        ) else m
                    }
                    .clickable { if (done) onUncomplete() else onComplete() },
                contentAlignment = Alignment.Center
            ) {
                if (done) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp).scale(scale)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .width(4.dp)
                    .height(44.dp)
                    .background(hexColor(row.task.colorHex), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(10.dp))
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
                        Spacer(Modifier.width(8.dp))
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
                TextButton(onClick = onPostponeTomorrow) {
                    Text(stringResource(R.string.postpone_day))
                }
            }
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.height(4.dp))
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
