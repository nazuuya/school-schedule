package com.example.schedule

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the latest GitHub release, downloads its APK and hands it to the system installer.
 * Release tags look like "v12" and the APK is signed with the same key, so updates install in place.
 */
object UpdateChecker {

    private const val LATEST_URL =
        "https://api.github.com/repos/nazuuya/school-schedule/releases/latest"

    class Release(val tag: String, val runNumber: Int, val apkUrl: String)

    /** Returns the newer release, or null if this build is already the latest. Blocking: call off the UI thread. */
    fun findNewerRelease(currentVersionCode: Int): Release? {
        val conn = URL(LATEST_URL).openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        try {
            if (conn.responseCode != 200) error("GitHub ответил ${conn.responseCode}")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val tag = json.getString("tag_name")
            val runNumber = tag.removePrefix("v").toIntOrNull() ?: error("Непонятный тег $tag")
            if (runNumber <= currentVersionCode) return null

            val assets = json.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.getString("name")
                if (name.endsWith(".apk")) {
                    return Release(tag, runNumber, asset.getString("browser_download_url"))
                }
            }
            error("В релизе $tag нет APK")
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads the APK into the app cache. Blocking: call off the UI thread. */
    fun download(context: Context, release: Release): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, "update-${release.tag}.apk")
        if (target.exists() && target.length() > 0) return target  // already downloaded, skip traffic
        dir.listFiles()?.forEach { it.delete() }  // drop older APKs to free space

        val part = File(dir, "download.part")
        val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true
        try {
            if (conn.responseCode != 200) error("Не удалось скачать APK: ${conn.responseCode}")
            conn.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
        } finally {
            conn.disconnect()
        }
        check(part.renameTo(target)) { "Не удалось сохранить APK" }
        return target
    }

    /** Whether the user has allowed this app to install packages (Android 8+). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Settings screen where the user allows installs from this app. */
    fun unknownSourcesSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))

    /** Opens the system installer for the downloaded APK. */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
