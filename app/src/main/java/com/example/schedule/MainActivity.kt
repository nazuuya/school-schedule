package com.example.schedule

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var listText: TextView
    private lateinit var refreshButton: Button
    private val dateFormat = SimpleDateFormat("EEE dd.MM HH:mm", Locale("ru"))

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            loadSchedule()
        } else {
            listText.text = "Без доступа к календарю приложение не работает."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        listText = findViewById(R.id.list_text)
        refreshButton = findViewById(R.id.refresh_button)
        refreshButton.setOnClickListener { ensurePermissionsThenLoad() }

        ensurePermissionsThenLoad()
    }

    override fun onResume() {
        super.onResume()
        if (hasCalendarPermissions()) loadSchedule()
    }

    private fun hasCalendarPermissions(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensurePermissionsThenLoad() {
        if (hasCalendarPermissions()) {
            loadSchedule()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
        }
    }

    private fun loadSchedule() {
        val from = startOfDay(System.currentTimeMillis())
        val to = from + 7L * 24 * 60 * 60 * 1000

        val lessons = try {
            ScheduleRepository.eventsBetween(this, from, to)
        } catch (e: SecurityException) {
            listText.text = "Нет доступа к календарю."
            return
        }

        if (lessons.isEmpty()) {
            listText.text = "На ближайшие 7 дней событий нет."
        } else {
            listText.text = lessons.joinToString("\n\n") { lesson ->
                val place = lesson.location?.let { "\n$it" } ?: ""
                "${dateFormat.format(lesson.start)} – ${lesson.title}$place"
            }
        }

        ScheduleWidget.refreshAll(this)
    }

    /** Opens the event in the calendar app, where it can be edited or deleted. */
    @Suppress("unused")
    private fun openEvent(eventId: Long) {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
        val intent = Intent(Intent.ACTION_VIEW).setData(uri)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Не нашлось приложение календаря", Toast.LENGTH_SHORT).show()
        }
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
