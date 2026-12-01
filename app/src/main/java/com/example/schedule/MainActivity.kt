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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var listText: TextView
    private lateinit var refreshButton: Button
    private lateinit var syncButton: Button
    private lateinit var updateButton: Button

    private val dateFormat = SimpleDateFormat("EEE dd.MM HH:mm", Locale("ru"))
    private val dayFormat = SimpleDateFormat("EEE dd.MM", Locale("ru"))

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
        syncButton = findViewById(R.id.sync_button)
        updateButton = findViewById(R.id.update_button)

        refreshButton.setOnClickListener { ensurePermissionsThenLoad() }
        syncButton.setOnClickListener { syncNow() }
        updateButton.setOnClickListener { checkForUpdate() }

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

    private fun checkForUpdate() {
        updateButton.isEnabled = false
        Toast.makeText(this, "Проверяю обновления...", Toast.LENGTH_SHORT).show()
        Thread {
            val installed = PackageInfoCompat.getLongVersionCode(
                packageManager.getPackageInfo(packageName, 0)
            ).toInt()
            val result = runCatching { UpdateChecker.findNewerRelease(installed) }
            runOnUiThread {
                updateButton.isEnabled = true
                val release = result.getOrElse {
                    Toast.makeText(this, "Ошибка: ${it.message}", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                if (release == null) {
                    Toast.makeText(this, "У вас последняя версия", Toast.LENGTH_SHORT).show()
                } else {
                    confirmAndDownload(release)
                }
            }
        }.start()
    }

    private fun confirmAndDownload(release: UpdateChecker.Release) {
        AlertDialog.Builder(this)
            .setTitle("Доступно обновление ${release.tag}")
            .setMessage("Скачать и установить новую версию?")
            .setPositiveButton("Установить") { _, _ -> downloadAndInstall(release) }
            .setNegativeButton("Позже", null)
            .show()
    }

    private fun downloadAndInstall(release: UpdateChecker.Release) {
        Toast.makeText(this, "Скачиваю...", Toast.LENGTH_SHORT).show()
        Thread {
            val result = runCatching { UpdateChecker.download(this, release) }
            runOnUiThread {
                val apk = result.getOrElse {
                    Toast.makeText(this, "Ошибка загрузки: ${it.message}", Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                if (!UpdateChecker.canInstall(this)) {
                    Toast.makeText(
                        this,
                        "Разрешите установку из этого приложения и нажмите кнопку ещё раз",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(UpdateChecker.unknownSourcesSettingsIntent(this))
                    return@runOnUiThread
                }
                startActivity(UpdateChecker.installIntent(this, apk))
            }
        }.start()
    }

    private fun syncNow() {
        if (!hasCalendarPermissions()) {
            ensurePermissionsThenLoad()
            return
        }
        try {
            val sources = ScheduleRepository.calendarSources(this)
            val count = ScheduleRepository.requestSync(sources)
            Toast.makeText(this, "Запрошена синхронизация аккаунтов: $count", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, "Нет разрешения на синхронизацию", Toast.LENGTH_LONG).show()
        }
        loadSchedule()
    }

    private fun loadSchedule() {
        val from = startOfDay(System.currentTimeMillis())
        val to = from + 7L * 24 * 60 * 60 * 1000

        val report = StringBuilder()

        try {
            // Diagnostics: which calendars the phone has.
            val sources = ScheduleRepository.calendarSources(this)
            report.append("КАЛЕНДАРИ НА ТЕЛЕФОНЕ (${sources.size}):\n")
            for (s in sources) {
                report.append("• ${s.displayName} | ${s.accountName} (${s.accountType}) ")
                report.append(if (s.visible) "видим" else "скрыт")
                report.append(if (s.syncEvents) ", синхр." else ", БЕЗ синхр.")
                report.append("\n")
            }
            report.append("\n")

            val lessons = ScheduleRepository.eventsBetween(this, from, to)

            // Diagnostics: how many events per day.
            report.append("СОБЫТИЙ ПО ДНЯМ (всего ${lessons.size}):\n")
            for (d in 0 until 7) {
                val dayStart = from + d * 24L * 60 * 60 * 1000
                val dayEnd = dayStart + 24L * 60 * 60 * 1000
                val count = lessons.count { it.start >= dayStart && it.start < dayEnd }
                report.append("${dayFormat.format(dayStart)} — $count\n")
            }
            report.append("\n")

            if (lessons.isEmpty()) {
                report.append("На ближайшие 7 дней событий нет.")
            } else {
                report.append(
                    lessons.joinToString("\n\n") { lesson ->
                        val place = lesson.location?.let { "\n$it" } ?: ""
                        "${dateFormat.format(lesson.start)} – ${lesson.title}$place"
                    }
                )
            }
        } catch (e: SecurityException) {
            report.append("Нет доступа к календарю.")
        }

        listText.text = report.toString()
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
