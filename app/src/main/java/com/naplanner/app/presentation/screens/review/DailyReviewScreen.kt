@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.review

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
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
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.DailyReview
import com.naplanner.app.domain.model.DayStats
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.ReviewItem
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ReviewViewModel(
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository
) : ViewModel() {

    data class Row(val task: Task, val occurrence: Occurrence, val category: Category?)

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val today: Long = com.naplanner.app.domain.util.DateUtils.todayEpochDay(),
        val incomplete: List<Row> = emptyList(),
        val completed: List<Row> = emptyList(),
        val postponed: List<Row> = emptyList(),
        val stats: DayStats = DayStats(0, 0, 0, 0, 0, 0),
        val plannedMinutes: Int = 0,
        val actualMinutes: Int = 0,
        val savedReview: DailyReview? = null,
        val history: List<DailyReview> = emptyList(),
        val loaded: Boolean = false
    )

    // Re-emits when the calendar day changes so the "today" window is never
    // frozen at ViewModel creation (a screen left open across midnight must
    // not show — and save! — yesterday's data under today's title).
    private val dayTick = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(DateUtils.todayEpochDay())
            kotlinx.coroutines.delay(30 * 60_000L)
        }
    }

    val uiState = dayTick.distinctUntilChanged().flatMapLatest { day ->
        combine(
            tasksRepo.observeOccurrences(day, day),
            tasksRepo.observeTasks(),
            metaRepo.observeCategories(),
            metaRepo.observeReviews()
        ) { occs, tasks, categories, reviews ->
            val today = day
            val nowMin = DateUtils.nowMinutes()
            val taskById = tasks.associateBy { it.id }
            val catById = categories.associateBy { it.id }
            fun rowOf(o: Occurrence): Row? =
                taskById[o.taskId]?.let { t -> Row(t, o, t.categoryId?.let { catById[it] }) }

            val all = occs.mapNotNull { rowOf(it) }
            val incomplete = all.filter {
                it.occurrence.status == OccurrenceStatus.PENDING || it.occurrence.status == OccurrenceStatus.MISSED
            }
            val completed = all.filter { it.occurrence.status == OccurrenceStatus.COMPLETED }
            val postponed = all.filter { it.occurrence.status == OccurrenceStatus.POSTPONED }
            val stats = ProductivityCalculator.dayStats(occs, today, today, nowMin)
            val plannedMinutes = all.filter { it.occurrence.status != OccurrenceStatus.CANCELLED && it.occurrence.status != OccurrenceStatus.POSTPONED }
                .sumOf { row ->
                    val s = row.occurrence.startMinutes
                    val e = row.occurrence.endMinutes
                    if (s != null && e != null) e - s else row.task.estimatedMinutes
                }
            val actualMinutes = completed.sumOf { it.occurrence.actualMinutes }
            UiState(
                today = today,
                incomplete = incomplete,
                completed = completed,
                postponed = postponed,
                stats = stats,
                plannedMinutes = plannedMinutes,
                actualMinutes = actualMinutes,
                savedReview = reviews.firstOrNull { it.epochDay == today },
                history = reviews.filter { it.epochDay != today },
                loaded = true
            )
        }
        // Review assembly (history filtering, day stats) stays off main.
        .flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    fun save(
        bestAchievement: String,
        note: String,
        reasons: Map<Long, Pair<Int, String>>
    ) {
        viewModelScope.launch {
            val s = uiState.value
            val items = s.incomplete.map { row ->
                val pair = reasons[row.occurrence.id]
                ReviewItem(
                    reviewEpochDay = s.today,
                    occurrenceId = row.occurrence.id,
                    taskTitle = row.task.title,
                    reasonIndex = pair?.first ?: -1,
                    reasonText = pair?.second.orEmpty()
                )
            }
            metaRepo.saveReview(
                DailyReview(
                    epochDay = s.today,
                    plannedCount = s.stats.due,
                    completedCount = s.stats.completed,
                    incompleteCount = s.incomplete.size,
                    postponedCount = s.postponed.size,
                    completionRate = s.stats.rate,
                    plannedMinutes = s.plannedMinutes,
                    actualMinutes = s.actualMinutes,
                    bestAchievement = bestAchievement,
                    improvementNote = note.trim(),
                    createdAt = System.currentTimeMillis()
                ),
                items
            )
        }
    }
}

@Composable
fun DailyReviewScreen(container: AppContainer) {
    val vm: ReviewViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ReviewViewModel(container.tasksRepository, container.metaRepository) }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reasonNames = stringArrayResource(R.array.failure_reasons)

    var reasons by remember(state.today) {
        mutableStateOf(mapOf<Long, Pair<Int, String>>())
    }
    var bestPick by remember(state.today) { mutableStateOf<String?>(null) }
    var note by remember(state.today) { mutableStateOf("") }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.daily_review)) }) }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(DateUtils.formatFullDate(state.today, Locale.getDefault()), style = MaterialTheme.typography.bodyMedium)
                    if (state.savedReview != null) {
                        Text(
                            stringResource(R.string.review_saved),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Summary card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row {
                            SummaryStat(stringResource(R.string.review_planned), "${state.stats.due}")
                            SummaryStat(stringResource(R.string.tasks_completed), "${state.stats.completed}")
                            SummaryStat(stringResource(R.string.review_incomplete), "${state.incomplete.size}")
                            SummaryStat(stringResource(R.string.review_postponed), "${state.postponed.size}")
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(progress = { state.stats.rate }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.percent_fmt, (state.stats.rate * 100).toInt()),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.planned_minutes_fmt, state.plannedMinutes) + " · " +
                                stringResource(R.string.actual_minutes_fmt, state.actualMinutes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Failure reasons
            if (state.incomplete.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.reasons_title), style = MaterialTheme.typography.titleMedium)
                }
                items(state.incomplete, key = { it.occurrence.id }) { row ->
                    ReasonRow(
                        title = row.task.title,
                        selectedReason = reasons[row.occurrence.id]?.first ?: -1,
                        customText = reasons[row.occurrence.id]?.second.orEmpty(),
                        reasonNames = reasonNames,
                        onReasonSelected = { idx ->
                            reasons = reasons.toMutableMap().apply {
                                put(row.occurrence.id, (idx to (this[row.occurrence.id]?.second ?: "")))
                            }
                        },
                        onCustomTextChanged = { text ->
                            reasons = reasons.toMutableMap().apply {
                                put(row.occurrence.id, ((this[row.occurrence.id]?.first ?: -1) to text))
                            }
                        }
                    )
                }
            }

            // Best achievement
            if (state.completed.isNotEmpty()) {
                item { Text(stringResource(R.string.best_achievement), style = MaterialTheme.typography.titleMedium) }
                items(state.completed, key = { "b" + it.occurrence.id }) { row ->
                    FilterChip(
                        selected = bestPick == row.task.title,
                        onClick = { bestPick = if (bestPick == row.task.title) null else row.task.title },
                        label = { Text(row.task.title) }
                    )
                }
            }

            // Improvement note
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

            // Save
            item {
                Button(
                    onClick = {
                        scope.launch {
                            vm.save(bestPick.orEmpty(), note, reasons)
                            Toast.makeText(context, R.string.review_saved, Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.save)) }
            }

            // History
            if (state.history.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.review_history), style = MaterialTheme.typography.titleMedium)
                }
                // observeReviews returns DESC (newest first) — take the NEWEST
                // 30, not the oldest (takeLast kept the oldest and dropped
                // recent reviews from the history list).
                items(state.history.take(30), key = { it.epochDay }) { review ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row {
                                Text(
                                    DateUtils.formatShortDate(review.epochDay, Locale.getDefault()),
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    stringResource(R.string.percent_fmt, (review.completionRate * 100).toInt()),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                stringResource(R.string.of_tasks, review.completedCount, review.plannedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (review.improvementNote.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(review.improvementNote, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else {
                item {
                    Text(
                        stringResource(R.string.review_empty_history),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String) {
    Column(Modifier.padding(end = 16.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ReasonRow(
    title: String,
    selectedReason: Int,
    customText: String,
    reasonNames: Array<String>,
    onReasonSelected: (Int) -> Unit,
    onCustomTextChanged: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { expanded = true }) {
                Text(if (selectedReason in reasonNames.indices) reasonNames[selectedReason] else stringResource(R.string.reason_other))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                reasonNames.forEachIndexed { index, name ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            onReasonSelected(index)
                            expanded = false
                        }
                    )
                }
            }
            if (selectedReason == reasonNames.size - 1) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customText,
                    onValueChange = onCustomTextChanged,
                    placeholder = { Text(stringResource(R.string.reason_other_hint)) },
                    minLines = 1,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
