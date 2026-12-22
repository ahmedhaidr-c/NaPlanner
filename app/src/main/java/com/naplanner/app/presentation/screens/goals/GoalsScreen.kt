@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.goals

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.naplanner.app.domain.model.Goal
import com.naplanner.app.domain.model.GoalStatus
import com.naplanner.app.domain.model.GoalType
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.ConfirmDialog
import com.naplanner.app.presentation.components.DatePickerField
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.categoryDisplayName
import com.naplanner.app.presentation.components.hexColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import com.naplanner.app.presentation.theme.extended

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModel(
    private val metaRepo: MetaRepository,
    private val tasksRepo: TasksRepository,
    private val weekStartKey: suspend () -> String = { "sat" }
) : ViewModel() {

    @Immutable  // stable UI model — skippable recomposition
    data class GoalUi(val goal: Goal, val current: Double)

    val uiState = combine(
        metaRepo.observeGoals(),
        metaRepo.observeCategories(),
        tasksRepo.observeTotalCompleted()
    ) { goals, categories, _ -> goals to categories }
        .flatMapLatest { (goals, categories) ->
            flow {
                val today = DateUtils.todayEpochDay()
                val uis = goals.map { goal ->
                    val auto = if (goal.autoCount && goal.categoryId != null) {
                        // Count completions inside the CURRENT cycle of the goal
                        // (day/week/month), not since creation — since creation
                        // made weekly goals never reset.
                        val since = when (goal.type) {
                            GoalType.DAILY -> today
                            GoalType.WEEKLY -> DateUtils.weekRange(DateUtils.localDate(today), weekStartKey()).first.toEpochDay()
                            GoalType.MONTHLY -> DateUtils.localDate(today).withDayOfMonth(1).toEpochDay()
                            else -> goal.createdAtEpochDay
                        }.coerceAtLeast(goal.createdAtEpochDay)
                        tasksRepo.completedInCategorySince(goal.categoryId!!, since)
                    } else 0
                    GoalUi(goal, auto + goal.manualDelta)
                }
                emit(uis to categories)
            }
        }
        // Per-goal completion counting stays off the main thread.
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList<GoalUi>() to emptyList<Category>()
        )

    fun save(goal: Goal) {
        viewModelScope.launch { metaRepo.saveGoal(goal) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { metaRepo.deleteGoal(id) }
    }

    fun increment(id: Long) {
        // Atomic DB-side increment: read-then-write lost taps on fast
        // double clicks (two +1 reads raced to the same value).
        viewModelScope.launch { metaRepo.incrementGoalDelta(id, 1.0) }
    }

    fun markAchieved(id: Long) {
        viewModelScope.launch {
            val pair = uiState.value.first
            val ui = pair.firstOrNull { it.goal.id == id } ?: return@launch
            if (ui.current >= ui.goal.targetValue && ui.goal.status != GoalStatus.ACHIEVED) {
                save(ui.goal.copy(status = GoalStatus.ACHIEVED))
            }
        }
    }
}

@Composable
fun GoalsScreen(container: AppContainer) {
    val vm: GoalsViewModel = viewModel(
        factory = viewModelFactory {
            initializer { GoalsViewModel(container.metaRepository, container.tasksRepository) { container.settings.current().weekStart } }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val (goalUis, categories) = state
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showAdd by remember { mutableStateOf(false) }
    var editGoal by remember { mutableStateOf<Goal?>(null) }
    var deleteGoal by remember { mutableStateOf<Goal?>(null) }
    var celebrated by remember { mutableStateOf<Goal?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.goals_title)) }) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                text = { Text(stringResource(R.string.add_goal)) }
            )
        }
    ) { padding ->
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
            if (goalUis.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Flag,
                        title = stringResource(R.string.goals_empty),
                        subtitle = stringResource(R.string.goals_empty_sub)
                    )
                }
            } else {
                items(goalUis, key = { it.goal.id }) { ui ->
                    GoalCard(
                        ui = ui,
                        categories = categories,
                        onEdit = { editGoal = ui.goal },
                        onDelete = { deleteGoal = ui.goal },
                        onIncrement = {
                            vm.increment(ui.goal.id)
                            if (ui.current + 1 >= ui.goal.targetValue && ui.goal.status != GoalStatus.ACHIEVED) {
                                celebrated = ui.goal
                                vm.markAchieved(ui.goal.id)
                            }
                        },
                        onMarkAchieved = { vm.markAchieved(ui.goal.id) }
                    )
                }
            }
        }
    }

    // Add / edit dialog
    if (showAdd || editGoal != null) {
        GoalDialog(
            initial = editGoal,
            categories = categories,
            onDismiss = {
                showAdd = false
                editGoal = null
            },
            onSave = { goal ->
                vm.save(goal)
                showAdd = false
                editGoal = null
            }
        )
    }

    deleteGoal?.let { goal ->
        ConfirmDialog(
            title = stringResource(R.string.delete),
            message = stringResource(R.string.delete_goal_confirm),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                vm.delete(goal.id)
                deleteGoal = null
                Toast.makeText(context, R.string.goal_deleted, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { deleteGoal = null }
        )
    }

    celebrated?.let { goal ->
        AlertDialog(
            onDismissRequest = { celebrated = null },
            title = { Text(stringResource(R.string.goal_achieved)) },
            text = { Text(stringResource(R.string.congrats_goal, goal.title)) },
            confirmButton = {
                TextButton(onClick = { celebrated = null }) { Text(stringResource(R.string.ok)) }
            }
        )
    }
}

@Composable
private fun GoalCard(
    ui: GoalsViewModel.GoalUi,
    categories: List<Category>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onIncrement: () -> Unit,
    onMarkAchieved: () -> Unit
) {
    val goal = ui.goal
    val progress = if (goal.targetValue <= 0.0) 0f
    else (ui.current / goal.targetValue).toFloat().coerceIn(0f, 1f)
    val achieved = goal.status == GoalStatus.ACHIEVED || ui.current >= goal.targetValue
    val daysLeft = goal.deadlineEpochDay?.let { (it - DateUtils.todayEpochDay()).toInt() }

    Surface(
        shape = RoundedCornerShape(com.naplanner.app.presentation.theme.NaDimens.RadiusCard),
        color = if (achieved) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (achieved) androidx.compose.ui.graphics.Color.Transparent
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Column(Modifier.fillMaxWidth().padding(com.naplanner.app.presentation.theme.NaDimens.CardPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = if (achieved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
                Spacer(Modifier.padding(2.dp))
                Text(goal.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.edit)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                color = if (achieved) MaterialTheme.extended.success else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(
                        R.string.goal_progress_fmt,
                        trimDouble(ui.current),
                        trimDouble(goal.targetValue)
                    ) + if (goal.unit.isNotBlank()) " " + goal.unit else "",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(goalTypeLabel(goal.type), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            goal.categoryId?.let { catId ->
                categories.firstOrNull { it.id == catId }?.let { cat ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .size(10.dp)
                                .background(hexColor(cat.colorHex), CircleShape)
                        )
                        Spacer(Modifier.padding(2.dp))
                        Text(
                            categoryDisplayName(cat) + (if (goal.autoCount) " · " + stringResource(R.string.auto_track) else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (daysLeft != null) {
                    Text(
                        stringResource(R.string.days_left, daysLeft),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        goalStatusLabel(goal.status),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!goal.autoCount && !achieved) {
                    Button(onClick = onIncrement) {
                        Text(stringResource(R.string.increment))
                    }
                }
            }
        }
    }
}

private fun trimDouble(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString()
    else String.format(Locale.ROOT, "%.1f", d)

@Composable
private fun goalTypeLabel(t: GoalType): String = stringResource(
    when (t) {
        GoalType.DAILY -> R.string.type_daily
        GoalType.WEEKLY -> R.string.type_weekly
        GoalType.MONTHLY -> R.string.type_monthly
        GoalType.YEARLY -> R.string.type_yearly
        GoalType.LONG_TERM -> R.string.type_long_term
    }
)

@Composable
private fun goalStatusLabel(s: GoalStatus): String = stringResource(
    when (s) {
        GoalStatus.ACTIVE -> R.string.goal_active
        GoalStatus.ACHIEVED -> R.string.goal_achieved_status
        GoalStatus.PAUSED -> R.string.goal_paused
    }
)

@Composable
private fun GoalDialog(
    initial: Goal?,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (Goal) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var target by remember { mutableStateOf(initial?.targetValue?.let { trimDouble(it) } ?: "") }
    var unit by remember { mutableStateOf(initial?.unit ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: GoalType.LONG_TERM) }
    var deadline by remember { mutableStateOf(initial?.deadlineEpochDay ?: DateUtils.todayEpochDay() + 365) }
    var hasDeadline by remember { mutableStateOf(initial?.deadlineEpochDay != null) }
    var categoryId by remember { mutableStateOf<Long?>(initial?.categoryId) }
    var autoCount by remember { mutableStateOf(initial?.autoCount ?: (initial?.categoryId != null)) }
    var catMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.add_goal else R.string.edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.goal_title_label)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = target,
                    // Accept BOTH Latin and Arabic-Indic digits: ٥٠ == 50.
                    // Arabic digits pass Character.isDigit but fail
                    // toDoubleOrNull, which silently stored goal = 1.0.
                    onValueChange = { t ->
                        target = t.map { c ->
                            val n = Character.getNumericValue(c)
                            if (c.isDigit() && n in 0..9) ('0' + n).toChar() else c
                        }.filter { it.isDigit() }.joinToString("")
                    },
                    label = { Text(stringResource(R.string.goal_target)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text(stringResource(R.string.goal_unit_hint)) },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        GoalType.DAILY to R.string.type_daily,
                        GoalType.WEEKLY to R.string.type_weekly,
                        GoalType.MONTHLY to R.string.type_monthly,
                        GoalType.YEARLY to R.string.type_yearly,
                        GoalType.LONG_TERM to R.string.type_long_term
                    ).forEach { (t, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(stringResource(label)) }
                        )
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = hasDeadline, onCheckedChange = { hasDeadline = it })
                    Text(stringResource(R.string.goal_deadline))
                }
                if (hasDeadline) {
                    DatePickerField(
                        label = stringResource(R.string.goal_deadline),
                        epochDay = deadline,
                        onChange = { deadline = it }
                    )
                }
                // Category link
                OutlinedButton(onClick = { catMenu = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        categoryId?.let { id ->
                            categories.firstOrNull { it.id == id }?.let { stringResource(R.string.goal_category) + ": " + categoryDisplayName(it) }
                        } ?: stringResource(R.string.goal_category)
                    )
                }
                DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(categoryDisplayName(cat)) },
                            onClick = {
                                categoryId = cat.id
                                autoCount = true
                                catMenu = false
                            }
                        )
                    }
                }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = autoCount, onCheckedChange = { autoCount = it })
                    Text(stringResource(R.string.auto_track))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val targetVal = target.toDoubleOrNull() ?: 1.0
                    if (title.isNotBlank()) {
                        onSave(
                            Goal(
                                id = initial?.id ?: 0L,
                                title = title.trim(),
                                type = type,
                                categoryId = if (autoCount) categoryId else null,
                                autoCount = autoCount,
                                targetValue = targetVal,
                                manualDelta = initial?.manualDelta ?: 0.0,
                                unit = unit.trim(),
                                deadlineEpochDay = if (hasDeadline) deadline else null,
                                status = initial?.status ?: GoalStatus.ACTIVE,
                                createdAtEpochDay = initial?.createdAtEpochDay ?: DateUtils.todayEpochDay()
                            )
                        )
                    }
                }
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
