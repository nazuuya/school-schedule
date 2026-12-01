package com.example.schedule

import android.app.ActivityManager
import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Recognition model files from Hugging Face. Downloaded once into the app's files and reused.
 * Phones with at least 7 GB of RAM get the larger quantization.
 */
object Models {
    private const val BASE = "https://huggingface.co/Qwen/Qwen3-VL-2B-Instruct-GGUF/resolve/main/"
    private const val LARGE_RAM_BYTES = 7_000_000_000L
    private const val REPORT_EVERY_BYTES = 1_000_000L

    fun totalMemory(context: Context): Long {
        val info = ActivityManager.MemoryInfo()
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        return info.totalMem
    }

    /** Model file and its vision projector, chosen by the device memory. */
    fun filesFor(totalMemory: Long): List<String> =
        if (totalMemory >= LARGE_RAM_BYTES) {
            listOf("Qwen3VL-2B-Instruct-Q8_0.gguf", "mmproj-Qwen3VL-2B-Instruct-F16.gguf")
        } else {
            listOf("Qwen3VL-2B-Instruct-Q4_K_M.gguf", "mmproj-Qwen3VL-2B-Instruct-Q8_0.gguf")
        }

    fun dir(context: Context): File = File(context.filesDir, "models").apply { mkdirs() }

    fun isReady(context: Context, names: List<String>): Boolean =
        names.all { File(dir(context), it).exists() }

    /**
     * Downloads the files that are missing. Each file is written to a .part name first,
     * so an interrupted download never looks complete. onProgress(file, done, total) is
     * called about every megabyte. Blocking: call off the UI thread.
     */
    fun download(context: Context, names: List<String>, onProgress: (String, Long, Long) -> Unit) {
        val target = dir(context)
        for (name in names) {
            val file = File(target, name)
            if (file.exists()) continue
            val conn = URL(BASE + name).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            try {
                if (conn.responseCode != 200) error("Не удалось скачать $name: ${conn.responseCode}")
                val size = conn.contentLengthLong
                check(size <= 0 || target.usableSpace > size) { "Мало места на телефоне для $name" }
                val part = File(target, "$name.part")
                conn.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var reported = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            if (done - reported >= REPORT_EVERY_BYTES) {
                                reported = done
                                onProgress(name, done, size)
                            }
                        }
                        onProgress(name, done, size)
                    }
                }
                check(size <= 0 || part.length() == size) { "Файл $name скачан не полностью" }
                check(part.renameTo(file)) { "Не удалось сохранить $name" }
            } finally {
                conn.disconnect()
            }
        }
    }
}
