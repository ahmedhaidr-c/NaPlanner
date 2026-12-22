package com.naplanner.app.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naplanner.app.presentation.theme.NaDimens
import com.naplanner.app.presentation.theme.NaMotion

/**
 * Press feedback: subtle scale (0.97f) with an optional light haptic tick.
 * Scale is deliberately small — enough to feel alive without shaking layout.
 */
@Composable
fun Modifier.pressFeedback(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
    hapticTick: HapticFeedbackType? = HapticFeedbackType.TextHandleMove
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = tween(NaMotion.Instant),
        label = "pressScale"
    )
    LaunchedEffect(pressed) {
        if (pressed && hapticTick != null) haptic.performHapticFeedback(hapticTick)
    }
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Destructive CTA — error-toned filled button for irreversible actions. */
@Composable
fun DestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    loading: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = !loading,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        modifier = modifier
            .height(52.dp)
            .fillMaxWidth()
            .pressFeedback(interaction),
        shape = RoundedCornerShape(NaDimens.RadiusButton),
        interactionSource = interaction
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onErrorContainer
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

/**
 * Unified confirmation dialog — elegant surface, clear icon, destructive
 * confirm tinted with the error color, dismiss stays neutral.
 */
@Composable
fun NaConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    icon: ImageVector = Icons.Rounded.Warning,
    destructive: Boolean = true
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(NaDimens.RadiusCard),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconContentColor = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        icon = {
            Box(
                Modifier
                    .size(40.dp)
                    .background(
                        (if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary).copy(alpha = 0.12f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

/** One action of the speed dial. */
data class SpeedAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit
)

/**
 * Smart floating action menu: the Add button morphs into a close affordance
 * and reveals contextual quick actions above it. Back press, scrim tap and
 * Esc all dismiss it; every action closes the menu before navigating.
 * RTL-safe: anchored to the layout-direction end and rows mirror naturally.
 */
@Composable
fun NaSpeedDial(
    actions: List<SpeedAction>,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Rounded.Add,
    fabDescription: String = "",
    scrimDescription: String = ""
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    if (expanded) {
        BackHandler { expanded = false }
    }

    Box(modifier) {
        // Dimmed scrim — tap outside dismisses. Never blocks while closed.
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(NaMotion.Fast)),
            exit = fadeOut(tween(NaMotion.Fast))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.32f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { expanded = false }
                    .semantics { if (scrimDescription.isNotBlank()) contentDescription = scrimDescription }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = NaDimens.ScreenPadding, bottom = NaDimens.SpacingLG),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(NaDimens.SpacingMD)
        ) {
            actions.asReversed().forEachIndexed { index, action ->
                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn(tween(NaMotion.Fast, delayMillis = 40)) +
                        scaleIn(
                            initialScale = 0.7f,
                            animationSpec = tween(NaMotion.Fast, delayMillis = 40),
                            transformOrigin = TransformOrigin(1f, 1f)
                        ),
                    exit = fadeOut(tween(NaMotion.Instant)) + scaleOut(targetScale = 0.7f)
                ) {
                    Surface(
                        onClick = { expanded = false; action.onClick() },
                        shape = RoundedCornerShape(NaDimens.RadiusButton),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            NaDimens.StrokeThin,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                start = NaDimens.SpacingMD,
                                end = NaDimens.SpacingSM,
                                top = NaDimens.SpacingSM,
                                bottom = NaDimens.SpacingSM
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .size(36.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    action.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(NaDimens.SpacingMD))
                            Text(
                                action.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // The FAB itself: icon morphs Add -> close (45 degree rotation).
            val rotation by animateFloatAsState(
                targetValue = if (expanded) 45f else 0f,
                animationSpec = tween(NaMotion.Fast),
                label = "fabRotation"
            )
            FloatingActionButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    expanded = !expanded
                },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(
                    icon,
                    contentDescription = if (fabDescription.isNotBlank()) fabDescription else null,
                    modifier = Modifier.graphicsLayer { rotationZ = rotation }
                )
            }
        }
    }
}
