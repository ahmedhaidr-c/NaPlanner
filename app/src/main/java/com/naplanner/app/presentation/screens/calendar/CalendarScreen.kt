package com.naplanner.app.presentation.screens.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.minutesLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

@Composable
fun CalendarScreen(container: AppContainer, onOpenEditor: (Long) -> Unit) {
    val today = DateUtils.todayEpochDay()
    val rows by produceState(emptyList<Pair<com.naplanner.app.domain.model.Task, com.naplanner.app.domain.model.Occurrence>>(), today) {
        value = withContext(Dispatchers.IO) {
            container.tasksRepository.occurrencesBetween(today, today + 6).mapNotNull { occ ->
                container.tasksRepository.taskById(occ.taskId)?.let { it to occ }
            }
        }
    }
    val locale = Locale.getDefault()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                DateUtils.formatMonthYear(LocalDate.now().year, LocalDate.now().monthValue, locale),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                DateUtils.formatFullDate(today, locale),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (rows.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.CalendarMonth,
                    title = stringResource(R.string.no_tasks_day),
                    subtitle = stringResource(R.string.no_tasks_today_sub)
                )
            }
        } else {
            items(rows, key = { it.second.id }) { (task, occ) ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(task.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            DateUtils.formatMediumDate(occ.epochDay, locale) +
                                (occ.startMinutes?.let { " · " + minutesLabel(it) } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (occ.status == OccurrenceStatus.COMPLETED) {
                            Text(
                                stringResource(R.string.status_completed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
