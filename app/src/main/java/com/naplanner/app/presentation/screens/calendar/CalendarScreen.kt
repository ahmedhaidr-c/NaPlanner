@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.calendar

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Scaffold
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
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.minutesLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(
    private val tasksRepo: TasksRepository,
    private val settings: SettingsDataStore
) : ViewModel() {

    enum class ViewMode { MONTH, WEEK, YEAR }

    data class DayUi(
        val epochDay: Long,
        val inMonth: Boolean,
        val isToday: Boolean,
        val selected: Boolean,
        val completed: Int,
        val due: Int,
        val dots: List<String>
    ) {
        val rate: Float get() = if (due == 0) 0f else completed.toFloat() / due
    }

    data class CalEntry(val task: Task, val occurrence: Occurrence)

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val mode: ViewMode = ViewMode.MONTH,
        val monthAnchor: LocalDate = LocalDate.now().withDayOfMonth(1),
        val dayCells: List<DayUi> = emptyList(),
        val selectedDay: Long = DateUtils.todayEpochDay(),
        val selectedEntries: List<CalEntry> = emptyList(),
        val weekDays: List<Pair<DayUi, List<CalEntry>>> = emptyList(),
        val yearMonths: List<Pair<LocalDate, ProductivityCalculatorHolder>> = emptyList(),
        val weekStartKey: String = "sat",
        val loaded: Boolean = false
    )

    data class ProductivityCalculatorHolder(val completed: Int, val due: Int) {
        val rate: Float get() = if (due == 0) 0f else completed.toFloat() / due
    }

    private val mode = MutableStateFlow(ViewMode.MONTH)
    private val month = MutableStateFlow(LocalDate.now().withDayOfMonth(1))
    private val selectedDay = MutableStateFlow(DateUtils.todayEpochDay())

    private data class Params(
        val mode: ViewMode,
        val month: LocalDate,
        val selected: Long,
        val weekStart: String,
        val tasks: List<Task>
    )

    val uiState = combine(mode, month, selectedDay, settings.flow, tasksRepo.observeTasks()) { m, mon, sel, s, tasks ->
        Params(m, mon, sel, s.weekStart, tasks)
    }.flatMapLatest { p ->
        val today = DateUtils.todayEpochDay()
        val nowMin = DateUtils.nowMinutes()
        val from: Long
        val to: Long
        when (p.mode) {
            ViewMode.MONTH -> {
                from = p.month.minusDays(7).toEpochDay()
                to = p.month.plusMonths(1).plusDays(7).toEpochDay()
            }
            ViewMode.WEEK -> {
                val (ws, _) = DateUtils.weekRange(DateUtils.localDate(p.selected), p.weekStart)
                from = ws.toEpochDay()
                to = from + 6
            }
            ViewMode.YEAR -> {
                val year = DateUtils.localDate(p.selected).withDayOfYear(1)
                from = year.toEpochDay()
                to = year.plusYears(1).minusDays(1).toEpochDay()
            }
        }
        tasksRepo.observeOccurrences(from, to).map { occs ->
            buildState(p, occs, from, to, today, nowMin)
            // Month/week/year grid assembly over hundreds of cells stays off
            // the main thread so month swipes and tab returns never jank.
        }.flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    private fun buildState(
        p: Params,
        occs: List<Occurrence>,
        from: Long,
        to: Long,
        today: Long,
        nowMin: Int
    ): UiState {
        val taskById = p.tasks.associateBy { it.id }
        fun entriesOf(day: Long): List<CalEntry> =
            occs.filter { it.epochDay == day && it.status != OccurrenceStatus.CANCELLED }
                .mapNotNull { o -> taskById[o.taskId]?.let { CalEntry(it, o) } }

        when (p.mode) {
            ViewMode.MONTH -> {
                val ws = DateUtils.weekStartDow(p.weekStart)
                var d = p.month
                while (d.dayOfWeek != ws) d = d.minusDays(1)
                val cells = (0 until 42).map { i ->
                    val day = d.plusDays(i.toLong()).toEpochDay()
                    val stats = ProductivityCalculator.dayStats(occs, day, today, nowMin)
                    DayUi(
                        epochDay = day,
                        inMonth = DateUtils.localDate(day).month == p.month.month,
                        isToday = day == today,
                        selected = day == p.selected,
                        completed = stats.completed,
                        due = stats.due,
                        dots = entriesOf(day).take(3).map { it.task.colorHex }
                    )
                }
                return UiState(
                    mode = ViewMode.MONTH,
                    monthAnchor = p.month,
                    dayCells = cells,
                    selectedDay = p.selected,
                    selectedEntries = entriesOf(p.selected),
                    weekStartKey = p.weekStart,
                    loaded = true
                )
            }
            ViewMode.WEEK -> {
                val (ws, _) = DateUtils.weekRange(DateUtils.localDate(p.selected), p.weekStart)
                val days = (0 until 7).map { i ->
                    val day = ws.plusDays(i.toLong()).toEpochDay()
                    val stats = ProductivityCalculator.dayStats(occs, day, today, nowMin)
                    DayUi(
                        epochDay = day,
                        inMonth = true,
                        isToday = day == today,
                        selected = day == p.selected,
                        completed = stats.completed,
                        due = stats.due,
                        dots = entriesOf(day).take(3).map { it.task.colorHex }
                    ) to entriesOf(day)
                }
                return UiState(
                    mode = ViewMode.WEEK,
                    selectedDay = p.selected,
                    weekDays = days,
                    weekStartKey = p.weekStart,
                    loaded = true
                )
            }
            ViewMode.YEAR -> {
                val year = DateUtils.localDate(p.selected).withDayOfYear(1)
                val months = (1..12).map { m ->
                    val monthStart = year.withMonth(m)
                    val stats = ProductivityCalculator.periodStats(
                        occs, monthStart.toEpochDay(), monthStart.plusMonths(1).minusDays(1).toEpochDay(),
                        today, nowMin
                    )
                    monthStart to ProductivityCalculatorHolder(stats.completed, stats.due)
                }
                return UiState(
                    mode = ViewMode.YEAR,
                    selectedDay = p.selected,
                    yearMonths = months,
                    weekStartKey = p.weekStart,
                    loaded = true
                )
            }
        }
    }

    fun setMode(m: ViewMode) { mode.value = m }

    fun previousMonth() { month.value = month.value.minusMonths(1) }

    fun nextMonth() { month.value = month.value.plusMonths(1) }

    fun selectDay(day: Long) {
        selectedDay.value = day
        val d = DateUtils.localDate(day)
        if (mode.value == ViewMode.MONTH) {
            month.value = d.withDayOfMonth(1)
        }
    }
}

@Composable
fun CalendarScreen(container: AppContainer, onOpenEditor: (Long) -> Unit, embedded: Boolean = false) {
    val vm: CalendarViewModel = viewModel(
        factory = viewModelFactory {
            initializer { CalendarViewModel(container.tasksRepository, container.settings) }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val locale = Locale.getDefault()

    Scaffold(
        topBar = {
            if (!embedded) {
                TopAppBar(title = { Text(stringResource(R.string.nav_calendar)) })
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                com.naplanner.app.presentation.components.SegmentedControl(
                    options = CalendarViewModel.ViewMode.values().map { m ->
                        stringResource(
                            when (m) {
                                CalendarViewModel.ViewMode.MONTH -> R.string.view_month
                                CalendarViewModel.ViewMode.WEEK -> R.string.view_week
                                                CalendarViewModel.ViewMode.YEAR -> R.string.view_year
                            }
                        )
                    },
                    selectedIndex = CalendarViewModel.ViewMode.values().indexOf(state.mode),
                    onSelect = { vm.setMode(CalendarViewModel.ViewMode.values()[it]) }
                )
            }

            when (state.mode) {
                CalendarViewModel.ViewMode.MONTH -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { vm.previousMonth() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            }
                            Text(
                                DateUtils.formatMonthYear(state.monthAnchor.year, state.monthAnchor.monthValue, locale),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                            IconButton(onClick = { vm.nextMonth() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                        }
                    }
                    item {
                        val dayNames = DateUtils.dayNames(state.weekStartKey, locale)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            dayNames.forEach {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    items(state.dayCells.chunked(7)) { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            week.forEach { cell ->
                                val todayFill = cell.isToday
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(2.dp)
                                        .size(46.dp)
                                        .background(
                                            when {
                                                todayFill -> MaterialTheme.colorScheme.primary
                                                cell.selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                                else -> androidx.compose.ui.graphics.Color.Transparent
                                            },
                                            CircleShape
                                        )
                                        .border(
                                            width = if (cell.selected && !todayFill) 2.dp else 0.dp,
                                            color = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape
                                        )
                                        .clickable { vm.selectDay(cell.epochDay) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            DateUtils.localDate(cell.epochDay).dayOfMonth.toString(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = when {
                                                todayFill -> MaterialTheme.colorScheme.onPrimary
                                                cell.inMonth -> MaterialTheme.colorScheme.onSurface
                                                else -> MaterialTheme.colorScheme.outline
                                            }
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            cell.dots.forEach { dot ->
                                                Box(
                                                    Modifier
                                                        .size(5.dp)
                                                        .background(
                                                            com.naplanner.app.presentation.components.hexColor(dot),
                                                            CircleShape
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { SelectedDayPanel(state, onOpenEditor) }
                }

                CalendarViewModel.ViewMode.WEEK -> {
                    items(state.weekDays) { (day, entries) ->
                        Surface(
                            shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (day.isToday) {
                                        Box(
                                            Modifier
                                                .size(8.dp)
                                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        DateUtils.formatMediumDate(day.epochDay, locale),
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        if (day.due == 0) stringResource(R.string.no_tasks_day)
                                        else stringResource(R.string.of_tasks, day.completed, day.due),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (entries.isNotEmpty()) Spacer(Modifier.height(6.dp))
                                entries.forEach { e -> CalTaskRow(e, onOpenEditor) }
                            }
                        }
                    }
                }

                CalendarViewModel.ViewMode.YEAR -> {
                    items(state.yearMonths) { (monthStart, stats) ->
                        Surface(
                            shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                                Text(
                                    monthStart.month.getDisplayName(
                                        java.time.format.TextStyle.FULL, locale
                                    ) + " " + monthStart.year,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { stats.rate },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                )
                                Text(
                                    stringResource(R.string.of_tasks, stats.completed, stats.due),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectedDayPanel(state: CalendarViewModel.UiState, onOpenEditor: (Long) -> Unit) {
    val locale = Locale.getDefault()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                DateUtils.formatMediumDate(state.selectedDay, locale),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            if (state.selectedEntries.isNotEmpty()) {
                val completed = state.selectedEntries.count { it.occurrence.status == OccurrenceStatus.COMPLETED }
                Text(
                    stringResource(R.string.of_tasks, completed, state.selectedEntries.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (state.selectedEntries.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.CalendarMonth,
                title = stringResource(R.string.no_tasks_day)
            )
        } else {
            state.selectedEntries.forEach { e -> CalTaskRow(e, onOpenEditor) }
        }
    }
}

@Composable
private fun CalTaskRow(entry: CalendarViewModel.CalEntry, onOpenEditor: (Long) -> Unit) {
    val (task, occ) = entry
    val done = occ.status == OccurrenceStatus.COMPLETED
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenEditor(task.id) }
            .padding(vertical = 6.dp, horizontal = 4.dp)
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(30.dp)
                .background(
                    com.naplanner.app.presentation.components.hexColor(task.colorHex),
                    RoundedCornerShape(2.dp)
                )
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                task.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
            )
            if (occ.startMinutes != null) {
                Text(
                    minutesLabel(occ.startMinutes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (occ.status == OccurrenceStatus.MISSED) {
            Text(
                stringResource(R.string.status_missed),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
