package com.example.schedule

import android.app.ActivityManager
import android.graphics.BitmapFactory
import android.widget.ScrollView
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var dateText: TextView
    private lateinit var todayList: LinearLayout
    private lateinit var weekList: LinearLayout
    private lateinit var scheduleInput: EditText
    private lateinit var bellsInput: EditText
    private lateinit var saveButton: Button
    private lateinit var updateButton: Button
    private lateinit var ocrButton: Button
    private lateinit var modelButton: Button
    private lateinit var modelProgress: ProgressBar
    private lateinit var modelStatus: TextView

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { recognizePhoto(it) }
    }

    private val dateHeaderFormat = SimpleDateFormat("EEEE, d MMMM", Locale("ru"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dateText = findViewById(R.id.date_text)
        todayList = findViewById(R.id.today_list)
        weekList = findViewById(R.id.week_list)
        scheduleInput = findViewById(R.id.schedule_input)
        bellsInput = findViewById(R.id.bells_input)
        saveButton = findViewById(R.id.save_button)
        updateButton = findViewById(R.id.update_button)
        ocrButton = findViewById(R.id.ocr_button)
        ocrButton.setOnClickListener { pickImage.launch("image/*") }
        modelButton = findViewById(R.id.model_button)
        modelProgress = findViewById(R.id.model_progress)
        modelStatus = findViewById(R.id.model_status)
        modelButton.setOnClickListener { downloadModel() }
        if (Models.isReady(this, Models.filesFor(Models.totalMemory(this)))) {
            modelStatus.text = "Модель скачана"
        }

        scheduleInput.setText(Schedule.asText(this))
        bellsInput.setText(Schedule.bellsText(this))
        showDeviceMemory()
        saveButton.setOnClickListener { saveSchedule() }
        updateButton.setOnClickListener { checkForUpdate() }

        listOf(R.id.nav_today, R.id.nav_week, R.id.nav_settings).forEach { id ->
            findViewById<View>(id).setOnClickListener { showTab(id) }
        }
        showTab(R.id.nav_today)
        // First start: nothing is entered yet, so open the settings where it is entered.
        if (Schedule.load(this).isEmpty()) {
            showTab(R.id.nav_settings)
            Toast.makeText(this, "Введите расписание и звонки", Toast.LENGTH_LONG).show()
        }
        loadSchedule()
    }

    override fun onResume() {
        super.onResume()
        loadSchedule()
        autoCheckForUpdate()
    }

    private fun showTab(itemId: Int) {
        findViewById<View>(R.id.pane_today).visibility = visibleIf(itemId == R.id.nav_today)
        findViewById<View>(R.id.pane_week).visibility = visibleIf(itemId == R.id.nav_week)
        findViewById<View>(R.id.pane_settings).visibility = visibleIf(itemId == R.id.nav_settings)
        for (id in listOf(R.id.nav_today, R.id.nav_week, R.id.nav_settings)) {
            findViewById<View>(id).setBackgroundResource(if (id == itemId) R.drawable.nav_selected else 0)
        }
    }

    private fun visibleIf(show: Boolean): Int = if (show) View.VISIBLE else View.GONE

    /** Downloads the model that fits this phone's memory. Runs in the background. */
    private fun downloadModel() {
        val names = Models.filesFor(Models.totalMemory(this))
        if (Models.isReady(this, names)) {
            Toast.makeText(this, "Модель уже скачана", Toast.LENGTH_SHORT).show()
            return
        }
        modelButton.isEnabled = false
        modelProgress.progress = 0
        modelProgress.visibility = View.VISIBLE
        modelStatus.text = "Начинаю загрузку..."
        Thread {
            val result = runCatching {
                Models.download(this, names) { file, done, total ->
                    val mb = { bytes: Long -> String.format(Locale("ru"), "%.0f", bytes / 1_000_000.0) }
                    runOnUiThread {
                        if (total > 0) modelProgress.progress = (done * 100 / total).toInt()
                        modelStatus.text = "$file: ${mb(done)} из ${mb(total)} МБ"
                    }
                }
            }
            runOnUiThread {
                modelButton.isEnabled = true
                modelProgress.visibility = View.GONE
                result.onSuccess {
                    modelStatus.text = "Модель скачана"
                }.onFailure {
                    modelStatus.text = "Ошибка загрузки: ${it.message}"
                }
            }
        }.start()
    }

    /** Shows the recognized text for review; nothing is saved until the user does it. */
    private fun recognizePhoto(uri: Uri) {
        Toast.makeText(this, "Распознаю...", Toast.LENGTH_SHORT).show()
        Thread {
            val result = runCatching {
                val bitmap = requireNotNull(contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }) {
                    "Не удалось открыть картинку"
                }
                Ocr.recognize(this, bitmap)
            }
            runOnUiThread {
                result.onSuccess { text ->
                    AlertDialog.Builder(this)
                        .setTitle("Распознанный текст")
                        .setMessage(text.ifBlank { "Текст не найден" })
                        .setPositiveButton("В поле расписания") { _, _ -> scheduleInput.append("\n$text") }
                        .setNegativeButton("Закрыть", null)
                        .show()
                }.onFailure {
                    Toast.makeText(this, "Ошибка распознавания: ${it.message}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun saveSchedule() {
        val lessonText = scheduleInput.text.toString()
        val bellText = bellsInput.text.toString()
        val badLessons = Schedule.invalidScheduleLines(lessonText)
        val badBells = Schedule.invalidBellLines(bellText)
        // Nothing is saved while any line is wrong: a silently dropped lesson is worse than a message.
        if (badLessons.isNotEmpty() || badBells.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Не сохранено")
                .setMessage(
                    "Исправьте строки.\n" +
                        (if (badLessons.isNotEmpty()) "Расписание: ${badLessons.joinToString()}\n" else "") +
                        (if (badBells.isNotEmpty()) "Звонки: ${badBells.joinToString()}" else "")
                )
                .setPositiveButton("Понятно", null)
                .show()
            return
        }
        val lessons = Schedule.save(this, lessonText)
        val bells = Schedule.saveBells(this, bellText)
        Toast.makeText(this, "Сохранено: уроков $lessons, звонков $bells", Toast.LENGTH_SHORT).show()
        loadSchedule()
        ScheduleWidget.refreshAll(this)
    }

    /** Shows the device memory: it decides which recognition models will be offered here. */
    private fun showDeviceMemory() {
        val info = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        val gb = String.format(Locale("ru"), "%.1f", info.totalMem / 1_000_000_000.0)
        val line = TextView(this).apply {
            text = "Память устройства: $gb ГБ"
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
        }
        (findViewById<ScrollView>(R.id.pane_settings).getChildAt(0) as LinearLayout).addView(line, 1)
    }

    private fun loadSchedule() {
        val now = Calendar.getInstance()
        dateText.text = dateHeaderFormat.format(now.time).replaceFirstChar { it.titlecase(Locale("ru")) }
        val lessons = Schedule.load(this)
        val today = Schedule.weekdayOf(now)
        fillLessons(todayList, lessons.filter { it.weekday == today }, "Сегодня уроков нет")
        fillWeek(lessons)
    }

    /** Whole week, grouped by day. Days without lessons are skipped. */
    private fun fillWeek(lessons: List<Lesson>) {
        weekList.removeAllViews()
        for (day in 1..7) {
            val dayLessons = lessons.filter { it.weekday == day }.sortedBy { it.number }
            if (dayLessons.isEmpty()) continue
            weekList.addView(dayHeader(Schedule.DAY_TITLES[day - 1]))
            dayLessons.forEach { weekList.addView(lessonRow(it)) }
        }
        if (weekList.childCount == 0) showMessage(weekList, "Расписание пока не заполнено")
    }

    private fun fillLessons(container: LinearLayout, lessons: List<Lesson>, emptyText: String) {
        container.removeAllViews()
        if (lessons.isEmpty()) {
            showMessage(container, emptyText)
            return
        }
        lessons.sortedBy { it.number }.forEach { container.addView(lessonRow(it)) }
    }

    private fun lessonRow(lesson: Lesson): View {
        val row = LayoutInflater.from(this).inflate(R.layout.lesson_item, null, false)
        val bell = Schedule.bell(this, lesson.number)
        row.findViewById<TextView>(R.id.time_text).text =
            if (bell == null) "" else "${bell.first}\n${bell.second}"
        row.findViewById<TextView>(R.id.lesson_title).text = lesson.subject
        val room = row.findViewById<TextView>(R.id.lesson_location)
        if (lesson.room.isEmpty()) {
            room.visibility = View.GONE
        } else {
            room.text = "Кабинет ${lesson.room}"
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
}
