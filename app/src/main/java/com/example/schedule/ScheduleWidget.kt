package com.example.schedule

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class ScheduleWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            manager.updateAppWidget(id, buildViews(context))
        }
    }

    companion object {
        private val timeFormat = SimpleDateFormat("HH:mm", Locale("ru"))

        /** Refreshes every placed widget, e.g. after the app changed the calendar. */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ScheduleWidget::class.java))
            for (id in ids) {
                manager.updateAppWidget(id, buildViews(context))
            }
        }

        private fun buildViews(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_schedule)
            val now = System.currentTimeMillis()
            val dayStart = startOfDay(now)
            val dayEnd = dayStart + 24L * 60 * 60 * 1000

            val text = try {
                val lessons = ScheduleRepository.eventsBetween(context, dayStart, dayEnd)
                val upcoming = lessons.filter { it.end >= now }
                when {
                    lessons.isEmpty() -> "Сегодня уроков нет"
                    upcoming.isEmpty() -> "Уроки на сегодня закончились"
                    else -> upcoming.joinToString("\n") { lesson ->
                        val place = lesson.location?.let { " · $it" } ?: ""
                        "${timeFormat.format(lesson.start)}–${timeFormat.format(lesson.end)}  ${lesson.title}$place"
                    }
                }
            } catch (e: SecurityException) {
                "Нет доступа к календарю. Откройте приложение и разрешите доступ."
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

        private fun startOfDay(millis: Long): Long {
            val cal = Calendar.getInstance()
            cal.timeInMillis = millis
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            return cal.timeInMillis
        }
    }
}
