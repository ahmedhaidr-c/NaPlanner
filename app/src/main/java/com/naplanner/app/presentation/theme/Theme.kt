package com.naplanner.app.presentation.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// ---------------------------------------------------------------------------
// Light scheme — airy blue-on-white premium feel.
// ---------------------------------------------------------------------------
private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = Color(0xFF0F766E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFF7C3AED),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF4C1D95),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF172033),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFEFF3F9),
    onSurfaceVariant = Color(0xFF64748B),
    surfaceTint = Color(0xFF2563EB),
    inverseSurface = Color(0xFF172033),
    inverseOnSurface = Color(0xFFF1F5F9),
    inversePrimary = Color(0xFF60A5FA),
    outline = Color(0xFFB6C2D2),
    outlineVariant = Color(0xFFE2E8F0),
    scrim = Color(0xFF172033),
    error = Color(0xFFDC4C64),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE9ED),
    onErrorContainer = Color(0xFF7A2738)
)

// ---------------------------------------------------------------------------
// Dark scheme — a designed deep-navy palette, not an inverted light one.
// Surfaces step up in brightness so layered cards stay readable.
// ---------------------------------------------------------------------------
private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1220),
    primaryContainer = Color(0xFF1E3A8A),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A),
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF17123A),
    tertiaryContainer = Color(0xFF3B2A6B),
    onTertiaryContainer = Color(0xFFEDE9FE),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF111C2E),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1B2940),
    onSurfaceVariant = Color(0xFFA7B4C7),
    surfaceTint = Color(0xFF60A5FA),
    inverseSurface = Color(0xFFF1F5F9),
    inverseOnSurface = Color(0xFF172033),
    inversePrimary = Color(0xFF2563EB),
    outline = Color(0xFF3D4F63),
    outlineVariant = Color(0xFF29374C),
    scrim = Color(0xFF060A12),
    error = Color(0xFFFB7185),
    onError = Color(0xFF2D0A14),
    errorContainer = Color(0xFF4C1220),
    onErrorContainer = Color(0xFFFECDD3)
)

/**
 * Semantic colors Material3 does not ship (success / warning / info).
 * Screens read them via [MaterialTheme.extended] — never raw hex values —
 * so completed items, streak flames and overdue warnings keep a guaranteed
 * contrast ratio in BOTH light and dark mode.
 */
data class ExtendedColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val info: Color,
    val onInfo: Color,
    val infoContainer: Color,
    val onInfoContainer: Color
)

private val ExtendedColorsLight = ExtendedColors(
    success = SuccessLight,
    onSuccess = OnSuccessLight,
    successContainer = SuccessContainerLight,
    onSuccessContainer = OnSuccessContainerLight,
    warning = WarningLight,
    onWarning = OnWarningLight,
    warningContainer = WarningContainerLight,
    onWarningContainer = OnWarningContainerLight,
    info = InfoLight,
    onInfo = OnInfoLight,
    infoContainer = InfoContainerLight,
    onInfoContainer = OnInfoContainerLight
)

private val ExtendedColorsDark = ExtendedColors(
    success = SuccessDark,
    onSuccess = OnSuccessDark,
    successContainer = SuccessContainerDark,
    onSuccessContainer = OnSuccessContainerDark,
    warning = WarningDark,
    onWarning = OnWarningDark,
    warningContainer = WarningContainerDark,
    onWarningContainer = OnWarningContainerDark,
    info = InfoDark,
    onInfo = OnInfoDark,
    infoContainer = InfoContainerDark,
    onInfoContainer = OnInfoContainerDark
)

val LocalExtendedColors = staticCompositionLocalOf { ExtendedColorsLight }

/** Accessor: MaterialTheme.extended.success / .warning / .info … */
val MaterialTheme.extended: ExtendedColors
    @Composable
    @ReadOnlyComposable
    get() = LocalExtendedColors.current

/** Material component shapes wired to the design tokens (14/18/24dp). */
private val NaShapes = Shapes(
    extraSmall = RoundedCornerShape(NaDimens.RadiusXS),
    small = RoundedCornerShape(NaDimens.RadiusButton),
    medium = RoundedCornerShape(NaDimens.RadiusCard),
    large = RoundedCornerShape(NaDimens.RadiusSheet),
    extraLarge = RoundedCornerShape(NaDimens.RadiusSheet)
)

@Composable
fun NaPlannerTheme(themeMode: String = "system", content: @Composable () -> Unit) {
    val darkTheme = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalExtendedColors provides if (darkTheme) ExtendedColorsDark else ExtendedColorsLight
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = rememberAppTypography(),
            shapes = NaShapes,
            content = content
        )
    }
}
