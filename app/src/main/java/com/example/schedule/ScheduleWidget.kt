package com.example.schedule

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.Calendar

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            manager.updateAppWidget(id, buildViews(context))
        }
    }

    companion object {
        /** Refreshes every placed widget, e.g. after the schedule was saved. */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            for (id in ids) {
                manager.updateAppWidget(id, buildViews(context))
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule)
            val now = Calendar.getInstance()
            val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

            val todays = Schedule.load(context)
                .filter { it.weekday == Schedule.weekdayOf(now) }
                .sortedBy { it.number }
            val upcoming = todays.filter { lesson ->
                Schedule.bell(context, lesson.number)?.let { Schedule.minutes(it.second) >= nowMinutes } ?: false
            }
            val text = when {
                todays.isEmpty() -> "Сегодня уроков нет"
                upcoming.isEmpty() -> "Уроки на сегодня закончились"
                else -> upcoming.joinToString("\n") { lesson ->
                    val bell = Schedule.bell(context, lesson.number)
                    val place = if (lesson.room.isEmpty()) "" else " · ${lesson.room}"
                    "${bell?.first ?: "--:--"}–${bell?.second ?: "--:--"}  ${lesson.subject}$place"
                }
            }
            views.setTextViewText(R.id.widget_text, text)

            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_text, openApp)
            return views
        }
    }
}
