package com.naplanner.app.presentation.screens.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.AppSettings
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.minutesLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.Locale

@Composable
fun DashboardScreen(
    container: AppContainer,
    onOpenEditor: (Long) -> Unit,
    onOpenTasks: () -> Unit,
    onOpenReview: () -> Unit
) {
    val today = DateUtils.todayEpochDay()
    var refresh by remember { mutableStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val settings by produceState(AppSettings(), refresh) {
        value = withContext(Dispatchers.IO) { container.settings.current() }
    }
    val rows by produceState(emptyList<Pair<Task, Occurrence>>(), refresh, today) {
        value = withContext(Dispatchers.IO) {
            container.tasksRepository.occurrencesBetween(today, today).mapNotNull { occ ->
                container.tasksRepository.taskById(occ.taskId)?.let { it to occ }
            }
        }
    }

    val hour = LocalTime.now().hour
    val greeting = when {
        hour < 12 -> stringResource(R.string.good_morning)
        hour < 17 -> stringResource(R.string.good_afternoon)
        hour < 21 -> stringResource(R.string.good_evening)
        else -> stringResource(R.string.good_night)
    }
    val quotes = stringArrayResource(R.array.motivational_quotes)
    val quote = quotes[(today % quotes.size).toInt()]

    val due = rows.count { it.second.status != OccurrenceStatus.CANCELLED && it.second.status != OccurrenceStatus.POSTPONED }
    val completed = rows.count { it.second.status == OccurrenceStatus.COMPLETED }
    val rate = if (due == 0) 0 else (completed * 100 / due)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    if (settings.userName.isBlank()) greeting
                    else stringResource(R.string.greeting_name, settings.userName),
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    DateUtils.formatFullDate(today, Locale.getDefault()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.today_progress),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            stringResource(R.string.percent_fmt, rate),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { rate / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.of_tasks, completed, due),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
        item {
            Text(
                stringResource(R.string.quote_of_day),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(quote, style = MaterialTheme.typography.bodyLarge)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.AssistChip(
                    onClick = onOpenTasks,
                    label = { Text(stringResource(R.string.today_tasks) + " (" + due + ")") },
                    leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) }
                )
                androidx.compose.material3.AssistChip(
                    onClick = onOpenReview,
                    label = { Text(stringResource(R.string.daily_review)) }
                )
            }
        }
        item {
            Text(stringResource(R.string.today_tasks), style = MaterialTheme.typography.titleMedium)
        }
        if (rows.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = stringResource(R.string.no_tasks_today),
                    subtitle = stringResource(R.string.no_tasks_today_sub)
                )
            }
        } else {
            items(rows, key = { it.second.id }) { (task, occ) ->
                val done = occ.status == OccurrenceStatus.COMPLETED
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .border(2.dp, if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    scope.launch {
                                        container.tasksRepository.completeOccurrence(occ.id, late = true)
                                        refresh++
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                task.title,
                                style = MaterialTheme.typography.titleSmall,
                                textDecoration = if (done) TextDecoration.LineThrough else null
                            )
                            if (occ.startMinutes != null) {
                                Text(
                                    minutesLabel(occ.startMinutes!!),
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
