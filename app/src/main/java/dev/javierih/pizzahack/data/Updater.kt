package dev.javierih.pizzahack.data

import android.content.Context
import dev.javierih.pizzahack.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A GitHub release that carries an installable APK. */
data class Release(val version: String, val apkUrl: String, val notes: String)

/** Checks GitHub releases for a newer build and downloads its APK. */
object Updater {
    /** Parses the GitHub "latest release" JSON; null if it has no APK asset. */
    fun parseRelease(json: String): Release? = runCatching {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val assets = o.optJSONArray("assets") ?: return null
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) } ?: return null
        Release(
            version = o.getString("tag_name").trim().removePrefix("v").removePrefix("V"),
            apkUrl = apk.getString("browser_download_url"),
            notes = o.optString("body").trim(),
        )
    }.getOrNull()

    /** True if [remote] is a higher dotted version than [local] ("0.10" > "0.9", "1.0" == "1"). */
    fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").split('.', '-')
            .map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val r = parts(remote); val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }; val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** The latest release if it is newer than [current], else null. Throws on network errors. */
    suspend fun check(current: String): Release? = withContext(Dispatchers.IO) {
        val c = URL(BuildConfig.UPDATE_URL).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "pizzahack-android")
            if (c.responseCode == 404) return@withContext null // no releases yet
            val body = c.inputStream.bufferedReader().use { it.readText() }
            parseRelease(body)?.takeIf { isNewer(it.version, current) }
        } finally { c.disconnect() }
    }

    /** Downloads the release APK into the cache dir, reporting progress in 0..1. */
    suspend fun download(ctx: Context, r: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val out = File(ctx.cacheDir, "update.apk")
        val c = URL(r.apkUrl).openConnection() as HttpURLConnection // follows GitHub's redirect to its CDN
        try {
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "pizzahack-android")
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        output.write(buf, 0, n); done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
        } finally { c.disconnect() }
        out
    }
}
