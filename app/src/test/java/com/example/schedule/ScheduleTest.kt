package com.example.schedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleTest {

    @Test
    fun parsesLessonWithRoom() {
        assertEquals(listOf(Lesson(1, 1, "Физика", "41")), Schedule.parseLessons("пн;1;Физика;41"))
    }

    @Test
    fun lessonWithoutRoomGetsEmptyRoom() {
        assertEquals(listOf(Lesson(2, 2, "История", "")), Schedule.parseLessons("вт;2;История"))
    }

    @Test
    fun dayNamesAreCaseInsensitive() {
        assertEquals(listOf(Lesson(3, 4, "Химия", "12")), Schedule.parseLessons("Ср;4;Химия;12"))
    }

    @Test
    fun badLinesAreReportedWithTheirNumbers() {
        val text = "пн;1;Физика;41\n\nxx;1;Нет дня\npn;9;Номер\nвт;3;"
        assertEquals(listOf(3, 4, 5), Schedule.invalidScheduleLines(text))
    }

    @Test
    fun blankLinesAreNotErrors() {
        assertTrue(Schedule.invalidScheduleLines("\n\n").isEmpty())
    }

    @Test
    fun parsesBells() {
        assertEquals(
            listOf("08:50" to "09:30", "09:45" to "10:25"),
            Schedule.parseBells("08:50-09:30\n09:45-10:25")
        )
    }

    @Test
    fun badBellLinesAreReported() {
        assertEquals(listOf(2), Schedule.invalidBellLines("08:50-09:30\n8-9\n"))
    }

    @Test
    fun calendarEventsBecomeLessonsByBellStart() {
        val bells = listOf("08:50" to "09:30", "09:45" to "10:25")
        val events = listOf(
            Schedule.CalEvent(1, "08:50", "Физика", "41"),
            Schedule.CalEvent(1, "09:45", "Химия;доп", ""),
            Schedule.CalEvent(1, "08:50", "Дубль", "9"),
            Schedule.CalEvent(2, "12:00", "Нет звонка", "")
        )
        assertEquals(
            "пн;1;Физика;41\nпн;2;Химия,доп;" to 1,
            Schedule.scheduleFromEvents(events, bells)
        )
    }

    @Test
    fun minutesOfTime() {
        assertEquals(8 * 60 + 50, Schedule.minutes("08:50"))
    }

    @Test
    fun weekdayOfDecemberFirst2026IsTuesday() {
        // 1 December 2026 is a Tuesday; weekdays are 1 = Monday ... 7 = Sunday.
        val cal = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 1) }
        assertEquals(2, Schedule.weekdayOf(cal))
    }
}
