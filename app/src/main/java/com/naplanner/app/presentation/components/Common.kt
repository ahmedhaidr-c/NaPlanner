@file:OptIn(ExperimentalMaterial3Api::class)

package com.naplanner.app.presentation.components

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.naplanner.app.R
import com.naplanner.app.domain.model.Category
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.presentation.theme.NaDimens

val PALETTE = listOf(
    "#2563EB", "#7C3AED", "#DB2777", "#DC2626", "#EA580C",
    "#D97706", "#16A34A", "#0D9488", "#0891B2", "#475569"
)

fun hexColor(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (e: IllegalArgumentException) {
    Color(0xFF2563EB)
}

fun iconForCategory(key: String): ImageVector = when (key) {
    "study" -> Icons.Rounded.School
    "work" -> Icons.Rounded.Work
    "health" -> Icons.Rounded.Favorite
    "fitness" -> Icons.Rounded.FitnessCenter
    "personal" -> Icons.Rounded.Person
    "reading" -> Icons.Rounded.MenuBook
    "business" -> Icons.Rounded.BusinessCenter
    else -> Icons.Rounded.Folder
}

fun priorityColor(priority: Priority): Color = when (priority) {
    Priority.LOW -> Color(0xFF64748B)
    Priority.MEDIUM -> Color(0xFF0D9488)
    Priority.HIGH -> Color(0xFFEA580C)
    Priority.URGENT -> Color(0xFFDC2626)
}

fun minutesLabel(minutes: Int): String = DateUtils.formatTime(minutes)

fun epochDayToUtcMillis(epochDay: Long): Long =
    LocalDate.ofEpochDay(epochDay).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun utcMillisToEpochDay(millis: Long): Long =
    Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

@Composable
fun defaultCategoryName(iconKey: String): String = stringResource(
    when (iconKey) {
        "study" -> R.string.cat_study
        "work" -> R.string.cat_work
        "health" -> R.string.cat_health
        "fitness" -> R.string.cat_fitness
        "personal" -> R.string.cat_personal
        "reading" -> R.string.cat_reading
        "business" -> R.string.cat_business
        else -> R.string.cat_other
    }
)

/** Custom categories keep their stored name; defaults are localized by iconKey. */
@Composable
fun categoryDisplayName(category: Category): String =
    if (category.isCustom) category.name else defaultCategoryName(category.iconKey)

/**
 * Animated task checkbox — the single most-tapped control in the app.
 *
 * Motion design (deliberately cheap — two floats, one color, no allocations
 * per frame):
 *  - The border & tint cross-fade between outline / primary.
 *  - The check glyph springs in/out (scale 0 -> 1 with a bouncy spring).
 * Used by Dashboard rows and Tasks rows so completing a task feels identical
 * everywhere.
 */
@Composable
fun AnimatedCheckbox(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = NaDimens.CheckboxSize,
    checkedColor: Color = MaterialTheme.colorScheme.primary,
    uncheckedColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentDescription: String? = null
) {
    // Reduce Motion: cross-fades collapse to instant state changes.
    val reduced = com.naplanner.app.presentation.theme.rememberReducedMotion()
    val borderColor by animateColorAsState(
        targetValue = if (checked) checkedColor else uncheckedColor,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(180),
        label = "checkboxBorder"
    )
    val fillColor by animateColorAsState(
        targetValue = if (checked) checkedColor.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(180),
        label = "checkboxFill"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduced) androidx.compose.animation.core.snap()
        else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "checkScale"
    )
    Box(
        modifier = modifier
            .size(size)
            .background(fillColor, CircleShape)
            .border(NaDimens.StrokeThick, borderColor, CircleShape)
            .clickable { onToggle() },
        contentAlignment = Alignment.Center
    ) {
        // Keep the icon composed (cheap) and only animate its scale so the
        // layout never re-measures during the pop.
        if (checkScale > 0.01f) {
            androidx.compose.material3.Icon(
                Icons.Rounded.Check,
                contentDescription = contentDescription,
                tint = checkedColor,
                modifier = Modifier
                    .size(size * 0.62f)
                    .scale(checkScale)
            )
        }
    }
}

@Composable
fun StatCard(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(NaDimens.RadiusMD),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(vertical = 8.dp)
    )
}

/**
 * Polished empty state: a soft tinted circle cradles the icon so the screen
 * never reads as "broken", plus a short message and an optional action.
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(88.dp)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            androidx.compose.material3.Button(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
fun PriorityDot(priority: Priority, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(10.dp).background(priorityColor(priority), CircleShape))
}

@Composable
fun CategoryDot(colorHex: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(10.dp).background(hexColor(colorHex), CircleShape))
}

@Composable
fun DatePickerField(label: String, epochDay: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }, modifier = modifier) {
        val text = LocalDate.ofEpochDay(epochDay)
            .format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.getDefault()))
        Text(if (label.isEmpty()) text else "$label — $text")
    }
    if (show) {
        val state = rememberDatePickerState(initialSelectedDateMillis = epochDayToUtcMillis(epochDay))
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(utcMillisToEpochDay(it)) }
                    show = false
                }) { Text(stringResource(R.string.ok)) }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun TimePickerField(label: String, minutes: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var show by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { show = true }, modifier = modifier) {
        Text(
            if (minutes != null) "$label — ${minutesLabel(minutes)}"
            else "$label — ${stringResource(R.string.all_day)}"
        )
    }
    if (show) {
        val init = minutes ?: 540
        val state = rememberTimePickerState(initialHour = init / 60, initialMinute = init % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text(label) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = { onChange(state.hour * 60 + state.minute); show = false }) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { onChange(null); show = false }) {
                    Text(stringResource(R.string.clear_time))
                }
            }
        )
    }
}

@Composable
fun DayOfWeekChips(selected: Set<Int>, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    val locale = Locale.getDefault()
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState())
    ) {
        // (1..7) always started on Monday; start at the user's chosen week
        // start so the chips match the rest of the app's calendar.
        val firstDow = com.naplanner.app.domain.util.DateUtils.weekStartDow("sat")
        (0..6).forEach { offset ->
            val dow = firstDow.plus(offset.toLong())
            val name = dow.getDisplayName(
                java.time.format.TextStyle.NARROW, locale
            )
            FilterChip(
                selected = dow.value in selected,
                onClick = { onToggle(dow.value) },
                label = { Text(name) },
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}

@Composable
fun ColorDotButton(colorHex: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(hexColor(colorHex))
            .border(
                width = if (selected) 3.dp else 0.dp,
                color = MaterialTheme.colorScheme.onSurface,
                shape = CircleShape
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
