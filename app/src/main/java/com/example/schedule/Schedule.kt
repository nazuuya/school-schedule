package com.example.schedule

import android.content.Context
import java.io.File
import java.util.Calendar
import java.util.Locale

/** One lesson of the weekly template. weekday: 1 = Monday ... 7 = Sunday. */
data class Lesson(val weekday: Int, val number: Int, val subject: String, val room: String)

/**
 * The weekly schedule lives in the app's own file, one lesson per line:
 * "пн;1;Физика;41". Lines that don't parse are ignored.
 */
object Schedule {
    private const val FILE = "schedule.txt"
    private val DAYS = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
    val DAY_TITLES = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    // Bell times of the first shift: lesson number 1..7 -> (start, end).
    private val BELLS = listOf(
        "08:50" to "09:30", "09:45" to "10:25", "10:40" to "11:20", "11:35" to "12:15",
        "12:30" to "13:10", "13:30" to "14:10", "14:25" to "15:05"
    )

    fun weekdayOf(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1

    fun bell(number: Int): Pair<String, String>? = BELLS.getOrNull(number - 1)

    fun minutes(hhmm: String): Int = hhmm.substringBefore(":").toInt() * 60 + hhmm.substringAfter(":").toInt()

    fun load(context: Context): List<Lesson> =
        File(context.filesDir, FILE).takeIf { it.exists() }?.readLines()?.mapNotNull { parse(it) } ?: emptyList()

    /** Stores the text and returns how many lessons it contains. */
    fun save(context: Context, text: String): Int {
        val lessons = text.lines().mapNotNull { parse(it) }
        File(context.filesDir, FILE).writeText(lessons.joinToString("\n") { format(it) })
        return lessons.size
    }

    fun asText(context: Context): String = load(context).joinToString("\n") { format(it) }

    private fun format(l: Lesson) = "${DAYS[l.weekday - 1]};${l.number};${l.subject};${l.room}"

    private fun parse(line: String): Lesson? {
        val p = line.split(";").map { it.trim() }
        if (p.size < 3) return null
        val day = DAYS.indexOf(p[0].lowercase(Locale("ru"))) + 1
        val number = p[1].toIntOrNull() ?: return null
        if (day == 0 || number !in 1..7 || p[2].isEmpty()) return null
        return Lesson(day, number, p[2], p.getOrElse(3) { "" })
    }
}
