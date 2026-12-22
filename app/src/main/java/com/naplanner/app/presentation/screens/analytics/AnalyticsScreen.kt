@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.analytics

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
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.naplanner.app.R
import com.naplanner.app.data.repository.MetaRepository
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.DayStats
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.PeriodStats
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import com.naplanner.app.presentation.components.AnimatedBarChart
import com.naplanner.app.presentation.components.AnimatedLineChart
import com.naplanner.app.presentation.components.CircularProgressRing
import com.naplanner.app.presentation.components.CategoryDonut
import com.naplanner.app.presentation.components.HeatmapCalendar
import com.naplanner.app.presentation.components.StatCard
import com.naplanner.app.presentation.components.hexColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import com.naplanner.app.presentation.theme.extended

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository,
    private val settings: SettingsDataStore
) : ViewModel() {

    enum class Period { DAY, WEEK, MONTH, YEAR }

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val period: Period = Period.WEEK,
        val current: PeriodStats = PeriodStats(),
        val previous: PeriodStats = PeriodStats(),
        val chartRates: List<Float> = emptyList(),
        val chartLabels: List<String> = emptyList(),
        val weeksRates: List<Float> = emptyList(),
        val weeksLabels: List<String> = emptyList(),
        val bestLabel: String? = null,
        val bestRate: Float = 0f,
        val worstLabel: String? = null,
        val worstRate: Float = 0f,
        val categorySlices: List<Pair<Category, Int>> = emptyList(),
        val heatmap: List<Pair<Long, Float>> = emptyList(),
        val loaded: Boolean = false
    )

    private val period = MutableStateFlow(Period.WEEK)

    private data class Params(
        val period: Period,
        val weekStart: String,
        val tasks: List<Task>,
        val categories: List<Category>
    )

    val uiState = combine(period, settings.flow, tasksRepo.observeTasks(), metaRepo.observeCategories()) { p, s, tasks, categories ->
        Params(p, s.weekStart, tasks, categories)
    }.flatMapLatest { p ->
        val today = DateUtils.todayEpochDay()
        val nowMin = DateUtils.nowMinutes()
        val todayDate = LocalDate.now()

        val curFrom: Long
        val curTo: Long
        val prevFrom: Long
        val prevTo: Long
        when (p.period) {
            Period.DAY -> {
                curFrom = today; curTo = today; prevFrom = today - 1; prevTo = today - 1
            }
            Period.WEEK -> {
                val (ws, _) = DateUtils.weekRange(todayDate, p.weekStart)
                curFrom = ws.toEpochDay(); curTo = today
                prevFrom = ws.minusDays(7).toEpochDay(); prevTo = ws.minusDays(1).toEpochDay()
            }
            Period.MONTH -> {
                val first = todayDate.withDayOfMonth(1)
                curFrom = first.toEpochDay(); curTo = today
                prevFrom = first.minusMonths(1).toEpochDay(); prevTo = first.minusDays(1).toEpochDay()
            }
            Period.YEAR -> {
                val first = todayDate.withDayOfYear(1)
                curFrom = first.toEpochDay(); curTo = today
                prevFrom = first.minusYears(1).toEpochDay(); prevTo = first.minusDays(1).toEpochDay()
            }
        }
        val windowFrom = minOf(curFrom, prevFrom, today - 84)
        tasksRepo.observeOccurrences(windowFrom, today).map { occs ->
            buildState(p, occs, today, nowMin, curFrom, curTo, prevFrom, prevTo)
        }
        // The heatmap/week loops below run over hundreds of days of data —
        // keep them OFF the main thread.
        .flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    fun setPeriod(p: Period) {
        period.value = p
    }

    private fun buildState(
        p: Params,
        occs: List<Occurrence>,
        today: Long,
        nowMin: Int,
        curFrom: Long,
        curTo: Long,
        prevFrom: Long,
        prevTo: Long
    ): UiState {
        val locale = Locale.getDefault()
        val taskById = p.tasks.associateBy { it.id }
        val current = ProductivityCalculator.periodStats(occs, curFrom, curTo, today, nowMin)
        val previous = ProductivityCalculator.periodStats(occs, prevFrom, prevTo, today, nowMin)

        val chartRates = mutableListOf<Float>()
        val chartLabels = mutableListOf<String>()
        val weeksRates = mutableListOf<Float>()
        val weeksLabels = mutableListOf<String>()
        var bestLabel: String? = null
        var bestRate = 0f
        var worstLabel: String? = null
        var worstRate = 0f

        when (p.period) {
            Period.DAY -> {
                for (i in 6 downTo 0) {
                    val day = today - i
                    val stats = ProductivityCalculator.dayStats(occs, day, today, nowMin)
                    chartRates.add(stats.rate)
                    chartLabels.add(
                        DateUtils.localDate(day).dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                    )
                }
            }
            Period.WEEK -> {
                val (ws, _) = DateUtils.weekRange(DateUtils.localDate(today), p.weekStart)
                // Draw only the days that have already passed — future days
                // would always show a misleading 0% bar.
                val elapsed = java.time.temporal.ChronoUnit.DAYS.between(ws, DateUtils.localDate(today)).toInt()
                for (i in 0..elapsed) {
                    val day = ws.plusDays(i.toLong()).toEpochDay()
                    val stats = ProductivityCalculator.dayStats(occs, day, today, nowMin)
                    chartRates.add(stats.rate)
                    chartLabels.add(DateUtils.localDate(day).dayOfWeek.getDisplayName(TextStyle.NARROW, locale))
                }
            }
            Period.MONTH -> {
                val first = DateUtils.localDate(today).withDayOfMonth(1)
                var cursor = first
                while (cursor.toEpochDay() <= today) {
                    val stats = ProductivityCalculator.dayStats(occs, cursor.toEpochDay(), today, nowMin)
                    if (stats.hasData) {
                        chartRates.add(stats.rate)
                        chartLabels.add(cursor.dayOfMonth.toString())
                    }
                    cursor = cursor.plusDays(1)
                }
                // weeks of this month
                var weekIndex = 1
                var weekStart = first
                while (weekStart.isBefore(DateUtils.localDate(today).plusDays(1))) {
                    val weekEnd = minOf(weekStart.plusDays(6), DateUtils.localDate(today))
                    val stats = ProductivityCalculator.periodStats(
                        occs, weekStart.toEpochDay(), weekEnd.toEpochDay(), today, nowMin
                    )
                    weeksRates.add(stats.rate)
                    weeksLabels.add(weekIndex.toString())
                    weekIndex++
                    weekStart = weekStart.plusWeeks(1)
                }
            }
            Period.YEAR -> {
                val year = DateUtils.localDate(today).withDayOfYear(1)
                for (m in 1..12) {
                    val monthStart = year.withMonth(m)
                    if (monthStart.toEpochDay() > today) break
                    val monthEnd = minOf(
                        monthStart.plusMonths(1).minusDays(1),
                        DateUtils.localDate(today)
                    )
                    val stats = ProductivityCalculator.periodStats(
                        occs, monthStart.toEpochDay(), monthEnd.toEpochDay(), today, nowMin
                    )
                    chartRates.add(stats.rate)
                    chartLabels.add(monthStart.month.getDisplayName(TextStyle.SHORT, locale))
                }
            }
        }

        // Best / worst within current period (excluding today for fairness? no — keep simple)
        val daysWith = (curFrom..curTo).map { ProductivityCalculator.dayStats(occs, it, today, nowMin) }
            .filter { it.hasData }
        when (p.period) {
            Period.DAY, Period.WEEK, Period.MONTH -> {
                if (daysWith.isNotEmpty()) {
                    val best = daysWith.maxBy { it.rate }
                    val worst = daysWith.minBy { it.rate }
                    bestLabel = DateUtils.formatShortDate(best.epochDay, locale)
                    bestRate = best.rate
                    worstLabel = DateUtils.formatShortDate(worst.epochDay, locale)
                    worstRate = worst.rate
                }
            }
            Period.YEAR -> {
                val bestMonth = chartRates.indices.maxByOrNull { chartRates[it] }
                val worstMonth = chartRates.indices.minByOrNull { chartRates[it] }
                if (bestMonth != null && worstMonth != null && chartRates.isNotEmpty()) {
                    bestLabel = chartLabels[bestMonth]
                    bestRate = chartRates[bestMonth]
                    worstLabel = chartLabels[worstMonth]
                    worstRate = chartRates[worstMonth]
                }
            }
        }

        // Category donut: completed occurrences of current period
        val catById = p.categories.associateBy { it.id }
        val counts = mutableMapOf<Category, Int>()
        occs.filter {
            it.epochDay in curFrom..curTo && it.status == com.naplanner.app.domain.model.OccurrenceStatus.COMPLETED
        }.forEach { o ->
            val task = taskById[o.taskId] ?: return@forEach
            val cat = task.categoryId?.let { catById[it] } ?: Category(id = 0, name = "-")
            counts[cat] = (counts[cat] ?: 0) + 1
        }

        // Heatmap: last 12 weeks of daily rates
        val heatmap = (today - 83..today).map { day ->
            val stats = ProductivityCalculator.dayStats(occs, day, today, nowMin)
            day to stats.rate
        }

        return UiState(
            period = p.period,
            current = current,
            previous = previous,
            chartRates = chartRates,
            chartLabels = chartLabels,
            weeksRates = weeksRates,
            weeksLabels = weeksLabels,
            bestLabel = bestLabel,
            bestRate = bestRate,
            worstLabel = worstLabel,
            worstRate = worstRate,
            categorySlices = counts.entries
                .sortedByDescending { it.value }
                .map { it.key to it.value },
            heatmap = heatmap,
            loaded = true
        )
    }
}

@Composable
fun AnalyticsScreen(container: AppContainer) {
    val vm: AnalyticsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                AnalyticsViewModel(container.tasksRepository, container.metaRepository, container.settings)
            }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    var selectedBar by remember { mutableStateOf<Int?>(null) }
    var selectedHeatDay by remember { mutableStateOf<Long?>(null) }
    val locale = Locale.getDefault()

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_growth)) }) }) { padding ->
        if (!state.loaded) {
            // Skeleton loading — the analytics pipeline crunches local data on
            // the first emission; this keeps the first paint structured.
            com.naplanner.app.presentation.components.LoadingRows(
                rows = 5,
                modifier = Modifier.padding(padding)
            )
        } else {
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(
                start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding,
                end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding,
                top = 4.dp,
                bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL
            ),
            verticalArrangement = Arrangement.spacedBy(com.naplanner.app.presentation.theme.NaDimens.CardInnerSpacing)
        ) {
            // Period selector
            item {
                com.naplanner.app.presentation.components.SegmentedControl(
                    options = AnalyticsViewModel.Period.values().map { p ->
                        stringResource(
                            when (p) {
                                AnalyticsViewModel.Period.DAY -> R.string.period_day
                                AnalyticsViewModel.Period.WEEK -> R.string.period_week
                                AnalyticsViewModel.Period.MONTH -> R.string.period_month
                                AnalyticsViewModel.Period.YEAR -> R.string.period_year
                            }
                        )
                    },
                    selectedIndex = AnalyticsViewModel.Period.values().indexOf(state.period),
                    onSelect = { vm.setPeriod(AnalyticsViewModel.Period.values()[it]) }
                )
            }

            // Ring + comparison
            item {
                Surface(
                    shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(com.naplanner.app.presentation.theme.NaDimens.CardPadding),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressRing(
                            progress = state.current.rate,
                            modifier = Modifier.size(110.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                stringResource(R.string.percent_fmt, (state.current.rate * 100).toInt()),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(com.naplanner.app.presentation.theme.NaDimens.SpacingLG))
                        Column {
                            Text(
                                stringResource(R.string.completion_rate),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(6.dp))
                            ComparisonChip(state.current.rate, state.previous.rate, state.previous.due)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.of_tasks, state.current.completed, state.current.due),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Stats row
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard(
                        label = stringResource(R.string.completed_tasks),
                        value = "${state.current.completed}",
                        icon = Icons.Rounded.TrendingUp,
                        tint = MaterialTheme.extended.success,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = stringResource(R.string.incomplete_tasks),
                        value = "${state.current.due - state.current.completed}",
                        icon = Icons.Rounded.TrendingDown,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = stringResource(R.string.time_spent),
                        value = stringResource(R.string.hours_fmt, state.current.minutes / 60),
                        icon = Icons.Rounded.TrendingUp,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                    StatCard(
                        label = stringResource(R.string.tasks_overdue),
                        value = "${state.current.overdue}",
                        icon = Icons.Rounded.TrendingDown,
                        tint = MaterialTheme.extended.warning,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Main chart
            item {
                ChartCard(title = chartTitle(state.period)) {
                    if (state.chartRates.size >= 2) {
                        if (state.period == AnalyticsViewModel.Period.MONTH || state.period == AnalyticsViewModel.Period.YEAR) {
                            AnimatedLineChart(
                                values = state.chartRates,
                                labels = state.chartLabels,
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            AnimatedBarChart(
                                values = state.chartRates,
                                labels = state.chartLabels,
                                modifier = Modifier.fillMaxWidth(),
                                onIndexSelected = { selectedBar = it }
                            )
                        }
                        selectedBar?.let { i ->
                            if (i < state.chartRates.size) {
                                Text(
                                    state.chartLabels.getOrNull(i) + ": " +
                                        stringResource(R.string.percent_fmt, (state.chartRates[i] * 100).toInt()),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    } else {
                        Text(stringResource(R.string.no_data), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Weeks comparison (month view)
            if (state.period == AnalyticsViewModel.Period.MONTH && state.weeksRates.size >= 2) {
                item {
                    ChartCard(title = stringResource(R.string.weeks_comparison)) {
                        AnimatedBarChart(
                            values = state.weeksRates,
                            labels = state.weeksLabels.map { "#$it" },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Best / worst
            if (state.bestLabel != null && state.worstLabel != null) {
                item {
                    ChartCard(
                        title = when (state.period) {
                            AnalyticsViewModel.Period.YEAR -> stringResource(R.string.months_comparison)
                            else -> stringResource(R.string.weekly_avg)
                        }
                    ) {
                        InfoRow(
                            label = if (state.period == AnalyticsViewModel.Period.YEAR)
                                stringResource(R.string.best_month) else stringResource(R.string.best_day),
                            value = "${state.bestLabel} · ${stringResource(R.string.percent_fmt, (state.bestRate * 100).toInt())}"
                        )
                        InfoRow(
                            label = if (state.period == AnalyticsViewModel.Period.YEAR)
                                stringResource(R.string.lowest_month) else stringResource(R.string.lowest_day),
                            value = "${state.worstLabel} · ${stringResource(R.string.percent_fmt, (state.worstRate * 100).toInt())}"
                        )
                    }
                }
            }

            // Category donut
            item {
                ChartCard(title = stringResource(R.string.by_category)) {
                    if (state.categorySlices.isEmpty()) {
                        Text(stringResource(R.string.no_data), style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val total = state.categorySlices.sumOf { it.second }.coerceAtLeast(1)
                            CategoryDonut(
                                slices = state.categorySlices.map { (cat, count) ->
                                    (count.toFloat() / total) to hexColor(cat.colorHex)
                                },
                                modifier = Modifier.size(120.dp)
                            ) {
                                Text(
                                    total.toString(),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column {
                                state.categorySlices.forEach { (cat, count) ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            Modifier
                                                .size(10.dp)
                                                .background(hexColor(cat.colorHex), CircleShape)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            (if (cat.id == 0L) stringResource(R.string.cat_other) else defaultCatName(cat)),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("$count", style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Heatmap
            item {
                ChartCard(title = stringResource(R.string.activity_heatmap)) {
                    HeatmapCalendar(
                        cells = state.heatmap,
                        modifier = Modifier.fillMaxWidth(),
                        onDaySelected = { selectedHeatDay = it }
                    )
                    selectedHeatDay?.let { day ->
                        val rate = state.heatmap.firstOrNull { it.first == day }?.second ?: 0f
                        Text(
                            DateUtils.formatShortDate(day, locale) + ": " +
                                stringResource(R.string.percent_fmt, (rate * 100).toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun defaultCatName(cat: Category): String =
    com.naplanner.app.presentation.components.categoryDisplayName(cat)

@Composable
private fun chartTitle(period: AnalyticsViewModel.Period): String = when (period) {
    AnalyticsViewModel.Period.DAY -> stringResource(R.string.vs_yesterday)
    AnalyticsViewModel.Period.WEEK -> stringResource(R.string.completed_this_week)
    AnalyticsViewModel.Period.MONTH -> stringResource(R.string.weeks_comparison)
    else -> stringResource(R.string.months_comparison)
}

@Composable
private fun ComparisonChip(current: Float, previous: Float, previousDue: Int = -1) {
    // A 0% previous week with real data is a baseline, not "no data";
    // only a week with zero DUE tasks is "no data".
    val hasPrev = if (previousDue >= 0) previousDue > 0 else previous > 0f
    val delta = if (hasPrev) (current - previous) * 100f else 0f
    val label = when {
        !hasPrev -> stringResource(R.string.no_data)
        delta > 0.5f -> stringResource(R.string.improvement_better, String.format(Locale.getDefault(), "%.0f", delta))
        delta < -0.5f -> stringResource(R.string.improvement_worse, String.format(Locale.getDefault(), "%.0f", -delta))
        else -> stringResource(R.string.same_as_before)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (hasPrev) {
            Icon(
                if (delta >= 0f) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                contentDescription = null,
                tint = if (delta >= 0f) MaterialTheme.extended.success
                else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (hasPrev && delta >= 0f) MaterialTheme.extended.success else if (hasPrev) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChartCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(Modifier.fillMaxWidth().padding(com.naplanner.app.presentation.theme.NaDimens.CardPadding)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}
