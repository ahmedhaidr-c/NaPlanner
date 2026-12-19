@file:OptIn(ExperimentalMaterial3Api::class)
package com.naplanner.app.presentation.screens.report

import androidx.compose.material3.ExperimentalMaterial3Api
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.naplanner.app.R
import com.naplanner.app.data.repository.ReportRepository
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.MonthReport
import com.naplanner.app.domain.model.MonthlyReflection
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.CircularProgressRing
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.HeatmapCalendar
import com.naplanner.app.presentation.components.CategoryDonut
import com.naplanner.app.presentation.components.hexColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.Locale

// ============================================================
// ViewModel
// ============================================================

class MonthlyReportViewModel(
    private val repo: ReportRepository
) : ViewModel() {

    data class UiState(
        val year: Int,
        val month: Int,
        val report: MonthReport? = null,
        val reflection: MonthlyReflection? = null,
        val monthsWithData: List<Pair<Int, Int>> = emptyList(),
        val loading: Boolean = true
    )

    private val state = MutableStateFlow(UiState(year = initialYear(), month = initialMonth()))
    val uiState = state

    private fun initialYear() = YearMonth.now().year
    private fun initialMonth() = YearMonth.now().monthValue

    /** Guards against races: a slow refresh for an old month never
     * overwrites a newer one (month navigation + saveReflection). */
    private var seq = 0L

    init {
        refresh()
    }

    fun refresh() {
        val my = ++seq
        viewModelScope.launch {
            val s = state.value
            val months = repo.monthsWithData()
            state.value = s.copy(loading = true)
            val report = repo.monthReport(s.year, s.month)
            val reflection = repo.reflection(s.year, s.month)
            if (seq == my) {
                state.value = UiState(s.year, s.month, report, reflection, months, loading = false)
            }
        }
    }

    fun previousMonth() {
        val s = state.value
        val ym = YearMonth.of(s.year, s.month).minusMonths(1)
        state.value = s.copy(year = ym.year, month = ym.monthValue, loading = true)
        refresh()
    }

    fun nextMonth() {
        val s = state.value
        val ym = YearMonth.of(s.year, s.month).plusMonths(1)
        state.value = s.copy(year = ym.year, month = ym.monthValue, loading = true)
        refresh()
    }

    fun jumpTo(year: Int, month: Int) {
        val s = state.value
        state.value = s.copy(year = year, month = month, loading = true)
        refresh()
    }

    fun saveReflection(wentWell: String, toImprove: String, biggestAch: String,
                       biggestChal: String, nextGoals: String, onDone: () -> Unit) {
        viewModelScope.launch {
            val s = state.value
            repo.saveReflection(
                MonthlyReflection(
                    year = s.year, month = s.month,
                    wentWell = wentWell, toImprove = toImprove,
                    biggestAchievement = biggestAch, biggestChallenge = biggestChal,
                    nextMonthGoals = nextGoals
                )
            )
            // Copy from the CURRENT state so a concurrent month navigation is
            // not overwritten by the stale year/month captured above.
            val now = state.value
            val saved = repo.reflection(s.year, s.month)
            state.value = now.copy(
                reflection = if (now.year == s.year && now.month == s.month) saved
                             else now.reflection
            )
            onDone()
        }
    }
}

// ============================================================
// Screen
// ============================================================

@Composable
fun MonthlyReportScreen(container: AppContainer, onBack: () -> Unit) {
    val vm: MonthlyReportViewModel = viewModel(
        factory = viewModelFactory {
            initializer { MonthlyReportViewModel(container.reportRepository) }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var shareImage by remember { mutableStateOf<java.io.File?>(null) }

    // PDF export via SAF
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        uri?.let {
            container.appScope.launch {
                val report = state.report ?: return@launch
                val ok = container.pdfExporter.exportMonthlyReport(
                    it, report,
                    monthTitle(state.year, state.month),
                    reflectionMap(state.reflection)
                )
                if (ok) {
                    android.widget.Toast.makeText(
                        context, context.getString(R.string.report_pdf_done),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.report_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(onClick = {
                        state.report?.let { r ->
                            container.appScope.launch {
                                val img = container.pdfExporter.exportReportImage(r, monthTitle(state.year, state.month))
                                if (img != null) shareImage = img
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.SaveAlt, contentDescription = stringResource(R.string.report_save_image))
                    }
                    IconButton(onClick = {
                        pdfLauncher.launch("NaPlanner_${state.year}_${state.month}.pdf")
                    }) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = stringResource(R.string.report_export_pdf))
                    }
                    IconButton(onClick = { shareReport(context, state.report, state.year, state.month) }) {
                        Icon(Icons.Rounded.IosShare, contentDescription = stringResource(R.string.report_share))
                    }
                }
            )
        }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator()
            }
            return@Scaffold
        }
        val report = state.report
        if (report == null || (report.totalTasks == 0 && report.focusMinutes == 0)) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.CalendarMonth,
                    title = stringResource(R.string.report_empty_month),
                    subtitle = stringResource(R.string.report_empty_month_sub)
                )
                MonthNavBar(vm, state)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ===== 1. Cover =====
            item {
                AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { -it / 2 }) {
                    CoverSection(report, state.year, state.month)
                }
            }

            // ===== 2. Month navigation =====
            item { MonthNavBar(vm, state) }

            // ===== 3. Overview stats =====
            item { OverviewSection(report) }

            // ===== 4. Analytics & charts =====
            item { ChartsSection(report, state.month) }

            // ===== 5. Personal growth insights =====
            item { InsightsSection(report) }

            // ===== 6. Achievements =====
            item { AchievementsSection(report) }

            // ===== 7. Reflection + next month goals =====
            item { ReflectionSection(vm, state) }
        }
    }

    // Share the saved image once generated
    LaunchedEffect(shareImage) {
        shareImage?.let { file ->
            try {
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context, context.packageName + ".fileprovider", file
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.report_share)))
            } catch (e: Exception) {
                // fall back to text share
                shareReport(context, state.report, state.year, state.month)
            }
            shareImage = null
        }
    }
}

@Composable
private fun CoverSection(report: MonthReport, year: Int, month: Int) {
    val rate = report.completionRate
    val animated by animateFloatAsState(rate, tween(1000))
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.report_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                monthTitle(year, month),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(18.dp))
            CircularProgressRing(
                progress = animated,
                modifier = Modifier.size(150.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "${(animated * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        stringResource(R.string.completion_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                stringResource(R.string.report_ach_completed, report.completedTasks),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun MonthNavBar(vm: MonthlyReportViewModel, state: MonthlyReportViewModel.UiState) {
    var showPicker by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.previousMonth() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.report_prev_month))
            }
            Text(
                monthTitle(state.year, state.month),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).clickable { showPicker = true }
            )
            IconButton(onClick = { vm.nextMonth() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = stringResource(R.string.report_next_month))
            }
        }
    }
    if (showPicker) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(stringResource(R.string.report_history)) },
            text = {
                Column {
                    if (state.monthsWithData.isEmpty()) {
                        Text(stringResource(R.string.report_insight_no_data))
                    }
                    state.monthsWithData.take(12).forEach { (y, m) ->
                        TextButton(onClick = {
                            vm.jumpTo(y, m)
                            showPicker = false
                        }) {
                            Text(monthTitle(y, m))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun OverviewSection(report: MonthReport) {
    SectionCard(stringResource(R.string.report_section_overview)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.report_stat_total), report.totalTasks.toString(), Modifier.weight(1f))
            StatMini(stringResource(R.string.report_stat_completed), report.completedTasks.toString(), Modifier.weight(1f))
            StatMini(stringResource(R.string.report_stat_incomplete), report.incompleteTasks.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.report_stat_overdue), report.overdueTasks.toString(), Modifier.weight(1f))
            StatMini(stringResource(R.string.report_stat_avg_daily), "${(report.avgDailyProductivity * 100).toInt()}%", Modifier.weight(1f))
            StatMini(stringResource(R.string.report_stat_goals), report.goalsAchieved.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.report_stat_focus), focusLabel(report.focusMinutes), Modifier.weight(1f))
            StatMini(
                stringResource(R.string.report_stat_streak),
                stringResource(R.string.report_streak_fmt, report.currentStreak, report.longestStreak),
                Modifier.weight(2f)
            )
        }
    }
}

@Composable
private fun StatMini(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ChartsSection(report: MonthReport, month: Int) {
    val context = LocalContext.current
    var selectedDay by remember { mutableStateOf<Long?>(null) }

    SectionCard(stringResource(R.string.report_section_charts)) {
        // 1. Daily productivity line
        Text(stringResource(R.string.report_chart_daily), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        com.naplanner.app.presentation.components.AnimatedLineChart(
            values = report.dailyRates.map { it.second },
            labels = report.dailyRates.map { (day, _) -> DateUtils.localDate(day).dayOfMonth.toString() }
        )
        Spacer(Modifier.height(14.dp))

        // 2. Weekly comparison bars
        Text(stringResource(R.string.report_chart_weekly), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        com.naplanner.app.presentation.components.AnimatedBarChart(
            values = report.weeklyRates.map { it.second },
            labels = report.weeklyRates.map { stringResource(R.string.report_week_fmt, it.first.toIntOrNull() ?: 1) }
        )
        Spacer(Modifier.height(14.dp))

        // 3. Task distribution donut
        Text(stringResource(R.string.report_chart_distribution), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        val completed = report.completedTasks.toFloat()
        val incomplete = report.incompleteTasks.toFloat()
        val postponed = report.postponedTasks.toFloat()
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryDonut(
                slices = listOf(
                    completed to MaterialTheme.colorScheme.primary,
                    incomplete to MaterialTheme.colorScheme.error,
                    postponed to MaterialTheme.colorScheme.outline
                ).filter { it.first > 0f },
                modifier = Modifier.size(120.dp)
            ) {
                Text("${report.completedTasks}", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(16.dp))
            Column {
                LegendDot(stringResource(R.string.report_stat_completed), MaterialTheme.colorScheme.primary, completed.toInt())
                LegendDot(stringResource(R.string.report_stat_incomplete), MaterialTheme.colorScheme.error, incomplete.toInt())
                LegendDot(stringResource(R.string.status_postponed), MaterialTheme.colorScheme.outline, postponed.toInt())
            }
        }
        Spacer(Modifier.height(14.dp))

        // 4. Category analytics
        if (report.categoryStats.isNotEmpty()) {
            Text(stringResource(R.string.report_chart_categories), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            val maxTasks = report.categoryStats.maxOf { it.tasksCompleted }.coerceAtLeast(1)
            report.categoryStats.sortedByDescending { it.tasksCompleted }.take(6).forEach { c ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Box(Modifier.size(10.dp).background(hexColor(c.colorHex), CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(c.name.ifBlank { stringResource(R.string.cat_other) }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(R.string.tasks_count_fmt, c.tasksCompleted),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // 5. Focus time chart
        if (report.focusMinutes > 0) {
            Text(stringResource(R.string.report_chart_focus), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                focusLabel(report.focusMinutes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(14.dp))
        }

        // 6. Heatmap (tap a day for details)
        Text(stringResource(R.string.report_chart_heatmap), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        HeatmapCalendar(
            cells = report.dailyRates,
            onDaySelected = { day -> selectedDay = day }
        )
        selectedDay?.let { day ->
            val rate = report.dailyRates.firstOrNull { it.first == day }?.second ?: 0f
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    stringResource(
                        R.string.heatmap_day_detail,
                        DateUtils.formatShortDate(day, Locale.getDefault()),
                        (rate * 100).toInt()
                    ) + if (rate >= 0.8f) " ✅" else "",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: androidx.compose.ui.graphics.Color, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text("$label · $count", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InsightsSection(report: MonthReport) {
    val ins = report.insights
    SectionCard(stringResource(R.string.report_section_growth)) {
        Text(stringResource(R.string.report_insights_title), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        val rows = buildList {
            ins.mostProductiveDay?.let {
                val rate = report.dailyRates.firstOrNull { d -> d.first == it }?.second ?: 0f
                add(stringResource(R.string.report_insight_most_productive, DateUtils.formatShortDate(it, Locale.getDefault()), (rate * 100).toInt()))
            }
            ins.leastProductiveDay?.let {
                val rate = report.dailyRates.firstOrNull { d -> d.first == it }?.second ?: 0f
                add(stringResource(R.string.report_insight_least_productive, DateUtils.formatShortDate(it, Locale.getDefault()), (rate * 100).toInt()))
            }
            ins.bestWeekLabel?.let {
                add(stringResource(R.string.report_insight_best_week, stringResource(R.string.report_week_fmt, it.toIntOrNull() ?: 1)))
            }
            ins.topCategoryByTasks?.let { add(stringResource(R.string.report_insight_top_category_tasks, it)) }
            ins.topCategoryByFocus?.let { add(stringResource(R.string.report_insight_top_category_focus, it)) }
            ins.goalTargetDays?.let { add(stringResource(R.string.report_insight_goal_days, it)) }
            ins.vsPreviousMonthDelta?.let { delta ->
                val formatted = kotlin.math.abs(delta).let { "%.1f".format(java.util.Locale.ROOT, it) }
                val prevLabel = java.time.YearMonth.of(report.year, report.month).minusMonths(1)
                val prevName = DateUtils.formatMonthYear(prevLabel.year, prevLabel.monthValue, Locale.getDefault())
                add(
                    if (delta >= 0) stringResource(R.string.report_delta_better, formatted, prevName)
                    else stringResource(R.string.report_delta_worse, formatted, prevName)
                )
            }
            ins.topFailureReason?.let { key ->
                // The calculator reports the failure-reason INDEX; show the
                // localized label, never the raw number.
                val reasons = stringArrayResource(R.array.failure_reasons)
                val label = key.toIntOrNull()?.let { reasons.getOrNull(it) } ?: key
                add(stringResource(R.string.report_insight_top_reason, label))
            }
        }
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.report_insight_no_data),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            rows.forEach { text ->
                Row(Modifier.padding(vertical = 4.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun AchievementsSection(report: MonthReport) {
    val h = report.monthHighlight
    SectionCard(stringResource(R.string.report_section_achievements)) {
        if (h.completedTasks == 0 && h.focusMinutes == 0) {
            Text(stringResource(R.string.report_no_achievements), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val items = buildList {
                if (h.completedTasks > 0) add(stringResource(R.string.report_ach_completed, h.completedTasks))
                if (h.focusMinutes > 0) add(stringResource(R.string.report_ach_focus, focusLabel(h.focusMinutes)))
                if (h.weeklyGoalsAchieved > 0) add(stringResource(R.string.report_ach_goals, h.weeklyGoalsAchieved))
                if (h.longestStreak > 0) add(stringResource(R.string.report_ach_streak, h.longestStreak))
                if (h.perfectDays > 0) add(stringResource(R.string.report_ach_perfect, h.perfectDays))
                if (h.bestDayRate > 0f) add(stringResource(R.string.report_ach_best, (h.bestDayRate * 100).toInt()))
            }
            items.forEach { text ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 5.dp)
                ) {
                    Box(
                        Modifier.size(28.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("★", color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun ReflectionSection(vm: MonthlyReportViewModel, state: MonthlyReportViewModel.UiState) {
    val existing = state.reflection
    var wentWell by remember(existing) { mutableStateOf(existing?.wentWell ?: "") }
    var toImprove by remember(existing) { mutableStateOf(existing?.toImprove ?: "") }
    var biggestAch by remember(existing) { mutableStateOf(existing?.biggestAchievement ?: "") }
    var biggestChal by remember(existing) { mutableStateOf(existing?.biggestChallenge ?: "") }
    var nextGoals by remember(existing) { mutableStateOf(existing?.nextMonthGoals ?: "") }
    var saved by remember { mutableStateOf(false) }
    val context = LocalContext.current

    SectionCard(stringResource(R.string.report_section_reflection)) {
        ReflectionField(stringResource(R.string.report_reflect_went_well), wentWell) { wentWell = it }
        Spacer(Modifier.height(8.dp))
        ReflectionField(stringResource(R.string.report_reflect_improve), toImprove) { toImprove = it }
        Spacer(Modifier.height(8.dp))
        ReflectionField(stringResource(R.string.report_reflect_big_achievement), biggestAch) { biggestAch = it }
        Spacer(Modifier.height(8.dp))
        ReflectionField(stringResource(R.string.report_reflect_big_challenge), biggestChal) { biggestChal = it }
        Spacer(Modifier.height(8.dp))
        ReflectionField(stringResource(R.string.report_reflect_next_goals), nextGoals) { nextGoals = it }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                vm.saveReflection(wentWell, toImprove, biggestAch, biggestChal, nextGoals) {
                    saved = true
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.save))
        }
        if (saved) {
            LaunchedEffect(Unit) {
                android.widget.Toast.makeText(
                    context, context.getString(R.string.report_reflection_saved),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

@Composable
private fun ReflectionField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(stringResource(R.string.report_reflect_hint)) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 1
    )
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            content
        }
    }
}

// ---------- helpers ----------

// Plain function (no @Composable): it is also called from non-composable
// SAF callbacks and coroutine onClick lambdas.
private fun monthTitle(year: Int, month: Int): String =
    DateUtils.formatMonthYear(year, month, Locale.getDefault())

private fun focusLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h > 0 -> "${h}h ${m}min"
        else -> "${m}min"
    }
}

private fun shareReport(context: android.content.Context, report: MonthReport?, year: Int, month: Int) {
    report ?: return
    val monthName = java.time.Month.of(month).getDisplayName(
        java.time.format.TextStyle.FULL, Locale.getDefault()
    )
    val text = context.getString(
        R.string.report_share_text,
        monthName, report.completedTasks,
        "${report.focusMinutes}min", (report.completionRate * 100).toInt()
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.report_share)))
}

private fun reflectionMap(r: com.naplanner.app.domain.model.MonthlyReflection?): Map<String, String> =
    mapOf(
        "wentWell" to (r?.wentWell ?: ""),
        "toImprove" to (r?.toImprove ?: ""),
        "biggestAchievement" to (r?.biggestAchievement ?: ""),
        "biggestChallenge" to (r?.biggestChallenge ?: ""),
        "nextMonthGoals" to (r?.nextMonthGoals ?: "")
    )
