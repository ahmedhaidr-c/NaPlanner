package com.naplanner.app.presentation.theme

import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * NaPlanner design tokens — the single source of truth for spacing, corner
 * radii, strokes, elevation and animation durations.
 *
 * Spacing scale  : 4 / 8 / 12 / 16 / 20 / 24 / 32 dp
 * Screen padding : 20dp | Card padding : 16dp
 * Card radius 18dp | Button radius 14dp | Bottom-sheet radius 24dp
 * Minimum touch target: 48dp
 */
object NaDimens {
    // ---- Spacing scale (4dp grid) ----
    val SpacingXS = 4.dp
    val SpacingSM = 8.dp
    val SpacingMD = 12.dp
    val SpacingLG = 16.dp
    val SpacingXL = 20.dp
    val SpacingXXL = 24.dp
    val SpacingXXXL = 32.dp

    // ---- Content padding inside a screen ----
    val ScreenPadding = 20.dp
    val CardPadding = 16.dp
    val CardInnerSpacing = 12.dp

    // ---- Corner radius scale ----
    val RadiusXS = 8.dp      // chips, small controls
    val RadiusButton = 14.dp // buttons, inputs
    val RadiusCard = 18.dp   // cards, tiles
    val RadiusSheet = 24.dp  // bottom sheets, dialogs
    val RadiusMD = 16.dp
    val RadiusFull = 9999.dp

    // Compatibility aliases for screens not yet swept to the new scale.
    val RadiusSM = 12.dp
    val RadiusLG = 18.dp
    val RadiusXL = 24.dp

    // ---- Strokes & borders ----
    val StrokeThin = 1.dp
    val StrokeThick = 2.dp
    val RingStroke = 12.dp

    // ---- Elevation ----
    val ElevationCard = 1.dp

    // ---- Touch targets ----
    val TouchTarget = 48.dp

    // ---- Component sizes ----
    val CheckboxSize = 32.dp
    val IconSizeSmall = 14.dp
    val IconSizeMedium = 20.dp
    val IconSizeLarge = 24.dp
    val ColorBarWidth = 4.dp
}

/**
 * Motion tokens (Smooth style):
 *   Button interaction 120–160ms | Card transitions 180–220ms
 *   Screen transitions 220–280ms | Bottom sheets 250–300ms
 *   Progress animations 500–700ms | Achievements 400–600ms
 */
object NaMotion {
    const val Instant = 120    // micro feedback (checkbox pop start)
    const val Fast = 160       // buttons, control color/state changes
    const val Normal = 250     // content/screen transitions
    const val Deliberate = 400 // emphasis
    const val Chart = 600      // chart story arcs
    const val RingFill = 650   // hero ring fill

    fun <T> fast() = tween<T>(Fast)
    fun <T> normal() = tween<T>(Normal)
    fun <T> chart() = tween<T>(Chart)
}

/**
 * True when the user disabled system animations (Reduce Motion).
 * Key story animations collapse to their final state instead of playing,
 * so the app still feels instant without motion.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        } catch (_: Exception) {
            false
        }
    }
}
