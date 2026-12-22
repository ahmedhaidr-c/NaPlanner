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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.model.StreakInfo
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import com.naplanner.app.domain.util.StreakCalculator
import com.naplanner.app.presentation.components.AnimatedNumber
import com.naplanner.app.presentation.components.CircularProgressRing
import com.naplanner.app.presentation.components.EmptyState
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Flag
import com.naplanner.app.presentation.components.SpeedAction
import com.naplanner.app.presentation.components.NaSpeedDial
import com.naplanner.app.presentation.components.NaSectionHeader
import com.naplanner.app.presentation.components.NaWeekDay
import com.naplanner.app.presentation.components.StatisticCard
import com.naplanner.app.presentation.components.TaskRowCard
import com.naplanner.app.presentation.components.WeekDateSelector
import com.naplanner.app.presentation.components.minutesLabel
import com.naplanner.app.presentation.theme.NaDimens
import com.naplanner.app.presentation.theme.NaMotion
import com.naplanner.app.presentation.theme.extended
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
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

    @Immutable  // stable UI model — skippable recomposition
    data class TaskRow(val task: Task, val occurrence: Occurrence, val category: Category?)

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val today: Long = DateUtils.todayEpochDay(),
        val selected: Long = DateUtils.todayEpochDay(),
        val rows: List<TaskRow> = emptyList(),
        val upcoming: List<TaskRow> = emptyList(),
        val stats: DayStats? = null,
        val weekStats: PeriodStats = PeriodStats(),
        val streak: StreakInfo = StreakInfo(),
        val weekDays: List<Pair<Long, Boolean>> = emptyList(),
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

    /** The day the user is browsing with the week strip (defaults to today). */
    private val selectedDay = MutableStateFlow(DateUtils.todayEpochDay())

    fun select(day: Long) {
        selectedDay.value = day
    }

    private data class Window(
        val day: Long,
        val occs: List<Occurrence>,
        val tasks: List<Task>,
        val categories: List<Category>,
        val s: com.naplanner.app.domain.model.AppSettings,
        val completedDays: List<Long>
    )

    private val windowFlow = dayTick.distinctUntilChanged().flatMapLatest { day ->
        combine(
            tasksRepo.observeOccurrences(day - 13, day + 8),
            tasksRepo.observeTasks(),
            metaRepo.observeCategories(),
            settings.flow,
            tasksRepo.observeCompletedDays()
        ) { occs, tasks, categories, s, completedDays ->
            Window(day, occs, tasks, categories, s, completedDays)
        }
    }

    val uiState = combine(windowFlow, selectedDay) { w, sel ->
        val today = w.day
        val nowMin = DateUtils.nowMinutes()
        val taskById = w.tasks.associateBy { it.id }
        val catById = w.categories.associateBy { it.id }
        // Rows for the browsed day — the week strip flips the whole dashboard
        // to any day of the week without a second query (same 21-day window).
        val dayRows = w.occs.filter { it.epochDay == sel && it.status != OccurrenceStatus.CANCELLED }
            .mapNotNull { o ->
                taskById[o.taskId]?.let { t ->
                    TaskRow(t, o, t.categoryId?.let { catById[it] })
                }
            }
            .sortedBy { it.occurrence.startMinutes ?: 24 * 60 }
        // Next 3 scheduled tasks after today — feeds the "Coming up"
        // section without a second DB query (same 21-day window).
        val upcomingRows = w.occs.filter { it.epochDay > today && it.status == OccurrenceStatus.PENDING }
            .mapNotNull { o -> taskById[o.taskId]?.let { t -> TaskRow(t, o, t.categoryId?.let { catById[it] }) } }
            .sortedWith(compareBy({ it.occurrence.epochDay }, { it.occurrence.startMinutes ?: 24 * 60 }))
            .take(3)
        val stats = ProductivityCalculator.dayStats(w.occs, sel, sel, nowMin)
        val (ws, _) = DateUtils.weekRange(LocalDate.now(), w.s.weekStart)
        val weekStats = ProductivityCalculator.periodStats(w.occs, ws.toEpochDay(), today, today, nowMin)
        // Current week strip: day flag = any non-cancelled occurrence.
        val weekDays = (0..6).map { offset ->
            val d = ws.plusDays(offset.toLong()).toEpochDay()
            d to w.occs.any { it.epochDay == d && it.status != OccurrenceStatus.CANCELLED }
        }
        val streak = StreakCalculator.compute(w.completedDays, today)
        UiState(
            today = today,
            selected = sel,
            rows = dayRows,
            upcoming = upcomingRows,
            stats = stats,
            weekStats = weekStats,
            streak = streak,
            weekDays = weekDays,
            userName = w.s.userName,
            loaded = true
        )
        // Day stats, period stats, streaks and row sorting run on every data
        // change AND on every tab return — keep them on a background dispatcher
        // so the first frame of the tab is never blocked by this pipeline.
        .flowOn(Dispatchers.Default)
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
    onOpenReport: () -> Unit = {},
    onOpenPlan: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenGoals: () -> Unit = {}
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
    val locale = Locale.getDefault()

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = NaDimens.ScreenPadding,
                end = NaDimens.ScreenPadding,
                top = NaDimens.SpacingMD,
                bottom = NaDimens.SpacingXXXL + 72.dp
            ),
            verticalArrangement = Arrangement.spacedBy(NaDimens.CardInnerSpacing)
        ) {
            // ---- Header: greeting + browsed date + profile avatar ----
            item(key = "header") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (state.userName.isBlank()) greeting
                            else stringResource(R.string.greeting_name, state.userName),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            DateUtils.formatFullDate(state.selected, locale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Profile shortcut — the same destination as the tab.
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                            .clickable { onOpenProfile() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            state.userName.take(1).ifBlank { "?" }.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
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
                    shape = RoundedCornerShape(NaDimens.RadiusCard),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(NaDimens.CardPadding),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressRing(
                            progress = rate,
                            modifier = Modifier.size(116.dp),
                            progressBrush = ringBrush,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                AnimatedNumber(
                                    target = (rate * 100).toInt(),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    suffix = "%"
                                )
                                Text(
                                    stringResource(R.string.completion_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(NaDimens.SpacingLG))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.today_progress),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(NaDimens.SpacingXS))
                            Text(
                                if (stats != null) stringResource(R.string.of_tasks, stats.completed, stats.due)
                                else stringResource(R.string.no_tasks_today),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(NaDimens.SpacingMD))
                            Row(horizontalArrangement = Arrangement.spacedBy(NaDimens.SpacingMD)) {
                                MiniKpi(
                                    label = stringResource(R.string.tasks_completed),
                                    value = "${stats?.completed ?: 0}",
                                    color = MaterialTheme.extended.success
                                )
                                MiniKpi(
                                    label = stringResource(R.string.tasks_overdue),
                                    value = "${stats?.overdue ?: 0}",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            // ---- Week strip: browse any day of the current week ----
            item(key = "week_strip") {
                val weekDays = remember(state.weekDays, locale) {
                    state.weekDays.map { (day, hasEvents) ->
                        val date = DateUtils.localDate(day)
                        NaWeekDay(
                            epochDay = day,
                            dayLetter = date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                            dayNumber = date.dayOfMonth.toString(),
                            isToday = day == state.today,
                            hasEvents = hasEvents
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(NaDimens.RadiusCard),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(Modifier.padding(NaDimens.CardPadding)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.your_week),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.selected != state.today) {
                                TextButton(onClick = { vm.select(state.today) }) {
                                    Text(stringResource(R.string.today_word))
                                }
                            }
                        }
                        Spacer(Modifier.height(NaDimens.SpacingSM))
                        WeekDateSelector(
                            days = weekDays,
                            selectedDay = state.selected,
                            onSelect = { vm.select(it) }
                        )
                    }
                }
            }

            // ---- Today's tasks (most important block: act in seconds) ----
            item(key = "today_header") {
                NaSectionHeader(
                    title = if (state.selected == state.today) stringResource(R.string.today_tasks)
                    else DateUtils.formatMediumDate(state.selected, locale),
                    count = state.rows.size,
                    actionLabel = stringResource(R.string.view_all),
                    onAction = onOpenTasks
                )
            }

            if (state.rows.isEmpty() && state.loaded) {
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
                    val done = row.occurrence.status == OccurrenceStatus.COMPLETED
                    val overdue = !done && ProductivityCalculator.isOverdue(
                        row.occurrence, state.today, DateUtils.nowMinutes()
                    )
                    TaskRowCard(
                            title = row.task.title,
                            completed = done,
                            onToggle = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (done) vm.uncompleteOccurrence(row.occurrence.id)
                                else {
                                    if (overdue) lateConfirm = row.occurrence
                                    else vm.completeOccurrence(row.occurrence.id, late = false)
                                }
                            },
                            onClick = { onOpenEditor(row.task.id) },
                            modifier = Modifier.animateItemPlacement(),
                            timeLabel = row.occurrence.startMinutes?.let { minutesLabel(it) },
                            priority = row.task.priority,
                            priorityLabel = priorityLabel(row.task.priority),
                            categoryLabel = row.category?.let { com.naplanner.app.presentation.components.categoryDisplayName(it) },
                            categoryColorHex = row.category?.colorHex,
                            overdue = overdue,
                            trailing = {
                                if (row.occurrence.status == OccurrenceStatus.PENDING) {
                                    IconButton(onClick = { vm.postpone(row.occurrence.id, state.today + 1) }) {
                                        Icon(
                                            Icons.Rounded.Schedule,
                                            contentDescription = stringResource(R.string.postpone_label),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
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
                    NaSectionHeader(title = stringResource(R.string.upcoming_preview))
                }
                items(state.upcoming, key = { "up_${it.occurrence.id}" }) { row ->
                    val inDays = row.occurrence.epochDay - state.today
                    Surface(
                        shape = RoundedCornerShape(NaDimens.RadiusCard),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItemPlacement()
                            .clickable { onOpenEditor(row.task.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = NaDimens.SpacingMD, vertical = NaDimens.SpacingMD),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Event,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(NaDimens.SpacingMD))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    row.task.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    DateUtils.formatMediumDate(row.occurrence.epochDay, locale) +
                                        (row.occurrence.startMinutes?.let { " • ${minutesLabel(it)}" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(NaDimens.RadiusXS),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    if (inDays == 1L) stringResource(R.string.tomorrow_word)
                                    else stringResource(R.string.in_days, inDays.toInt()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                item(key = "upcoming_more") {
                    TextButton(onClick = onOpenTasks) {
                        Text(stringResource(R.string.view_all))
                    }
                }
            }

            // ---- Quick actions: vivid tiles (Focus / Templates / Report) ----
            item(key = "quick_actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(NaDimens.SpacingSM),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatisticCard(
                        label = stringResource(R.string.more_focus),
                        value = "",
                        icon = Icons.Rounded.Bolt,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        gradient = true,
                        onClick = onOpenFocus
                    )
                    StatisticCard(
                        label = stringResource(R.string.more_templates),
                        value = "",
                        icon = Icons.Rounded.Dashboard,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                        gradient = true,
                        onClick = onOpenTemplates
                    )
                    StatisticCard(
                        label = stringResource(R.string.more_monthly_report),
                        value = "",
                        icon = Icons.Rounded.Timeline,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                        gradient = true,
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
                    shape = RoundedCornerShape(NaDimens.RadiusCard),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(Modifier.fillMaxWidth().padding(NaDimens.CardPadding)) {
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
                                    color = MaterialTheme.extended.success,
                                    suffix = "%"
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(NaDimens.RadiusButton),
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
                        Spacer(Modifier.height(NaDimens.SpacingXS + 2.dp))
                        LinearProgressIndicator(
                            progress = { animatedWeekRate },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }

            // ---- Quote of the day ----
            item(key = "quote") {
                Surface(
                    shape = RoundedCornerShape(NaDimens.RadiusCard),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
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

        // Smart floating action menu — one tap reveals the four most
        // common entry points (task / goal / focus / review) in place,
        // without ever covering the bottom navigation bar.
        NaSpeedDial(
            actions = listOf(
                SpeedAction(Icons.Rounded.Add, stringResource(R.string.add_task)) { onOpenEditor(-1L) },
                SpeedAction(Icons.Rounded.Flag, stringResource(R.string.add_goal)) { onOpenGoals() },
                SpeedAction(Icons.Rounded.Bolt, stringResource(R.string.start_focus)) { onOpenFocus() },
                SpeedAction(Icons.Rounded.RateReview, stringResource(R.string.daily_review)) { onOpenReview() }
            ),
            modifier = Modifier.fillMaxSize(),
            fabDescription = stringResource(R.string.speed_dial_expand),
            scrimDescription = stringResource(R.string.close_menu)
        )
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
private fun MiniKpi(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(4.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = color
        )
        Spacer(Modifier.width(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun priorityLabel(p: Priority): String = stringResource(
    when (p) {
        Priority.LOW -> R.string.prio_low
        Priority.MEDIUM -> R.string.prio_medium
        Priority.HIGH -> R.string.prio_high
        Priority.URGENT -> R.string.prio_urgent
    }
)
