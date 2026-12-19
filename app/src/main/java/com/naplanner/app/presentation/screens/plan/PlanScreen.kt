package com.naplanner.app.presentation.screens.plan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.naplanner.app.R
import com.naplanner.app.di.AppContainer
import com.naplanner.app.presentation.components.NaFab
import com.naplanner.app.presentation.components.SegmentedControl
import com.naplanner.app.presentation.screens.calendar.CalendarScreen
import com.naplanner.app.presentation.screens.tasks.TasksScreen
import com.naplanner.app.presentation.theme.NaDimens

/**
 * Plan — the planning hub: an interactive calendar and the full task list
 * side by side under one segmented control, with quick task creation always
 * one tap away. Hosts the existing Calendar/Tasks screens (all logic,
 * ViewModels and filters intact) so nothing about the data pipeline changes.
 */
@Composable
fun PlanScreen(
    container: AppContainer,
    onOpenEditor: (Long) -> Unit
) {
    // 0 = Calendar view, 1 = Tasks list view
    var mode by rememberSaveable { mutableStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Header: title + view switcher
            Column(Modifier.padding(horizontal = NaDimens.ScreenPadding, vertical = NaDimens.SpacingSM)) {
                Text(
                    stringResource(R.string.nav_plan),
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            SegmentedControl(
                options = listOf(
                    stringResource(R.string.plan_mode_calendar),
                    stringResource(R.string.plan_mode_list)
                ),
                selectedIndex = mode,
                onSelect = { mode = it },
                modifier = Modifier.padding(horizontal = NaDimens.ScreenPadding)
            )

            // Embedded content keeps each view's own filters and interactions
            Box(Modifier.weight(1f)) {
                when (mode) {
                    0 -> CalendarScreen(container = container, onOpenEditor = onOpenEditor, embedded = true)
                    else -> TasksScreen(container = container, onOpenEditor = onOpenEditor, embedded = true)
                }
            }
        }

        // Quick task creation — available on both views
        NaFab(
            label = stringResource(R.string.add_task),
            onClick = { onOpenEditor(-1L) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = NaDimens.ScreenPadding, bottom = NaDimens.SpacingXL)
        )
    }
}
