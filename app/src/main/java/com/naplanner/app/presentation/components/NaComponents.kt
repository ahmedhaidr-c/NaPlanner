package com.naplanner.app.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.naplanner.app.domain.model.Priority
import com.naplanner.app.presentation.theme.NaDimens
import com.naplanner.app.presentation.theme.NaMotion
import com.naplanner.app.presentation.theme.extended

// ===========================================================================
// BUTTONS
// ===========================================================================

/** Primary CTA — filled, 14dp radius, 52dp height, optional loading spinner. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(52.dp).fillMaxWidth(),
        shape = RoundedCornerShape(NaDimens.RadiusButton)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            if (icon != null) {
                Icon(icon, contentDescription = null)
                Spacer(Modifier.width(NaDimens.SpacingSM))
            }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Secondary action — tonal surface, same geometry as [PrimaryButton]. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp).fillMaxWidth(),
        shape = RoundedCornerShape(NaDimens.RadiusButton)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(NaDimens.SpacingSM))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Compact variant for inline rows and dialogs. */
@Composable
fun SecondaryCompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(NaDimens.RadiusButton)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(NaDimens.SpacingSM))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** 48dp touch-target icon button with guaranteed accessible description. */
@Composable
fun NaIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    IconButton(onClick = onClick, modifier = modifier.size(NaDimens.TouchTarget)) {
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}

/** Extended FAB — the one "Add task" surface reused across Home and Plan. */
@Composable
fun NaFab(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Add
) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(NaDimens.RadiusButton),
        icon = { Icon(icon, contentDescription = null) },
        text = { Text(label, style = MaterialTheme.typography.labelLarge) }
    )
}

// ===========================================================================
// CHIPS
// ===========================================================================

/** Theme-aware priority accent (replaces raw-hex priorityColor in new UI). */
@Composable
fun priorityTint(priority: Priority): Color = when (priority) {
    Priority.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
    Priority.MEDIUM -> MaterialTheme.colorScheme.secondary
    Priority.HIGH -> MaterialTheme.extended.warning
    Priority.URGENT -> MaterialTheme.colorScheme.error
}

@Composable
private fun ChipLabel(label: String, tint: Color, selected: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = NaDimens.SpacingMD, vertical = 6.dp)
    ) {
        Box(Modifier.size(8.dp).background(tint, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/** Priority chip: tinted dot + label inside a soft container. */
@Composable
fun PriorityChip(
    label: String,
    priority: Priority,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val tint = priorityTint(priority)
    val bg = if (selected) tint.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val border = if (selected) tint else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    if (onClick != null) {
        Surface(
            modifier = modifier
                .clip(RoundedCornerShape(NaDimens.RadiusXS))
                .clickable { onClick() },
            color = bg,
            shape = RoundedCornerShape(NaDimens.RadiusXS)
        ) { ChipLabel(label, tint, selected) }
    } else {
        Surface(
            modifier = modifier,
            color = bg,
            shape = RoundedCornerShape(NaDimens.RadiusXS),
            border = BorderStroke(NaDimens.StrokeThin, border)
        ) { ChipLabel(label, tint, selected) }
    }
}

/** Category chip: colored dot + name; selected state for filtering. */
@Composable
fun CategoryChip(
    label: String,
    colorHex: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val catColor = hexColor(colorHex)
    val bg = if (selected) catColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    if (onClick != null) {
        Surface(
            modifier = modifier
                .clip(RoundedCornerShape(NaDimens.RadiusXS))
                .clickable { onClick() },
            color = bg,
            shape = RoundedCornerShape(NaDimens.RadiusXS)
        ) { ChipLabel(label, catColor, selected) }
    } else {
        Surface(
            modifier = modifier,
            color = bg,
            shape = RoundedCornerShape(NaDimens.RadiusXS)
        ) { ChipLabel(label, catColor, selected) }
    }
}

/** Small inline time chip (icon + text) used on task rows and lists. */
@Composable
fun TimeChip(label: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Rounded.Schedule) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(NaDimens.RadiusXS)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ===========================================================================
// CARDS & TILES
// ===========================================================================

@Composable
private fun StatContent(label: String, value: String, icon: ImageVector, tint: Color, gradient: Boolean) {
    val contentColor = if (gradient) Color.White else MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(NaDimens.CardPadding)) {
        Box(
            Modifier
                .size(34.dp)
                .background(
                    if (gradient) Color.White.copy(alpha = 0.22f) else tint.copy(alpha = 0.14f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (gradient) Color.White else tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(NaDimens.SpacingMD))
        if (value.isNotEmpty()) {
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (gradient) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * KPI statistic tile (reference-image style): icon + big value + label.
 * Set [gradient] for the vivid dashboard quick-action tiles; defaults to a
 * calm bordered surface so chart and list screens stay quiet.
 */
@Composable
fun StatisticCard(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    gradient: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val bg = if (gradient) {
        Brush.linearGradient(listOf(tint, tint.copy(alpha = 0.72f)))
    } else {
        Brush.linearGradient(
            listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surface)
        )
    }
    val shape = RoundedCornerShape(NaDimens.RadiusCard)
    val base = if (onClick != null) {
        modifier.clip(shape).clickable { onClick() }
    } else {
        modifier
    }
    Surface(
        modifier = base,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(
            NaDimens.StrokeThin,
            if (gradient) Color.Transparent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Box(Modifier.background(bg, shape)) {
            StatContent(label, value, icon, tint, gradient)
        }
    }
}

/** Animated linear progress card with title, value and colored track. */
@Composable
fun ProgressCard(
    title: String,
    valueLabel: String,
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NaDimens.RadiusCard),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(Modifier.padding(NaDimens.CardPadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(NaDimens.SpacingSM))
                }
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(valueLabel, style = MaterialTheme.typography.titleSmall, color = color)
            }
            Spacer(Modifier.height(NaDimens.SpacingMD))
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(NaDimens.RadiusFull)),
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

// ===========================================================================
// SECTION HEADER
// ===========================================================================

/** Section header with optional count badge and trailing action. */
@Composable
fun NaSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = NaDimens.SpacingSM),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (count != null) {
            Surface(
                shape = RoundedCornerShape(NaDimens.RadiusFull),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                )
            }
            Spacer(Modifier.width(NaDimens.SpacingSM))
        }
        if (actionLabel != null && onAction != null) {
            Text(
                actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(NaDimens.RadiusButton))
                    .clickable { onAction() }
                    .padding(horizontal = NaDimens.SpacingSM, vertical = NaDimens.SpacingXS)
            )
        }
    }
}

// ===========================================================================
// TASK ROW — the shared card used by Home, Plan and Calendar lists
// ===========================================================================

/**
 * Unified task row: animated checkbox, title, time chip, priority + category
 * accents, optional trailing slot. Completed tasks strike the title and mute
 * the card so lists read instantly; overdue tasks carry a red border.
 */
@Composable
fun TaskRowCard(
    title: String,
    completed: Boolean,
    onToggle: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    overline: String? = null,
    timeLabel: String? = null,
    priority: Priority? = null,
    priorityLabel: String? = null,
    categoryLabel: String? = null,
    categoryColorHex: String? = null,
    overdue: Boolean = false,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NaDimens.RadiusCard))
            .clickable { onClick() },
        shape = RoundedCornerShape(NaDimens.RadiusCard),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            NaDimens.StrokeThin,
            if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = NaDimens.SpacingMD, vertical = NaDimens.SpacingMD),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedCheckbox(checked = completed, onToggle = onToggle, contentDescription = title)
            Spacer(Modifier.width(NaDimens.SpacingMD))
            Column(Modifier.weight(1f)) {
                if (overline != null) {
                    Text(
                        overline,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (completed) TextDecoration.LineThrough else null,
                    color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                if (timeLabel != null || priorityLabel != null || categoryLabel != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(NaDimens.SpacingSM)
                    ) {
                        if (timeLabel != null) TimeChip(timeLabel)
                        if (priority != null && priorityLabel != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.semantics { contentDescription = priorityLabel }
                            ) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(priorityTint(priority), CircleShape)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    priorityLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (categoryLabel != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(
                                            categoryColorHex?.let { hexColor(it) }
                                                ?: MaterialTheme.colorScheme.primary,
                                            CircleShape
                                        )
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    categoryLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(NaDimens.SpacingXS))
                trailing()
            }
        }
    }
}

// ===========================================================================
// SELECTORS
// ===========================================================================

/** Search field — rounded, leading search icon, trailing clear button. */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(NaDimens.RadiusButton),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = NaDimens.SpacingMD),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(NaDimens.SpacingSM))
            Box(Modifier.weight(1f).padding(vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable { onValueChange("") }
                )
            }
        }
    }
}

/**
 * Animated segmented control (Day / Week / Month …). The selected segment's
 * container cross-fades into a soft pill — RTL-safe because no absolute
 * offsets are animated.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(NaDimens.RadiusButton),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        Row(Modifier.padding(4.dp)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    label = "segBg"
                )
                Surface(
                    shape = RoundedCornerShape(NaDimens.RadiusButton - 4.dp),
                    color = bg,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(NaDimens.RadiusButton - 4.dp))
                        .clickable { onSelect(index) }
                        .semantics { contentDescription = label }
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
            }
        }
    }
}

/** One day cell of the week strip: dow letter, date pill, event dots. */
data class NaWeekDay(
    val epochDay: Long,
    val dayLetter: String,
    val dayNumber: String,
    val isToday: Boolean,
    val hasEvents: Boolean
)

/**
 * Week date selector (reference-image pattern): a 7-day strip where the
 * selected day fills a pill and days with tasks carry a small dot. The
 * strip lays out start-to-end so RTL mirrors it automatically.
 */
@Composable
fun WeekDateSelector(
    days: List<NaWeekDay>,
    selectedDay: Long,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(NaDimens.SpacingXS)
    ) {
        days.forEach { day ->
            val selected = day.epochDay == selectedDay
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(NaDimens.RadiusCard))
                    .clickable { onSelect(day.epochDay) }
                    .padding(vertical = NaDimens.SpacingXS)
            ) {
                Text(
                    day.dayLetter,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(NaDimens.SpacingXS))
                val pill = if (selected) MaterialTheme.colorScheme.primary
                else if (day.isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else Color.Transparent
                Box(
                    Modifier
                        .size(34.dp)
                        .background(pill, CircleShape)
                        .border(
                            width = if (day.isToday && !selected) NaDimens.StrokeThin else 0.dp,
                            color = if (day.isToday && !selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        day.dayNumber,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.height(NaDimens.SpacingXS))
                Box(
                    Modifier
                        .size(5.dp)
                        .background(
                            if (day.hasEvents) MaterialTheme.colorScheme.primary else Color.Transparent,
                            CircleShape
                        )
                )
            }
        }
    }
}

// ===========================================================================
// STATES — loading skeleton / error
// ===========================================================================

/** Soft shimmer brush for skeleton placeholders. */
@Composable
fun shimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -400f,
        targetValue = 400f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerX"
    )
    val base = MaterialTheme.colorScheme.surfaceVariant
    val hi = MaterialTheme.colorScheme.surface
    return Brush.linearGradient(
        colors = listOf(base, hi.copy(alpha = 0.7f), base),
        start = Offset(x, 0f),
        end = Offset(x + 400f, 120f)
    )
}

/** Skeleton block — building stone of loading placeholders. */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, corner: Dp = NaDimens.RadiusCard) {
    Spacer(modifier = modifier.clip(RoundedCornerShape(corner)).background(shimmerBrush()))
}

/** Skeleton list mirroring task rows so first paint never looks empty. */
@Composable
fun LoadingRows(rows: Int = 5, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(NaDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(NaDimens.SpacingMD)
    ) {
        repeat(rows) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(NaDimens.RadiusCard))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(NaDimens.CardPadding),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SkeletonBox(Modifier.size(32.dp), corner = NaDimens.RadiusFull)
                Spacer(Modifier.width(NaDimens.SpacingMD))
                Column(Modifier.weight(1f)) {
                    SkeletonBox(Modifier.fillMaxWidth(0.62f).height(16.dp), corner = NaDimens.RadiusXS)
                    Spacer(Modifier.height(NaDimens.SpacingSM))
                    SkeletonBox(Modifier.fillMaxWidth(0.38f).height(12.dp), corner = NaDimens.RadiusXS)
                }
            }
        }
    }
}

/** Understandable error state — icon, message, retry action. */
@Composable
fun ErrorState(
    title: String,
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(NaDimens.SpacingXXXL),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(88.dp)
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(NaDimens.SpacingMD))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(NaDimens.SpacingXS))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(NaDimens.SpacingLG))
        SecondaryCompactButton(
            text = retryLabel,
            onClick = onRetry,
            icon = Icons.Rounded.Refresh
        )
    }
}

// ===========================================================================
// SETTINGS / PROFILE rows
// ===========================================================================

/** Grouped settings card — replaces long flat lists with titled groups. */
@Composable
fun SettingGroupCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = NaDimens.SpacingLG, bottom = NaDimens.SpacingSM)
        )
        Surface(
            shape = RoundedCornerShape(NaDimens.RadiusCard),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(NaDimens.StrokeThin, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Column { content() }
        }
    }
}

/** One row inside a [SettingGroupCard]: icon, title, subtitle, trailing. */
@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = NaDimens.CardPadding, vertical = NaDimens.SpacingMD),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(tint.copy(alpha = 0.12f), RoundedCornerShape(NaDimens.RadiusXS)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(NaDimens.SpacingMD))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}

/** Divider used inside grouped cards. */
@Composable
fun NaDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = NaDimens.SpacingXL + NaDimens.SpacingXXXL)
            .height(NaDimens.StrokeThin)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    )
}
