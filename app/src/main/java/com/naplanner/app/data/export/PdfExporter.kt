package com.naplanner.app.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.naplanner.app.R
import com.naplanner.app.data.local.dao.ReportDao
import com.naplanner.app.data.local.entity.ExportHistoryEntity
import com.naplanner.app.domain.model.MonthReport
import com.naplanner.app.domain.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * PDF export of the Monthly Life Report (and simple task summaries) using
 * the built-in android.graphics.pdf API — fully offline, no third-party
 * dependencies. A4 portrait pages.
 */
class PdfExporter(
    private val context: Context,
    private val reportDao: ReportDao
) {

    companion object {
        // A4 at 72dpi
        private const val PAGE_W = 595
        private const val PAGE_H = 842
        private const val MARGIN = 44f
        private val BLUE = Color.rgb(37, 99, 235)
        private val DARK = Color.rgb(15, 23, 42)
        private val GREY = Color.rgb(100, 116, 139)
        private val LIGHT = Color.rgb(241, 245, 249)
    }

    private val titlePaint = Paint().apply {
        color = DARK; textSize = 22f; isAntiAlias = true
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val headingPaint = Paint().apply {
        color = BLUE; textSize = 15f; isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD
    }
    private val bodyPaint = Paint().apply { color = DARK; textSize = 11f; isAntiAlias = true }
    private val smallPaint = Paint().apply { color = GREY; textSize = 9f; isAntiAlias = true }
    private val bigNumberPaint = Paint().apply {
        color = BLUE; textSize = 26f; isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD
    }
    private val linePaint = Paint().apply { color = LIGHT; strokeWidth = 1f }
    private val barPaint = Paint().apply { color = BLUE; isAntiAlias = true }
    private val trackPaint = Paint().apply { color = LIGHT; isAntiAlias = true }

    /** Renders the monthly report to a PDF and saves it via SAF. */
    suspend fun exportMonthlyReport(
        uri: Uri,
        report: MonthReport,
        monthName: String,
        reflectionTexts: Map<String, String>
    ): Boolean = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
            var canvas = page.canvas
            var y = MARGIN
            var pageNo = 1

            fun newPageIfNeeded(needed: Float) {
                if (y + needed > PAGE_H - MARGIN) {
                    doc.finishPage(page)
                    pageNo++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                    canvas = page.canvas
                    y = MARGIN
                }
            }

            fun text(t: String, x: Float, paint: Paint) {
                canvas.drawText(t, x, y, paint)
            }

            fun heading(label: String) {
                newPageIfNeeded(60f)
                y += 26f
                canvas.drawRoundRect(MARGIN, y - 14f, MARGIN + 4f, y + 4f, 2f, 2f, barPaint)
                text(label, MARGIN + 14f, headingPaint)
                y += 8f
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
                y += 4f
            }

            // ===== Cover =====
            y += 90f
            canvas.drawRoundRect(MARGIN, y - 40f, PAGE_W - MARGIN, y + 110f, 14f, 14f, trackPaint)
            text("NaPlanner", MARGIN + 24f, headingPaint.apply { textSize = 18f })
            headingPaint.textSize = 15f
            y += 34f
            val title = context.getString(R.string.report_title)
            text(title, MARGIN + 24f, titlePaint)
            y += 30f
            text(monthName, MARGIN + 24f, bigNumberPaint)
            y += 96f

            // ===== Overview stats =====
            heading(context.getString(R.string.report_section_overview))
            val stats = listOf(
                context.getString(R.string.report_stat_total) to report.totalTasks.toString(),
                context.getString(R.string.report_stat_completed) to report.completedTasks.toString(),
                context.getString(R.string.report_stat_incomplete) to report.incompleteTasks.toString(),
                context.getString(R.string.report_stat_overdue) to report.overdueTasks.toString(),
                context.getString(R.string.report_stat_rate) to "${(report.completionRate * 100).toInt()}%",
                context.getString(R.string.report_stat_avg_daily) to "${(report.avgDailyProductivity * 100).toInt()}%",
                context.getString(R.string.report_stat_focus) to focusLabel(report.focusMinutes),
                context.getString(R.string.report_stat_goals) to report.goalsAchieved.toString(),
                context.getString(R.string.report_stat_streak) to "${report.currentStreak} / ${report.longestStreak}"
            )
            stats.chunked(3).forEach { chunk ->
                newPageIfNeeded(60f)
                y += 26f
                chunk.forEachIndexed { i, (label, value) ->
                    val x = MARGIN + i * ((PAGE_W - 2 * MARGIN) / 3f)
                    canvas.drawRoundRect(x, y - 18f, x + (PAGE_W - 2 * MARGIN) / 3f - 10f, y + 22f, 8f, 8f, trackPaint)
                    canvas.drawText(value, x + 10f, y + 2f, bigNumberPaint.apply { textSize = 16f })
                    bigNumberPaint.textSize = 26f
                    canvas.drawText(label, x + 10f, y + 16f, smallPaint)
                }
                y += 34f
            }

            // ===== Daily productivity chart =====
            heading(context.getString(R.string.report_chart_daily))
            newPageIfNeeded(150f)
            y = drawDailyChart(canvas, report, y) + 10f

            // ===== Category distribution =====
            if (report.categoryStats.isNotEmpty()) {
                heading(context.getString(R.string.report_chart_categories))
                newPageIfNeeded(40f + report.categoryStats.size * 20f)
                report.categoryStats.sortedByDescending { it.tasksCompleted }.take(10).forEach { c ->
                    y += 20f
                    canvas.drawText(c.name, MARGIN, y, bodyPaint)
                    val maxTasks = report.categoryStats.maxOf { it.tasksCompleted }.coerceAtLeast(1)
                    val barW = (PAGE_W - 2 * MARGIN - 60f) * (c.tasksCompleted.toFloat() / maxTasks)
                    canvas.drawRoundRect(MARGIN + 130f, y - 9f, MARGIN + 130f + barW.coerceAtLeast(2f), y + 1f, 3f, 3f, barPaint)
                    canvas.drawText("${c.tasksCompleted} · ${focusLabel(c.focusMinutes)}", MARGIN + 138f + barW, y, smallPaint)
                }
                y += 12f
            }

            // ===== Achievements =====
            heading(context.getString(R.string.report_section_achievements))
            val h = report.monthHighlight
            val lines = listOf(
                context.getString(R.string.report_ach_completed, h.completedTasks),
                context.getString(R.string.report_ach_focus, focusLabel(h.focusMinutes)),
                context.getString(R.string.report_ach_goals, h.weeklyGoalsAchieved),
                context.getString(R.string.report_ach_streak, h.longestStreak),
                context.getString(R.string.report_ach_perfect, h.perfectDays),
                context.getString(R.string.report_ach_best, (h.bestDayRate * 100).toInt())
            )
            lines.forEach { l ->
                newPageIfNeeded(24f)
                y += 18f
                canvas.drawCircle(MARGIN + 4f, y - 4f, 3f, barPaint)
                canvas.drawText(l, MARGIN + 16f, y, bodyPaint)
            }

            // ===== Reflection =====
            heading(context.getString(R.string.report_section_reflection))
            val refl = listOf(
                context.getString(R.string.report_reflect_went_well) to (reflectionTexts["wentWell"] ?: ""),
                context.getString(R.string.report_reflect_improve) to (reflectionTexts["toImprove"] ?: ""),
                context.getString(R.string.report_reflect_big_achievement) to (reflectionTexts["biggestAchievement"] ?: ""),
                context.getString(R.string.report_reflect_big_challenge) to (reflectionTexts["biggestChallenge"] ?: ""),
                context.getString(R.string.report_reflect_next_goals) to (reflectionTexts["nextMonthGoals"] ?: "")
            )
            refl.forEach { (label, value) ->
                newPageIfNeeded(50f)
                y += 18f
                canvas.drawText(label, MARGIN, y, bodyPaint.apply { typeface = Typeface.DEFAULT_BOLD })
                bodyPaint.typeface = Typeface.DEFAULT
                y += 14f
                if (value.isBlank()) {
                    canvas.drawText("—", MARGIN + 8f, y, smallPaint)
                    y += 4f
                } else {
                    wrapWords(value, 80).forEach { part ->
                        newPageIfNeeded(16f)
                        y += 13f
                        canvas.drawText(part, MARGIN + 8f, y, smallPaint)
                    }
                }
            }

            // Footer
            canvas.drawText(
                "NaPlanner · " + LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                MARGIN, PAGE_H - 24f, smallPaint
            )
            doc.finishPage(page)

            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                doc.writeTo(out)
            } ?: return@withContext false

            reportDao.insertExport(
                ExportHistoryEntity(
                    format = "PDF", scope = "report",
                    fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "report.pdf",
                    itemCount = 1, createdAt = System.currentTimeMillis()
                )
            )
            true
        } catch (e: Exception) {
            false
        } finally {
            // PdfDocument holds native resources; close it on every path.
            try {
                doc.close()
            } catch (_: Exception) {
            }
        }
    }

    /** Mini bar chart of daily rates drawn directly on the PDF canvas.
     * Returns the Y coordinate just below the chart. */
    private fun drawDailyChart(canvas: Canvas, report: MonthReport, topY: Float): Float {
        val chartTop = topY + 10f
        val chartBottom = chartTop + 90f
        val chartLeft = MARGIN + 6f
        val chartRight = PAGE_W - MARGIN - 6f
        canvas.drawRoundRect(chartLeft, chartTop, chartRight, chartBottom, 6f, 6f, trackPaint)
        val rates = report.dailyRates
        if (rates.isEmpty()) return chartBottom
        val slot = (chartRight - chartLeft) / rates.size
        rates.forEachIndexed { i, (_, rate) ->
            val barH = (chartBottom - chartTop - 8f) * rate.coerceIn(0f, 1f)
            if (barH > 0.5f) {
                canvas.drawRoundRect(
                    chartLeft + i * slot + 1.5f, chartBottom - 4f - barH,
                    chartLeft + (i + 1) * slot - 1.5f, chartBottom - 4f,
                    2f, 2f, barPaint
                )
            }
        }
        return chartBottom
    }

    /** Splits text into lines of at most [maxChars] chars without cutting a
     * word in half (Arabic letters connect; breaking mid-word breaks glyphs). */
    private fun wrapWords(text: String, maxChars: Int): List<String> {
        val words = text.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        words.forEach { w ->
            val candidate = if (current.isEmpty()) w else current.toString() + " " + w
            if (candidate.length > maxChars && current.isNotEmpty()) {
                lines.add(current.toString())
                current = StringBuilder(w)
            } else {
                current = StringBuilder(candidate)
            }
        }
        if (current.isNotEmpty()) lines.add(current.toString())
        return lines
    }

    /** Renders the report to a PNG image (Save as image option). */
    suspend fun exportReportImage(
        report: MonthReport,
        monthName: String
    ): File? = withContext(Dispatchers.IO) {
        try {
            val w = 1080
            val h = 1700
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            // Cover band
            val band = Paint().apply { color = BLUE }
            canvas.drawRoundRect(40f, 40f, w - 40f, 300f, 24f, 24f, band)
            val white = Paint().apply { color = Color.WHITE; isAntiAlias = true }
            white.textSize = 44f; white.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText("NaPlanner", 80f, 130f, white)
            white.textSize = 60f
            canvas.drawText(context.getString(R.string.report_title), 80f, 210f, white)
            white.textSize = 34f
            canvas.drawText(monthName, 80f, 265f, white)

            val big = Paint().apply { color = BLUE; textSize = 56f; isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD }
            val label = Paint().apply { color = GREY; textSize = 26f; isAntiAlias = true }
            val dark = Paint().apply { color = DARK; textSize = 30f; isAntiAlias = true }

            var yy = 380f
            val cols = 3
            val cellW = (w - 80f) / cols
            val cells = listOf(
                context.getString(R.string.report_stat_completed) to report.completedTasks.toString(),
                context.getString(R.string.report_stat_rate) to "${(report.completionRate * 100).toInt()}%",
                context.getString(R.string.report_stat_focus) to focusLabel(report.focusMinutes),
                context.getString(R.string.tasks_completed) to report.completedTasks.toString(),
                context.getString(R.string.report_stat_goals) to report.goalsAchieved.toString(),
                context.getString(R.string.longest_streak_label) to "${report.longestStreak}"
            )
            cells.forEachIndexed { i, (l, v) ->
                val cx = 40f + (i % cols) * cellW
                val cy = 380f + (i / cols) * 180f
                yy = cy
                canvas.drawRoundRect(cx, cy, cx + cellW - 20f, cy + 150f, 16f, 16f, trackPaint)
                canvas.drawText(v, cx + 20f, cy + 80f, big)
                canvas.drawText(l, cx + 20f, cy + 125f, label)
            }
            yy += 380f

            // Highlight list
            val hl = report.monthHighlight
            val lines = listOf(
                context.getString(R.string.report_ach_completed, hl.completedTasks),
                context.getString(R.string.report_ach_focus, focusLabel(hl.focusMinutes)),
                context.getString(R.string.report_ach_streak, hl.longestStreak),
                context.getString(R.string.report_ach_perfect, hl.perfectDays)
            )
            lines.forEach { l ->
                canvas.drawText("•  $l", 60f, yy, dark)
                yy += 56f
            }

            val file = File(context.filesDir, "report_${report.year}_${report.month}.png")
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            file
        } catch (e: Exception) {
            null
        }
    }

    private fun focusLabel(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 -> "${h}h ${m}min"
            else -> "${m}min"
        }
    }
}
