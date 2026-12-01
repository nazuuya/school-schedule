package com.example.schedule

import android.accounts.Account
import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.CalendarContract

data class Lesson(
    val eventId: Long,
    val title: String,
    val start: Long,
    val end: Long,
    val location: String?
)

/** A calendar that the phone knows about (e.g. a synced Google calendar). */
data class CalendarSource(
    val displayName: String,
    val accountName: String,
    val accountType: String,
    val visible: Boolean,
    val syncEvents: Boolean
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

    /** Lists all calendars on the phone, so we can see which accounts are present. */
    fun calendarSources(context: Context): List<CalendarSource> {
        val result = mutableListOf<CalendarSource>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME,
                CalendarContract.Calendars.ACCOUNT_TYPE,
                CalendarContract.Calendars.VISIBLE,
                CalendarContract.Calendars.SYNC_EVENTS
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                result += CalendarSource(
                    displayName = cursor.getString(0) ?: "",
                    accountName = cursor.getString(1) ?: "",
                    accountType = cursor.getString(2) ?: "",
                    visible = cursor.getInt(3) == 1,
                    syncEvents = cursor.getInt(4) == 1
                )
            }
        }
        return result
    }

    /**
     * Asks the system to sync every Google account now.
     * Returns the number of accounts a sync was requested for.
     */
    fun requestSync(sources: List<CalendarSource>): Int {
        val accounts = sources
            .filter { it.accountType.isNotEmpty() && it.accountName.isNotEmpty() }
            .map { Account(it.accountName, it.accountType) }
            .distinct()

        for (account in accounts) {
            val extras = Bundle().apply {
                putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
            }
            ContentResolver.requestSync(account, CalendarContract.AUTHORITY, extras)
        }
        return accounts.size
    }
}
