package com.naplanner.app.presentation.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.naplanner.app.R

/**
 * NaPlanner typography.
 *
 * Latin UI renders in Inter, Arabic UI in IBM Plex Sans Arabic — both bundled
 * in res/font so the app never downloads fonts at runtime (offline-first).
 * IBM Plex Sans Arabic also carries Latin glyphs, so mixed text keeps one
 * coherent voice when the Arabic family is active.
 */

val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val PlexArabicFamily = FontFamily(
    Font(R.font.plexar_regular, FontWeight.Normal),
    Font(R.font.plexar_medium, FontWeight.Medium),
    Font(R.font.plexar_semibold, FontWeight.SemiBold),
    Font(R.font.plexar_bold, FontWeight.Bold)
)

/** True while the active locale renders Arabic (UI direction is RTL). */
@Composable
@ReadOnlyComposable
fun isArabicLocale(): Boolean =
    LocalConfiguration.current.locales[0]?.language == "ar"

/** The brand font family for the CURRENT locale (Inter for LTR, Plex Arabic for RTL). */
@Composable
@ReadOnlyComposable
fun naFontFamily(): FontFamily =
    if (isArabicLocale()) PlexArabicFamily else InterFamily

/**
 * Numeric statistics style — tabular figures keep digits from jittering while
 * counters animate, and the heavier weight makes KPIs pop inside cards.
 */
@Composable
fun numericStatStyle(): TextStyle = TextStyle(
    fontFamily = naFontFamily(),
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.5).sp,
    fontFeatureSettings = "tnum"
)

@Composable
@ReadOnlyComposable
fun rememberAppTypography(): Typography {
    val family = naFontFamily()
    return Typography(
        displaySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = (-0.75).sp),
        headlineLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 40.sp, letterSpacing = (-0.5).sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.4).sp),
        headlineSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = (-0.3).sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
        titleSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
        labelMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.3.sp)
    )
}

/** Big numbers inside dashboards/stat tiles (78 %, streak counts, timers). */
@Composable
fun bigNumberStyle(): TextStyle = TextStyle(
    fontFamily = naFontFamily(),
    fontWeight = FontWeight.Bold,
    fontSize = 34.sp,
    lineHeight = 41.sp,
    letterSpacing = (-0.75).sp,
    fontFeatureSettings = "tnum"
)
