@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.tasks

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.naplanner.app.presentation.components.NaConfirmDialog
import com.naplanner.app.presentation.components.NaIconButton
import com.naplanner.app.presentation.components.SecondaryCompactButton
import com.naplanner.app.presentation.theme.NaDimens
import com.naplanner.app.presentation.theme.NaMotion
import com.naplanner.app.presentation.theme.extended
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.naplanner.app.R
import com.naplanner.app.data.local.entity.SubtaskCountRow
import com.naplanner.app.data.repository.AchievementService
import com.naplanner.app.data.repository.MetaRepository
import com.naplanner.app.data.repository.TasksRepository
import com.naplanner.app.data.widget.WidgetUpdater
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.Occurrence
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.model.Subtask
import com.naplanner.app.domain.model.Task
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import com.naplanner.app.presentation.components.AnimatedCheckbox
import com.naplanner.app.presentation.components.ConfirmDialog
import com.naplanner.app.presentation.components.DatePickerField
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.TimePickerField
import com.naplanner.app.presentation.components.categoryDisplayName
import com.naplanner.app.presentation.components.hexColor
import com.naplanner.app.presentation.components.minutesLabel
import com.naplanner.app.presentation.components.priorityColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModel(
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository,
    private val achievements: AchievementService,
    private val widgetUpdater: WidgetUpdater? = null
) : ViewModel() {

    enum class Filter { TODAY, UPCOMING, COMPLETED, OVERDUE, ALL }

    @Immutable  // stable UI model — skippable recomposition
    data class TaskRow(
        val task: Task,
        val occurrence: Occurrence,
        val category: Category?,
        val subtaskDone: Int,
        val subtaskTotal: Int
    )

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val rows: List<TaskRow> = emptyList(),
        val today: Long = 0L
    )

    private val filter = MutableStateFlow(Filter.TODAY)
    private val categoryFilter = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow("")

    // Single source of truth for the UI chips: survives rotation, so the
    // chips can never desync from the data after a config change.
    val filterState: kotlinx.coroutines.flow.StateFlow<Filter> = filter
    val categoryFilterState: kotlinx.coroutines.flow.StateFlow<Long?> = categoryFilter

    /** Live search text (title contains, case-insensitive). */
    val queryState: kotlinx.coroutines.flow.StateFlow<String> = query

    fun setQuery(q: String) {
        query.value = q
    }

    val categories = metaRepo.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private data class ListParams(val f: Filter, val cat: Long?, val q: String, val tasks: List<Task>)

    val uiState = combine(filter, categoryFilter, query, tasksRepo.observeTasks()) { f, cat, q, tasks ->
        ListParams(f, cat, q, tasks)
    }.flatMapLatest { p ->
        val f = p.f
        val cat = p.cat
        val q = p.q
        val tasks = p.tasks
        val today = DateUtils.todayEpochDay()
        val nowMin = DateUtils.nowMinutes()
        val window: Pair<Long, Long> = when (f) {
            Filter.TODAY -> today to today
            Filter.UPCOMING -> today to today + 90
            Filter.COMPLETED -> today - 365 to today + 365
            Filter.OVERDUE -> today - 365 to today
            Filter.ALL -> today - 365 to today + 365
        }
        combine(
            tasksRepo.observeOccurrences(window.first, window.second),
            tasksRepo.observeSubtaskCounts()
        ) { occs, subCounts ->
            val countMap: Map<Long, SubtaskCountRow> = subCounts.associateBy { it.taskId }
            // O(1) task lookup instead of firstOrNull per occurrence —
            // building rows is linear instead of quadratic on big lists.
            val taskById = tasks.associateBy { it.id }
            val rows = occs.mapNotNull { occ ->
                val task = taskById[occ.taskId] ?: return@mapNotNull null
                if (cat != null && task.categoryId != cat) return@mapNotNull null
                if (q.isNotBlank() && !task.title.contains(q, ignoreCase = true)) return@mapNotNull null
                val keep = when (f) {
                    Filter.TODAY -> occ.epochDay == today
                    Filter.UPCOMING -> occ.epochDay > today && occ.status == OccurrenceStatus.PENDING
                    Filter.COMPLETED -> occ.status == OccurrenceStatus.COMPLETED
                    Filter.OVERDUE -> ProductivityCalculator.isOverdue(occ, today, nowMin)
                    Filter.ALL -> true
                }
                if (!keep) return@mapNotNull null
                val sc = countMap[occ.taskId]
                TaskRow(
                    task = task,
                    occurrence = occ,
                    category = null,
                    subtaskDone = sc?.done ?: 0,
                    subtaskTotal = sc?.total ?: 0
                )
            }
            UiState(rows = rows, today = today)
        }
        // Filtering + grouping thousands of rows must never run on the main
        // thread — move the whole row-building pipeline to a background
        // dispatcher; only the final UiState value reaches the UI.
        .flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    fun setFilter(f: Filter) {
        filter.value = f
    }

    fun setCategoryFilter(id: Long?) {
        categoryFilter.value = id
    }

    fun completeOccurrence(id: Long, late: Boolean) {
        viewModelScope.launch {
            if (tasksRepo.completeOccurrence(id, late)) {
                achievements.evaluate()
            }
        }
    }

    fun uncompleteOccurrence(id: Long) {
        viewModelScope.launch { tasksRepo.uncompleteOccurrence(id) }
    }

    fun postpone(id: Long, newDay: Long) {
        viewModelScope.launch { tasksRepo.postponeOccurrence(id, newDay, null, null) }
    }

    fun changeTime(id: Long, start: Int?, end: Int?) {
        viewModelScope.launch { tasksRepo.updateOccurrenceTime(id, start, end) }
    }

    fun setPriority(taskId: Long, priority: Priority) {
        viewModelScope.launch { tasksRepo.setPriority(taskId, priority) }
    }

    // ---- Contextual multi-selection ----
    private val _selection = MutableStateFlow<Set<Long>>(emptySet())
    val selectionState: kotlinx.coroutines.flow.StateFlow<Set<Long>> = _selection

    fun toggleSelection(id: Long) {
        _selection.value = _selection.value.let { if (id in it) it - id else it + id }
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    /** Completes selected non-completed occurrences; overdue ones are marked late. */
    fun completeSelectedOccurrences(occurrences: List<Occurrence>) {
        if (occurrences.isEmpty()) return
        viewModelScope.launch {
            val today = DateUtils.todayEpochDay()
            val nowMin = DateUtils.nowMinutes()
            occurrences.forEach { occ ->
                if (occ.status == OccurrenceStatus.PENDING || occ.status == OccurrenceStatus.POSTPONED) {
                    val late = ProductivityCalculator.isOverdue(occ, today, nowMin)
                    tasksRepo.completeOccurrence(occ.id, late)
                }
            }
            achievements.evaluate()
            _selection.value = emptySet()
        }
    }

    /** Deletes the tasks behind the selected rows with a single Undo for the batch. */
    fun deleteSelectedWithUndo(tasks: List<Task>) {
        if (tasks.isEmpty()) return
        viewModelScope.launch {
            val deleted = tasks.distinctBy { it.id }.map { task ->
                val subtasks = tasksRepo.subtasksOf(task.id)
                tasksRepo.deleteTask(task.id)
                DeletedTask(task, subtasks)
            }
            widgetUpdater?.updateAll()
            _batchDeleteEvents.value = deleted
            _selection.value = emptySet()
        }
    }

    private val _batchDeleteEvents = MutableStateFlow<List<DeletedTask>>(emptyList())

    /** Emits the batch right after selected tasks were deleted (Undo restores all). */
    val batchDeleteEvents: kotlinx.coroutines.flow.StateFlow<List<DeletedTask>> = _batchDeleteEvents

    fun restoreAll(deleted: List<DeletedTask>) {
        viewModelScope.launch {
            deleted.forEach { tasksRepo.restoreTask(it.task, it.subtasks) }
            widgetUpdater?.updateAll()
            clearBatchDeleteEvent()
        }
    }

    fun clearBatchDeleteEvent() {
        _batchDeleteEvents.value = emptyList()
    }

    // ---- Undo-able delete ----
    /** Snapshot needed to restore a deleted task (with its subtasks). */
    data class DeletedTask(val task: Task, val subtasks: List<Subtask>)

    private val _deleteEvents = MutableStateFlow<DeletedTask?>(null)

    /** Emits a snapshot right after a task was deleted (drives the Undo snackbar). */
    val deleteEvents: kotlinx.coroutines.flow.StateFlow<DeletedTask?> = _deleteEvents

    fun deleteTaskWithUndo(task: Task) {
        viewModelScope.launch {
            val subtasks = tasksRepo.subtasksOf(task.id)
            tasksRepo.deleteTask(task.id)
            widgetUpdater?.updateAll()
            _deleteEvents.value = DeletedTask(task, subtasks)
        }
    }

    /** Re-inserts the task (same id — REPLACE strategy) plus its subtasks. */
    fun restoreTask(deleted: DeletedTask) {
        viewModelScope.launch {
            tasksRepo.restoreTask(deleted.task, deleted.subtasks)
            widgetUpdater?.updateAll()
            clearDeleteEvent()
        }
    }

    fun clearDeleteEvent() {
        _deleteEvents.value = null
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch { tasksRepo.deleteTask(taskId) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TasksScreen(container: AppContainer, onOpenEditor: (Long) -> Unit, embedded: Boolean = false) {
    val vm: TasksViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                TasksViewModel(
                    container.tasksRepository,
                    container.metaRepository,
                    container.achievementService,
                    container.widgetUpdater
                )
            }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Undo-able deletion: the snackbar holds the deleted snapshot; tapping
    // Undo restores task + subtasks (same ids), dismiss just forgets it.
    val deleteEvents by vm.deleteEvents.collectAsStateWithLifecycle()
    LaunchedEffect(deleteEvents) {
        val deleted = deleteEvents ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = context.getString(R.string.task_deleted),
            actionLabel = context.getString(R.string.undo),
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            vm.restoreTask(deleted)
            val restoreMsg = context.getString(R.string.task_restored)
            snackbarHostState.showSnackbar(message = restoreMsg)
        } else {
            vm.clearDeleteEvent()
        }
    }

    // Batch undo for multi-selection delete — one snackbar restores everything.
    val batchDeleteEvents by vm.batchDeleteEvents.collectAsStateWithLifecycle()
    LaunchedEffect(batchDeleteEvents) {
        if (batchDeleteEvents.isEmpty()) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = context.getString(R.string.tasks_deleted_count, batchDeleteEvents.size),
            actionLabel = context.getString(R.string.undo),
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            vm.restoreAll(batchDeleteEvents)
        } else {
            vm.clearBatchDeleteEvent()
        }
    }

    val selection by vm.selectionState.collectAsStateWithLifecycle()

    val filter by vm.filterState.collectAsStateWithLifecycle()
    var categoryMenu by remember { mutableStateOf(false) }
    val selectedCategory by vm.categoryFilterState.collectAsStateWithLifecycle()
    val query by vm.queryState.collectAsStateWithLifecycle()
    var sortPriority by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }

    var lateConfirmOcc by remember { mutableStateOf<Occurrence?>(null) }
    var postponeOcc by remember { mutableStateOf<Occurrence?>(null) }
    var postponeDay by remember { mutableStateOf(DateUtils.todayEpochDay() + 1) }
    var timeOcc by remember { mutableStateOf<Occurrence?>(null) }
    var timeStart by remember { mutableStateOf<Int?>(null) }
    var timeEnd by remember { mutableStateOf<Int?>(null) }
    var deleteTask by remember { mutableStateOf<Task?>(null) }
    var priorityTask by remember { mutableStateOf<Task?>(null) }

    Scaffold(
        topBar = { if (!embedded) { TopAppBar(title = { Text(stringResource(R.string.nav_tasks)) }) } },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (!embedded) {
                ExtendedFloatingActionButton(
                    onClick = { onOpenEditor(-1L) },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_task)) }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            com.naplanner.app.presentation.components.SearchField(
                value = query,
                onValueChange = { vm.setQuery(it) },
                placeholder = stringResource(R.string.search_tasks),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            ) {
                FilterChip(
                    selected = sortPriority,
                    onClick = { sortPriority = !sortPriority },
                    label = { Text(stringResource(R.string.sort_by_priority)) }
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(TasksViewModel.Filter.values()) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = {
                            vm.setFilter(f)
                        },
                        label = { Text(filterLabel(f)) }
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Box {
                    FilterChip(
                        selected = selectedCategory != null,
                        onClick = { categoryMenu = !categoryMenu },
                        label = {
                            val name = selectedCategory?.let { id ->
                                categories.firstOrNull { it.id == id }?.let { categoryDisplayName(it) }
                            }
                            Text(name ?: stringResource(R.string.all_categories))
                        }
                    )
                    DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.all_categories)) },
                            onClick = {
                                vm.setCategoryFilter(null)
                                categoryMenu = false
                            }
                        )
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(categoryDisplayName(cat)) },
                                leadingIcon = {
                                    Box(Modifier.size(10.dp).background(hexColor(cat.colorHex), CircleShape))
                                },
                                onClick = {
                                    vm.setCategoryFilter(cat.id)
                                    categoryMenu = false
                                }
                            )
                        }
                    }
                }
            }

            if (state.rows.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = stringResource(R.string.empty_tasks),
                    subtitle = stringResource(R.string.empty_tasks_sub),
                    actionLabel = stringResource(R.string.add_task),
                    onAction = { onOpenEditor(-1L) }
                )
            } else {
                // Group once per data change — recompositions from dialogs or
                // chips no longer re-run groupBy over the whole list.
                val grouped = remember(state.rows, sortPriority) {
                    state.rows
                        .groupBy { it.occurrence.epochDay }
                        .mapValues { (_, rows) ->
                            if (sortPriority) rows.sortedByDescending { it.task.priority }
                            else rows
                        }
                }
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    grouped.forEach { (day, rows) ->
                        item(key = "header_$day") {
                            Text(
                                text = if (day == state.today) stringResource(R.string.today_word)
                                else DateUtils.formatMediumDate(day, Locale.getDefault()),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }
                        items(rows, key = { it.occurrence.id }) { row ->
                            // Swipe gestures: toward End = complete (undo-safe),
                            // toward Start = delete with Undo snackbar. Gestures
                            // pause while multi-selecting so taps stay precise.
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    // Gestures pause while multi-selecting so taps
                                    // stay precise (replaces the removed
                                    // gesturesEnabled parameter).
                                    if (selection.isNotEmpty()) {
                                        false
                                    } else when (value) {
                                        SwipeToDismissBoxValue.StartToEnd -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            val occ = row.occurrence
                                            if (occ.status == OccurrenceStatus.COMPLETED) {
                                                vm.uncompleteOccurrence(occ.id)
                                            } else if (ProductivityCalculator.isOverdue(occ, state.today, DateUtils.nowMinutes())) {
                                                lateConfirmOcc = occ
                                            } else {
                                                vm.completeOccurrence(occ.id, late = false)
                                            }
                                            false
                                        }
                                        SwipeToDismissBoxValue.EndToStart -> {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            vm.deleteTaskWithUndo(row.task)
                                            false
                                        }
                                        else -> false
                                    }
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                modifier = Modifier.animateItemPlacement(),
                                backgroundContent = {
                                    val bgColor = when (dismissState.targetValue) {
                                        SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.extended.success
                                        SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.errorContainer
                                        else -> Color.Transparent
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(bgColor, RoundedCornerShape(NaDimens.RadiusCard))
                                    ) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.92f),
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .padding(start = 20.dp)
                                        )
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.92f),
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .padding(end = 20.dp)
                                        )
                                    }
                                }
                            ) {
                            TaskRowItem(
                                row = row,
                                onComplete = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    val occ = row.occurrence
                                    if (ProductivityCalculator.isOverdue(occ, state.today, DateUtils.nowMinutes())) {
                                        lateConfirmOcc = occ
                                    } else {
                                        vm.completeOccurrence(occ.id, late = false)
                                    }
                                },
                                onUncomplete = { vm.uncompleteOccurrence(row.occurrence.id) },
                                onEdit = { onOpenEditor(row.task.id) },
                                onPostpone = { postponeOcc = row.occurrence },
                                onChangeTime = {
                                    timeOcc = row.occurrence
                                    timeStart = row.occurrence.startMinutes
                                    timeEnd = row.occurrence.endMinutes
                                },
                                onPriority = { priorityTask = row.task },
                                onDelete = { deleteTask = row.task },
                                selectionMode = selection.isNotEmpty(),
                                selected = row.occurrence.id in selection,
                                onToggleSelect = { vm.toggleSelection(row.occurrence.id) }
                            )
                            }
                        }
                    }
                }
            }
        }

        // ---- Contextual toolbar (multi-selection) ----
        // Appears only while rows are selected; slides away cleanly otherwise.
        AnimatedVisibility(
            visible = selection.isNotEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(NaMotion.Normal)) { it / 2 } + fadeIn(tween(NaMotion.Normal)),
            exit = slideOutVertically(tween(NaMotion.Fast)) { it / 2 } + fadeOut(tween(NaMotion.Fast))
        ) {
            val selRows = state.rows.filter { it.occurrence.id in selection }
            val pendingOccs = selRows
                .filter { it.occurrence.status == OccurrenceStatus.PENDING || it.occurrence.status == OccurrenceStatus.POSTPONED }
                .map { it.occurrence }
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    NaDimens.StrokeThin,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                ),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.selection_count, selection.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryCompactButton(
                        text = stringResource(R.string.selection_complete),
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.completeSelectedOccurrences(pendingOccs)
                        },
                        icon = Icons.Rounded.CheckCircle
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.deleteSelectedWithUndo(selRows.map { it.task })
                        }
                    ) {
                        Text(
                            stringResource(R.string.selection_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    NaIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.selection_clear),
                        onClick = { vm.clearSelection() }
                    )
                }
            }
        }
        }
    }

    // ---- Dialogs ----
    lateConfirmOcc?.let { occ ->
        ConfirmDialog(
            title = stringResource(R.string.complete_late_title),
            message = stringResource(R.string.complete_late_msg),
            confirmLabel = stringResource(R.string.done),
            onConfirm = {
                vm.completeOccurrence(occ.id, late = true)
                lateConfirmOcc = null
            },
            onDismiss = { lateConfirmOcc = null }
        )
    }

    postponeOcc?.let { occ ->
        AlertDialog(
            onDismissRequest = { postponeOcc = null },
            title = { Text(stringResource(R.string.postpone_label)) },
            text = {
                Column {
                    TextButton(onClick = {
                        vm.postpone(occ.id, DateUtils.todayEpochDay() + 1)
                        postponeOcc = null
                    }) { Text(stringResource(R.string.postpone_day)) }
                    TextButton(onClick = {
                        vm.postpone(occ.id, DateUtils.todayEpochDay() + 7)
                        postponeOcc = null
                    }) { Text(stringResource(R.string.postpone_week)) }
                    Spacer(Modifier.height(8.dp))
                    DatePickerField(
                        label = stringResource(R.string.postpone_pick),
                        epochDay = postponeDay,
                        onChange = { postponeDay = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.postpone(occ.id, postponeDay)
                    postponeOcc = null
                    Toast.makeText(
                        context,
                        context.getString(R.string.postponed_to, DateUtils.formatShortDate(postponeDay, Locale.getDefault())),
                        Toast.LENGTH_SHORT
                    ).show()
                }) { Text(stringResource(R.string.ok)) }
            }
        )
    }

    timeOcc?.let { occ ->
        AlertDialog(
            onDismissRequest = { timeOcc = null },
            title = { Text(stringResource(R.string.change_time)) },
            text = {
                Column {
                    TimePickerField(
                        label = stringResource(R.string.pick_start_time),
                        minutes = timeStart,
                        onChange = { timeStart = it }
                    )
                    Spacer(Modifier.height(8.dp))
                    TimePickerField(
                        label = stringResource(R.string.pick_end_time),
                        minutes = timeEnd,
                        onChange = { timeEnd = it }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.changeTime(occ.id, timeStart, timeEnd)
                    timeOcc = null
                }) { Text(stringResource(R.string.ok)) }
            }
        )
    }

    priorityTask?.let { task ->
        AlertDialog(
            onDismissRequest = { priorityTask = null },
            title = { Text(stringResource(R.string.set_priority)) },
            text = {
                Column {
                    listOf(Priority.LOW, Priority.MEDIUM, Priority.HIGH, Priority.URGENT).forEach { p ->
                        FilterChip(
                            selected = task.priority == p,
                            onClick = {
                                vm.setPriority(task.id, p)
                                priorityTask = null
                            },
                            label = { Text(priorityLabel(p)) },
                            leadingIcon = {
                                Box(Modifier.size(10.dp).background(priorityColor(p), CircleShape))
                            }
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { priorityTask = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    deleteTask?.let { task ->
        NaConfirmDialog(
            title = stringResource(R.string.delete),
            message = stringResource(R.string.delete_task_confirm),
            confirmLabel = stringResource(R.string.delete),
            dismissLabel = stringResource(R.string.cancel),
            icon = Icons.Rounded.Delete,
            onConfirm = {
                vm.deleteTaskWithUndo(task)
                deleteTask = null
            },
            onDismiss = { deleteTask = null }
        )
    }
}

@Composable
private fun filterLabel(f: TasksViewModel.Filter): String = stringResource(
    when (f) {
        TasksViewModel.Filter.TODAY -> R.string.filter_today
        TasksViewModel.Filter.UPCOMING -> R.string.filter_upcoming
        TasksViewModel.Filter.COMPLETED -> R.string.filter_completed
        TasksViewModel.Filter.OVERDUE -> R.string.filter_overdue
        TasksViewModel.Filter.ALL -> R.string.filter_all
    }
)

@Composable
private fun priorityLabel(p: Priority): String = stringResource(
    when (p) {
        Priority.LOW -> R.string.prio_low
        Priority.MEDIUM -> R.string.prio_medium
        Priority.HIGH -> R.string.prio_high
        Priority.URGENT -> R.string.prio_urgent
    }
)

@Composable
private fun statusLabel(s: OccurrenceStatus): String = stringResource(
    when (s) {
        OccurrenceStatus.PENDING -> R.string.status_upcoming
        OccurrenceStatus.COMPLETED -> R.string.status_completed
        OccurrenceStatus.MISSED -> R.string.status_missed
        OccurrenceStatus.POSTPONED -> R.string.status_postponed
        OccurrenceStatus.CANCELLED -> R.string.status_cancelled
    }
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TaskRowItem(
    row: TasksViewModel.TaskRow,
    modifier: Modifier = Modifier,
    onComplete: () -> Unit,
    onUncomplete: () -> Unit,
    onEdit: () -> Unit,
    onPostpone: () -> Unit,
    onChangeTime: () -> Unit,
    onPriority: () -> Unit,
    onDelete: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {}
) {
    val done = row.occurrence.status == OccurrenceStatus.COMPLETED
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard)

    Surface(
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .clip(shape)
            .combinedClickable(
                onClick = { if (selectionMode) onToggleSelect() else onEdit() },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleSelect()
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedCheckbox(
                checked = done,
                onToggle = { if (done) onUncomplete() else onComplete() },
                contentDescription = stringResource(R.string.mark_done)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .width(4.dp)
                    .height(46.dp)
                    .background(hexColor(row.task.colorHex), RoundedCornerShape(2.dp))
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        row.task.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        modifier = Modifier.weight(1f)
                    )
                    Box(Modifier.size(10.dp).background(priorityColor(row.task.priority), CircleShape))
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val start = row.occurrence.startMinutes
                    val end = row.occurrence.endMinutes
                    if (start != null) {
                        Icon(
                            Icons.Rounded.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            if (end != null) "${minutesLabel(start)} – ${minutesLabel(end)}" else minutesLabel(start),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (row.occurrence.status != OccurrenceStatus.PENDING &&
                        row.occurrence.status != OccurrenceStatus.COMPLETED
                    ) {
                        Text(
                            statusLabel(row.occurrence.status),
                            style = MaterialTheme.typography.labelSmall,
                            color = when (row.occurrence.status) {
                                OccurrenceStatus.MISSED -> MaterialTheme.colorScheme.error
                                OccurrenceStatus.POSTPONED -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    if (row.subtaskTotal > 0) {
                        Text(
                            stringResource(R.string.subtasks_progress, row.subtaskDone, row.subtaskTotal),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { menu = false; onEdit() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.postpone_label)) },
                        leadingIcon = { Icon(Icons.Rounded.CalendarMonth, contentDescription = null) },
                        onClick = { menu = false; onPostpone() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.change_time)) },
                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
                        onClick = { menu = false; onChangeTime() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.set_priority)) },
                        leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                        onClick = { menu = false; onPriority() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = { menu = false; onDelete() }
                    )
                }
            }
        }
    }
}
