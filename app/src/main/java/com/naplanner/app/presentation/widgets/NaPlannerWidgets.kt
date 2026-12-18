package com.naplanner.app.presentation.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionRunCallback
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.naplanner.app.MainActivity
import com.naplanner.app.NaPlannerApp
import com.naplanner.app.R
import com.naplanner.app.domain.model.FocusStatus
import com.naplanner.app.domain.model.OccurrenceStatus
import com.naplanner.app.domain.util.DateUtils
import com.naplanner.app.domain.util.FocusEngine
import kotlinx.coroutines.runBlocking
import java.util.Locale

/**
 * Home-screen widgets (Glance). All four read live state from Room through
 * the app container — no snapshots, no fake data. They refresh via
 * WidgetUpdater (on every data change) plus a periodic worker.
 */

// ============================================================
// State loading (runs on the widget provider process)
// ============================================================

internal data class WidgetTaskRow(
    val occurrenceId: Long,
    val title: String,
    val startMinutes: Int?,
    val done: Boolean
)

internal data class WidgetDayState(
    val completed: Int,
    val due: Int,
    val rate: Float,
    val rows: List<WidgetTaskRow>
)

internal object WidgetStateLoader {

    fun loadDay(context: Context): WidgetDayState {
        val app = context.applicationContext as? NaPlannerApp
            ?: return WidgetDayState(0, 0, 0f, emptyList())
        return runBlocking {
            val today = DateUtils.todayEpochDay()
            val dao = app.container.taskDao
            val rows = dao.occurrenceTitleRows(today, today)
                .filter { it.status != "CANCELLED" && it.status != "POSTPONED" }
            val completed = rows.count { it.status == "COMPLETED" }
            WidgetDayState(
                completed = completed,
                due = rows.size,
                rate = if (rows.isEmpty()) 0f else completed.toFloat() / rows.size,
                rows = rows
                    .sortedBy { it.startMinutes ?: 24 * 60 }
                    .take(6)
                    .map { o ->
                        WidgetTaskRow(
                            occurrenceId = o.occurrenceId,
                            title = o.title,
                            startMinutes = o.startMinutes,
                            done = o.status == "COMPLETED"
                        )
                    }
            )
        }
    }

    fun loadWeek(context: Context): Pair<Float, List<Pair<Long, Float>>> {
        val app = context.applicationContext as? NaPlannerApp ?: return 0f to emptyList()
        return runBlocking {
            val today = DateUtils.todayEpochDay()
            val from = today - 6
            val dao = app.container.taskDao
            val occs = dao.occurrencesBetween(from, today)
            val series = (from..today).map { day ->
                val dayOcc = occs.filter { it.epochDay == day }
                val due = dayOcc.count {
                    it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED
                }
                val done = dayOcc.count { it.status == OccurrenceStatus.COMPLETED }
                day to (if (due == 0) 0f else done.toFloat() / due)
            }
            val dueAll = occs.count {
                it.status != OccurrenceStatus.CANCELLED && it.status != OccurrenceStatus.POSTPONED
            }
            val doneAll = occs.count { it.status == OccurrenceStatus.COMPLETED }
            (if (dueAll == 0) 0f else doneAll.toFloat() / dueAll) to series
        }
    }

    /** title, remainingMillis, isPaused */
    fun loadFocus(context: Context): Triple<String, Long, Boolean>? {
        val app = context.applicationContext as? NaPlannerApp ?: return null
        return runBlocking {
            val session = app.container.focusRepository.activeSession()
                ?: return@runBlocking null
            val pauseStart = app.container.focusSettings.pauseStartedAt()
            val live = FocusEngine.liveState(session, System.currentTimeMillis(), pauseStart)
            Triple(
                session.taskTitle.ifBlank { "" },
                live.remainingMillis,
                session.status == FocusStatus.PAUSED
            )
        }
    }
}

// ============================================================
// 1. Daily Progress (2x2)
// ============================================================

class DailyProgressWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = WidgetStateLoader.loadDay(context)
        provideContent {
            GlanceTheme {
                WidgetScaffold {
                    Column(
                        modifier = GlanceModifier.fillMaxSize().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            context.getString(R.string.widget_daily_progress),
                            style = TextStyle(fontWeight = FontWeight.Medium)
                        )
                        Spacer(GlanceModifier.height(8.dp))
                        // Glance has no determinate progress ring; show the
                        // completion percent as the primary visual instead.
                        Text(
                            "${(state.rate.coerceIn(0f, 1f) * 100).toInt()}%",
                            style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        )
                        Spacer(GlanceModifier.height(6.dp))
                        Text(
                            context.getString(R.string.widget_completed_fmt, state.completed) +
                                " · " +
                                context.getString(R.string.widget_remaining_fmt, (state.due - state.completed).coerceAtLeast(0)),
                            style = TextStyle(fontSize = 11.sp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================
// 2. Today's Tasks (3x3)
// ============================================================

class TodayTasksWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = WidgetStateLoader.loadDay(context)
        provideContent {
            GlanceTheme {
                WidgetScaffold {
                    Column(
                        modifier = GlanceModifier.fillMaxSize().padding(10.dp)
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                context.getString(R.string.widget_today_tasks),
                                style = TextStyle(fontWeight = FontWeight.Bold),
                                modifier = GlanceModifier.defaultWeight()
                            )
                            Text(
                                context.getString(
                                    R.string.widget_task_left_fmt,
                                    (state.due - state.completed).coerceAtLeast(0)
                                ),
                                style = TextStyle(fontSize = 11.sp)
                            )
                        }
                        Spacer(GlanceModifier.height(6.dp))
                        if (state.rows.isEmpty()) {
                            Text(
                                context.getString(R.string.widget_no_tasks),
                                style = TextStyle(fontSize = 12.sp)
                            )
                        } else {
                            state.rows.forEach { row ->
                                Row(
                                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (row.done) "✓" else "○",
                                        style = TextStyle(
                                            color = ColorProvider(Color(0xFF2563EB), Color(0xFF93C5FD)),
                                            fontWeight = FontWeight.Bold
                                        ),
                                        modifier = GlanceModifier.clickable(
                                            if (row.done) actionStartActivity(MainActivity::class.java)
                                            else actionRunCallback<CompleteOccurrenceAction>(
                                                parameters = actionParametersOf(
                                                    occurrenceIdParamKey to row.occurrenceId
                                                )
                                            )
                                        )
                                    )
                                    Spacer(GlanceModifier.width(6.dp))
                                    Text(
                                        row.title,
                                        style = TextStyle(fontSize = 12.sp),
                                        modifier = GlanceModifier.defaultWeight().clickable(
                                            actionStartActivity(MainActivity::class.java)
                                        )
                                    )
                                    row.startMinutes?.let {
                                        Text(
                                            DateUtils.formatTime(it),
                                            style = TextStyle(fontSize = 10.sp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================
// 3. Focus Timer (2x2)
// ============================================================

class FocusTimerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val focus = WidgetStateLoader.loadFocus(context)
        provideContent {
            GlanceTheme {
                WidgetScaffold {
                    Column(
                        modifier = GlanceModifier.fillMaxSize().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            context.getString(R.string.widget_focus_timer),
                            style = TextStyle(fontWeight = FontWeight.Medium)
                        )
                        Spacer(GlanceModifier.height(6.dp))
                        if (focus == null) {
                            Text(
                                context.getString(R.string.widget_no_session),
                                style = TextStyle(fontSize = 12.sp)
                            )
                            Spacer(GlanceModifier.height(8.dp))
                            Text(
                                context.getString(R.string.widget_open_focus),
                                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                modifier = GlanceModifier.clickable(
                                    actionStartActivity(MainActivity::class.java)
                                )
                            )
                        } else {
                            Text(
                                focus.first.ifBlank {
                                    context.getString(R.string.focus_no_task)
                                },
                                style = TextStyle(fontSize = 12.sp)
                            )
                            Spacer(GlanceModifier.height(4.dp))
                            Text(
                                FocusEngine.formatClock(focus.second),
                                style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            )
                            Spacer(GlanceModifier.height(6.dp))
                            Text(
                                context.getString(
                                    if (focus.third) R.string.focus_pause
                                    else R.string.focus_remaining
                                ) + " · " + context.getString(R.string.widget_open_focus),
                                style = TextStyle(fontSize = 11.sp),
                                modifier = GlanceModifier.clickable(
                                    actionStartActivity(MainActivity::class.java)
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================
// 4. Weekly Progress (3x2)
// ============================================================

class WeeklyProgressWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val (rate, series) = WidgetStateLoader.loadWeek(context)
        provideContent {
            GlanceTheme {
                WidgetScaffold {
                    Column(
                        modifier = GlanceModifier.fillMaxSize().padding(12.dp)
                    ) {
                        Row(
                            modifier = GlanceModifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                context.getString(R.string.widget_week_progress),
                                style = TextStyle(fontWeight = FontWeight.Bold),
                                modifier = GlanceModifier.defaultWeight()
                            )
                            Text(
                                "${(rate * 100).toInt()}%",
                                style = TextStyle(fontWeight = FontWeight.Bold)
                            )
                        }
                        Spacer(GlanceModifier.height(8.dp))
                        // 7-day bar chart
                        Row(
                            modifier = GlanceModifier.fillMaxWidth().height(40.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            series.forEach { (_, dayRate) ->
                                Column(
                                    modifier = GlanceModifier.defaultWeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = GlanceModifier
                                            .fillMaxWidth()
                                            .height((4 + 32 * dayRate.coerceIn(0f, 1f)).dp)
                                            .background(
                                                ColorProvider(Color(0xFF2563EB), Color(0xFF60A5FA))
                                            )
                                    ) {}
                                }
                            }
                        }
                        Spacer(GlanceModifier.height(6.dp))
                        val best = series.filter { it.second > 0f }.maxByOrNull { it.second }
                        Text(
                            context.getString(R.string.widget_best_day) + ": " +
                                (best?.first?.let {
                                    DateUtils.formatShortDate(it, Locale.getDefault())
                                } ?: "—"),
                            style = TextStyle(fontSize = 11.sp)
                        )
                    }
                }
            }
        }
    }
}

// ============================================================
// Receivers (one per widget so each pins independently)
// ============================================================

class DailyProgressWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DailyProgressWidget()
}

class TodayTasksWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayTasksWidget()
}

class FocusTimerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FocusTimerWidget()
}

class WeeklyProgressWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeeklyProgressWidget()
}

// ============================================================
// Shared scaffold
// ============================================================

@Composable
internal fun WidgetScaffold(content: @Composable () -> Unit) {
    Box(
        modifier = GlanceModifier.fillMaxSize().cornerRadius(16.dp).background(
            // Day/night: a dark-themed launcher renders light text, which is
            // unreadable on a hardcoded white background.
            ColorProvider(Color(0xFFF8FAFC), Color(0xFF111A2C))
        ),
        contentAlignment = Alignment.TopStart
    ) {
        content()
    }
}

// ============================================================
// Widget actions
// ============================================================

internal val occurrenceIdParamKey = ActionParameters.Key<Long>("occurrenceId")

/** Completes a task occurrence straight from the Today's-tasks widget. */
class CompleteOccurrenceAction : androidx.glance.action.ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val id = parameters[occurrenceIdParamKey] ?: return
        val app = context.applicationContext as? NaPlannerApp ?: return
        try {
            // late = true: tapping ✓ on the widget is an explicit user intent,
            // the same as confirming the "complete late?" dialog in the app.
            app.container.tasksRepository.completeOccurrence(id, late = true)
            app.container.widgetUpdater.updateAll()
        } catch (_: Exception) {
            // Never crash the widget process; the next refresh shows reality.
        }
    }
}
