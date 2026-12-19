package com.naplanner.app.presentation.theme

import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.tween

/**
 * NaPlanner design tokens.
 *
 * Single source of truth for spacing, corner radii, strokes, elevation and
 * animation durations. Screens should read values from here instead of
 * scattering arbitrary 10/12/14/16/20 dp literals — that inconsistency was
 * one of the audit findings (cards with 16, 18, 20 and 24 dp corners on the
 * same screen).
 */
object NaDimens {
    // ---- Spacing scale (4dp grid) ----
    val SpacingXS = 4.dp
    val SpacingSM = 8.dp
    val SpacingMD = 12.dp
    val SpacingLG = 16.dp
    val SpacingXL = 20.dp
    val SpacingXXL = 24.dp

    // ---- Content padding inside a screen ----
    val ScreenPadding = 16.dp
    val CardPadding = 16.dp
    val CardInnerSpacing = 10.dp

    // ---- Corner radius scale ----
    val RadiusSM = 12.dp
    val RadiusMD = 16.dp
    val RadiusLG = 20.dp
    val RadiusXL = 24.dp
    val RadiusFull = 50.dp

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
 * Motion tokens. All animations across the app come from this scale so the
 * app feels like one product: quick control feedback, medium content
 * changes, slow story-telling (charts) — nothing longer than a second.
 */
object NaMotion {
    const val Instant = 100     // micro feedback (checkbox pop start)
    const val Fast = 180        // control color/state changes
    const val Normal = 280      // content appears / cards
    const val Deliberate = 400  // emphasis
    const val Chart = 700       // chart story arcs
    const val RingFill = 900     // hero ring fill

    fun <T> fast() = tween<T>(Fast)
    fun <T> normal() = tween<T>(Normal)
    fun <T> chart() = tween<T>(Chart)
}
