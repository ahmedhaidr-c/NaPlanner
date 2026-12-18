package com.naplanner.app.data.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.naplanner.app.presentation.widgets.DailyProgressWidget
import com.naplanner.app.presentation.widgets.FocusTimerWidget
import com.naplanner.app.presentation.widgets.TodayTasksWidget
import com.naplanner.app.presentation.widgets.WeeklyProgressWidget

/**
 * Single entry point for "the data changed, refresh the home widgets".
 * Repositories and services call updateAll() after writes; Glance then
 * re-reads state from the DB. A periodic WorkManager job calls it too, so
 * widgets stay fresh even when the app is not used for days (battery-safe:
 * one periodic job for all widgets, no per-widget alarm storms).
 */
class WidgetUpdater(private val context: Context) {

    private val manager by lazy { GlanceAppWidgetManager(context) }

    private val widgets = listOf(
        DailyProgressWidget(),
        TodayTasksWidget(),
        FocusTimerWidget(),
        WeeklyProgressWidget()
    )

    suspend fun updateAll() {
        // Per-instance update through GlanceAppWidgetManager: works on every
        // Glance version and only touches widgets the user actually placed.
        try {
            widgets.forEach { widget ->
                try {
                    manager.getGlanceIds(widget.javaClass).forEach { id ->
                        try {
                            widget.update(context, id)
                        } catch (e: Exception) {
                            // ignore single-instance failures
                        }
                    }
                } catch (e: Exception) {
                    // ignore single-widget failures
                }
            }
        } catch (e: Exception) {
            // Widgets are a passive surface; never crash data flows for them.
        }
    }

    /** Updates only the focus-timer widget (called every second by the service). */
    suspend fun updateFocusWidget() {
        updateOnly(FocusTimerWidget())
    }

    /** Updates a single widget class — cheap for the every-second focus tick. */
    private suspend fun updateOnly(widget: androidx.glance.appwidget.GlanceAppWidget) {
        try {
            manager.getGlanceIds(widget.javaClass).forEach { id ->
                try {
                    widget.update(context, id)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun hasAnyWidget(): Boolean = try {
        widgets.any { widget ->
            manager.getGlanceIds(widget.javaClass).isNotEmpty()
        }
    } catch (e: Exception) {
        false
    }
}
