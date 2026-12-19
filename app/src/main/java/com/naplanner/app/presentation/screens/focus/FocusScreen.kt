package com.naplanner.app.presentation.screens.focus

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.NotInterested
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.DistractionReason
import com.naplanner.app.domain.model.FocusSession
import com.naplanner.app.domain.model.FocusSessionType
import com.naplanner.app.domain.model.FocusSettings
import com.naplanner.app.domain.model.FocusSound
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.FocusEngine
import com.naplanner.app.presentation.components.CircularProgressRing
import com.naplanner.app.presentation.components.EmptyState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

// ============================================================
// ViewModel
// ============================================================

class FocusViewModel(
    private val container: AppContainer
) : ViewModel() {

    data class UiState(
        val active: FocusSession? = null,
        val pauseStartedAt: Long? = null,
        val focusElapsed: Long = 0L,
        val remaining: Long = 0L,
        val progress: Float = 0f,
        val settings: FocusSettings = FocusSettings(),
        val completedPomodoros: Int = 0,
        val taskTitle: String = "",
        val taskEstimatedMinutes: Int = 0
    )

    private val state = MutableStateFlow(UiState())
    val uiState = state

    init {
        viewModelScope.launch {
            container.focusSettings.flow.collect { s ->
                state.value = state.value.copy(settings = s)
            }
        }
        viewModelScope.launch {
            container.focusSettings.completedPomodorosFlow.collect { c ->
                state.value = state.value.copy(completedPomodoros = c)
            }
        }
        // Live DB observation: when the foreground service auto-completes a
        // session (time is up) or auto-chains into the next break, the screen
        // must reflect it immediately instead of ticking a stale snapshot.
        viewModelScope.launch {
            container.focusRepository.observeActiveSession().collect { session ->
                val pauseStart = container.focusSettings.pauseStartedAt()
                recompute(session, pauseStart)
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val session = container.focusRepository.activeSession()
            val pauseStart = container.focusSettings.pauseStartedAt()
            recompute(session, pauseStart)
        }
    }

    private suspend fun recompute(session: FocusSession?, pauseStart: Long?) {
        if (session == null) {
            state.value = state.value.copy(active = null, focusElapsed = 0, remaining = 0, progress = 0f, taskTitle = "")
            return
        }
        val live = FocusEngine.liveState(session, System.currentTimeMillis(), pauseStart)
        val task = session.taskId?.let { container.tasksRepository.taskById(it) }
        state.value = state.value.copy(
            active = session,
            pauseStartedAt = pauseStart,
            focusElapsed = live.focusElapsedMillis,
            remaining = live.remainingMillis,
            progress = live.progress,
            taskTitle = task?.title ?: session.taskTitle,
            taskEstimatedMinutes = task?.estimatedMinutes ?: 0
        )
    }

    /** Ticks the UI; all values are recomputed from timestamps every second. */
    fun tick() {
        viewModelScope.launch {
            val s = state.value
            val live = FocusEngine.liveState(
                s.active ?: return@launch,
                System.currentTimeMillis(),
                s.pauseStartedAt
            )
            state.value = s.copy(
                focusElapsed = live.focusElapsedMillis,
                remaining = live.remainingMillis,
                progress = live.progress
            )
        }
    }

    fun startSession(taskId: Long?, plannedMinutes: Int, type: FocusSessionType, onStarted: (Boolean) -> Unit) {
        viewModelScope.launch {
            val task = taskId?.let { container.tasksRepository.taskById(it) }
            val session = container.focusRepository.startSession(
                taskId = taskId,
                taskTitle = task?.title ?: container.appContext.getString(R.string.focus_no_task),
                categoryId = task?.categoryId,
                plannedMinutes = plannedMinutes,
                type = type
            )
            if (session != null) {
                com.naplanner.app.data.focus.FocusService.start(container.appContext)
                recompute(session, null)
                onStarted(true)
            } else onStarted(false)
        }
    }

    fun pause() {
        viewModelScope.launch {
            val s = state.value.active ?: return@launch
            container.focusRepository.pause(s.id)
            refresh()
        }
    }

    fun resume() {
        viewModelScope.launch {
            val s = state.value.active ?: return@launch
            container.focusRepository.resume(s.id)
            com.naplanner.app.data.focus.FocusService.sendAction(container.appContext, com.naplanner.app.data.focus.FocusService.ACTION_RESUME)
            refresh()
        }
    }

    fun finish(completed: Boolean, onDone: (Long) -> Unit) {
        viewModelScope.launch {
            val s = state.value.active ?: return@launch
            val result = container.focusRepository.finishSession(s.id, completed)
            com.naplanner.app.data.focus.FocusService.stop(container.appContext)
            onDone(result?.focusMillis ?: 0L)
            container.widgetUpdater.updateAll()
            refresh()
        }
    }

    fun logDistraction(reason: DistractionReason, onDone: () -> Unit) {
        viewModelScope.launch {
            state.value.active?.let { container.focusRepository.logInterruption(it.id, reason, "") }
            onDone()
        }
    }

    fun setSound(sound: FocusSound) {
        viewModelScope.launch { container.focusSettings.setSound(sound) }
    }
}

// ============================================================
// Main screen
// ============================================================

@Composable
fun FocusScreen(container: AppContainer, onOpenSettings: () -> Unit, onOpenAnalytics: () -> Unit) {
    val vm: FocusViewModel = viewModel(
        factory = viewModelFactory {
            initializer { FocusViewModel(container) }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var showDistraction by remember { mutableStateOf(false) }
    var sessionDoneMillis by remember { mutableStateOf<Long?>(null) }

    // UI ticker: recomputes from timestamps (not from an in-memory counter).
    LaunchedEffect(state.active?.id, state.active?.status) {
        while (state.active != null) {
            vm.tick()
            delay(1000)
        }
    }
    // Keep the screen alive with fresh state after process death.
    LaunchedEffect(Unit) { vm.refresh() }

    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: settings + analytics
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.focus_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onOpenAnalytics) {
                    Icon(Icons.Rounded.Bolt, contentDescription = stringResource(R.string.focus_stats_title))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.focus_settings_title))
                }
            }

            val active = state.active
            if (active == null) {
                StartSessionSection(vm, state)
            } else {
                // ==================== Active session ====================
                Spacer(Modifier.height(10.dp))
                Text(
                    state.taskTitle.ifBlank { stringResource(R.string.focus_no_task) },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                if (state.taskEstimatedMinutes > 0) {
                    Text(
                        stringResource(R.string.focus_estimated, stringResource(R.string.focus_min_fmt, state.taskEstimatedMinutes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(24.dp))

                val isPaused = active.status == FocusStatus.PAUSED
                val progressAnimated by animateFloatAsState(state.progress, tween(600))
                val ringPrimary = MaterialTheme.colorScheme.primary
                val ringTertiary = MaterialTheme.colorScheme.tertiary
                val ringBrush = androidx.compose.runtime.remember(ringPrimary, ringTertiary) {
                    androidx.compose.ui.graphics.Brush.sweepGradient(
                        listOf(ringPrimary, ringTertiary, ringPrimary)
                    )
                }
                CircularProgressRing(
                    progress = progressAnimated,
                    modifier = Modifier.size(250.dp),
                    stroke = 16.dp,
                    color = if (isPaused) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                    progressBrush = if (isPaused) null else ringBrush
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            FocusEngine.formatClock(state.remaining),
                            style = MaterialTheme.typography.displaySmall
                        )
                        Text(
                            stringResource(
                                if (isPaused) R.string.focus_pause else R.string.focus_remaining
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (active.interruptionCount > 0) {
                            Text(
                                stringResource(R.string.focus_interruptions_fmt, active.interruptionCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.focus_actual, FocusEngine.formatClock(state.focusElapsed)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (state.taskEstimatedMinutes > 0) {
                    val remainingEst = (state.taskEstimatedMinutes - state.focusElapsed / 60000).coerceAtLeast(0)
                    Text(
                        stringResource(R.string.focus_remaining_estimate, stringResource(R.string.focus_min_fmt, remainingEst)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(24.dp))

                // Control buttons
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isPaused) {
                        OutlinedButton(
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.pause() },
                            modifier = Modifier.size(64.dp),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(Icons.Rounded.Pause, contentDescription = stringResource(R.string.focus_pause))
                        }
                    } else {
                        Button(
                            onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.resume() },
                            modifier = Modifier.size(64.dp),
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.focus_resume))
                        }
                    }
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.finish(true) { millis -> sessionDoneMillis = millis }
                        },
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.focus_finish))
                    }
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.finish(false) { }
                        },
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = stringResource(R.string.focus_cancel))
                    }
                }

                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = { showDistraction = true }) {
                    Icon(Icons.Rounded.NotInterested, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.focus_distracted))
                }

                // Pomodoro cycle info: visual dots + compact label
                if (state.settings.sessionsBeforeLongBreak > 0) {
                    Spacer(Modifier.height(12.dp))
                    val total = state.settings.sessionsBeforeLongBreak
                    val current = state.completedPomodoros % total
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(total) { i ->
                            val filled = i < current
                            androidx.compose.foundation.layout.Box(
                                Modifier
                                    .size(if (i == current) 11.dp else 8.dp)
                                    .background(
                                        if (filled || i == current) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        androidx.compose.foundation.shape.CircleShape
                                    )
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(
                            R.string.focus_session_of,
                            current + 1,
                            total
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // Distraction reason dialog
    if (showDistraction) {
        AlertDialog(
            onDismissRequest = { showDistraction = false },
            title = { Text(stringResource(R.string.focus_distraction_title)) },
            text = {
                Column {
                    listOf(
                        DistractionReason.PHONE to R.string.distraction_phone,
                        DistractionReason.SOCIAL_MEDIA to R.string.distraction_social,
                        DistractionReason.NOTIFICATIONS to R.string.distraction_notifications,
                        DistractionReason.EXTERNAL to R.string.distraction_external,
                        DistractionReason.THOUGHTS to R.string.distraction_thoughts,
                        DistractionReason.OTHER to R.string.distraction_other
                    ).forEach { (reason, label) ->
                        TextButton(onClick = {
                            vm.logDistraction(reason) { }
                            showDistraction = false
                        }) {
                            Text(stringResource(label))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDistraction = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Session-completed celebration
    sessionDoneMillis?.let { millis ->
        AlertDialog(
            onDismissRequest = { sessionDoneMillis = null },
            title = { Text(stringResource(R.string.focus_notif_done_title)) },
            text = { Text(stringResource(R.string.focus_completed_toast, stringResource(R.string.focus_min_fmt, (millis / 60000).toInt()))) },
            confirmButton = {
                TextButton(onClick = { sessionDoneMillis = null }) { Text(stringResource(R.string.ok)) }
            }
        )
    }
}

@Composable
private fun StartSessionSection(vm: FocusViewModel, state: FocusViewModel.UiState) {
    var customMinutes by remember(state.settings.focusMinutes) { mutableStateOf(state.settings.focusMinutes) }
    var sessionType by remember { mutableStateOf(FocusSessionType.POMODORO) }
    val haptic = LocalHapticFeedback.current

    Spacer(Modifier.height(16.dp))

    // Sound selector
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf(
            FocusSound.SILENCE to R.string.focus_sound_silence,
            FocusSound.RAIN to R.string.focus_sound_rain,
            FocusSound.NATURE to R.string.focus_sound_nature
        ).forEach { (sound, label) ->
            FilterChip(
                selected = state.settings.sound == sound,
                onClick = { vm.setSound(sound) },
                label = { Text(stringResource(label)) }
            )
        }
    }
    Spacer(Modifier.height(24.dp))

    // Session type
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = sessionType == FocusSessionType.POMODORO,
            onClick = { sessionType = FocusSessionType.POMODORO; customMinutes = state.settings.focusMinutes },
            label = { Text(stringResource(R.string.focus_pomodoro) + " (${state.settings.focusMinutes})") }
        )
        FilterChip(
            selected = sessionType == FocusSessionType.CUSTOM,
            onClick = { sessionType = FocusSessionType.CUSTOM },
            label = { Text(stringResource(R.string.focus_custom)) }
        )
    }
    if (sessionType == FocusSessionType.CUSTOM) {
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 45, 60, 90).forEach { m ->
                FilterChip(
                    selected = customMinutes == m,
                    onClick = { customMinutes = m },
                    label = { Text(stringResource(R.string.focus_min_fmt, m)) }
                )
            }
        }
    }

    Spacer(Modifier.height(32.dp))

    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            vm.startSession(null, customMinutes, sessionType) { }
        },
        shape = CircleShape,
        modifier = Modifier.size(170.dp),
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(44.dp))
            Text(stringResource(R.string.focus_start), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.focus_min_fmt, customMinutes),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    Spacer(Modifier.height(16.dp))
    if (state.completedPomodoros > 0) {
        Text(
            stringResource(R.string.focus_stat_completed, state.completedPomodoros),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
