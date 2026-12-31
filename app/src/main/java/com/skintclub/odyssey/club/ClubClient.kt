package com.skintclub.odyssey.club

import android.content.Context
import android.util.Base64
import androidx.datastore.preferences.core.edit
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.skintclub.odyssey.constants.AutoLoginKey
import com.skintclub.odyssey.constants.ClubAccessTokenKey
import com.skintclub.odyssey.constants.ClubContentGroupingsCacheKey
import com.skintclub.odyssey.constants.ClubContentGroupingsViewerKey
import com.skintclub.odyssey.constants.ClubLastPinKey
import com.skintclub.odyssey.constants.ClubLastViewerIdKey
import com.skintclub.odyssey.constants.ClubMembershipExpiresKey
import com.skintclub.odyssey.constants.ClubPinKey
import com.skintclub.odyssey.constants.ClubRefreshTokenKey
import com.skintclub.odyssey.constants.ClubProfileNameKey
import com.skintclub.odyssey.constants.ClubProfilePictureKey
import com.skintclub.odyssey.constants.ClubViewerIdKey
import com.skintclub.odyssey.constants.LoggedOutLikesKey
import com.skintclub.odyssey.playback.ODYSSEY_MEDIA_HOST
import com.skintclub.odyssey.viewmodels.albumNumberOf
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.utils.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ClubProfile(
    @SerializedName("viewer_id") val viewerId: String = "",
    val username: String = "",
    @SerializedName("hasPIN") val hasPin: Boolean = false,
    @SerializedName("profile_picture") val profilePictureUrl: String? = null,
)

private data class ClubMembershipStatus(
    @SerializedName("membership_expires") val membershipExpires: String? = null,
)

private data class ClubViewerMetadata(
    val membershipStatus: ClubMembershipStatus? = null,
)

data class ClubTag(
    @SerializedName("topic_id") val topicId: String? = null,
    val name: String? = null,
)

/** The selected profile's progress on a content item: [status] "New", "In Progress" or
 * "Complete", [current] in milliseconds, and [timestamp] (ISO, UTC) when it was last saved. */
data class ClubProgress(
    val status: String? = null,
    @SerializedName("current_progress") val current: Long = 0,
    @SerializedName("content_activity_time_stamp") val timestamp: String? = null,
)

data class ClubContent(
    val id: String = "",
    val type: String = "",
    val subtype: String? = null,
    val name: String = "",
    @SerializedName("short_name") val shortName: String? = null,
    val description: String? = null,
    @SerializedName("thumbnail_small") val thumbnailSmall: String? = null,
    @SerializedName("thumbnail_medium") val thumbnailMedium: String? = null,
    @SerializedName("media_variant") val mediaVariant: String? = null,
    @SerializedName("media_length") val mediaLength: Long = 0,
    @SerializedName("download_url") val downloadUrl: String? = null,
    @SerializedName("album_name") val albumName: String? = null,
    @SerializedName("last_published_date") val lastPublishedDate: String? = null,
    val progress: ClubProgress? = null,
    @SerializedName("is_bookmarked") val isBookmarked: Boolean = false,
    val tags: List<ClubTag> = emptyList(),
)

/** A character featured in a content item ("characters" on its detail). */
data class ClubCharacter(
    val id: String? = null,
    val name: String? = null,
    @SerializedName("thumbnail_small") val thumbnailSmall: String? = null,
    @SerializedName("thumbnail_medium") val thumbnailMedium: String? = null,
)

/** A crew member credited on a content item ("authors" on its detail) - director, writer, ... */
data class ClubCrewMember(
    val name: String? = null,
    val role: String? = null,
)

/** The parts of a content item's full detail (`content/{id}`) the app uses: its streaming
 * URL for "Content request" playback, and everything the episode details page shows. */
data class ClubContentDetails(
    val id: String = "",
    val type: String? = null,
    val subtype: String? = null,
    val name: String? = null,
    @SerializedName("short_name") val shortName: String? = null,
    val description: String? = null,
    @SerializedName("thumbnail_small") val thumbnailSmall: String? = null,
    @SerializedName("thumbnail_medium") val thumbnailMedium: String? = null,
    @SerializedName("thumbnail_large") val thumbnailLarge: String? = null,
    @SerializedName("last_published_date") val lastPublishedDate: String? = null,
    /** An Article's HTML body; [contentBodyHtml] is an older rendering, used when it's empty. */
    @SerializedName("content_body") val contentBody: String? = null,
    @SerializedName("content_body_html") val contentBodyHtml: String? = null,
    @SerializedName("download_url") val downloadUrl: String? = null,
    @SerializedName("air_date") val airDate: String? = null,
    val characters: List<ClubCharacter>? = null,
    val authors: List<ClubCrewMember>? = null,
    val tags: List<ClubTag>? = null,
    @SerializedName("long_theme") val longTheme: String? = null,
    @SerializedName("bible_verse") val bibleVerse: String? = null,
    /** HTML. */
    val devotional: String? = null,
    val recommendations: List<ClubContent>? = null,
    /** The response body this was parsed from, for the details page's "View response". Not a
     * JSON field ([Transient] keeps Gson from looking for one). */
    @Transient val rawJson: String? = null,
)

data class ClubGrouping(
    val id: String = "",
    val type: String = "",
    val name: String = "",
    // Present only on playlists a viewer created themselves (as opposed to e.g. official
    // "Playlist"-type groupings), used to sort those to the top of the playlist picker.
    @SerializedName("viewer_id") val viewerId: String? = null,
    val description: String? = null,
    @SerializedName("full_description") val fullDescription: String? = null,
    @SerializedName("imageURL") val imageUrl: String? = null,
    @SerializedName("total_runtime") val totalRuntime: Long = 0,
    @SerializedName("is_bookmarked") val isBookmarked: Boolean = false,
    @SerializedName("is_editable") val isEditable: Boolean = false,
    @SerializedName("contentList") val contentList: List<ClubContent> = emptyList(),
    // The API returns this as either a number or a string depending on endpoint, so it's kept
    // as a raw JsonElement and normalized by [toYearStringOrNull] where it's actually used.
    @SerializedName("album_copyright_year") val albumCopyrightYear: JsonElement? = null,
)

/** A "Playlist"-type grouping as offered to the randomizer's blacklist/whitelist picker and
 * the Playlists tab. */
data class ClubPlaylistOption(
    val id: String,
    val name: String,
    val isUserCreated: Boolean,
    val imageUrl: String?,
    val episodeCount: Int,
) {
    /** Made in the app and kept on this device, rather than on the club. */
    val isLocal: Boolean get() = isLocalPlaylistId(id)
}

private data class ClubProfilesResponse(
    val profiles: List<ClubProfile> = emptyList(),
    val metadata: ClubViewerMetadata? = null,
)

private data class ClubArticleBody(
    @SerializedName("content_body") val contentBody: String? = null,
    @SerializedName("content_body_html") val contentBodyHtml: String? = null,
)

/** The reply to a progress update: status "Success", or "Error" with why it was skipped. */
private data class ClubProgressUpdateResponse(
    val status: String? = null,
    val error: String? = null,
)

private data class ClubGroupingsPageMetadata(val totalPageCount: Int = 1)

/** One page of a `content/search` - the endpoint behind the club site's own content-type pages
 * (Animations, Video Podcasts, ...). */
/** One of the club's home page banners: a 960x400 image, and where tapping it goes (a path
 * on the club's web app like "/content/{id}", or a full URL). */
data class ClubBanner(
    val id: String = "",
    @SerializedName("imageUrl") val imageUrl: String? = null,
    val hyperlink: String? = null,
)

/** The full address this banner opens, or null if it doesn't open anything. */
val ClubBanner.url: String?
    get() = hyperlink?.trim()?.takeIf { it.isNotEmpty() }?.let { if (it.startsWith("/")) "https://$CLUB_WEB_HOST$it" else it }

/** Whether this banner opens a badge on the club's site (/badges/{id}). */
val ClubBanner.isBadge: Boolean
    get() = url?.toHttpUrlOrNull()?.let {
        it.host.equals(CLUB_WEB_HOST, ignoreCase = true) && it.pathSegments.first().equals("badges", ignoreCase = true)
    } == true

private data class ClubViewerHome(val carousel: List<ClubBanner>? = null)

private data class ClubContentSearchPage(
    @SerializedName("results") val results: List<ClubContent>? = null,
    @SerializedName("total_pages") val totalPages: Int = 1,
)

/** The playback fields of a single content item. */
private data class ClubPlaybackDetail(
    @SerializedName("stream_url") val streamUrl: String? = null,
    @SerializedName("download_url") val downloadUrl: String? = null,
    @SerializedName("signed_cookie") val signedCookie: String? = null,
    @SerializedName("is_bookmarked") val isBookmarked: Boolean? = null,
)

/**
 * Where a video streams from. The club site plays [streamUrl] (HLS) when there is one and
 * [downloadUrl] (a single file) otherwise, authorizing every request - the HLS playlist and each
 * of its segments alike - with the CloudFront cookies in [cookieHeader], valid until
 * [expiresAtMillis]. [isBookmarked] is whether the profile likes it, if the club says.
 */
data class ClubVideoSource(
    val streamUrl: String?,
    val downloadUrl: String?,
    val cookieHeader: String?,
    val expiresAtMillis: Long,
    val isBookmarked: Boolean? = null,
)

private data class ClubGroupingsPageResponse(
    val metadata: ClubGroupingsPageMetadata? = null,
    val contentGroupings: List<ClubGrouping> = emptyList(),
)

/** Whether [content] is offered for audio playback: only audio. Videos have their own
 * player (see the Videos section); articles and the rest never play. */
fun isPlayableContent(content: ClubContent): Boolean = content.type == "Audio"

/** The club no longer accepts the stored login: the user has to log in again (or
 * [tryLoginSilently] has to). Unlike a plain [IOException], retrying won't help. */
class ClubAuthException(message: String) : IOException(message)

/** The club answered a request with an error status ([code]) other than 401. */
class ClubHttpException(val code: Int, message: String) : IOException(message)

/** A signed CDN credential (cookie query string or pre-signed URL) and when it stops working. */
private class CachedSigned(val value: String, val expiresAtMillis: Long)

/** A progress update's `timestamp`, as the website sends it: UTC with milliseconds always
 * present ("2026-10-09T21:37:54.956Z"). Instant.toString() would drop ".000". */
private val progressTimestampFormat =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

/** Runs this call like `execute()`, but cancellably: cancelling the calling coroutine cancels
 * the HTTP request instead of waiting it out (e.g. leaving an episode page mid-load). */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) {
                if (continuation.isActive) continuation.resume(response) else response.close()
            }

            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        },
    )
}

private fun JsonElement?.toYearStringOrNull(): String? {
    if (this == null || isJsonNull || !isJsonPrimitive) return null
    val primitive = asJsonPrimitive
    return if (primitive.isNumber) {
        primitive.asNumber.toInt().takeIf { it > 0 }?.toString()
    } else {
        primitive.asString.takeIf { it.isNotBlank() }
    }
}

/**
 * Talks to the Adventures in Odyssey Club API: OAuth2 + PKCE login, profile/PIN selection,
 * and content browsing. An unauthenticated counterpart for browsing without an account may
 * follow later, hence the "Club" (rather than app-specific) naming.
 */
class ClubClient(private val context: Context) {
    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun getAccessToken(): String? = context.dataStore.data.first()[ClubAccessTokenKey]
    private suspend fun setAccessToken(value: String?) = context.dataStore.edit {
        if (value == null) it.remove(ClubAccessTokenKey) else it[ClubAccessTokenKey] = value
    }

    private suspend fun getRefreshToken(): String? = context.dataStore.data.first()[ClubRefreshTokenKey]
    private suspend fun setRefreshToken(value: String?) = context.dataStore.edit {
        if (value == null) it.remove(ClubRefreshTokenKey) else it[ClubRefreshTokenKey] = value
    }

    suspend fun getViewerId(): String? = context.dataStore.data.first()[ClubViewerIdKey]
    private suspend fun setViewerId(value: String?) = context.dataStore.edit {
        if (value == null) it.remove(ClubViewerIdKey) else it[ClubViewerIdKey] = value
    }

    private suspend fun getPin(): String = context.dataStore.data.first()[ClubPinKey] ?: "0000"
    private suspend fun setPin(value: String) = context.dataStore.edit { it[ClubPinKey] = value }

    /** Keeps [profile]'s name and picture for showing which profile is selected. */
    private suspend fun rememberProfile(profile: ClubProfile) = context.dataStore.edit {
        it[ClubProfileNameKey] = profile.username
        val picture = profile.profilePictureUrl
        if (picture.isNullOrBlank()) it.remove(ClubProfilePictureKey) else it[ClubProfilePictureKey] = picture
    }

    /** Re-fetches the selected profile's name and picture, for a profile picked before they
     * were kept, or renamed since. */
    suspend fun refreshSelectedProfile() {
        val viewerId = getViewerId() ?: return
        fetchProfiles().find { it.viewerId == viewerId }?.let { rememberProfile(it) }
    }

    private val clientId = "3MVG9l2zHsylwlpTFc1ZB3ryOQlpLYIqNo0UV4d0lBRjkbb6TXbw9UNhdcJfom2nnbB.AbNpkRbGoTfruF0gB"
    private val clientSecret = "B25FC7FE3E4C155E77C73EA2AC72D410E0762C897798816FC257F0C8FA3618AD"
    private val apiBase = "https://fotf.my.site.com/aio/services/"
    private val redirectUrl = "https://app.adventuresinodyssey.com/callback"
    private val experienceName = "Adventures In Odyssey"

    var codeVerifier: String? = null

    private fun playableFilter(includeVideos: Boolean = false): (ClubContent) -> Boolean =
        { isPlayableContent(it) || (includeVideos && isVideoContent(it)) }

    companion object {
        /** The grouping cache's JSON as last parsed, and what it parsed to (see
         * [getCachedContentGroupings]). Shared by every ClubClient, since there are many. */
        @Volatile
        private var parsedGroupingsCache: Pair<String, List<ClubGrouping>>? = null

        private val _loginLost = MutableSharedFlow<SilentLoginResult>(extraBufferCapacity = 1)

        /** Fires when the club no longer accepts the stored login (its refresh token was turned
         * down) and logging back in silently didn't work or wasn't on, from any ClubClient. Says
         * how the silent login went. Not when there's simply no login. */
        val loginLost: SharedFlow<SilentLoginResult> = _loginLost.asSharedFlow()

        /** Outlives any one request, so a renewal others are waiting on (or whose new refresh
         * token has yet to be saved) isn't cut short by its page being left. */
        private val renewalScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val renewalMutex = Mutex()

        /** The renewal under way, shared by every request that needs one. */
        private var renewal: Deferred<String?>? = null

        /** Set when a background login attempt already reached the email and password form,
         * so the login screen shows its page straight away instead of hiding it first. Read
         * (and cleared) by the login screen. */
        @Volatile
        var loginFormExpected = false
        /** The club's own logout page. It doesn't render anything useful itself — it just
         * kicks off a server-side session teardown and, once that's done, redirects away -
         * to a Salesforce domain, or sometimes just back to the club's own homepage - which
         * is what [isLogoutComplete] watches for. */
        const val LOGOUT_URL = "https://app.adventuresinodyssey.com/logout"

        /** Grouping types behind the Home screen's category tiles. */
        const val EPISODE_HOME_TYPE = "Episode Home"
        const val SERIES_TYPE = "Series"
        const val PODCAST_YEAR_TYPE = "Podcast Year"
        const val COLLECTION_TYPE = "Collection"
        const val BOOK_SERIES_TYPE = "Book Series"
        const val BONUS_VIDEO_HOME_TYPE = "Bonus Video Home"

        private val firstNumberRegex = Regex("""\d+""")

        /** The CDN's signed cookie and content-request URLs (keyed by content id), shared
         * process-wide: MusicService, DownloadUtil and the view model each build their own
         * ClubClient, but all stream from the same CDN. */
        @Volatile
        private var cachedSignedCookie: CachedSigned? = null
        private val signedCookieMutex = Mutex()
        private val cachedContentDownloadUrls = ConcurrentHashMap<String, CachedSigned>()

        /** Content details fetched this session, least recently used dropped past 200 - enough
         * to page back and forth through a randomizer run without refetching. */
        private val contentDetailsCache = object : LinkedHashMap<String, ClubContentDetails>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ClubContentDetails>?) = size > 200
        }

        /** Refresh this long before a signature's own expiry, so a request that starts just
         * before it doesn't get cut off partway through loading. */
        private const val SIGNED_REFRESH_MARGIN_MS = 2 * 60 * 1000L

        /** Assumed lifetime when a signature can't be parsed for an expiry. */
        private const val SIGNED_FALLBACK_TTL_MS = 30 * 60 * 1000L

        private val policyExpiryRegex = Regex(""""DateLessThan"\s*:\s*\{\s*"AWS:EpochTime"\s*:\s*(\d+)""")

        /** Forgets every cached signed cookie/URL so the next request fetches new ones - for
         * when the CDN rejects one before its signature said it would expire. */
        fun invalidateSignedUrls() {
            cachedSignedCookie = null
            cachedContentDownloadUrls.clear()
        }

        private fun CachedSigned.isFresh() = System.currentTimeMillis() < expiresAtMillis - SIGNED_REFRESH_MARGIN_MS

        /** When a CloudFront-signed [url] stops being valid: its canned-policy `Expires`, or
         * else the `DateLessThan` inside its custom `Policy` (CloudFront's URL-safe base64:
         * `-`/`_`/`~` stand in for `+`/`=`/`/`). */
        private fun signedExpiryMillis(url: HttpUrl?): Long {
            url?.queryParameter("Expires")?.toLongOrNull()?.let { return it * 1000 }
            val policyJson = url?.queryParameter("Policy")?.let { policy ->
                runCatching {
                    String(Base64.decode(policy.replace('-', '+').replace('_', '=').replace('~', '/'), Base64.DEFAULT))
                }.getOrNull()
            }
            val epochSeconds = policyJson?.let { policyExpiryRegex.find(it) }?.groupValues?.get(1)?.toLongOrNull()
            return epochSeconds?.times(1000) ?: (System.currentTimeMillis() + SIGNED_FALLBACK_TTL_MS)
        }

        /** True once the logout redirect chain has landed somewhere other than the logout
         * page itself, meaning the server-side session is gone and it's safe to clear local
         * state. */
        fun isLogoutComplete(url: String): Boolean {
            val httpUrl = url.toHttpUrlOrNull() ?: return false
            if (httpUrl.host.endsWith("salesforce.com", ignoreCase = true) ||
                httpUrl.host.endsWith("force.com", ignoreCase = true)
            ) {
                return true
            }
            return httpUrl.host.equals("app.adventuresinodyssey.com", ignoreCase = true) &&
                (httpUrl.encodedPath == "/" || httpUrl.encodedPath.isEmpty())
        }
    }

    /** Whether [url] is where the club sends the login page once it's done, with the
     * authorization `code` (or an `error`). */
    fun isLoginCallback(url: String): Boolean = url.startsWith(redirectUrl)

    /** The club's login page, for a WebView. */
    fun generateLoginUrl(): String {
        val sr = SecureRandom()
        val code = ByteArray(32)
        sr.nextBytes(code)
        codeVerifier = Base64.encodeToString(code, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val md = MessageDigest.getInstance("SHA-256")
        val challengeBytes = md.digest(codeVerifier!!.toByteArray())
        val codeChallenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        return apiBase + "oauth2/authorize?" +
                "response_type=code&" +
                "client_id=$clientId&" +
                "redirect_uri=$redirectUrl&" +
                "code_challenge=$codeChallenge&" +
                "code_challenge_method=S256&" +
                "scope=api web refresh_token"
    }

    suspend fun exchangeCodeForToken(code: String): Boolean = withContext(Dispatchers.IO) {
        val formBody = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", redirectUrl)
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .add("code_verifier", codeVerifier ?: "")
            .build()

        val request = Request.Builder()
            .url(apiBase + "oauth2/token")
            .post(formBody)
            .build()

        try {
            val response = client.newCall(request).execute()
            response.use {
                if (!it.isSuccessful) return@withContext false
                val body = it.body?.string()
                val map: Map<String, Any> = gson.fromJson(body, object : TypeToken<Map<String, Any>>() {}.type)
                setAccessToken(map["access_token"] as? String)
                setRefreshToken(map["refresh_token"] as? String)
                true
            }
        } catch (e: IOException) {
            false
        }
    }

    /** Exchanges the stored refresh token for a new access token (and possibly a rotated
     * refresh token). False when the club turns the refresh token down; a connection failure or
     * the club having trouble throws instead, since it says nothing about whether the login
     * still works. */
    private suspend fun refreshAccessToken(): Boolean = withContext(Dispatchers.IO) {
        val refreshToken = getRefreshToken() ?: return@withContext false
        val formBody = FormBody.Builder()
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .add("client_id", clientId)
            .add("client_secret", clientSecret)
            .build()
        val request = Request.Builder().url(apiBase + "oauth2/token").post(formBody).build()
        client.newCall(request).await().use {
            if (it.code in 400..403) return@withContext false
            if (!it.isSuccessful) throw ClubHttpException(it.code, "Refreshing the login failed: HTTP ${it.code}")
            val body = it.body?.string()
            val map: Map<String, Any> = gson.fromJson(body, object : TypeToken<Map<String, Any>>() {}.type)
            val newAccessToken = map["access_token"] as? String ?: return@withContext false
            val newRefreshToken = map["refresh_token"] as? String
            context.dataStore.edit { prefs ->
                // Not if the user logged out (or in again) meanwhile.
                if (prefs[ClubRefreshTokenKey] != refreshToken) return@edit
                prefs[ClubAccessTokenKey] = newAccessToken
                if (newRefreshToken != null) prefs[ClubRefreshTokenKey] = newRefreshToken
            }
            true
        }
    }

    /** A working access token to use instead of [rejected], or null if the login is lost. Only
     * one renewal runs at a time: requests that fail together share it, and one that failed
     * with a token that's been replaced since just gets the new one. [refresh] is false when
     * [rejected] itself came from refreshing. */
    private suspend fun renewAccessToken(rejected: String, refresh: Boolean): String? {
        val running = renewalMutex.withLock {
            val current = getAccessToken() ?: return null
            if (current != rejected) return current
            renewal?.takeIf { it.isActive }
                ?: renewalScope.async { renewLogin(refresh) }.also { renewal = it }
        }
        return running.await()
    }

    /** Refreshes the login or, if the club won't, logs back in silently when "Attempt auto
     * login" is on and the app is open. Tells [loginLost] when neither works. */
    private suspend fun renewLogin(refresh: Boolean): String? {
        if (refresh && refreshAccessToken()) return getAccessToken()
        if (!isLoggedIn()) return null
        val appOpen = _loginLost.subscriptionCount.value > 0
        val result = if (appOpen && context.dataStore.data.first()[AutoLoginKey] == true) {
            tryLoginSilently(context)
        } else {
            SilentLoginResult.Failed
        }
        if (result == SilentLoginResult.LoggedIn) return getAccessToken()
        _loginLost.tryEmit(result)
        return null
    }

    /** Runs an authenticated request built from the current access token. On a 401 the login is
     * renewed (see [renewAccessToken]) and the request sent again, so neither an expired token
     * nor a login that can be restored silently fails it. The club did nothing with a request it
     * answered with a 401, so sending it again can't, say, post twice. The caller owns the
     * returned [Response] and must close it.
     *
     * Throws [ClubAuthException] when the login itself no longer works, and [ClubHttpException]
     * for any other error status; any other failure, like no connection, is a plain
     * [IOException]. */
    private suspend fun authorizedCall(label: String, build: (accessToken: String) -> Request): Response =
        withContext(Dispatchers.IO) {
            var token = getAccessToken() ?: throw ClubAuthException("$label failed: not logged in")
            var response = client.newCall(build(token)).await()
            // First by refreshing. If the club turns even the new token down, by logging in again.
            for (refresh in listOf(true, false)) {
                if (response.code != 401) break
                response.close()
                token = renewAccessToken(token, refresh) ?: throw ClubAuthException("$label failed: login lost")
                response = client.newCall(build(token)).await()
            }
            if (response.code == 401) {
                response.close()
                _loginLost.tryEmit(SilentLoginResult.Failed)
                throw ClubAuthException("$label failed: HTTP 401 after logging in again")
            }
            if (!response.isSuccessful) {
                val code = response.code
                response.close()
                throw ClubHttpException(code, "$label failed: HTTP $code")
            }
            response
        }

    suspend fun fetchProfiles(): List<ClubProfile> = withContext(Dispatchers.IO) {
        val response = authorizedCall("fetchProfiles") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/viewer")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .build()
        }
        val body = response.use { it.body?.string() }
        val parsed = gson.fromJson(body, ClubProfilesResponse::class.java)
        parsed?.metadata?.membershipStatus?.membershipExpires
            ?.takeIf { it.isNotBlank() }
            ?.let { setMembershipExpiry(it) }
        parsed?.profiles ?: emptyList()
    }

    private suspend fun setMembershipExpiry(isoDate: String) = context.dataStore.edit {
        it[ClubMembershipExpiresKey] = isoDate
    }

    /** The cached membership expiry date (YYYY-MM-DD) from the last /viewer fetch, or null if
     * never fetched. Read locally so it can be checked on app open without a network call. */
    suspend fun getMembershipExpiry(): String? = context.dataStore.data.first()[ClubMembershipExpiresKey]

    /** Verifies a profile's PIN against the server. Returns false (rather than throwing) when
     * the server reports the PIN is wrong, so the caller can show an inline error and let the
     * user retry instead of being bounced back through the full login flow. */
    suspend fun verifyPin(viewerId: String, pin: String): Boolean =
        try {
            authorizedCall("verifyPin") { token ->
                Request.Builder()
                    .url(apiBase + "apexrest/v1/viewer/verifyPIN")
                    .header("Authorization", "Bearer $token")
                    .header("x-experience-name", experienceName)
                    .header("x-viewer-id", viewerId)
                    .header("x-pin", pin)
                    .build()
            }.close()
            true
        } catch (e: ClubHttpException) {
            if (e.code == 403) false else throw e
        }

    /** Likes or unlikes [contentId]: with the club, or while logged out on this device, there
     * being no account to save it to (see [LoggedOutLikesKey]). Throws if it wasn't saved. */
    suspend fun setLiked(contentId: String, liked: Boolean) {
        if (!isLoggedIn()) {
            context.dataStore.edit {
                val likes = it[LoggedOutLikesKey].orEmpty()
                it[LoggedOutLikesKey] = if (liked) likes + contentId else likes - contentId
            }
        } else if (liked) {
            addBookmark(contentId)
        } else {
            removeBookmark(contentId)
        }
    }

    /** Bookmarks (likes) a piece of content. */
    private suspend fun addBookmark(contentId: String) = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val payload = mapOf(
            "subject_id" to contentId,
            "bookmark_type" to "Bookmark",
            "subject_type" to "Content__c",
        )
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = gson.toJson(payload).toRequestBody(mediaType)
        authorizedCall("addBookmark") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/bookmark")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .post(requestBody)
                .build()
        }.close()
    }

    /** Removes a bookmark (unlikes). */
    private suspend fun removeBookmark(contentId: String) = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        authorizedCall("removeBookmark") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/bookmark?subject_type=Content__c&subject_id=$contentId&bookmark_type=bookmark")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .delete()
                .build()
        }.close()
    }

    /** Saves the current profile's progress on [contentId], like the website's player: a PUT
     * to `content` with [positionMs] as `current_progress` (milliseconds) and/or [status]
     * ("New", "In Progress" or "Completed"). Only what's given is sent, plus [timestamp] (when
     * the progress was taken), which the club stores as `content_activity_time_stamp`.
     *
     * The club may skip an update (one older than the last saved, or for something already
     * Completed) and still answer HTTP 200 with status "Error". Returns why when that happens,
     * or null when it was saved. */
    suspend fun updateContentProgress(
        contentId: String,
        positionMs: Long?,
        status: String?,
        timestamp: Instant = Instant.now(),
    ): String? {
        val vid = getViewerId()
        val p = getPin()
        val payload = buildMap {
            put("content_id", contentId)
            if (!status.isNullOrBlank()) put("status", status)
            if (positionMs != null) put("current_progress", positionMs)
            put("timestamp", progressTimestampFormat.format(timestamp))
        }
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = gson.toJson(payload).toRequestBody(mediaType)
        val response = authorizedCall("updateContentProgress") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/content")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .put(requestBody)
                .build()
        }
        val body = withContext(Dispatchers.IO) { response.use { it.body?.string() } }
        val result = runCatching { gson.fromJson(body, ClubProgressUpdateResponse::class.java) }.getOrNull()
        return if (result == null || result.status.equals("Success", ignoreCase = true)) {
            null
        } else {
            result.error?.takeIf { it.isNotBlank() } ?: "status ${result.status}"
        }
    }

    /** Overwrites a playlist's name/cover/content list in one PUT - what [addContentToPlaylist],
     * [updatePlaylist] and playlist creation all boil down to at the API level. */
    private suspend fun putPlaylist(playlistId: String, name: String, imageUrl: String?, contentIds: List<String>) {
        val vid = getViewerId()
        val p = getPin()
        val payload = mapOf(
            "contentGroupings" to listOf(
                mapOf(
                    "id" to playlistId,
                    "name" to name,
                    "imageURL" to (imageUrl ?: ""),
                    "contentList" to contentIds.map { mapOf("id" to it) },
                ),
            ),
        )
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = gson.toJson(payload).toRequestBody(mediaType)
        authorizedCall("putPlaylist") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/contentgrouping/$playlistId")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .put(requestBody)
                .build()
        }.close()
    }

    /** Adds content to an existing user playlist. Unlike the reference client, this skips
     * re-fetching the playlist first - the local grouping cache already has its name/cover/
     * content list, which is all the PUT body needs. */
    suspend fun addContentToPlaylist(playlistId: String, contentIds: List<String>, groupings: List<ClubGrouping>): Boolean {
        val playlist = groupings.firstOrNull { it.type == "Playlist" && it.id == playlistId } ?: return false
        val mergedIds = playlist.contentList.map { it.id }.toMutableList()
        val existingIds = mergedIds.toMutableSet()
        contentIds.forEach { id -> if (existingIds.add(id)) mergedIds.add(id) }
        putPlaylist(playlistId, playlist.name, playlist.imageUrl, mergedIds)
        return true
    }

    /** Renames a playlist and/or reorders its content in one save. */
    suspend fun updatePlaylist(playlistId: String, name: String, orderedContentIds: List<String>, groupings: List<ClubGrouping>): Boolean {
        val playlist = groupings.firstOrNull { it.type == "Playlist" && it.id == playlistId } ?: return false
        putPlaylist(playlistId, name, playlist.imageUrl, orderedContentIds)
        return true
    }

    /** Creates a playlist for the current profile, like the website's "New playlist": a POST
     * to `contentgrouping` with the whole playlist. Returns the new playlist's id. */
    suspend fun createPlaylist(name: String, imageUrl: String?, contentIds: List<String>): String {
        val vid = getViewerId()
        val p = getPin()
        val payload = mapOf(
            "contentGroupings" to listOf(
                mapOf(
                    "name" to name,
                    "imageURL" to (imageUrl ?: ""),
                    "contentList" to contentIds.map { mapOf("id" to it) },
                ),
            ),
        )
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = gson.toJson(payload).toRequestBody(mediaType)
        val response = authorizedCall("createPlaylist") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/contentgrouping")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .post(requestBody)
                .build()
        }
        val body = withContext(Dispatchers.IO) { response.use { it.body?.string() } }
        val id = runCatching {
            gson.fromJson(body, JsonElement::class.java).asJsonObject
                .getAsJsonArray("contentGroupings")[0].asJsonObject
                .get("id").asString
        }.getOrNull()
        return id?.takeIf { it.isNotBlank() } ?: throw IOException("createPlaylist: no playlist id in the response")
    }

    /** Replaces a playlist's name, cover and content on the club, whatever the cached
     * groupings say about it (see [putPlaylist]). */
    suspend fun replacePlaylist(playlistId: String, name: String, imageUrl: String?, contentIds: List<String>) =
        putPlaylist(playlistId, name, imageUrl, contentIds)

    /** Deletes a user-created playlist. */
    suspend fun deletePlaylist(playlistId: String) {
        val vid = getViewerId()
        val p = getPin()
        authorizedCall("deletePlaylist") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/contentgrouping/$playlistId")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .delete()
                .build()
        }.close()
    }

    suspend fun selectProfile(profile: ClubProfile, enteredPin: String? = null) {
        setViewerId(profile.viewerId)
        rememberProfile(profile)
        if (enteredPin != null) {
            setPin(enteredPin)
        }
        context.dataStore.edit {
            it[ClubLastViewerIdKey] = profile.viewerId
            if (enteredPin != null) it[ClubLastPinKey] = enteredPin else it.remove(ClubLastPinKey)
        }
    }

    /** The profile among [profiles] that was in use before the login was lost, with its PIN
     * (null for a profile without one), so logging back in can go straight to it. Null when
     * there isn't one, it's no longer on the account, or its saved PIN no longer works. */
    suspend fun rememberedProfileIn(profiles: List<ClubProfile>): Pair<ClubProfile, String?>? {
        val prefs = context.dataStore.data.first()
        val viewerId = prefs[ClubLastViewerIdKey] ?: return null
        val profile = profiles.find { it.viewerId == viewerId } ?: return null
        if (!profile.hasPin) return profile to null
        val pin = prefs[ClubLastPinKey] ?: return null
        val correct = try {
            verifyPin(profile.viewerId, pin)
        } catch (e: IOException) {
            false
        }
        return if (correct) profile to pin else null
    }

    private suspend fun fetchContentGroupingsPage(pageNumber: Int, pageSize: Int = 300): Pair<List<ClubGrouping>, Int> {
        val vid = getViewerId()
        val p = getPin()
        val payload = mapOf(
            "community" to "Adventures in Odyssey",
            "pageNumber" to pageNumber,
            "pageSize" to pageSize,
        )
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBody = gson.toJson(payload).toRequestBody(mediaType)

        val response = authorizedCall("fetchContentGroupings") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/contentgrouping/search")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .post(requestBody)
                .build()
        }
        val body = response.use { it.body?.string() }
        val page = gson.fromJson(body, ClubGroupingsPageResponse::class.java)
        return page.contentGroupings to (page.metadata?.totalPageCount ?: 1)
    }

    /** Fetches every content grouping the club exposes (albums, playlists, themes, etc.),
     * not just albums, so the local cache can grow to cover more than the album browser this
     * screen currently renders. */
    private suspend fun fetchAllContentGroupings(): List<ClubGrouping> = withContext(Dispatchers.IO) {
        val all = mutableListOf<ClubGrouping>()
        var page = 1
        var totalPages = 1
        while (page <= totalPages) {
            val (groupings, pages) = fetchContentGroupingsPage(page)
            all += groupings
            if (page == 1) totalPages = pages
            page++
        }
        all
    }

    /** Logged out: every grouping as the club lists them to anyone (see
     * [AIOClient.fetchContentGroupings]), cached like [fetchAllGroupings]' so search, the
     * category tiles and the album pages work without a login. */
    suspend fun fetchPublicGroupings(): List<ClubGrouping> = withContext(Dispatchers.IO) {
        val groupings = AIOClient.fetchContentGroupings()
        setCachedContentGroupings(groupings, null)
        groupings
    }

    /** Fetches and caches every content grouping. Callers derive whatever view they need
     * (albums via [albumEpisodesFrom], playlists via [playlistsFrom]) from the result. */
    suspend fun fetchAllGroupings(): List<ClubGrouping> = withContext(Dispatchers.IO) {
        val viewerId = getViewerId()
        val groupings = fetchAllContentGroupings()
        setCachedContentGroupings(groupings, viewerId)
        groupings
    }

    /** Flattens the "Album" groupings' audio content into the simple episode-map shape the
     * rest of the app (queue building, album/episode screens) already expects. */
    fun albumEpisodesFrom(groupings: List<ClubGrouping>): List<Map<String, Any>> {
        val isPlayable = playableFilter()
        val episodes = mutableListOf<Map<String, Any>>()
        for (grouping in groupings) {
            if (grouping.type != "Album") continue
            val albumYear = grouping.albumCopyrightYear.toYearStringOrNull()
            for (content in grouping.contentList) {
                if (!isPlayable(content)) continue
                val episode = mutableMapOf<String, Any>(
                    "id" to content.id,
                    "name" to content.name,
                    "album_name" to grouping.name,
                    "download_url" to (content.downloadUrl ?: ""),
                    "image_small" to (content.thumbnailSmall ?: grouping.imageUrl ?: ""),
                    "image_medium" to (content.thumbnailMedium ?: grouping.imageUrl ?: ""),
                    "image_large" to (grouping.imageUrl ?: content.thumbnailMedium ?: ""),
                    "is_bookmarked" to content.isBookmarked,
                )
                content.description?.let { episode["description"] = it }
                content.shortName?.let { episode["short_name"] = it }
                albumYear?.let { episode["album_copyright_year"] = it }
                episodes.add(episode)
            }
        }
        return episodes
    }

    /** The "Playlist"-type groupings, offered to the randomizer's blacklist/whitelist
     * picker and the Playlists tab. User-created playlists (which carry a viewer_id) sort
     * first. */
    fun playlistsFrom(groupings: List<ClubGrouping>): List<ClubPlaylistOption> =
        groupings
            .filter { it.type == "Playlist" }
            .map {
                ClubPlaylistOption(
                    id = it.id,
                    name = it.name,
                    isUserCreated = !it.viewerId.isNullOrBlank(),
                    imageUrl = it.imageUrl,
                    episodeCount = it.contentList.size,
                )
            }
            .sortedWith(compareByDescending<ClubPlaylistOption> { it.isUserCreated }.thenBy { it.name })

    /** The episode ids belonging to a given playlist, for the randomizer's blacklist/whitelist
     * filter to check episode membership against. */
    fun playlistEpisodeIds(groupings: List<ClubGrouping>, playlistId: String): Set<String> =
        groupings
            .firstOrNull { it.type == "Playlist" && it.id == playlistId }
            ?.contentList
            ?.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } }
            ?.toSet()
            ?: emptySet()

    /** Flattens a playlist's audio (and video, with [includeVideos]) content into the same episode-map shape [albumEpisodesFrom]
     * produces. Unlike an album, a playlist's episodes can come from different albums - and
     * the API's own `album_name` on a playlist's content items is unreliable (it's been seen
     * always echoing the *playlist's* name instead), so each episode's real album is instead
     * resolved by cross-referencing every cached Album grouping's own content by id. Only
     * falls back to the playlist's name if an episode genuinely isn't in any cached album.
     * Videos are marked for [isVideoEpisode]; only pass [includeVideos] where they're handled
     * apart from the episodes, which are all the audio player can play. */
    fun playlistEpisodesFrom(
        groupings: List<ClubGrouping>,
        playlistId: String,
        includeVideos: Boolean = false,
    ): List<Map<String, Any>> {
        val grouping = groupings.firstOrNull { it.type == "Playlist" && it.id == playlistId } ?: return emptyList()
        val albumNameByContentId = buildMap {
            groupings.filter { it.type == "Album" }.forEach { album ->
                album.contentList.forEach { content -> put(content.id, album.name) }
            }
        }
        // A playlist can reference the same content more than once (seen on at least one
        // debug playlist on the club) - the episode list is keyed by content id downstream
        // (LazyColumn keys, download cache keys, etc.), so duplicates need to go here rather
        // than wherever it's consumed.
        return grouping.contentList.filter(playableFilter(includeVideos)).distinctBy { it.id }.map { content ->
            val episode = mutableMapOf<String, Any>(
                "id" to content.id,
                "name" to content.name,
                "album_name" to (albumNameByContentId[content.id] ?: grouping.name),
                "download_url" to (content.downloadUrl ?: ""),
                "image_small" to (content.thumbnailSmall ?: grouping.imageUrl ?: ""),
                "image_medium" to (content.thumbnailMedium ?: grouping.imageUrl ?: ""),
                "image_large" to (grouping.imageUrl ?: content.thumbnailMedium ?: ""),
                "is_bookmarked" to content.isBookmarked,
            )
            content.description?.let { episode["description"] = it }
            content.shortName?.let { episode["short_name"] = it }
            if (isVideoContent(content)) episode + videoEpisodeExtras(content) else episode
        }
    }

    /** Every grouping of [type] (e.g. "Series", "Podcast Year"), ordered by the first number in
     * its name ("Episodes 51 to 100", "2007") so numbered groupings come out in sequence
     * regardless of API order; unnumbered ones follow, alphabetically. */
    fun groupingsOfType(groupings: List<ClubGrouping>, type: String): List<ClubGrouping> =
        groupings
            .filter { it.type == type }
            .sortedWith(
                compareBy<ClubGrouping>(
                    { firstNumberRegex.find(it.name)?.value?.toIntOrNull() ?: Int.MAX_VALUE },
                    { it.name },
                ),
            )

    /** The "Collection" groupings (soundtracks, themed sets, ...) that have anything playable,
     * in the API's own order - their names mix numbering schemes ("Season 3 Soundtrack",
     * "Vol. 1"), so [groupingsOfType]'s number sort would scramble them. A couple are all
     * articles (or videos, while "Play videos as audio" is off), which would only open an
     * empty episode list. */
    fun collectionsFrom(groupings: List<ClubGrouping>): List<ClubGrouping> {
        val isPlayable = playableFilter()
        return groupings.filter { grouping ->
            grouping.type == COLLECTION_TYPE && grouping.contentList.any(isPlayable)
        }
    }

    /** The audiobook groupings ("Imagination Station Audiobooks", ...) that have anything
     * playable. They don't have a grouping type of their own - they're filed alongside the
     * prose books and comics - so they're picked out by name. */
    fun audiobooksFrom(groupings: List<ClubGrouping>): List<ClubGrouping> {
        val isPlayable = playableFilter()
        return groupings
            .filter { grouping ->
                grouping.name.contains("audiobook", ignoreCase = true) &&
                    grouping.contentList.any(isPlayable)
            }
            .distinctBy { it.id }
    }

    /** The comics in the grouping cache: the "Elsewhere in Odyssey" arc groupings (type "Book
     * Series", like the prose books, store listings and audiobooks it's otherwise used for).
     * The cache only holds the newest few arcs - the full, ordered list comes from the club's
     * arc index (see [com.skintclub.odyssey.club.fetchIndexedComicSeries]), which this is
     * merged under. */
    fun comicSeriesFrom(groupings: List<ClubGrouping>): List<ClubGrouping> =
        groupings.filter { grouping ->
            grouping.type == BOOK_SERIES_TYPE &&
                grouping.name.startsWith("Elsewhere in Odyssey", ignoreCase = true) &&
                grouping.contentList.any { it.type == "Article" }
        }

    /** A single content grouping by id - for groupings the bulk search leaves out, like all
     * but the newest few comic arcs. */
    suspend fun fetchGrouping(groupingId: String): ClubGrouping? = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchGrouping") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/contentgrouping/$groupingId")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        gson.fromJson(body, ClubGroupingsPageResponse::class.java)?.contentGroupings?.firstOrNull()
    }

    /** A single content item by id - for a link to something the grouping cache doesn't hold. */
    suspend fun fetchContent(contentId: String): ClubContent? = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchContent") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/content/$contentId")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        gson.fromJson(body, ClubContent::class.java)?.takeIf { it.id.isNotBlank() }
    }

    /** Every content item the club's `content/search` returns for [contentType] (and, if given,
     * [subtype]) in [orderBy] order (a Salesforce ORDER BY clause, e.g. "Episode_Number__c
     * ASC") - what the club site's own content-type pages (Animations, Video Podcasts, ...)
     * list. Stops after [maxPages] pages, as a guard against a runaway result set. */
    suspend fun searchContent(
        contentType: String,
        subtype: String?,
        orderBy: String,
        pageSize: Int = 50,
        maxPages: Int = 20,
    ): List<ClubContent> = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val all = mutableListOf<ClubContent>()
        var page = 1
        var totalPages = 1
        while (page <= totalPages && page <= maxPages) {
            val url = (apiBase + "apexrest/v1/content/search").toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("community", "Adventures in Odyssey")
                .addQueryParameter("content_type", contentType)
                .apply { if (subtype != null) addQueryParameter("content_subtype", subtype) }
                .addQueryParameter("orderby", orderBy)
                .addQueryParameter("pagenum", page.toString())
                .addQueryParameter("pagecount", pageSize.toString())
                .build()
            val response = authorizedCall("searchContent") { token ->
                Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .header("x-experience-name", experienceName)
                    .header("x-viewer-id", vid ?: "")
                    .header("x-pin", p)
                    .build()
            }
            val body = response.use { it.body?.string() }
            val parsed = gson.fromJson(body, ClubContentSearchPage::class.java)
            val results = parsed?.results.orEmpty()
            all += results
            if (page == 1) totalPages = parsed?.totalPages ?: 1
            if (results.isEmpty()) break
            page++
        }
        all.distinctBy { it.id }
    }

    /** A page of comments, newest first, as the raw JSON for [parseCommentsPage]: those on
     * [relatedToId] (a page, or a comment for its replies) with their replies, or with null the
     * latest from the whole club. A POST to `comment/search`, like adventuresinodyssey-py's
     * `fetch_comments`. */
    suspend fun fetchComments(relatedToId: String?, pageNumber: Int, pageSize: Int = 20): String = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val payload = buildMap<String, Any> {
            put("pageNumber", pageNumber)
            put("pageSize", pageSize)
            put("orderBy", "CreatedDate DESC")
            if (relatedToId != null) put("relatedToId", relatedToId)
        }
        val requestBody = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val response = authorizedCall("fetchComments") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/comment/search")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .post(requestBody)
                .build()
        }
        response.use { it.body?.string() } ?: throw IOException("fetchComments: empty response")
    }

    /** Posts [message] as the current profile: a comment on the page [relatedToId], or a reply
     * when it's a comment's id. Returns the club's raw JSON response. Like
     * adventuresinodyssey-py's `post_comment` / `post_reply`, which send the same thing. */
    suspend fun postComment(relatedToId: String, message: String): String = withContext(Dispatchers.IO) {
        val vid = getViewerId() ?: throw IOException("postComment: no profile selected")
        val p = getPin()
        val payload = mapOf("comment" to mapOf("relatedToId" to relatedToId, "viewerProfileId" to vid, "message" to message))
        val requestBody = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val response = authorizedCall("postComment") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/comment")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid)
                .header("x-pin", p)
                .post(requestBody)
                .build()
        }
        response.use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("postComment: HTTP ${r.code} $body")
            body
        }
    }

    /** One comment by its id, as the raw JSON for [parseCommentsPage]: `comment/search` with
     * an `id`, like adventuresinodyssey-py's `fetch_comment`. */
    suspend fun fetchComment(commentId: String, relatedToId: String? = null): String = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val payload = buildMap<String, Any> {
            put("id", commentId)
            if (relatedToId != null) put("relatedToId", relatedToId)
        }
        val requestBody = gson.toJson(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
        val response = authorizedCall("fetchComment") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/comment/search")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .post(requestBody)
                .build()
        }
        response.use { it.body?.string() } ?: throw IOException("fetchComment: empty response")
    }

    /** The club's home page banners, as the web app's home page shows them. */
    suspend fun fetchBanners(): List<ClubBanner> = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchBanners") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/viewer/home?carousel=true")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        gson.fromJson(body, ClubViewerHome::class.java)?.carousel.orEmpty()
            .filter { !it.imageUrl.isNullOrBlank() }
    }

    /** The [count] most recently published content items of every kind (episodes, podcasts,
     * videos, articles, books...), newest first - the club's "new content". */
    suspend fun fetchNewContent(count: Int): List<ClubContent> = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val url = (apiBase + "apexrest/v1/content/search").toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("community", "Adventures In Odyssey")
            .addQueryParameter("orderby", "Last_Published_Date__c DESC NULLS LAST")
            .addQueryParameter("pagenum", "1")
            .addQueryParameter("pagecount", count.toString())
            .build()
        val response = authorizedCall("fetchNewContent") { token ->
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        gson.fromJson(body, ClubContentSearchPage::class.java)?.results.orEmpty()
    }

    /** Where video [contentId] streams from, fetched fresh - the same content request the club
     * site's own video player makes. Null if the club gives no URL for it at all. */
    suspend fun fetchVideoSource(contentId: String): ClubVideoSource? = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchVideoSource") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/content/$contentId?tag=true&series=true&recommendations=true&player=true&parent=true")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        val detail = gson.fromJson(body, ClubPlaybackDetail::class.java) ?: return@withContext null
        fun String?.toMediaUrl() = this?.takeIf { it.isNotBlank() }?.let { url ->
            if (url.startsWith("http", ignoreCase = true)) url else "https://$ODYSSEY_MEDIA_HOST/${url.trimStart('/')}"
        }
        val streamUrl = detail.streamUrl.toMediaUrl()
        val downloadUrl = detail.downloadUrl.toMediaUrl()
        if (streamUrl == null && downloadUrl == null) return@withContext null
        // The signed cookie arrives as a URL whose query holds the three CloudFront values; the
        // site turns them into cookies, which (unlike a signed URL's query) also cover every
        // segment an HLS playlist points at.
        val cookieUrl = detail.signedCookie?.toHttpUrlOrNull()
        val cookieHeader = cookieUrl?.let { url ->
            val policy = url.queryParameter("Policy")
            val signature = url.queryParameter("Signature")
            val keyPairId = url.queryParameter("Key-Pair-Id")
            if (policy == null || signature == null || keyPairId == null) {
                null
            } else {
                "CloudFront-Policy=$policy; CloudFront-Signature=$signature; CloudFront-Key-Pair-Id=$keyPairId"
            }
        }
        ClubVideoSource(
            streamUrl = streamUrl,
            downloadUrl = downloadUrl,
            cookieHeader = cookieHeader,
            expiresAtMillis = signedExpiryMillis(cookieUrl ?: (streamUrl ?: downloadUrl)?.toHttpUrlOrNull()),
            isBookmarked = detail.isBookmarked,
        )
    }

    /** An Article's HTML body (both the current and legacy renderings, either of which may be
     * missing), for pulling out whatever it links to. */
    suspend fun fetchArticleBodies(contentId: String): List<String> = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchArticleBodies") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/content/$contentId")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        val article = gson.fromJson(body, ClubArticleBody::class.java)
        listOfNotNull(article?.contentBody, article?.contentBodyHtml).filter { it.isNotBlank() }
    }

    /** Flattens any grouping's audio content into the episode-map shape. Episodes that also
     * live in an Album reuse that album's own episode map (real album name, album cover as
     * the player artwork, copyright year) so they look identical to browsing the album;
     * anything album-less - podcasts, mostly - is built from the grouping itself. */
    fun groupingEpisodesFrom(groupings: List<ClubGrouping>, grouping: ClubGrouping): List<Map<String, Any>> {
        val albumEpisodeById = albumEpisodesFrom(groupings).associateBy { it["id"] as String }
        return groupingEpisodesFrom(grouping, albumEpisodeById, playableFilter())
    }

    private fun groupingEpisodesFrom(
        grouping: ClubGrouping,
        albumEpisodeById: Map<String, Map<String, Any>>,
        isPlayable: (ClubContent) -> Boolean,
    ): List<Map<String, Any>> {
        // Each audiobook has its own cover, so the player shows that rather than the shared
        // audiobooks grouping's image - the same cover as the book's page.
        val ownCovers = grouping.name.contains("audiobook", ignoreCase = true)
        return grouping.contentList.filter(isPlayable).distinctBy { it.id }.map { content ->
            albumEpisodeById[content.id] ?: mutableMapOf<String, Any>(
                "id" to content.id,
                "name" to content.name,
                "album_name" to grouping.name,
                "download_url" to (content.downloadUrl ?: ""),
                "image_small" to (content.thumbnailSmall ?: grouping.imageUrl ?: ""),
                "image_medium" to (content.thumbnailMedium ?: grouping.imageUrl ?: ""),
                "image_large" to (
                    (if (ownCovers) content.thumbnailMedium?.takeIf { it.isNotBlank() } else null)
                        ?: grouping.imageUrl ?: content.thumbnailMedium ?: ""
                    ),
                "is_bookmarked" to content.isBookmarked,
            ).apply {
                // No shared album cover to fall back on, so scrolling rows show the episode's
                // own small thumbnail rather than the grouping's cover on every card.
                content.thumbnailSmall?.let { put("list_thumbnail", it) }
                content.description?.let { put("description", it) }
                content.shortName?.let { put("short_name", it) }
            }
        }
    }

    /** Pairs each of [sections] (e.g. the "Episodes 1 to 50", ... blocks, or the podcast
     * years) with its episodes, dropping any with nothing playable. [groupings] is the full
     * cache, used to resolve album-backed episodes. */
    fun sectionsFrom(
        groupings: List<ClubGrouping>,
        sections: List<ClubGrouping>,
    ): List<Pair<ClubGrouping, List<Map<String, Any>>>> {
        val albumEpisodeById = albumEpisodesFrom(groupings).associateBy { it["id"] as String }
        val isPlayable = playableFilter()
        return sections
            .map { it to groupingEpisodesFrom(it, albumEpisodeById, isPlayable) }
            .filter { (_, episodes) -> episodes.isNotEmpty() }
    }

    /** The Episodes page's rows: the club's "Episodes 1 to 50", ... blocks. The club files a
     * new album's episodes into a block some time after releasing it, so until then they'd only
     * be on the Albums page - they're added to the end of the last block ("1001 and above") here
     * instead. Only albums numbered at or past the newest one the blocks reach count (and only
     * their episodes missing from every block), so older albums' extras never turn up. */
    fun episodeSectionsFrom(groupings: List<ClubGrouping>): List<Pair<ClubGrouping, List<Map<String, Any>>>> {
        val blocks = groupingsOfType(groupings, EPISODE_HOME_TYPE)
        val sections = sectionsFrom(groupings, blocks)
        val (lastBlock, lastEpisodes) = sections.lastOrNull() ?: return sections
        val inBlocks = sections.flatMapTo(HashSet()) { (_, episodes) -> episodes.map { it["id"] } }
        val albums = groupings.filter { it.type == "Album" }
            .mapNotNull { album -> albumNumberOf(album.name)?.let { album to it } }
        val newestInBlocks = albums
            .filter { (album, _) -> album.contentList.any { it.id in inBlocks } }
            .maxOfOrNull { (_, number) -> number }
            ?: return sections
        val unfiled = albums
            .filter { (_, number) -> number >= newestInBlocks }
            .sortedBy { (_, number) -> number }
            .flatMap { (album, _) -> albumEpisodesFrom(listOf(album)).filter { it["id"] !in inBlocks } }
            .distinctBy { it["id"] }
        if (unfiled.isEmpty()) return sections
        return sections.dropLast(1) + (lastBlock to lastEpisodes + unfiled)
    }

    /** A grouping's episodes for its own list screen - for an episode block, as the Episodes
     * page shows it (so the last block has the not-yet-filed new episodes too). */
    fun groupingScreenEpisodesFrom(groupings: List<ClubGrouping>, grouping: ClubGrouping): List<Map<String, Any>> =
        if (grouping.type == EPISODE_HOME_TYPE) {
            episodeSectionsFrom(groupings).firstOrNull { (block, _) -> block.id == grouping.id }?.second
                ?: groupingEpisodesFrom(groupings, grouping)
        } else {
            groupingEpisodesFrom(groupings, grouping)
        }

    /** A content item's download_url, ready to stream from as-is (no signed-cookie query
     * string needed). Used by the "Content request" audio-loading mode, which trades an extra
     * round-trip per episode for not depending on the shared signed cookie that
     * [fetchSignedCookie] hands out. Cached per content id until its signature nears expiry,
     * since the player resolves a URL for every range request (each seek, each chunk). The
     * request is the same one [getContentDetails] makes, and each fills the other's cache. */
    suspend fun getContentDownloadUrl(contentId: String): String? {
        cachedContentDownloadUrls[contentId]?.takeIf { it.isFresh() }?.let { return it.value }
        return fetchContentDetails(contentId)?.downloadUrl
    }

    /** A content item's full detail, for the episode details page - from this session's cache
     * when it's been fetched before (by an earlier visit, or by "Content request" playback of
     * the same episode). Cancelling the calling coroutine cancels the request. */
    suspend fun getContentDetails(contentId: String): ClubContentDetails? =
        cachedContentDetails(contentId) ?: fetchContentDetails(contentId)

    /** [getContentDetails] without the network - null if it hasn't been fetched this session. */
    fun cachedContentDetails(contentId: String): ClubContentDetails? =
        synchronized(contentDetailsCache) { contentDetailsCache[contentId] }

    private suspend fun fetchContentDetails(contentId: String): ClubContentDetails? {
        if (!isLoggedIn()) {
            // Logged out, the page anyone sees, whose download URL is only the promo clip: it's
            // kept out of the caches, so it's never played as the episode after logging in.
            val body = AIOClient.fetchPromoContentJson(contentId)
            return gson.fromJson(body, ClubContentDetails::class.java)?.copy(rawJson = body)?.takeIf { it.id.isNotBlank() }
        }
        val details = requestContentDetails(contentId) ?: return null
        synchronized(contentDetailsCache) { contentDetailsCache[contentId] = details }
        details.downloadUrl?.takeIf { it.isNotBlank() }?.let { url ->
            cachedContentDownloadUrls[contentId] = CachedSigned(url, signedExpiryMillis(url.toHttpUrlOrNull()))
        }
        return details
    }

    private suspend fun requestContentDetails(contentId: String): ClubContentDetails? = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchContentDetails") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/content/$contentId?tag=true&series=true&recommendations=true&player=true&parent=true")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        gson.fromJson(body, ClubContentDetails::class.java)?.copy(rawJson = body)
    }

    /** The CDN's signed cookie as a `?Policy=...&Signature=...&Key-Pair-Id=...` query string,
     * from the process-wide cache unless it's missing, within [SIGNED_REFRESH_MARGIN_MS] of
     * expiring, or [forceRefresh] is set. Only grants access to
     * [com.skintclub.odyssey.playback.isSignedCookiePath] paths. */
    suspend fun getSignedCookie(forceRefresh: Boolean = false): String? {
        fun freshCached() = cachedSignedCookie?.takeIf { it.isFresh() }?.value
        if (!forceRefresh) freshCached()?.let { return it }
        return signedCookieMutex.withLock {
            // Another caller may have refreshed it while this one waited on the lock.
            if (!forceRefresh) freshCached()?.let { return@withLock it }
            val query = fetchSignedCookie()
            cachedSignedCookie = query?.let { CachedSigned(it, signedExpiryMillis("https://$ODYSSEY_MEDIA_HOST/$it".toHttpUrlOrNull())) }
            query
        }
    }

    private suspend fun fetchSignedCookie(): String? = withContext(Dispatchers.IO) {
        val vid = getViewerId()
        val p = getPin()
        val response = authorizedCall("fetchSignedCookie") { token ->
            Request.Builder()
                .url(apiBase + "apexrest/v1/content/a354W0000046V5fQAE?tag=true&series=true&recommendations=true&player=true&parent=true")
                .header("Authorization", "Bearer $token")
                .header("x-experience-name", experienceName)
                .header("x-viewer-id", vid ?: "")
                .header("x-pin", p)
                .build()
        }
        val body = response.use { it.body?.string() }
        val data: Map<String, Any> = gson.fromJson(body, object : TypeToken<Map<String, Any>>() {}.type)
        val signedCookie = data["signed_cookie"] as? String
        val url = signedCookie?.toHttpUrlOrNull()
        if (url?.query != null) "?" + url.query else null
    }

    suspend fun isLoggedIn(): Boolean {
        return getAccessToken() != null
    }

    /** Reactive counterpart to [isLoggedIn], for UI that should update immediately after a
     * login or logout instead of only on next composition/refresh. */
    fun isLoggedInFlow(): Flow<Boolean> = context.dataStore.data.map { it[ClubAccessTokenKey] != null }

    private suspend fun getCachedContentGroupings(): List<ClubGrouping>? = withContext(Dispatchers.IO) {
        val json = context.dataStore.data.first()[ClubContentGroupingsCacheKey] ?: return@withContext null
        // The cache is several MB of JSON; Android Auto reads it on every tap, so an unchanged
        // cache (the very same string DataStore holds in memory) isn't parsed again.
        parsedGroupingsCache?.let { (source, parsed) -> if (source === json) return@withContext parsed }
        runCatching {
            val type = object : TypeToken<List<ClubGrouping>>() {}.type
            gson.fromJson<List<ClubGrouping>>(json, type)
        }.getOrNull()?.also { parsedGroupingsCache = json to it }
    }

    private suspend fun setCachedContentGroupings(groupings: List<ClubGrouping>, viewerId: String?) =
        withContext(Dispatchers.IO) {
            context.dataStore.edit {
                it[ClubContentGroupingsCacheKey] = gson.toJson(groupings)
                if (viewerId != null) it[ClubContentGroupingsViewerKey] = viewerId else it.remove(ClubContentGroupingsViewerKey)
            }
        }

    /** The profile the cached groupings (and so their progress) were fetched for; null for a
     * cache saved before this was kept. */
    suspend fun getCachedGroupingsViewerId(): String? =
        context.dataStore.data.first()[ClubContentGroupingsViewerKey]

    /** So the album/playlist state can render instantly on launch instead of waiting on
     * [fetchAllGroupings]; the view model shows this immediately, then refreshes from the
     * network in the background, which keeps the cache current as a side effect. */
    suspend fun getCachedGroupings(): List<ClubGrouping> = withContext(Dispatchers.IO) {
        getCachedContentGroupings() ?: emptyList()
    }

    /** Clears the login. [forgetProfile] is false when the club dropped the login rather than
     * the user logging out, so the profile in use (see [rememberedProfileIn]) is kept for when
     * they log back in. */
    suspend fun logout(forgetProfile: Boolean = true) {
        invalidateSignedUrls()
        context.dataStore.edit {
            if (forgetProfile) {
                it.remove(ClubLastViewerIdKey)
                it.remove(ClubLastPinKey)
            } else if (it[ClubLastViewerIdKey] == null) {
                // A profile picked before these were kept.
                it[ClubViewerIdKey]?.let { viewerId -> it[ClubLastViewerIdKey] = viewerId }
                it[ClubPinKey]?.let { pin -> it[ClubLastPinKey] = pin }
            }
            it.remove(ClubAccessTokenKey)
            it.remove(ClubRefreshTokenKey)
            it.remove(ClubViewerIdKey)
            it.remove(ClubProfileNameKey)
            it.remove(ClubProfilePictureKey)
            it.remove(ClubContentGroupingsCacheKey)
            it.remove(ClubContentGroupingsViewerKey)
            it[ClubPinKey] = "0000"
        }
    }
}
