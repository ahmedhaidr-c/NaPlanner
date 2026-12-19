@file:OptIn(ExperimentalMaterial3Api::class)
package com.naplanner.app.presentation.screens.export

import androidx.compose.material3.ExperimentalMaterial3Api
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.naplanner.app.R
import com.naplanner.app.data.backup.BackupManager
import com.naplanner.app.data.export.CsvExporter
import com.naplanner.app.data.local.entity.toDomain
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.ExportRecord
import com.naplanner.app.domain.util.DateUtils
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

// ============================================================
// ViewModel
// ============================================================

class ExportViewModel(
    private val container: AppContainer
) : ViewModel() {

    val history = container.database.reportDao().observeExports()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch { container.database.reportDao().deleteExport(id) }
    }

    /** Runs a CSV export for the chosen scope, then reports the row count. */
    fun exportCsv(uri: Uri, scope: String, from: Long?, to: Long?, onDone: (Boolean, Int) -> Unit) {
        viewModelScope.launch {
            try {
                val csv: CsvExporter = container.csvExporter
                val result = when (scope) {
                    "tasks" -> csv.exportTasks(uri, from, to)
                    "history" -> csv.exportOccurrences(uri, from, to)
                    "goals" -> csv.exportGoals(uri, from, to)
                    "focus" -> csv.exportFocus(uri, from, to)
                    "reports" -> csv.exportHistory(uri, from, to)
                    "reviews" -> csv.exportReviews(uri, from, to)
                    else -> csv.exportTasks(uri, from, to)
                }
                onDone(true, result.rows)
            } catch (e: Exception) {
                onDone(false, 0)
            }
        }
    }

    fun exportJsonBackup(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(container.backupManager.exportTo(uri)) }
    }

    fun validateBackup(uri: Uri, onDone: (BackupManager.Validation) -> Unit) {
        viewModelScope.launch { onDone(container.backupManager.validate(uri)) }
    }

    fun restoreBackup(uri: Uri, merge: Boolean, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = if (merge) container.backupManager.restoreMerge(uri)
            else container.backupManager.restoreReplace(uri)
            onDone(ok)
        }
    }
}

// ============================================================
// Screen
// ============================================================

@Composable
fun ExportScreen(container: AppContainer, onBack: () -> Unit) {
    val vm: ExportViewModel = viewModel(
        factory = viewModelFactory {
            initializer { ExportViewModel(container) }
        }
    )
    val context = LocalContext.current
    val history by vm.history.collectAsStateWithLifecycle()

    var csvScope by rememberSaveable { mutableStateOf("tasks") }
    var rangeEnabled by rememberSaveable { mutableStateOf(false) }
    var rangeFrom by rememberSaveable { mutableStateOf(DateUtils.todayEpochDay() - 30) }
    var rangeTo by rememberSaveable { mutableStateOf(DateUtils.todayEpochDay()) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var pendingSummary by remember { mutableStateOf<BackupManager.BackupSummary?>(null) }
    var mergeMode by remember { mutableStateOf(false) }

    // ---------- Launchers ----------
    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        uri?.let {
            val (from, to) = if (rangeEnabled) rangeFrom to rangeTo else null to null
            vm.exportCsv(it, csvScope, from, to) { ok, rows ->
                Toast.makeText(
                    context,
                    if (ok) context.getString(R.string.export_done) + " · " +
                        context.getString(R.string.export_items_fmt, rows)
                    else context.getString(R.string.export_failed),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    val jsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let {
            vm.exportJsonBackup(it) { ok ->
                Toast.makeText(context, if (ok) R.string.export_done else R.string.export_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { pendingRestore = it } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---------- Export formats ----------
            item {
                SectionCard(stringResource(R.string.export_section_formats)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "tasks" to R.string.export_scope_tasks,
                            "history" to R.string.export_scope_history,
                            "goals" to R.string.export_scope_goals
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = csvScope == key,
                                onClick = { csvScope = key },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "reviews" to R.string.export_scope_reviews,
                            "focus" to R.string.export_scope_focus
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = csvScope == key,
                                onClick = { csvScope = key },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    // Date range toggle
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.export_scope_range), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = rangeEnabled, onCheckedChange = { rangeEnabled = it })
                    }
                    if (rangeEnabled) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.export_range_from) + " " +
                                LocalDate.ofEpochDay(rangeFrom) + " → " +
                                stringResource(R.string.export_range_to) + " " +
                                LocalDate.ofEpochDay(rangeTo),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = { rangeFrom = DateUtils.todayEpochDay() - 7 }) {
                                Text("7d")
                            }
                            OutlinedButton(onClick = { rangeFrom = DateUtils.todayEpochDay() - 30 }) {
                                Text("30d")
                            }
                            OutlinedButton(onClick = { rangeFrom = DateUtils.todayEpochDay() - 90 }) {
                                Text("90d")
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { csvLauncher.launch("naplanner_${csvScope}.csv") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.export_format_csv))
                    }
                    Text(
                        stringResource(R.string.export_csv_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { jsonLauncher.launch("naplanner-backup.json") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.backup_create))
                    }
                }
            }

            // ---------- Backup & restore ----------
            item {
                SectionCard(stringResource(R.string.backup_section)) {
                    val lastBackup = remember { container.backupManager.lastAutoBackupAt() }
                    OutlinedButton(
                        onClick = { restoreLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.backup_restore))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.backup_last) + ": " + if (lastBackup == 0L) stringResource(R.string.backup_last_never)
                        else DateUtils.formatMediumDate(
                            java.time.Instant.ofEpochMilli(lastBackup).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay(),
                            Locale.getDefault()
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.backup_auto_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------- Export history ----------
            item {
                SectionCard(stringResource(R.string.export_history_title)) {
                    if (history.isEmpty()) {
                        Text(
                            stringResource(R.string.export_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    history.take(10).forEach { h ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SaveAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${h.format} · ${h.fileName}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    DateUtils.formatMediumDate(
                                        java.time.Instant.ofEpochMilli(h.createdAt).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay(),
                                        Locale.getDefault()
                                    ) + " · " + stringResource(R.string.export_items_fmt, h.itemCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { vm.deleteHistoryEntry(h.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // ---------- Privacy ----------
            item {
                Text(
                    stringResource(R.string.privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // ---------- Restore confirmation dialog ----------
    pendingRestore?.let { uri ->
        LaunchedEffect(uri) {
            vm.validateBackup(uri) { result ->
                when (result) {
                    is BackupManager.Validation.Ok -> {
                        pendingSummary = result.summary
                    }
                    BackupManager.Validation.NewerSchema -> {
                        Toast.makeText(context, R.string.backup_schema_newer, Toast.LENGTH_SHORT).show()
                        pendingRestore = null
                    }
                    else -> {
                        Toast.makeText(context, R.string.backup_invalid_file, Toast.LENGTH_SHORT).show()
                        pendingRestore = null
                    }
                }
            }
        }
        pendingSummary?.let { summary ->
            AlertDialog(
                onDismissRequest = {
                    pendingRestore = null
                    pendingSummary = null
                },
                title = { Text(stringResource(R.string.backup_restore)) },
                text = {
                    Column {
                        Text(stringResource(R.string.backup_restore_summary))
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.backup_restore_tasks_fmt, summary.tasks, summary.occurrences))
                        Text(stringResource(R.string.backup_restore_others_fmt, summary.categories, summary.goals))
                        Text(stringResource(R.string.backup_restore_reviews_fmt, summary.reviews))
                        if (summary.focusSessions > 0) {
                            Text(stringResource(R.string.backup_restore_focus_fmt, summary.focusSessions))
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.backup_merge_option), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = mergeMode, onCheckedChange = { mergeMode = it })
                        }
                        if (!mergeMode) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.backup_restore_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val target = uri
                        vm.restoreBackup(target, mergeMode) { ok ->
                            Toast.makeText(
                                context,
                                if (ok) R.string.backup_restore_done else R.string.backup_restore_failed,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        pendingRestore = null
                        pendingSummary = null
                    }) { Text(stringResource(R.string.ok)) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        pendingRestore = null
                        pendingSummary = null
                    }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            content
        }
    }
}
