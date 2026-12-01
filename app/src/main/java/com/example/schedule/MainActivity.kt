package com.example.schedule

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.google.android.material.bottomnavigation.BottomNavigationView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private const val DAY_MS = 24L * 60 * 60 * 1000

class MainActivity : AppCompatActivity() {

    private lateinit var dateText: TextView
    private lateinit var todayList: LinearLayout
    private lateinit var weekList: LinearLayout
    private lateinit var diagText: TextView
    private lateinit var refreshButton: Button
    private lateinit var syncButton: Button
    private lateinit var updateButton: Button

    private val timeFormat = SimpleDateFormat("HH:mm", Locale("ru"))
    private val dayFormat = SimpleDateFormat("EEE, d MMM", Locale("ru"))
    private val dateHeaderFormat = SimpleDateFormat("EEEE, d MMMM", Locale("ru"))
    private val diagDayFormat = SimpleDateFormat("EEE dd.MM", Locale("ru"))

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            loadSchedule()
        } else {
            showMessage(todayList, "Без доступа к календарю приложение не работает.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dateText = findViewById(R.id.date_text)
        todayList = findViewById(R.id.today_list)
        weekList = findViewById(R.id.week_list)
        diagText = findViewById(R.id.diag_text)
        refreshButton = findViewById(R.id.refresh_button)
        syncButton = findViewById(R.id.sync_button)
        updateButton = findViewById(R.id.update_button)

        refreshButton.setOnClickListener { ensurePermissionsThenLoad() }
        syncButton.setOnClickListener { syncNow() }
        updateButton.setOnClickListener { checkForUpdate() }

        findViewById<BottomNavigationView>(R.id.bottom_nav).setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }

        ensurePermissionsThenLoad()
    }

    private fun showTab(itemId: Int) {
        findViewById<View>(R.id.pane_today).visibility = visibleIf(itemId == R.id.nav_today)
        findViewById<View>(R.id.pane_week).visibility = visibleIf(itemId == R.id.nav_week)
        findViewById<View>(R.id.pane_settings).visibility = visibleIf(itemId == R.id.nav_settings)
    }

    private fun visibleIf(show: Boolean): Int = if (show) View.VISIBLE else View.GONE

    override fun onResume() {
        super.onResume()
        if (hasCalendarPermissions()) loadSchedule()
        autoCheckForUpdate()
    }

    /** Silent check at most every 12 hours; asks only when a newer release exists. */
    private fun autoCheckForUpdate() {
        val prefs = getSharedPreferences("updates", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("last_check", 0L) < 12 * 60 * 60 * 1000L) return
        prefs.edit().putLong("last_check", now).apply()
        Thread {
            val release = runCatching { UpdateChecker.findNewerRelease(installedVersionCode()) }.getOrNull()
            if (release != null) runOnUiThread { if (!isFinishing) confirmAndDownload(release) }
        }.start()
    }

    private fun installedVersionCode(): Int =
        PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0)).toInt()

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
            val result = runCatching { UpdateChecker.findNewerRelease(installedVersionCode()) }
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
        val now = System.currentTimeMillis()
        val from = startOfDay(now)
        dateText.text = dateHeaderFormat.format(now).replaceFirstChar { it.titlecase(Locale("ru")) }

        val diag = StringBuilder()
        try {
            val sources = ScheduleRepository.calendarSources(this)
            diag.append("КАЛЕНДАРИ НА ТЕЛЕФОНЕ (${sources.size}):\n")
            for (s in sources) {
                diag.append("• ${s.displayName} | ${s.accountName} (${s.accountType}) ")
                diag.append(if (s.visible) "видим" else "скрыт")
                diag.append(if (s.syncEvents) ", синхр." else ", БЕЗ синхр.")
                diag.append("\n")
            }
            diag.append("\n")

            val lessons = ScheduleRepository.eventsBetween(this, from, from + 7 * DAY_MS)
            fillLessons(todayList, lessons.filter { it.start in from until from + DAY_MS }, "Сегодня уроков нет")
            fillWeek(lessons, from)

            diag.append("СОБЫТИЙ ПО ДНЯМ (всего ${lessons.size}):\n")
            for (d in 0 until 7) {
                val dayStart = from + d * DAY_MS
                val count = lessons.count { it.start >= dayStart && it.start < dayStart + DAY_MS }
                diag.append("${diagDayFormat.format(dayStart)} — $count\n")
            }
        } catch (e: SecurityException) {
            showMessage(todayList, "Нет доступа к календарю.")
            weekList.removeAllViews()
            diag.append("Нет доступа к календарю.")
        }

        diagText.text = diag.toString()
        ScheduleWidget.refreshAll(this)
    }

    /** Rest of the week after today, grouped by day. */
    private fun fillWeek(lessons: List<Lesson>, from: Long) {
        weekList.removeAllViews()
        var any = false
        for (d in 1 until 7) {
            val dayStart = from + d * DAY_MS
            val dayLessons = lessons.filter { it.start >= dayStart && it.start < dayStart + DAY_MS }
            if (dayLessons.isEmpty()) continue
            any = true
            weekList.addView(dayHeader(dayFormat.format(dayStart)))
            dayLessons.forEach { weekList.addView(lessonRow(it)) }
        }
        if (!any) showMessage(weekList, "На остальные дни уроков нет")
    }

    private fun fillLessons(container: LinearLayout, lessons: List<Lesson>, emptyText: String) {
        container.removeAllViews()
        if (lessons.isEmpty()) {
            showMessage(container, emptyText)
            return
        }
        lessons.forEach { container.addView(lessonRow(it)) }
    }

    private fun lessonRow(lesson: Lesson): View {
        val row = LayoutInflater.from(this).inflate(R.layout.lesson_item, null, false)
        row.findViewById<TextView>(R.id.time_text).text =
            "${timeFormat.format(lesson.start)}\n${timeFormat.format(lesson.end)}"
        row.findViewById<TextView>(R.id.lesson_title).text = lesson.title
        val location = row.findViewById<TextView>(R.id.lesson_location)
        if (lesson.location.isNullOrBlank()) {
            location.visibility = View.GONE
        } else {
            location.text = lesson.location
        }
        return row
    }

    private fun dayHeader(label: String): TextView = TextView(this).apply {
        text = label
        setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun showMessage(container: LinearLayout, message: String) {
        container.removeAllViews()
        container.addView(TextView(this).apply {
            text = message
            textSize = 15f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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
