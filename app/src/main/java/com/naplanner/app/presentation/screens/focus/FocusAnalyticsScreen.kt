@file:OptIn(ExperimentalMaterial3Api::class)
package com.naplanner.app.presentation.screens.focus

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.FocusSession
import com.naplanner.app.domain.model.FocusSettings
import com.naplanner.app.domain.model.FocusSound
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.FocusEngine
import com.naplanner.app.presentation.components.AnimatedBarChart
import com.naplanner.app.presentation.components.EmptyState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

// ============================================================
// Analytics ViewModel (also loads history for the History tab)
// ============================================================

class FocusAnalyticsViewModel(private val container: AppContainer) : ViewModel() {

    data class UiState(
        val stats: com.naplanner.app.domain.model.FocusStats? = null,
        val sessions: List<FocusSession> = emptyList()
    )

    private val state = MutableStateFlow(UiState())
    val uiState = state

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            val settings = container.focusSettings.current()
            val appSettings = container.settings.current()
            val stats = container.focusRepository.stats(settings, appSettings.weekStart)
            val recent = container.focusRepository.sessionsBetween(
                DateUtils.todayEpochDay() - 30, DateUtils.todayEpochDay() + 1
            )
            state.value = UiState(stats, recent)
        }
    }

    fun sessionById(id: Long, onDone: (FocusSession?) -> Unit) {
        viewModelScope.launch { onDone(container.focusRepository.sessionById(id)) }
    }
}

// ============================================================
// Analytics screen
// ============================================================

@Composable
fun FocusAnalyticsScreen(container: AppContainer, onBack: () -> Unit) {
    val vm: FocusAnalyticsViewModel = viewModel(
        factory = viewModelFactory { initializer { FocusAnalyticsViewModel(container) } }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.focus_stats_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        val stats = state.stats
        if (stats == null || stats.completedSessions == 0 && stats.totalFocusMillis == 0L) {
            EmptyState(
                icon = Icons.Rounded.Bolt,
                title = stringResource(R.string.focus_history_empty),
                subtitle = stringResource(R.string.focus_history_empty_sub),
                modifier = Modifier.padding(padding)
            )
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Stat grid
            item {
                StatGrid(stats)
            }
            // Daily chart
            item {
                SectionCard(stringResource(R.string.report_chart_focus)) {
                    AnimatedBarChart(
                        // dailySeries is in MINUTES; the chart wants 0..1
                        // fractions — scale to an 8-hour day.
                        values = stats.dailySeries.map { (it.second / 60f / 8f).coerceIn(0f, 1f) },
                        labels = stats.dailySeries.map { DateUtils.formatShortDate(it.first, java.util.Locale.getDefault()) }
                    )
                    Text(
                        stringResource(R.string.focus_total) + ": " + stringResource(
                            R.string.focus_time_fmt,
                            (stats.totalFocusMillis / 3_600_000L).toInt(),
                            ((stats.totalFocusMillis % 3_600_000L) / 60_000L).toInt()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // By category
            if (stats.byCategory.isNotEmpty()) {
                item {
                    SectionCard(stringResource(R.string.focus_stat_by_category)) {
                        stats.byCategory.forEach { (catName, millis) ->
                            Row(Modifier.padding(vertical = 4.dp)) {
                                Text(catName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(FocusEngine.formatClock(millis), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            // History list
            item {
                SectionCard(stringResource(R.string.focus_history_title)) {
                    if (state.sessions.isEmpty()) {
                        Text(stringResource(R.string.focus_history_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    state.sessions.take(15).forEach { s ->
                        SessionRow(s)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatGrid(stats: com.naplanner.app.domain.model.FocusStats) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.focus_stat_total), focusHours(stats.totalFocusMillis), Modifier.weight(1f))
            StatMini(stringResource(R.string.focus_stat_today), focusHours(stats.dailyFocusMillis), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.focus_stat_week), focusHours(stats.weeklyFocusMillis), Modifier.weight(1f))
            StatMini(stringResource(R.string.focus_stat_month), focusHours(stats.monthlyFocusMillis), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.focus_stat_completed), "${stats.completedSessions}", Modifier.weight(1f))
            StatMini(stringResource(R.string.focus_stat_interrupted), "${stats.interruptedSessions}", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMini(stringResource(R.string.focus_stat_avg_session), stringResource(R.string.focus_min_fmt, stats.avgSessionMinutes.toInt()), Modifier.weight(1f))
            StatMini(stringResource(R.string.focus_stat_longest), stringResource(R.string.focus_min_fmt, stats.longestSessionMinutes), Modifier.weight(1f))
        }
        stats.mostProductiveHour?.let { hour ->
            StatMini(
                stringResource(R.string.focus_stat_peak_hour),
                String.format(java.util.Locale.ROOT, "%02d:00", hour),
                Modifier.fillMaxWidth()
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
private fun SessionRow(s: FocusSession) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                s.taskTitle.ifBlank { stringResource(R.string.focus_no_task) },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                DateUtils.formatMediumDate(s.startedAtEpochDay, java.util.Locale.getDefault()) +
                    " · " + stringResource(
                        if (s.status == FocusStatus.COMPLETED) R.string.status_completed
                        else R.string.focus_stat_interrupted
                    ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            FocusEngine.formatClock(s.focusMillis),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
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

@Composable
private fun focusHours(millis: Long): String {
    val h = millis / 3_600_000L
    val m = (millis % 3_600_000L) / 60_000L
    return if (h > 0) stringResource(R.string.focus_time_fmt, h.toInt(), m.toInt())
    else stringResource(R.string.focus_min_fmt, m.toInt())
}

// ============================================================
// Focus settings screen
// ============================================================

@Composable
fun FocusSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val settings by container.focusSettings.flow.collectAsStateWithLifecycle(initialValue = FocusSettings())
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun set(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.focus_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionCard(stringResource(R.string.focus_dur_label)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 25, 30, 45).forEach { m ->
                            FilterChip(
                                selected = settings.focusMinutes == m,
                                onClick = { set { container.focusSettings.setFocusMinutes(m) } },
                                label = { Text(stringResource(R.string.focus_min_fmt, m)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.focus_short_break), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 5, 10).forEach { m ->
                            FilterChip(
                                selected = settings.shortBreakMinutes == m,
                                onClick = { set { container.focusSettings.setShortBreak(m) } },
                                label = { Text(stringResource(R.string.focus_min_fmt, m)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.focus_long_break), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 20, 30).forEach { m ->
                            FilterChip(
                                selected = settings.longBreakMinutes == m,
                                onClick = { set { container.focusSettings.setLongBreak(m) } },
                                label = { Text(stringResource(R.string.focus_min_fmt, m)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.focus_sessions_before_long), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4, 5).forEach { m ->
                            FilterChip(
                                selected = settings.sessionsBeforeLongBreak == m,
                                onClick = { set { container.focusSettings.setSessionsBeforeLong(m) } },
                                label = { Text("$m") }
                            )
                        }
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.focus_sound_label)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            FocusSound.SILENCE to R.string.focus_sound_silence,
                            FocusSound.RAIN to R.string.focus_sound_rain,
                            FocusSound.WHITE_NOISE to R.string.focus_sound_white
                        ).forEach { (s, label) ->
                            FilterChip(
                                selected = settings.sound == s,
                                onClick = { set { container.focusSettings.setSound(s) } },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            FocusSound.NATURE to R.string.focus_sound_nature,
                            FocusSound.FIREPLACE to R.string.focus_sound_fireplace
                        ).forEach { (s, label) ->
                            FilterChip(
                                selected = settings.sound == s,
                                onClick = { set { container.focusSettings.setSound(s) } },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.focus_settings_title)) {
                    SwitchRow(stringResource(R.string.focus_autostart_break), settings.autoStartBreak) {
                        set { container.focusSettings.setAutoStartBreak(it) }
                    }
                    SwitchRow(stringResource(R.string.focus_autostart_session), settings.autoStartNextSession) {
                        set { container.focusSettings.setAutoStartNext(it) }
                    }
                    SwitchRow(stringResource(R.string.focus_haptic), settings.hapticFeedback) {
                        set { container.focusSettings.setHaptic(it) }
                    }
                    SwitchRow(stringResource(R.string.focus_keep_screen), settings.keepScreenOn) {
                        set { container.focusSettings.setKeepScreenOn(it) }
                    }
                    SwitchRow(stringResource(R.string.focus_notify_finish), settings.notifyOnFinish) {
                        set { container.focusSettings.setNotifyFinish(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
