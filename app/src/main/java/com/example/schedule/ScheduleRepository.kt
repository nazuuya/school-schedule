package com.example.schedule

import android.content.Context
import android.provider.CalendarContract

data class Lesson(
    val eventId: Long,
    val title: String,
    val start: Long,
    val end: Long,
    val location: String?
)

object ScheduleRepository {

    /**
     * Returns event instances (including repeated ones) between [from] and [to], in millis.
     * Needs READ_CALENDAR permission; throws SecurityException otherwise.
     */
    fun eventsBetween(context: Context, from: Long, to: Long): List<Lesson> {
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(from.toString())
            .appendPath(to.toString())
            .build()

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_LOCATION
        )

        val result = mutableListOf<Lesson>()
        context.contentResolver.query(
            uri,
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                result += Lesson(
                    eventId = cursor.getLong(0),
                    title = cursor.getString(1) ?: "(без названия)",
                    start = cursor.getLong(2),
                    end = cursor.getLong(3),
                    location = cursor.getString(4)?.takeIf { it.isNotBlank() }
                )
            }
        }
        return result
    }
}
