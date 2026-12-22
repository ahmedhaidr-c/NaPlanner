@file:OptIn(ExperimentalMaterial3Api::class)
package com.naplanner.app.presentation.screens.templates

import androidx.compose.material3.ExperimentalMaterial3Api
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.naplanner.app.R
import com.naplanner.app.data.repository.TemplateRepository
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.Template
import com.naplanner.app.domain.model.TemplateTask
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.components.EmptyState
import com.naplanner.app.presentation.components.DatePickerField
import com.naplanner.app.presentation.components.iconForCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ============================================================
// ViewModel
// ============================================================

class TemplatesViewModel(
    private val repo: TemplateRepository,
    private val appContext: android.content.Context
) : ViewModel() {

    @Immutable  // stable UI model — skippable recomposition
    data class UiState(
        val templates: List<Template> = emptyList(),
        val search: String = "",
        val tab: Int = 0   // 0 mine, 1 recommended, 2 recent, 3 favorites
    )

    private val search = MutableStateFlow("")
    private val tab = MutableStateFlow(0)

    val uiState = combine(repo.observeTemplates(), search, tab) { templates, s, t ->
        val filtered = if (s.isBlank()) templates else templates.filter {
            displayName(it).contains(s, ignoreCase = true)
        }
        val visible = when (t) {
            1 -> filtered.filter { it.isPrebuilt }
            2 -> filtered.filter { it.lastUsedAt > 0 }.sortedByDescending { it.lastUsedAt }
            3 -> filtered.filter { it.isFavorite }
            else -> filtered.filter { !it.isPrebuilt }
        }
        UiState(templates = visible, search = s, tab = t)
        // Template sorting/filtering stays off the main thread.
        .flowOn(Dispatchers.Default)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    /** Resolves prebuilt resource keys through the APP context, so search
     * matches what the user actually reads (Arabic included). */
    private fun displayName(t: Template): String {
        val n = templateKeyRes(t.name)?.let { appContext.getString(it) } ?: t.name
        val d = templateKeyRes(t.description)?.let { appContext.getString(it) } ?: t.description
        return "$n $d"
    }

    fun setSearch(v: String) { search.value = v }
    fun setTab(v: Int) { tab.value = v }

    fun toggleFavorite(id: Long, current: Boolean) {
        viewModelScope.launch { repo.setFavorite(id, !current) }
    }

    fun duplicate(id: Long, displayBase: String) {
        viewModelScope.launch { repo.duplicateTemplate(id, displayBase) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repo.deleteTemplate(id) }
    }

    /** Applies the template; returns created task count via callback.
     * Note: startMinutes is Int? — null means "no time set". */
    fun applyTemplate(templateId: Long, dateEpochDay: Long, overrides: Map<Int, Pair<String, Int?>>, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val n = repo.applyTemplate(templateId, dateEpochDay, overrides)
            onDone(n)
        }
    }

    fun saveTemplate(template: Template, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                repo.saveTemplate(template)
                onDone(true)
            } catch (e: Exception) {
                onDone(false)
            }
        }
    }

    fun exportTemplate(id: Long, uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(repo.exportTemplate(id, uri)) }
    }

    fun importTemplate(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(repo.importTemplate(uri)) }
    }

    suspend fun tasksOf(id: Long): List<TemplateTask> = repo.tasksOfTemplate(id)
}

// ============================================================
// Screen
// ============================================================

@Composable
fun TemplatesScreen(container: AppContainer, onBack: () -> Unit) {
    val vm: TemplatesViewModel = viewModel(
        factory = viewModelFactory {
            initializer { TemplatesViewModel(container.templateRepository, container.appContext) }
        }
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showEditor by remember { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<Template?>(null) }
    var applyTarget by remember { mutableStateOf<Template?>(null) }
    var confirmDelete by remember { mutableStateOf<Template?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.importTemplate(it) { ok ->
            Toast.makeText(
                context,
                if (ok) R.string.template_imported else R.string.template_import_failed,
                Toast.LENGTH_SHORT
            ).show()
        } }
    }
    var exportTarget by remember { mutableStateOf<Template?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { u ->
            exportTarget?.let { t ->
                vm.exportTemplate(t.id, u) { ok ->
                    if (ok) Toast.makeText(context, R.string.template_exported, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.templates_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    IconButton(onClick = { showEditor = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.template_new))
                    }
                    IconButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) {
                        Icon(Icons.Rounded.LibraryAdd, contentDescription = stringResource(R.string.template_import))
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Search + tabs
            OutlinedTextField(
                value = state.search,
                onValueChange = { vm.setSearch(it) },
                placeholder = { Text(stringResource(R.string.templates_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(listOf(
                    R.string.templates_mine,
                    R.string.templates_recommended,
                    R.string.templates_recent,
                    R.string.templates_favorites
                )) { i, label ->
                    FilterChip(
                        selected = state.tab == i,
                        onClick = { vm.setTab(i) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (state.templates.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.LibraryAdd,
                    title = stringResource(R.string.templates_empty),
                    subtitle = stringResource(R.string.templates_empty_sub)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.templates, key = { it.id }) { t ->
                        val shownName = templateDisplayName(t)
                        TemplateCard(
                            template = t,
                            onApply = { applyTarget = t },
                            onEdit = { editingTemplate = t; showEditor = true },
                            onDuplicate = { vm.duplicate(t.id, shownName) },
                            onDelete = { confirmDelete = t },
                            onFavorite = { vm.toggleFavorite(t.id, t.isFavorite) },
                            onExport = { exportTarget = t; exportLauncher.launch(shownName + ".json") }
                        )
                    }
                }
            }
        }
    }

    // ---------- Apply dialog ----------
    applyTarget?.let { template ->
        ApplyTemplateDialog(
            vm = vm,
            template = template,
            onDismiss = { applyTarget = null },
            onApplied = { count ->
                applyTarget = null
                Toast.makeText(
                    context,
                    context.getString(R.string.template_applied_fmt, count),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // ---------- Editor dialog ----------
    if (showEditor) {
        TemplateEditorDialog(
            vm = vm,
            existing = editingTemplate,
            onDismiss = {
                showEditor = false
                editingTemplate = null
            }
        )
    }

    // ---------- Delete confirm ----------
    confirmDelete?.let { t ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.template_delete_confirm)) },
            text = { Text(templateDisplayName(t)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(t.id)
                    confirmDelete = null
                    Toast.makeText(context, R.string.template_deleted, Toast.LENGTH_SHORT).show()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

// ============================================================
// Template card
// ============================================================

@Composable
private fun TemplateCard(
    template: Template,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onFavorite: () -> Unit,
    onExport: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth().animateContentSize()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).background(
                        com.naplanner.app.presentation.components.hexColor(template.colorHex).copy(alpha = 0.2f),
                        CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        iconForCategory(template.iconKey),
                        contentDescription = null,
                        tint = com.naplanner.app.presentation.components.hexColor(template.colorHex)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(templateDisplayName(template), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        templateDescription(template) +
                            (if (template.tasks.isNotEmpty()) " · " + stringResource(R.string.template_task_count_fmt, template.tasks.size) else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onFavorite) {
                    Icon(
                        if (template.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(R.string.templates_favorites),
                        tint = if (template.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.template_edit)) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = { menuOpen = false; onEdit() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.template_duplicate)) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            onClick = { menuOpen = false; onDuplicate() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.template_export)) },
                            leadingIcon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
                            onClick = { menuOpen = false; onExport() }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            onClick = { menuOpen = false; onDelete() }
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(onClick = onApply, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.LibraryAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.template_create))
            }
        }
    }
}

// ============================================================
// Apply dialog: pick date, adjust task times, confirm
// ============================================================

@Composable
private fun ApplyTemplateDialog(
    vm: TemplatesViewModel,
    template: Template,
    onDismiss: () -> Unit,
    onApplied: (Int) -> Unit
) {
    var tasks by remember { mutableStateOf<List<TemplateTask>>(emptyList()) }
    var dateEpochDay by remember { mutableStateOf(DateUtils.todayEpochDay()) }
    var loaded by remember { mutableStateOf(false) }
    // Composable lookup precomputed here: onClick lambdas cannot call
    // @Composable templateTaskName().
    val taskLabels: Map<Int, Pair<String, Int?>> =
        tasks.associate { t -> t.position to (templateTaskName(t) to t.startMinutes) }

    androidx.compose.runtime.LaunchedEffect(template.id) {
        tasks = vm.tasksOf(template.id)
        loaded = true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.template_apply_title) + " · " + templateDisplayName(template)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.template_edit_independent),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                DatePickerField(
                    label = stringResource(R.string.template_apply_start),
                    epochDay = dateEpochDay,
                    onChange = { dateEpochDay = it }
                )
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.template_apply_hint), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                tasks.take(8).forEachIndexed { idx, t ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        Checkbox(checked = true, onCheckedChange = null)
                        Column(Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(templateTaskName(t), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        }
                        if (t.startMinutes != null) {
                            Text(
                                DateUtils.formatTime(t.startMinutes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.applyTemplate(template.id, dateEpochDay, taskLabels) { count ->
                    onApplied(count)
                }
            }) {
                Text(stringResource(R.string.template_apply_confirm, tasks.size))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ============================================================
// Editor dialog (create / edit a template)
// ============================================================

@Composable
private fun TemplateEditorDialog(
    vm: TemplatesViewModel,
    existing: Template?,
    onDismiss: () -> Unit
) {
    // Precompute display names in composable context: remember's
    // calculation lambda is not composable.
    val initialName = existing?.name?.let { templateKeyToDisplay(it) } ?: ""
    val initialDescription = existing?.description?.let { templateKeyToDisplay(it) } ?: ""
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    // CRITICAL: observeTemplates() delivers templates with an EMPTY task
    // list, so the tasks MUST be loaded from the DB here — otherwise saving
    // the dialog would delete every task of the template.
    var tasks by remember { mutableStateOf<List<TemplateTask>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(existing?.id) {
        tasks = existing?.let { vm.tasksOf(it.id) } ?: listOf(TemplateTask(title = ""))
    }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) stringResource(R.string.template_new)
                else stringResource(R.string.template_edit)
            )
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.template_name_label)) },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.template_desc_label)) },
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.template_tasks_label), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                tasks.forEachIndexed { i, t ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                        OutlinedTextField(
                            value = templateTaskKeyToDisplay(t.title),
                            onValueChange = { v ->
                                tasks = tasks.toMutableList().also { list -> list[i] = t.copy(title = v) }
                            },
                            placeholder = { Text(stringResource(R.string.template_task_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            tasks = tasks.toMutableList().also { it.removeAt(i) }
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = null)
                        }
                    }
                }
                TextButton(onClick = {
                    tasks = tasks + TemplateTask(title = "")
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text(stringResource(R.string.template_add_task))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isBlank()) return@TextButton
                vm.saveTemplate(
                    Template(
                        id = existing?.id ?: 0L,
                        name = name,
                        description = description,
                        iconKey = existing?.iconKey ?: "personal",
                        categoryKey = existing?.categoryKey ?: "personal",
                        priority = existing?.priority ?: com.naplanner.app.domain.model.Priority.MEDIUM,
                        colorHex = existing?.colorHex ?: "#2563EB",
                        isRoutine = (tasks.size > 1),
                        isPrebuilt = existing?.isPrebuilt ?: false,
                        // Keep metadata the dialog does not edit — overwriting
                        // them dropped favorites and usage history on edit.
                        isFavorite = existing?.isFavorite ?: false,
                        lastUsedAt = existing?.lastUsedAt ?: 0L,
                        createdAt = existing?.createdAt ?: 0L,
                        tasks = tasks.filter { it.title.isNotBlank() }
                    )
                ) { ok ->
                    if (ok) onDismiss()
                }
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

// ============================================================
// Prebuilt-name resolution: template names/descriptions store resource
// keys ("tpl_study_daily"); user templates store plain text.
// ============================================================

private fun templateKeyRes(key: String): Int? = when (key) {
    "tpl_study_daily" -> R.string.tpl_study_daily
    "tpl_study_daily_d" -> R.string.tpl_study_daily_d
    "tpl_study_exam" -> R.string.tpl_study_exam
    "tpl_study_exam_d" -> R.string.tpl_study_exam_d
    "tpl_study_lecture" -> R.string.tpl_study_lecture
    "tpl_study_lecture_d" -> R.string.tpl_study_lecture_d
    "tpl_study_revision" -> R.string.tpl_study_revision
    "tpl_study_revision_d" -> R.string.tpl_study_revision_d
    "tpl_health_morning" -> R.string.tpl_health_morning
    "tpl_health_morning_d" -> R.string.tpl_health_morning_d
    "tpl_health_walking" -> R.string.tpl_health_walking
    "tpl_health_walking_d" -> R.string.tpl_health_walking_d
    "tpl_health_routine" -> R.string.tpl_health_routine
    "tpl_health_routine_d" -> R.string.tpl_health_routine_d
    "tpl_prod_morning" -> R.string.tpl_prod_morning
    "tpl_prod_morning_d" -> R.string.tpl_prod_morning_d
    "tpl_prod_evening" -> R.string.tpl_prod_evening
    "tpl_prod_evening_d" -> R.string.tpl_prod_evening_d
    "tpl_prod_weekly" -> R.string.tpl_prod_weekly
    "tpl_prod_weekly_d" -> R.string.tpl_prod_weekly_d
    "tpl_prod_review" -> R.string.tpl_prod_review
    "tpl_prod_review_d" -> R.string.tpl_prod_review_d
    "tpl_pd_reading" -> R.string.tpl_pd_reading
    "tpl_pd_reading_d" -> R.string.tpl_pd_reading_d
    "tpl_pd_skill" -> R.string.tpl_pd_skill
    "tpl_pd_skill_d" -> R.string.tpl_pd_skill_d
    "tpl_pd_language" -> R.string.tpl_pd_language
    "tpl_pd_language_d" -> R.string.tpl_pd_language_d
    "tpl_task_water" -> R.string.tpl_task_water
    "tpl_task_exercise" -> R.string.tpl_task_exercise
    "tpl_task_reading" -> R.string.tpl_task_reading
    "tpl_task_study" -> R.string.tpl_task_study
    "tpl_task_wake" -> R.string.tpl_task_wake
    "tpl_task_plan" -> R.string.tpl_task_plan
    "tpl_task_voc" -> R.string.tpl_task_voc
    "tpl_task_listen" -> R.string.tpl_task_listen
    "tpl_task_speak" -> R.string.tpl_task_speak
    "tpl_task_stretch" -> R.string.tpl_task_stretch
    "tpl_task_early_sleep" -> R.string.tpl_task_early_sleep
    "tpl_task_plan_tomorrow" -> R.string.tpl_task_plan_tomorrow
    "tpl_task_review_day" -> R.string.tpl_task_review_day
    "tpl_task_notes" -> R.string.tpl_task_notes
    "tpl_task_summary" -> R.string.tpl_task_summary
    "tpl_task_exercises" -> R.string.tpl_task_exercises
    "tpl_task_weak_points" -> R.string.tpl_task_weak_points
    "tpl_task_mock_exam" -> R.string.tpl_task_mock_exam
    "tpl_task_practice" -> R.string.tpl_task_practice
    "tpl_task_theory" -> R.string.tpl_task_theory
    else -> null
}

@Composable
private fun templateKeyToDisplay(key: String): String =
    templateKeyRes(key)?.let { stringResource(it) } ?: key

@Composable
private fun templateTaskKeyToDisplay(key: String): String =
    templateKeyRes(key)?.let { stringResource(it) } ?: key

@Composable
fun templateDisplayName(t: Template): String = templateKeyToDisplay(t.name)

@Composable
fun templateTaskName(t: TemplateTask): String = templateTaskKeyToDisplay(t.title)

@Composable
private fun templateDescription(t: Template): String =
    templateKeyToDisplay(t.description)
