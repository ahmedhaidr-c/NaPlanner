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
        try {
            widgets.forEach { widget ->
                try {
                    widget.updateAll(context)
                } catch (e: Exception) {
                    // ignore single-widget failures
                }
            }
        } catch (e: Exception) {
            // Widgets are a passive surface; never crash data flows for them.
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
