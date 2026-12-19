@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.tasks

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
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
import com.naplanner.app.domain.model.IntervalUnit
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.model.RecurrenceType
import com.naplanner.app.domain.model.Subtask
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.ConfirmDialog
import com.naplanner.app.presentation.components.ColorDotButton
import com.naplanner.app.presentation.components.DayOfWeekChips
import com.naplanner.app.presentation.components.DatePickerField
import com.naplanner.app.presentation.components.PALETTE
import com.naplanner.app.presentation.components.TimePickerField
import com.naplanner.app.presentation.components.categoryDisplayName
import com.naplanner.app.presentation.components.iconForCategory
import com.naplanner.app.presentation.components.priorityColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class TaskEditorViewModel(
    private val tasksRepo: TasksRepository,
    private val metaRepo: MetaRepository,
    private val taskId: Long
) : ViewModel() {

    data class Form(
        val id: Long = 0L,
        val title: String = "",
        val description: String = "",
        val dateEpochDay: Long = DateUtils.todayEpochDay(),
        val startMinutes: Int? = null,
        val endMinutes: Int? = null,
        val estimatedMinutes: Int = 30,
        val priority: Priority = Priority.MEDIUM,
        val categoryId: Long? = null,
        val colorHex: String = PALETTE.first(),
        val isRecurring: Boolean = false,
        val recurrence: RecurrenceType = RecurrenceType.NONE,
        val interval: Int = 1,
        val unit: IntervalUnit = IntervalUnit.DAY,
        val weeklyDays: Set<Int> = emptySet(),
        val dayOfMonth: Int = LocalDate.now().dayOfMonth,
        val monthOfYear: Int = LocalDate.now().monthValue,
        val reminderMinutes: Int = 15,
        val notes: String = "",
        val createdAt: Long = 0L,
        val subtasks: List<Subtask> = emptyList(),
        val loaded: Boolean = false,
        val showTitleError: Boolean = false
    )

    private val form = MutableStateFlow(Form(id = if (taskId > 0) taskId else 0L))

    val formState = form

    val categories = metaRepo.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (taskId > 0) {
            viewModelScope.launch { load() }
        }
    }

    private suspend fun load() {
        val task = tasksRepo.taskById(taskId) ?: return
        val subtasks = tasksRepo.subtasksOf(taskId)
        form.value = Form(
            id = task.id,
            title = task.title,
            description = task.description,
            dateEpochDay = task.anchorEpochDay,
            startMinutes = task.startMinutes,
            endMinutes = task.endMinutes,
            estimatedMinutes = task.estimatedMinutes,
            priority = task.priority,
            categoryId = task.categoryId,
            colorHex = task.colorHex,
            isRecurring = task.isRecurring,
            recurrence = task.recurrence,
            interval = task.recurrenceInterval,
            unit = task.recurrenceUnit,
            weeklyDays = task.weeklyDays,
            dayOfMonth = task.dayOfMonth,
            monthOfYear = task.monthOfYear,
            reminderMinutes = task.reminderMinutes,
            notes = task.notes,
            createdAt = task.createdAt,
            subtasks = subtasks,
            loaded = true
        )
    }

    fun update(transform: (Form) -> Form) {
        form.value = transform(form.value)
    }

    fun addSubtask(title: String) {
        if (title.isBlank()) return
        update { it.copy(subtasks = it.subtasks + Subtask(id = -System.nanoTime(), title = title.trim())) }
    }

    fun removeSubtask(index: Int) {
        update {
            if (index in it.subtasks.indices) it.copy(subtasks = it.subtasks.filterIndexed { i, _ -> i != index })
            else it
        }
    }

    fun toggleSubtask(index: Int) {
        update {
            if (index in it.subtasks.indices) {
                it.copy(subtasks = it.subtasks.mapIndexed { i, s ->
                    if (i == index) s.copy(isDone = !s.isDone) else s
                })
            } else it
        }
    }

    suspend fun save(): Boolean {
        val f = form.value
        if (f.title.isBlank()) {
            form.value = f.copy(showTitleError = true)
            return false
        }
        val task = com.naplanner.app.domain.model.Task(
            id = f.id,
            title = f.title.trim(),
            description = f.description.trim(),
            categoryId = f.categoryId,
            colorHex = f.colorHex,
            priority = f.priority,
            isRecurring = f.isRecurring,
            recurrence = if (f.isRecurring) f.recurrence else RecurrenceType.NONE,
            recurrenceInterval = f.interval,
            recurrenceUnit = f.unit,
            weeklyDays = f.weeklyDays,
            dayOfMonth = f.dayOfMonth,
            monthOfYear = f.monthOfYear,
            startMinutes = f.startMinutes,
            endMinutes = f.endMinutes,
            estimatedMinutes = f.estimatedMinutes,
            reminderMinutes = f.reminderMinutes,
            notes = f.notes.trim(),
            anchorEpochDay = f.dateEpochDay,
            // Keep the ORIGINAL creation date on edit — resetting it re-sorted
            // the task list and corrupted CSV exports.
            createdAt = if (f.id > 0L && f.createdAt > 0L) f.createdAt else System.currentTimeMillis()
        )
        tasksRepo.saveTask(task, f.subtasks)
        return true
    }

    suspend fun delete() {
        if (taskId > 0) tasksRepo.deleteTask(taskId)
    }
}

@Composable
fun TaskEditorScreen(container: AppContainer, taskId: Long, onDone: () -> Unit) {
    val vm: TaskEditorViewModel = viewModel(
        factory = viewModelFactory {
            initializer { TaskEditorViewModel(container.tasksRepository, container.metaRepository, taskId) }
        }
    )
    val form by vm.formState.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var newSubtaskTitle by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (taskId > 0) R.string.edit_task else R.string.add_task)) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close))
                    }
                },
                actions = {
                    if (taskId > 0) {
                        IconButton(onClick = { showDelete = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                    TextButton(onClick = {
                        scope.launch {
                            if (vm.save()) {
                                Toast.makeText(context, R.string.task_saved, Toast.LENGTH_SHORT).show()
                                onDone()
                            }
                        }
                    }) { Text(stringResource(R.string.save)) }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            OutlinedTextField(
                value = form.title,
                onValueChange = { t -> vm.update { it.copy(title = t, showTitleError = false) } },
                label = { Text(stringResource(R.string.field_title)) },
                placeholder = { Text(stringResource(R.string.field_title_hint)) },
                isError = form.showTitleError,
                supportingText = if (form.showTitleError) {
                    { Text(stringResource(R.string.title_required)) }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = form.description,
                onValueChange = { t -> vm.update { it.copy(description = t) } },
                label = { Text(stringResource(R.string.field_description)) },
                placeholder = { Text(stringResource(R.string.field_description_hint)) },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Text(stringResource(R.string.schedule), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            DatePickerField(
                label = stringResource(R.string.pick_date),
                epochDay = form.dateEpochDay,
                // Keep the monthly/yearly recurrence anchors in sync with the
                // picked date — otherwise a monthly task anchored to "today's
                // day-of-month" can produce ZERO occurrences.
                onChange = { day -> vm.update {
                    val d = DateUtils.localDate(day)
                    it.copy(dateEpochDay = day, dayOfMonth = d.dayOfMonth, monthOfYear = d.monthValue)
                } },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimePickerField(
                    label = stringResource(R.string.pick_start_time),
                    minutes = form.startMinutes,
                    onChange = { m -> vm.update { it.copy(startMinutes = m) } },
                    modifier = Modifier.weight(1f)
                )
                TimePickerField(
                    label = stringResource(R.string.pick_end_time),
                    minutes = form.endMinutes,
                    onChange = { m -> vm.update { it.copy(endMinutes = m) } },
                    modifier = Modifier.weight(1f)
                )
            }

            // Duration chips
            Text(stringResource(R.string.duration_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(15, 30, 45, 60, 90, 120)) { min ->
                    FilterChip(
                        selected = form.estimatedMinutes == min,
                        onClick = { vm.update { it.copy(estimatedMinutes = min) } },
                        label = { Text(stringResource(R.string.minutes_fmt, min)) }
                    )
                }
            }

            // Priority
            Text(stringResource(R.string.priority_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Priority.LOW, Priority.MEDIUM, Priority.HIGH, Priority.URGENT).forEach { p ->
                    FilterChip(
                        selected = form.priority == p,
                        onClick = { vm.update { it.copy(priority = p) } },
                        label = {
                            Text(
                                stringResource(
                                    when (p) {
                                        Priority.LOW -> R.string.prio_low
                                        Priority.MEDIUM -> R.string.prio_medium
                                        Priority.HIGH -> R.string.prio_high
                                        Priority.URGENT -> R.string.prio_urgent
                                    }
                                )
                            )
                        },
                        leadingIcon = {
                            Box(Modifier.size(10.dp).background(priorityColor(p), CircleShape))
                        }
                    )
                }
            }

            // Category
            Text(stringResource(R.string.category_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = form.categoryId == cat.id,
                        onClick = {
                            vm.update {
                                it.copy(categoryId = cat.id, colorHex = if (!it.loaded) cat.colorHex else it.colorHex)
                            }
                        },
                        label = { Text(categoryDisplayName(cat)) },
                        leadingIcon = {
                            Icon(iconForCategory(cat.iconKey), contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
                item {
                    FilterChip(
                        selected = false,
                        onClick = { showCategoryDialog = true },
                        label = { Text(stringResource(R.string.add_category)) },
                        leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }

            // Color
            Text(stringResource(R.string.choose_color), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PALETTE) { c ->
                    ColorDotButton(colorHex = c, selected = form.colorHex == c, onClick = {
                        vm.update { it.copy(colorHex = c) }
                    })
                }
            }

            // Recurrence
            Text(stringResource(R.string.repeat_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val options = listOf(RecurrenceType.NONE, RecurrenceType.DAILY, RecurrenceType.WEEKLY, RecurrenceType.MONTHLY, RecurrenceType.YEARLY, RecurrenceType.CUSTOM)
                items(options) { r ->
                    FilterChip(
                        selected = form.isRecurring && form.recurrence == r,
                        onClick = { vm.update { it.copy(isRecurring = r != RecurrenceType.NONE, recurrence = r) } },
                        label = {
                            Text(
                                stringResource(
                                    when (r) {
                                        RecurrenceType.NONE -> R.string.repeat_none
                                        RecurrenceType.DAILY -> R.string.repeat_daily
                                        RecurrenceType.WEEKLY -> R.string.repeat_weekly
                                        RecurrenceType.MONTHLY -> R.string.repeat_monthly
                                        RecurrenceType.YEARLY -> R.string.repeat_yearly
                                        RecurrenceType.CUSTOM -> R.string.repeat_custom
                                    }
                                )
                            )
                        }
                    )
                }
            }
            if (form.isRecurring) {
                RecurrenceDetail(vm = vm, form = form)
            }

            // Reminder
            ReminderDropdown(selected = form.reminderMinutes, onSelect = { m -> vm.update { it.copy(reminderMinutes = m) } })

            // Subtasks
            Text(stringResource(R.string.subtasks_label), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            form.subtasks.forEachIndexed { index, subtask ->
                Surface(
                    shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusButton),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                        Checkbox(checked = subtask.isDone, onCheckedChange = { vm.toggleSubtask(index) })
                        Text(
                            subtask.title,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { vm.removeSubtask(index) }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newSubtaskTitle,
                    onValueChange = { newSubtaskTitle = it },
                    placeholder = { Text(stringResource(R.string.subtask_hint)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    vm.addSubtask(newSubtaskTitle)
                    newSubtaskTitle = ""
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.add_subtask))
                }
            }

            // Notes
            OutlinedTextField(
                value = form.notes,
                onValueChange = { t -> vm.update { it.copy(notes = t) } },
                label = { Text(stringResource(R.string.notes_label)) },
                placeholder = { Text(stringResource(R.string.notes_hint)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(96.dp))
        }
    }

    if (showDelete) {
        ConfirmDialog(
            title = stringResource(R.string.delete),
            message = stringResource(R.string.delete_task_confirm),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                scope.launch {
                    vm.delete()
                    Toast.makeText(context, R.string.task_deleted, Toast.LENGTH_SHORT).show()
                    onDone()
                }
                showDelete = false
            },
            onDismiss = { showDelete = false }
        )
    }

    if (showCategoryDialog) {
        NewCategoryDialog(
            onDismiss = { showCategoryDialog = false },
            onCreate = { name, color, icon ->
                scope.launch {
                    container.metaRepository.addCategory(name, color, icon)
                }
                showCategoryDialog = false
            }
        )
    }
}

@Composable
private fun RecurrenceDetail(vm: TaskEditorViewModel, form: TaskEditorViewModel.Form) {
    when (form.recurrence) {
        RecurrenceType.WEEKLY -> {
            Text(stringResource(R.string.weekly_on), style = MaterialTheme.typography.bodySmall)
            DayOfWeekChips(
                selected = form.weeklyDays,
                onToggle = { dow ->
                    vm.update {
                        it.copy(weeklyDays = if (dow in it.weeklyDays) it.weeklyDays - dow else it.weeklyDays + dow)
                    }
                }
            )
        }
        RecurrenceType.MONTHLY -> {
            OutlinedTextField(
                value = if (form.dayOfMonth in 1..31) form.dayOfMonth.toString() else "",
                onValueChange = { t ->
                    val n = t.toIntOrNull()?.coerceIn(1, 31) ?: 1
                    vm.update { it.copy(dayOfMonth = n) }
                },
                label = { Text(stringResource(R.string.monthly_day_of_month)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        RecurrenceType.YEARLY -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                var monthMenu by remember { mutableStateOf(false) }
                OutlinedButton(onClick = { monthMenu = true }) {
                    Text(stringResource(R.string.yearly_month) + ": " + form.monthOfYear)
                }
                DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                    (1..12).forEach { m ->
                        DropdownMenuItem(
                            text = { Text(java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())) },
                            onClick = { vm.update { it.copy(monthOfYear = m) }; monthMenu = false }
                        )
                    }
                }
                OutlinedTextField(
                    value = form.dayOfMonth.toString(),
                    onValueChange = { t ->
                        val n = t.toIntOrNull()?.coerceIn(1, 31) ?: 1
                        vm.update { it.copy(dayOfMonth = n) }
                    },
                    label = { Text(stringResource(R.string.yearly_day)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        RecurrenceType.CUSTOM -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = form.interval.toString(),
                    onValueChange = { t ->
                        val n = t.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        vm.update { it.copy(interval = n) }
                    },
                    label = { Text(stringResource(R.string.every_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.width(90.dp)
                )
                listOf(IntervalUnit.DAY to R.string.interval_days, IntervalUnit.WEEK to R.string.interval_weeks, IntervalUnit.MONTH to R.string.interval_months).forEach { (unit, label) ->
                    FilterChip(
                        selected = form.unit == unit,
                        onClick = { vm.update { it.copy(unit = unit) } },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
        }
        else -> Unit
    }
}

@Composable
private fun ReminderDropdown(selected: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(-1, 0, 5, 15, 30, 60, 120)
    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.reminder_label) + ": " +
                when (selected) {
                    -1 -> stringResource(R.string.reminder_none)
                    0 -> stringResource(R.string.reminder_at_time)
                    else -> stringResource(R.string.reminder_before, selected)
                }
        )
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        options.forEach { option ->
            DropdownMenuItem(
                text = {
                    Text(
                        when (option) {
                            -1 -> stringResource(R.string.reminder_none)
                            0 -> stringResource(R.string.reminder_at_time)
                            else -> stringResource(R.string.reminder_before, option)
                        }
                    )
                },
                onClick = { onSelect(option); expanded = false }
            )
        }
    }
}

@Composable
private fun NewCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, colorHex: String, iconKey: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(PALETTE.first()) }
    var iconKey by remember { mutableStateOf("study") }
    val iconKeys = listOf("study", "work", "health", "fitness", "personal", "reading", "business", "other")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_category)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.category_name)) },
                    singleLine = true
                )
                Text(stringResource(R.string.choose_icon), style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(iconKeys) { key ->
                        Surface(
                            shape = CircleShape,
                            color = if (iconKey == key) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            onClick = { iconKey = key }
                        ) {
                            Icon(
                                iconForCategory(key),
                                contentDescription = key,
                                modifier = Modifier.padding(10.dp).size(22.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Text(stringResource(R.string.choose_color), style = MaterialTheme.typography.bodySmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PALETTE) { c ->
                        ColorDotButton(colorHex = c, selected = color == c, onClick = { color = c })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onCreate(name.trim(), color, iconKey) }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
