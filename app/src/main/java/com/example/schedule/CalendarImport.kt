package com.example.schedule

import android.content.Context
import android.provider.CalendarContract
import java.util.Calendar

/** Reads the phone's calendar for the next 7 days and replaces the timetable with it. */
object CalendarImport {
    /** Needs READ_CALENDAR; throws SecurityException without it. Returns (lessons saved, events skipped). */
    fun importWeek(context: Context): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString())
            .appendPath((now + 7 * 24 * 3600_000L).toString())
            .build()
        val events = mutableListOf<Schedule.CalEvent>()
        context.contentResolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.EVENT_LOCATION),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val cal = Calendar.getInstance().apply { timeInMillis = cursor.getLong(1) }
                val start = "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                events += Schedule.CalEvent(
                    Schedule.weekdayOf(cal), start, cursor.getString(0) ?: "", cursor.getString(2) ?: ""
                )
            }
        }
        val (text, skipped) = Schedule.scheduleFromEvents(events, Schedule.bells(context))
        return Schedule.save(context, text) to skipped
    }
}
