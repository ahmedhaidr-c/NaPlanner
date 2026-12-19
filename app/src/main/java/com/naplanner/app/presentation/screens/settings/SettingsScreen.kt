@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.screens.settings

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.naplanner.app.R
import com.naplanner.app.data.backup.BackupManager
import com.naplanner.app.data.notification.AlarmScheduler
import com.naplanner.app.data.settings.SettingsDataStore
import com.naplanner.app.di.AppContainer
import com.naplanner.app.domain.model.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class SettingsViewModel(
    private val context: Context,
    private val settings: SettingsDataStore,
    private val backup: BackupManager,
    private val alarmScheduler: AlarmScheduler
) : ViewModel() {

    val ui = settings.flow

    fun setTheme(mode: String) = launchIO { settings.setThemeMode(mode) }
    fun setLanguage(lang: String) = launchIO { settings.setLanguage(lang) }
    fun setUserName(name: String) = launchIO { settings.setUserName(name) }
    fun setReminders(enabled: Boolean) = launchIO {
        settings.setRemindersEnabled(enabled)
        if (!enabled) {
            // Turning reminders off must also kill alarms armed earlier.
            alarmScheduler.cancelTaskAlarms()
        } else {
            alarmScheduler.rescheduleAll()
        }
    }
    fun setDailyReport(enabled: Boolean) = launchIO {
        settings.setDailyReportEnabled(enabled)
        alarmScheduler.rescheduleAll()
    }

    fun setAchievementsNotif(enabled: Boolean) = launchIO { settings.setAchievementsNotifications(enabled) }

    fun setWeekStart(key: String) = launchIO { settings.setWeekStart(key) }

    fun setReportTime(minutes: Int) = launchIO {
        settings.setDailyReportMinutes(minutes)
        alarmScheduler.scheduleDailyReport(minutes)
    }

    fun exportTo(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { backup.exportTo(uri) }
            onDone(ok)
        }
    }

    fun importFrom(uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { backup.restoreReplace(uri) }
            onDone(ok)
        }
    }

    fun copyAvatar(source: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val dir = avatarDir()
                    dir.mkdirs()
                    val file = File(dir, "avatar.jpg")
                    // Downsample while copying: a 12MP photo would otherwise
                    // be stored and decoded full-size for a 56dp circle.
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    val sample = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 512)
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    context.contentResolver.openInputStream(source)?.use { input ->
                        val bmp = BitmapFactory.decodeStream(input, null, opts)
                        file.outputStream().use { output ->
                            bmp?.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, output)
                        }
                    } != null
                } catch (e: Exception) {
                    false
                }
            }
            if (ok) launchIO { settings.setAvatar(File(avatarDir(), "avatar.jpg").absolutePath) }
            onDone(ok)
        }
    }

    private fun avatarDir(): File = File(context.filesDir, "avatar")

    private fun launchIO(block: suspend () -> Unit) {
        viewModelScope.launch { withContext(Dispatchers.IO) { block() } }
    }
}

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    container.appContext,
                    container.settings,
                    container.backupManager,
                    container.alarmScheduler
                )
            }
        }
    )
    val settings by vm.ui.collectAsStateWithLifecycle(initialValue = AppSettings())
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(settings.userName) { mutableStateOf(settings.userName) }
    var showImportConfirm by remember { mutableStateOf<Uri?>(null) }
    // Re-request POST_NOTIFICATIONS when the user turns a notification
    // feature ON — the first-run prompt may have been denied back then.
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { vm.exportTo(it) { ok ->
            Toast.makeText(context, if (ok) R.string.export_done else R.string.export_failed, Toast.LENGTH_SHORT).show()
        } }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) showImportConfirm = uri }
    val avatarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { vm.copyAvatar(it) { } }
    }

    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Exception) {
            "1.0.0"
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) }) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, end = com.naplanner.app.presentation.theme.NaDimens.ScreenPadding, top = 4.dp, bottom = com.naplanner.app.presentation.theme.NaDimens.SpacingXXXL),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ---------- Profile ----------
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.profile_section), style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Off-main + downsampled decode: full-size camera
                            // photos froze the composition (and risked OOM)
                            // for a 56dp circle.
                            val avatarBitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(
                                initialValue = null,
                                key1 = settings.avatarPath
                            ) {
                                value = withContext(Dispatchers.IO) {
                                    settings.avatarPath.takeIf { it.isNotBlank() && File(it).exists() }?.let { p ->
                                        try {
                                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                            BitmapFactory.decodeFile(p, bounds)
                                            val sample = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / 256)
                                            BitmapFactory.decodeFile(p, BitmapFactory.Options().apply { inSampleSize = sample })
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }
                                }
                            }
                            val bmp = avatarBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(56.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                )
                            } else {
                                Box(
                                    Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        settings.userName.take(1).ifBlank { "?" }.uppercase(),
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            OutlinedButton(onClick = {
                                avatarLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }) {
                                Text(stringResource(R.string.change_photo))
                            }
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            // Commit on focus-lost only: writing DataStore on
                            // every keystroke re-emitted a stale userName that
                            // reverted characters while typing.
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { st ->
                                    if (!st.isFocused && name != settings.userName) {
                                        vm.setUserName(name.trim())
                                    }
                                },
                            label = { Text(stringResource(R.string.your_name)) },
                            placeholder = { Text(stringResource(R.string.name_hint)) },
                            singleLine = true
                        )
                    }
                }
            }

            // ---------- Appearance ----------
            item {
                SettingSection(stringResource(R.string.appearance_section)) {
                    Text(stringResource(R.string.theme_label), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("system" to R.string.theme_system, "light" to R.string.theme_light, "dark" to R.string.theme_dark)
                            .forEach { (mode, label) ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { vm.setTheme(mode) },
                                    label = { Text(stringResource(label)) }
                                )
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.language_label), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("system" to R.string.lang_system, "en" to R.string.lang_en, "ar" to R.string.lang_ar)
                            .forEach { (lang, label) ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = {
                                        vm.setLanguage(lang)
                                        AppCompatDelegate.setApplicationLocales(
                                            if (lang == "system") LocaleListCompat.getEmptyLocaleList()
                                            else LocaleListCompat.forLanguageTags(lang)
                                        )
                                    },
                                    label = { Text(stringResource(label)) }
                                )
                            }
                    }
                }
            }

            // ---------- Notifications ----------
            item {
                SettingSection(stringResource(R.string.notifications_section)) {
                    SwitchRow(
                        title = stringResource(R.string.reminders_setting),
                        checked = settings.remindersEnabled,
                        onChange = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context, android.Manifest.permission.POST_NOTIFICATIONS
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            vm.setReminders(enabled)
                        }
                    )
                    SwitchRow(
                        title = stringResource(R.string.daily_report_setting),
                        checked = settings.dailyReportEnabled,
                        onChange = { enabled ->
                            if (enabled && android.os.Build.VERSION.SDK_INT >= 33 &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context, android.Manifest.permission.POST_NOTIFICATIONS
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            vm.setDailyReport(enabled)
                        }
                    )
                    SwitchRow(
                        title = stringResource(R.string.achievements_setting),
                        checked = settings.achievementsNotifications,
                        onChange = { vm.setAchievementsNotif(it) }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.report_time_label), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1260 to "21:00", 1200 to "20:00", 1140 to "19:00", 1320 to "22:00").forEach { (mins, label) ->
                            FilterChip(
                                selected = settings.dailyReportMinutes == mins,
                                onClick = { vm.setReportTime(mins) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // ---------- Week / calendar ----------
            item {
                SettingSection(stringResource(R.string.calendar_label)) {
                    Text(stringResource(R.string.week_start_label), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("sat" to R.string.week_start_sat, "sun" to R.string.week_start_sun, "mon" to R.string.week_start_mon)
                            .forEach { (key, label) ->
                                FilterChip(
                                    selected = settings.weekStart == key,
                                    onClick = { vm.setWeekStart(key) },
                                    label = { Text(stringResource(label)) }
                                )
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.calendar_gregorian),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------- Data ----------
            item {
                SettingSection(stringResource(R.string.data_section)) {
                    Button(
                        onClick = { exportLauncher.launch("naplanner-backup.json") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.backup_label)) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { exportLauncher.launch("naplanner-export.json") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.export_label)) }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json")) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.import_label)) }
                }
            }

            // ---------- About ----------
            item {
                SettingSection(stringResource(R.string.about_section)) {
                    Text(
                        stringResource(R.string.version_label) + ": " + versionName,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    showImportConfirm?.let { uri ->
        AlertDialog(
            onDismissRequest = { showImportConfirm = null },
            title = { Text(stringResource(R.string.import_label)) },
            text = { Text(stringResource(R.string.import_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    val target = uri
                    showImportConfirm = null
                    vm.importFrom(target) { ok ->
                        Toast.makeText(
                            context,
                            if (ok) R.string.import_done else R.string.import_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showImportConfirm = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun SettingSection(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
