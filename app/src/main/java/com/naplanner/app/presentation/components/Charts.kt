package com.naplanner.app.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Animated circular progress ring with a center slot (percentage, counters...).
 *
 *  [progressBrush] optionally paints the progress arc with a multi-hue sweep
 *  gradient (premium hero rings) instead of a flat color; the caller still
 *  controls the palette so the identity stays blue-first.
 */
@Composable
fun CircularProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    stroke: Dp = 12.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    progressBrush: Brush? = null,
    centerContent: @Composable BoxScope.() -> Unit = {}
) {
    val target = progress.coerceIn(0f, 1f)
    val reduced = com.naplanner.app.presentation.theme.rememberReducedMotion()
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = if (reduced) 0 else 900, easing = FastOutSlowInEasing)
    )
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = stroke.toPx()
            val inset = strokePx / 2
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = topLeft, size = arcSize,
                style = Stroke(strokePx, cap = StrokeCap.Round)
            )
            if (progressBrush != null) {
                drawArc(
                    brush = progressBrush, startAngle = -90f, sweepAngle = 360f * animated, useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(strokePx, cap = StrokeCap.Round)
                )
            } else {
                drawArc(
                    color = color, startAngle = -90f, sweepAngle = 360f * animated, useCenter = false,
                    topLeft = topLeft, size = arcSize,
                    style = Stroke(strokePx, cap = StrokeCap.Round)
                )
            }
        }
        centerContent()
    }
}

/**
 * Animated numeric counter (percentages, scores, streaks).
 *
 * The number eases toward the target and is reformatted every frame, so the
 * hero percentage "counts up" instead of jumping. Uses an Animatable keyed on
 * the target only — it does NOT restart when the parent recomposes, which was
 * the old bug with re-entering animations.
 */
@Composable
fun AnimatedNumber(
    target: Int,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = Color.Unspecified,
    suffix: String = ""
) {
    val counter = remember { Animatable(target.toFloat()) }
    val reduced = com.naplanner.app.presentation.theme.rememberReducedMotion()
    LaunchedEffect(target) {
        if (reduced) counter.snapTo(target.toFloat())
        else counter.animateTo(target.toFloat(), tween(700, easing = FastOutSlowInEasing))
    }
    Text(
        text = counter.value.roundToInt().toString() + suffix,
        style = style,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
        modifier = modifier
    )
}

/**
 * Animated bar chart. `values` are 0..1 fractions. Tapping a bar invokes
 * [onIndexSelected] with the bar index so callers can show details.
 */
@Composable
fun AnimatedBarChart(
    values: List<Float>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
    onIndexSelected: ((Int) -> Unit)? = null
) {
    val transition = remember { Animatable(0f) }
    LaunchedEffect(values) {
        transition.snapTo(0f)
        transition.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    Column(modifier = modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .pointerInput(values) {
                    detectTapGestures { offset ->
                        if (onIndexSelected != null && values.isNotEmpty()) {
                            val slot = size.width / values.size
                            val index = (offset.x / slot).toInt().coerceIn(0, values.size - 1)
                            onIndexSelected(index)
                        }
                    }
                }
        ) {
            if (values.isNotEmpty()) {
                val gap = 4.dp.toPx()
                val barWidth = (size.width - gap * (values.size - 1)) / values.size
                values.forEachIndexed { i, v ->
                    val barHeight = (size.height - 4f) * (v * transition.value)
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.3f + 0.7f * v.coerceIn(0f, 1f)),
                        topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }
        }
        // The Canvas above always draws index 0 at the LEFT edge; force the
        // label row to the same LTR order so every label sits under its own
        // bar even in RTL (Arabic) layouts.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth()) {
                labels.forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

/** Animated line chart with a progressive path reveal. Values are 0..1. */
@Composable
fun AnimatedLineChart(
    values: List<Float>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    lineColor: Color = MaterialTheme.colorScheme.primary
) {
    val transition = remember { Animatable(0f) }
    LaunchedEffect(values) {
        transition.snapTo(0f)
        transition.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
    }
    Column(modifier = modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(130.dp)
        ) {
            if (values.size >= 2) {
                val usableHeight = size.height - 12f
                val stepX = size.width / (values.size - 1)
                val points = values.mapIndexed { i, v ->
                    Offset(i * stepX, usableHeight - usableHeight * v.coerceIn(0f, 1f))
                }
                val path = Path()
                path.moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) path.lineTo(points[i].x, points[i].y)
                val measure = PathMeasure()
                measure.setPath(path, false)
                val segment = Path()
                measure.getSegment(0f, measure.length * transition.value, segment, true)
                drawPath(segment, lineColor, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                points.forEach { drawCircle(lineColor, radius = 3.5f, center = it) }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth()) {
                val shown = if (labels.size > 12) labels.filterIndexed { i, _ -> i % (labels.size / 8 + 1) == 0 } else labels
                shown.forEach {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

/** Donut chart for category distributions; slices are (fraction, color). */
@Composable
fun CategoryDonut(
    slices: List<Pair<Float, Color>>,
    modifier: Modifier = Modifier,
    centerContent: @Composable BoxScope.() -> Unit = {}
) {
    val transition = remember { Animatable(0f) }
    LaunchedEffect(slices) {
        transition.snapTo(0f)
        transition.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = 16.dp.toPx()
            val inset = strokePx / 2 + 2f
            val arcSize = Size(size.width - strokePx - 4, size.height - strokePx - 4)
            val topLeft = Offset(inset, inset)
            val total = slices.map { it.first }.sum()
            if (total <= 0f) {
                drawArc(
                    color = Color.LightGray, startAngle = 0f, sweepAngle = 360f, useCenter = false,
                    topLeft = topLeft, size = arcSize, style = Stroke(strokePx)
                )
            } else {
                var start = -90f
                slices.forEach { (value, color) ->
                    val sweep = (value / total) * 360f * transition.value
                    drawArc(
                        color = color, startAngle = start, sweepAngle = sweep, useCenter = false,
                        topLeft = topLeft, size = arcSize, style = Stroke(strokePx, cap = StrokeCap.Butt)
                    )
                    start += (value / total) * 360f
                }
            }
        }
        centerContent()
    }
}

/**
 * GitHub-style activity heatmap. `cells` maps epochDay -> rate (0..1),
 * newest last. Cells are laid out as week columns of 7 rows.
 */
@Composable
fun HeatmapCalendar(
    cells: List<Pair<Long, Float>>,
    modifier: Modifier = Modifier,
    onDaySelected: ((Long) -> Unit)? = null
) {
    val base = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.surfaceVariant
    val weeks = cells.chunked(7)
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        weeks.forEach { week ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                week.forEach { (day, rate) ->
                    val color = if (rate > 0f) {
                        base.copy(alpha = 0.25f + 0.75f * rate.coerceIn(0f, 1f))
                    } else {
                        empty
                    }
                    Box(
                        Modifier
                            .size(13.dp)
                            .background(color)
                            .let { m ->
                                if (onDaySelected != null) m.clickable { onDaySelected(day) } else m
                            }
                    )
                }
            }
        }
    }
}
