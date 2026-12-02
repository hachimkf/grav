package com.grav.app

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A GitHub release that carries an installable APK. */
data class AppRelease(val tag: String, val version: String, val notes: String, val apkUrl: String, val sizeBytes: Long)

/** True when [remote] (e.g. "v0.3.0" or "0.3") is a higher dotted version than [local]. Non-numeric parts are ignored. */
fun isNewerVersion(remote: String, local: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V").split('.', '-', '+')
        .map { it.takeWhile(Char::isDigit) }.takeWhile { it.isNotEmpty() }.map { it.toInt() }
    val r = parts(remote); val l = parts(local)
    if (r.isEmpty()) return false
    for (i in 0 until maxOf(r.size, l.size)) {
        val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
        if (a != b) return a > b
    }
    return false
}

/**
 * Manual, user-initiated updates from public GitHub Releases.
 * Network is used only when the user taps "Check for updates"; no readings or identifiers are sent.
 * Android itself refuses an update APK signed with a different key, and [verify] rejects other packages or downgrades.
 */
object AppUpdater {
    private const val API = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"
    private val allowedHosts = setOf("github.com", "api.github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

    private fun open(url: String): HttpURLConnection {
        val u = URL(url)
        require(u.protocol == "https" && u.host in allowedHosts) { "Unexpected update host" }
        return (u.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000; readTimeout = 30_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "GRAV-Android")
            instanceFollowRedirects = false
        }
    }

    /** Follows GitHub's download redirects manually so every hop stays on an allowed https host. */
    private fun connect(url: String): HttpURLConnection {
        var next = url
        repeat(5) {
            val c = open(next)
            val code = c.responseCode
            if (code in 300..399) { next = c.getHeaderField("Location") ?: error("Missing redirect"); c.disconnect() } else return c
        }
        error("Too many redirects")
    }

    /** Latest release with an .apk asset, or null when the repository has no published release yet. */
    suspend fun latest(): AppRelease? = withContext(Dispatchers.IO) {
        val c = connect(API)
        try {
            if (c.responseCode == 404) return@withContext null
            check(c.responseCode == 200) { "GitHub responded ${c.responseCode}" }
            val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val assets = json.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
                ?: return@withContext null
            val tag = json.getString("tag_name")
            AppRelease(tag, tag.removePrefix("v"), json.optString("body").take(600), apk.getString("browser_download_url"), apk.optLong("size"))
        } finally { c.disconnect() }
    }

    suspend fun download(context: Context, release: AppRelease, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val target = File(dir, "grav-${release.version}.apk")
        val c = connect(release.apkUrl)
        try {
            check(c.responseCode == 200) { "Download failed (${c.responseCode})" }
            val total = c.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            c.inputStream.use { input -> target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024); var done = 0L
                while (true) {
                    val n = input.read(buffer); if (n < 0) break
                    out.write(buffer, 0, n); done += n
                    if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            } }
        } finally { c.disconnect() }
        verify(context, target)
        target
    }

    /** Rejects files that are not a newer build of this same app. */
    private fun verify(context: Context, apk: File) {
        val pm = context.packageManager
        val archive = pm.getPackageArchiveInfo(apk.path, 0) ?: run { apk.delete(); error("Downloaded file is not a valid app") }
        val installed = pm.getPackageInfo(context.packageName, 0)
        val newCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else @Suppress("DEPRECATION") archive.versionCode.toLong()
        val oldCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else @Suppress("DEPRECATION") installed.versionCode.toLong()
        if (archive.packageName != context.packageName || newCode <= oldCode) { apk.delete(); error("This download is not a newer GRAV build") }
    }

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Hands the verified APK to the system installer; the user confirms there. Existing readings are kept by Android's update install. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.exports", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
