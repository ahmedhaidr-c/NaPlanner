package com.naplanner.app.presentation.screens.review

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.DailyReview
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun DailyReviewScreen(container: AppContainer) {
    val today = DateUtils.todayEpochDay()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }

    val data by produceState(Triple(0, 0, 0), today) {
        value = withContext(Dispatchers.IO) {
            val occs = container.tasksRepository.occurrencesBetween(today, today)
            val stats = ProductivityCalculator.dayStats(occs, today, today, DateUtils.nowMinutes())
            Triple(stats.completed, stats.due, stats.postponed)
        }
    }
    val (completed, due, postponed) = data
    val rate = if (due == 0) 0 else completed * 100 / due

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text(stringResource(R.string.daily_review), style = MaterialTheme.typography.headlineSmall) }
        item { Text(DateUtils.formatFullDate(today, Locale.getDefault()), style = MaterialTheme.typography.bodyMedium) }
        item {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.review_planned) + ": " + due, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.tasks_completed) + ": " + completed, style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.review_postponed) + ": " + postponed, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.completion_label) + ": " + stringResource(R.string.percent_fmt, rate),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text(stringResource(R.string.what_improve)) },
                placeholder = { Text(stringResource(R.string.what_improve_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(onClick = {
                scope.launch {
                    withContext(Dispatchers.IO) {
                        container.metaRepository.saveReview(
                            DailyReview(
                                epochDay = today,
                                plannedCount = due,
                                completedCount = completed,
                                incompleteCount = due - completed,
                                postponedCount = postponed,
                                completionRate = rate / 100f,
                                plannedMinutes = 0,
                                actualMinutes = 0,
                                bestAchievement = "",
                                improvementNote = note.trim(),
                                createdAt = System.currentTimeMillis()
                            ),
                            emptyList()
                        )
                    }
                    Toast.makeText(context, R.string.review_saved, Toast.LENGTH_LONG).show()
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
        }
    }
}
