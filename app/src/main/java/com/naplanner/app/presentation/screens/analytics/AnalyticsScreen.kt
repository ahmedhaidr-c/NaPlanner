package com.naplanner.app.presentation.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.naplanner.app.domain.model.DayStats
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.ProductivityCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun AnalyticsScreen(container: AppContainer) {
    val today = DateUtils.todayEpochDay()
    val stats by produceState(emptyList<DayStats>(), today) {
        value = withContext(Dispatchers.IO) {
            val occs = container.tasksRepository.occurrencesBetween(today - 6, today)
            ProductivityCalculator.seriesByDay(occs, today - 6, today, today, DateUtils.nowMinutes())
        }
    }
    val locale = Locale.getDefault()
    val avg = if (stats.isEmpty()) 0f else stats.map { it.rate }.average().toFloat()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(stringResource(R.string.nav_analytics), style = MaterialTheme.typography.headlineSmall)
        }
        item {
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        stringResource(R.string.completion_rate),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        stringResource(R.string.percent_fmt, (avg * 100).toInt()),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        item { Text(stringResource(R.string.weekly_avg), style = MaterialTheme.typography.titleMedium) }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                stats.forEach { d ->
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .width(28.dp)
                                .height((20 + 80 * d.rate).dp)
                        ) { }
                        Text(
                            DateUtils.localDate(d.epochDay).dayOfWeek
                                .getDisplayName(java.time.format.TextStyle.NARROW, locale),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}
