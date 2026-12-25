package com.skintclub.odyssey.playback

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToLong

/** Where the ads are in one airing of a radio episode. */
class RadioAds(
    /** The airing's file name on the CDN. Another airing can have other ads. */
    val airing: String,
    val durationMs: Long,
    val ads: List<Ad>,
) {
    data class Ad(val startMs: Long, val endMs: Long)
}

/**
 * What's known about the ads in radio episodes: timestamps for one airing of each, and what the
 * story sounds like around them, to find them in other airings (see [AdFinder]). Both are bundled
 * with the app, and updated from its GitHub repository.
 */
class RadioAdsStore(private val context: Context) {
    private val timestamps = UpdatedAsset(context, "radio_ads.json") { parseRadioAds(it) }
    private val fingerprints = UpdatedAsset(context, "ad_fingerprints.json") {
        JSONObject(it).apply { getJSONObject("episodes") }
    }

    /** Ads found in airings there are no timestamps for. */
    private val found by lazy {
        context.getSharedPreferences("found_radio_ads", Context.MODE_PRIVATE).also {
            // Another version of the app may find more, or bring better fingerprints.
            val appUpdated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            if (it.getLong(FOUND_BY, 0) != appUpdated) it.edit { clear().putLong(FOUND_BY, appUpdated) }
        }
    }

    /** The timestamps, by content id. */
    suspend fun radioAds(): Map<String, RadioAds> = withContext(Dispatchers.IO) { timestamps.read() }

    /** Every episode with a radio version, whether or not it has ads. */
    fun contentIds(): Set<String> = timestamps.read().keys

    /**
     * For each of [contentId]'s [ads], in the same order, the places it's known to have been, or
     * null if there are no fingerprints. The first is where it is in [ads], and any others are
     * from airings that had it at another point in the story.
     */
    suspend fun places(contentId: String, ads: RadioAds): List<List<AdPlace>>? =
        withContext(Dispatchers.IO) {
            val all = fingerprints.read()
            val episode = all.getJSONObject("episodes").optJSONArray(contentId)?.takeIf { it.length() == ads.ads.size }
                ?: return@withContext null
            val step = all.optInt("step", 1)
            val others = all.optJSONObject("other_airings")?.optJSONArray(contentId)
                ?.let { array -> List(array.length()) { array.getJSONObject(it) } }
                .orEmpty()
            ads.ads.mapIndexed { index, ad ->
                listOfNotNull(episode.getJSONObject(index).toPlace(ad, step)) +
                    others.filter { it.getInt("ad") == index }.mapNotNull { it.toPlace(it.toAd(), step) }
            }
        }

    private fun JSONObject.toPlace(ad: RadioAds.Ad, step: Int): AdPlace? {
        if (!has("before") || !has("after")) return null
        fun fingerprint(side: String) = unpackFingerprint(Base64.decode(getString(side), Base64.DEFAULT))
        return AdPlace(ad, fingerprint("before"), fingerprint("after"), step)
    }

    suspend fun foundAds(contentId: String, airing: String): List<RadioAds.Ad>? =
        withContext(Dispatchers.IO) {
            val saved = found.getString("$contentId/$airing", null) ?: return@withContext null
            val times = JSONArray(saved)
            List(times.length() / 2) { RadioAds.Ad(times.getLong(it * 2), times.getLong(it * 2 + 1)) }
        }

    fun saveFoundAds(contentId: String, airing: String, ads: List<RadioAds.Ad>) =
        found.edit { putString("$contentId/$airing", JSONArray(ads.flatMap { listOf(it.startMs, it.endMs) }).toString()) }

    /** Gets newer files from GitHub, checking at most once a day. Returns whether there were any. */
    suspend fun update(): Boolean =
        withContext(Dispatchers.IO) {
            val updated = listOf(timestamps, fingerprints).count { it.update() } > 0
            // They may be findable now, or better.
            if (updated) found.edit { found.all.keys.filter { it != FOUND_BY }.forEach(::remove) }
            updated
        }

    private fun parseRadioAds(json: String): Map<String, RadioAds> {
        val episodes = JSONObject(json)
        return episodes.keys().asSequence().associateWith { id ->
            val episode = episodes.getJSONObject(id)
            val ads = episode.getJSONArray("ads")
            RadioAds(
                airing = episode.getString("airing"),
                durationMs = episode.getDouble("duration").secondsToMs(),
                ads = List(ads.length()) { ads.getJSONObject(it).toAd() },
            )
        }
    }

    private fun JSONObject.toAd() = RadioAds.Ad(getDouble("start").secondsToMs(), getDouble("end").secondsToMs())

    private fun Double.secondsToMs() = (this * 1000).roundToLong()

    private companion object {
        /** When the app that found the ads was installed. */
        const val FOUND_BY = "found_by"
    }
}

/** The asset [name], replaced by its latest version on GitHub once that's been downloaded. */
private class UpdatedAsset<T>(
    private val context: Context,
    private val name: String,
    private val parse: (String) -> T,
) {
    private val file = context.filesDir.resolve(name)
    private val etag = context.filesDir.resolve("$name.etag")

    fun read(): T {
        // An app update brings a newer one than was downloaded before it.
        val appUpdated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        if (file.lastModified() > appUpdated) {
            runCatching { return parse(file.readText()) }.onFailure { Timber.w(it, "Couldn't read the downloaded $name") }
        }
        return parse(context.assets.open(name).bufferedReader().use { it.readText() })
    }

    fun update(): Boolean {
        if (System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS) return false
        val connection = (URL(REPOSITORY_ASSETS + name).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            if (file.exists() && etag.exists()) setRequestProperty("If-None-Match", etag.readText())
        }
        try {
            if (connection.responseCode == HttpURLConnection.HTTP_NOT_MODIFIED) {
                file.setLastModified(System.currentTimeMillis())
                return false
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("GitHub answered ${connection.responseCode} for $name")
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            // Parsed first, so a bad download never replaces a good one.
            parse(text)
            val partial = context.filesDir.resolve("$name.part")
            partial.writeText(text)
            etag.delete()
            if (!partial.renameTo(file)) error("Couldn't save $file")
            connection.getHeaderField("ETag")?.let(etag::writeText)
            return true
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val REPOSITORY_ASSETS = "https://raw.githubusercontent.com/tacokev/Odyssium/dev/app/src/main/assets/"
        const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
    }
}
