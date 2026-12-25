package com.skintclub.odyssey.club

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** The website has no radio audio to play for an episode. */
class NoRadioVersionException(contentId: String) : IOException("$contentId isn't free to listen to right now")

/** One of the radio episodes [AIOClient.fetchAiredRadio] lists. */
data class RadioEpisode(
    val id: String = "",
    val name: String = "",
    @SerializedName("short_name") val shortName: String? = null,
    val description: String? = null,
    @SerializedName("thumbnail_small") val thumbnailSmall: String? = null,
    @SerializedName("thumbnail_medium") val thumbnailMedium: String? = null,
    @SerializedName("media_length") val mediaLength: Long? = null,
    /** When it last aired, as an ISO date-time ("2026-10-24T00:00:00.000Z"). */
    @SerializedName("recent_air_date") val recentAirDate: String? = null,
)

/**
 * The club's API without logging in, like adventuresinodyssey-py's AIOClient: what the website
 * shows anyone, such as the episodes aired on the radio in the last few days (free to listen
 * to), every album and other grouping, and each episode's page with its promo clip. Every
 * request only needs the `x-experience-name` header.
 */
object AIOClient {
    private const val API_BASE = "https://fotf.my.site.com/aio/services/apexrest/v1/"
    private const val EXPERIENCE_NAME = "Adventures In Odyssey"

    /** How long a radio episode's download URL is reused. The club signs them for about a day. */
    private const val DOWNLOAD_URL_MAX_AGE_MS = 30 * 60 * 1000L

    private val client by lazy { OkHttpClient() }
    private val gson = Gson()
    private val downloadUrls = ConcurrentHashMap<String, Pair<String, Long>>()

    private class SearchResponse(val results: List<RadioEpisode>?)

    private class ContentResponse(@SerializedName("download_url") val downloadUrl: String?)

    private class GroupingsPage(
        val metadata: GroupingsPageMetadata?,
        val contentGroupings: List<ClubGrouping>?,
    )

    private class GroupingsPageMetadata(val totalPageCount: Int?)

    private val promoUrls = ConcurrentHashMap<String, Pair<String, Long>>()

    /** Every content grouping (albums, series, collections...) as the club lists them to anyone,
     * like adventuresinodyssey-py's `cache_content_groupings`. The same shape the logged-in
     * request returns, without anything of a profile's own (its playlists, likes, progress). */
    suspend fun fetchContentGroupings(): List<ClubGrouping> {
        val all = mutableListOf<ClubGrouping>()
        var page = 1
        var totalPages = 1
        while (page <= totalPages) {
            val body = gson.toJson(
                mapOf("community" to "Adventures in Odyssey", "pageNumber" to page, "pageSize" to 300),
            )
            val response = gson.fromJson(post(API_BASE + "contentgrouping/search", body), GroupingsPage::class.java)
            all += response?.contentGroupings.orEmpty()
            if (page == 1) totalPages = response?.metadata?.totalPageCount ?: 1
            page++
        }
        return all
    }

    /** A content item's page as the website shows it to anyone (adventuresinodyssey-py's
     * `fetch_content` with the "promo" page type): its details, plus a 30-second promo clip as
     * the download URL instead of the episode itself. The raw JSON, for
     * [ClubClient.getContentDetails] to read like its own. */
    suspend fun fetchPromoContentJson(contentId: String): String {
        val url = (API_BASE + "content/$contentId").toHttpUrl().newBuilder()
            .addQueryParameter("tag", "true")
            .addQueryParameter("series", "true")
            .addQueryParameter("recommendations", "true")
            .addQueryParameter("player", "true")
            .addQueryParameter("parent", "true")
            .build()
        val json = get(url.toString())
        gson.fromJson(json, ContentResponse::class.java)?.downloadUrl?.takeIf { it.isNotBlank() }?.let {
            promoUrls[contentId] = it to System.currentTimeMillis()
        }
        return json
    }

    /** A freshly signed URL for the content [contentId]'s 30-second promo clip, which anyone
     * can listen to. */
    suspend fun fetchPromoDownloadUrl(contentId: String): String {
        promoUrls[contentId]?.let { (url, fetchedAt) ->
            if (System.currentTimeMillis() - fetchedAt < DOWNLOAD_URL_MAX_AGE_MS) return url
        }
        fetchPromoContentJson(contentId)
        return promoUrls[contentId]?.first ?: throw IOException("$contentId has no promo to play")
    }

    /** The [count] most recently aired radio episodes, newest first, as the website's radio
     * page lists them. These are the ones anyone can listen to. */
    suspend fun fetchAiredRadio(count: Int = 5): List<RadioEpisode> {
        val url = (API_BASE + "content/search").toHttpUrl().newBuilder()
            .addQueryParameter("content_type", "Audio")
            .addQueryParameter("content_subtype", "Episode")
            .addQueryParameter("community", EXPERIENCE_NAME)
            .addQueryParameter("orderby", "Recent_Air_Date__c DESC")
            .addQueryParameter("pagenum", "1")
            .addQueryParameter("pagecount", count.toString())
            .addQueryParameter("radio_page_type", "aired")
            .build()
        val response = gson.fromJson(get(url.toString()), SearchResponse::class.java)
        return response?.results.orEmpty().filter { it.id.isNotBlank() }
    }

    /** A freshly signed URL for the radio episode [contentId]'s audio, as the website's player
     * gets it. Only works while the episode is one of the free ones. */
    suspend fun fetchRadioDownloadUrl(contentId: String): String {
        downloadUrls[contentId]?.let { (url, fetchedAt) ->
            if (System.currentTimeMillis() - fetchedAt < DOWNLOAD_URL_MAX_AGE_MS) return url
        }
        val url = (API_BASE + "content/$contentId").toHttpUrl().newBuilder()
            .addQueryParameter("player", "true")
            .addQueryParameter("radio_page_type", "aired")
            .build()
        val downloadUrl = gson.fromJson(get(url.toString()), ContentResponse::class.java)?.downloadUrl
            ?.takeIf { it.isNotBlank() }
            ?: throw NoRadioVersionException(contentId)
        downloadUrls[contentId] = downloadUrl to System.currentTimeMillis()
        return downloadUrl
    }

    /** Forgets every signed URL, so the next request fetches new ones. */
    fun invalidateSignedUrls() {
        downloadUrls.clear()
        promoUrls.clear()
    }

    private suspend fun post(url: String, json: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("x-experience-name", EXPERIENCE_NAME)
            .post(json.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            response.body?.string() ?: throw IOException("Empty response for $url")
        }
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("x-experience-name", EXPERIENCE_NAME)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            response.body?.string() ?: throw IOException("Empty response for $url")
        }
    }
}
