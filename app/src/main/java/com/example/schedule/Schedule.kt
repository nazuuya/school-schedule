package com.example.schedule

import android.content.Context
import java.io.File
import java.util.Calendar
import java.util.Locale

/** One lesson of the weekly template. weekday: 1 = Monday ... 7 = Sunday. */
data class Lesson(val weekday: Int, val number: Int, val subject: String, val room: String)

/**
 * Everything the user enters lives in the app's own files:
 * - schedule.txt: one lesson per line, "пн;1;Физика;41";
 * - bells.txt: one bell per line, "08:50-09:30", lesson 1 is the first line.
 * Parsing is pure text work, so it is covered by unit tests without Android.
 */
object Schedule {
    private const val SCHEDULE_FILE = "schedule.txt"
    private const val BELLS_FILE = "bells.txt"
    private val DAYS = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
    private val TIME = Regex("""\d{1,2}:\d{2}""")
    val DAY_TITLES = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    /** Default bells of the first shift, used until the user enters their own. */
    val DEFAULT_BELLS = "08:50-09:30\n09:45-10:25\n10:40-11:20\n11:35-12:15\n12:30-13:10\n13:30-14:10\n14:25-15:05"

    fun weekdayOf(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1

    fun minutes(hhmm: String): Int = hhmm.substringBefore(":").toInt() * 60 + hhmm.substringAfter(":").toInt()

    // ---- Pure text parsing (no Android) ----

    fun parseLessons(text: String): List<Lesson> = text.lines().mapNotNull { parseLesson(it) }

    /** Numbers (1-based) of lines that are not valid lessons. Blank lines are fine. */
    fun invalidScheduleLines(text: String): List<Int> =
        text.lines().withIndex().filter { it.value.isNotBlank() && parseLesson(it.value) == null }.map { it.index + 1 }

    fun parseBells(text: String): List<Pair<String, String>> = text.lines().mapNotNull { parseBell(it) }

    /** Numbers (1-based) of lines that are not valid bell times. Blank lines are fine. */
    fun invalidBellLines(text: String): List<Int> =
        text.lines().withIndex().filter { it.value.isNotBlank() && parseBell(it.value) == null }.map { it.index + 1 }

    fun format(l: Lesson): String = "${DAYS[l.weekday - 1]};${l.number};${l.subject};${l.room}"

    fun parseLesson(line: String): Lesson? {
        val p = line.split(";").map { it.trim() }
        if (p.size < 3) return null
        val day = DAYS.indexOf(p[0].lowercase(Locale("ru"))) + 1
        val number = p[1].toIntOrNull() ?: return null
        if (day == 0 || number < 1 || p[2].isEmpty()) return null
        return Lesson(day, number, p[2], p.getOrElse(3) { "" })
    }

    private fun parseBell(line: String): Pair<String, String>? {
        val p = line.split("-").map { it.trim() }
        return if (p.size == 2 && TIME.matches(p[0]) && TIME.matches(p[1])) p[0] to p[1] else null
    }

    // ---- Storage in the app's files ----

    fun bellsText(context: Context): String =
        File(context.filesDir, BELLS_FILE).takeIf { it.exists() }?.readText() ?: DEFAULT_BELLS

    fun bells(context: Context): List<Pair<String, String>> = parseBells(bellsText(context))

    /** Bell (start, end) of the given lesson number, or null if the user has no bell for it. */
    fun bell(context: Context, number: Int): Pair<String, String>? = bells(context).getOrNull(number - 1)

    /** Stores the bells and returns how many of them were valid. */
    fun saveBells(context: Context, text: String): Int {
        val bells = parseBells(text)
        File(context.filesDir, BELLS_FILE).writeText(bells.joinToString("\n") { "${it.first}-${it.second}" })
        return bells.size
    }

    fun load(context: Context): List<Lesson> {
        val file = File(context.filesDir, SCHEDULE_FILE)
        return if (file.exists()) parseLessons(file.readText()) else emptyList()
    }

    /** Stores the lessons and returns how many of them were valid. */
    /** A calendar event reduced to what the timetable needs. start is "HH:mm". */
    data class CalEvent(val weekday: Int, val start: String, val title: String, val room: String)

    /**
     * Turns calendar events into schedule.txt text. An event becomes a lesson when its start equals
     * a bell start; the bell's index is the lesson number. Returns the text and the count of skipped events.
     */
    fun scheduleFromEvents(events: List<CalEvent>, bells: List<Pair<String, String>>): Pair<String, Int> {
        var skipped = 0
        val lines = LinkedHashMap<Pair<Int, Int>, String>()
        for (e in events) {
            val number = bells.indexOfFirst { it.first == e.start } + 1
            if (number == 0) { skipped++; continue }
            // First event wins for a lesson slot; ';' is the field separator, so it is replaced.
            lines.getOrPut(e.weekday to number) {
                "${DAYS[e.weekday - 1]};$number;${e.title.replace(';', ',')};${e.room.replace(';', ',')}"
            }
        }
        return lines.values.joinToString("\n") to skipped
    }

    fun save(context: Context, text: String): Int {
        val lessons = parseLessons(text)
        File(context.filesDir, SCHEDULE_FILE).writeText(lessons.joinToString("\n") { format(it) })
        return lessons.size
    }

    fun asText(context: Context): String = load(context).joinToString("\n") { format(it) }
}
