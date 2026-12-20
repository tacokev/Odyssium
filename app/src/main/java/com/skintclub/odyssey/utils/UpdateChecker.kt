package com.skintclub.odyssey.utils

import com.google.gson.JsonParser
import com.skintclub.odyssey.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** A release on the app's GitHub page. [apkUrl] is its attached APK, if it has one. */
data class AppRelease(
    val version: String,
    val name: String,
    val notes: String,
    val pageUrl: String,
    val apkUrl: String?,
)

/** Checks the app's GitHub releases for a newer version than the one running. */
object UpdateChecker {
    private const val LATEST_RELEASE_URL = "https://api.github.com/repos/tacokev/Odyssium/releases/latest"

    /** How long the launch check waits before asking GitHub again. */
    const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /** The latest release. Throws when GitHub can't be reached or answers with an error. */
    suspend fun latestRelease(): AppRelease = withContext(Dispatchers.IO) {
        val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Odyssium-Android")
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                error("GitHub answered ${connection.responseCode}")
            }
            val json = JsonParser.parseString(connection.inputStream.bufferedReader().use { it.readText() }).asJsonObject
            val tag = json.get("tag_name").asString
            val pageUrl = json.get("html_url").asString
            val apk = json.getAsJsonArray("assets")
                ?.map { it.asJsonObject }
                ?.firstOrNull { it.get("name").asString.endsWith(".apk", ignoreCase = true) }
            AppRelease(
                version = tag.removePrefix("v").removePrefix("V"),
                name = json.get("name")?.takeUnless { it.isJsonNull }?.asString?.takeIf { it.isNotBlank() } ?: tag,
                notes = json.get("body")?.takeUnless { it.isJsonNull }?.asString.orEmpty().trim(),
                pageUrl = pageUrl,
                apkUrl = apk?.get("browser_download_url")?.asString,
            )
        } finally {
            connection.disconnect()
        }
    }

    /** Whether [release] is newer than this build. */
    fun isNewer(release: AppRelease, currentVersion: String = BuildConfig.VERSION_NAME): Boolean =
        compareVersions(release.version, currentVersion) > 0

    /** Compares dotted versions number by number ("1.10" > "1.9", "1.3" == "1.3.0"); anything
     * after a dash or plus (a "-beta" suffix) is ignored. */
    fun compareVersions(a: String, b: String): Int {
        fun parts(version: String) = version.substringBefore('-').substringBefore('+')
            .split('.').map { part -> part.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val left = parts(a)
        val right = parts(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }
}
