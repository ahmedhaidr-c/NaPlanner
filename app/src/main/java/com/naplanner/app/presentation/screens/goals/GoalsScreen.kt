package com.naplanner.app.presentation.screens.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Goal
import com.naplanner.app.domain.model.GoalType
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.EmptyState
import kotlinx.coroutines.launch

@Composable
fun GoalsScreen(container: AppContainer) {
    val goals by container.metaRepository.observeGoals().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(GoalType.LONG_TERM) }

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
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (goals.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Flag,
                        title = stringResource(R.string.goals_empty),
                        subtitle = stringResource(R.string.goals_empty_sub)
                    )
                }
            } else {
                items(goals, key = { it.id }) { goal ->
                    GoalCard(goal)
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.add_goal)) },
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
                        onValueChange = { target = it.filter { c -> c.isDigit() } },
                        label = { Text(stringResource(R.string.goal_target)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text(stringResource(R.string.goal_unit_hint)) },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val targetVal = target.toDoubleOrNull() ?: 1.0
                    if (title.isNotBlank()) {
                        scope.launch {
                            container.metaRepository.saveGoal(
                                Goal(
                                    title = title.trim(),
                                    type = type,
                                    targetValue = targetVal,
                                    unit = unit.trim(),
                                    createdAtEpochDay = DateUtils.todayEpochDay()
                                )
                            )
                        }
                        showAdd = false
                        title = ""; target = ""; unit = ""
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun GoalCard(goal: Goal) {
    val progress = if (goal.targetValue <= 0.0) 0f else (goal.manualDelta / goal.targetValue).toFloat().coerceIn(0f, 1f)
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row {
                Text(goal.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(goalTypeLabel(goal.type), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text(
                stringResource(
                    R.string.goal_progress_fmt,
                    trimDouble(goal.manualDelta), trimDouble(goal.targetValue)
                ) + if (goal.unit.isNotBlank()) " " + goal.unit else "",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun trimDouble(d: Double): String =
    if (d == d.toLong().toDouble()) d.toLong().toString() else String.format(java.util.Locale.ROOT, "%.1f", d)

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
