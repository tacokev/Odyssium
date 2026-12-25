package com.skintclub.odyssey.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import com.skintclub.odyssey.club.isSecretEpisodeId
import com.skintclub.odyssey.constants.ClubAccessTokenKey
import com.skintclub.odyssey.constants.RadioModeKey
import com.skintclub.odyssey.extensions.metadata
import com.skintclub.odyssey.playback.queues.ODYSSEY_CONTENT_URI_SCHEME
import com.skintclub.odyssey.playback.queues.ODYSSEY_PROMO_URI_SCHEME
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_MODE_URI_SCHEME
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_URI_SCHEME
import com.skintclub.odyssey.playback.queues.PROMO_TITLE_SUFFIX
import com.skintclub.odyssey.playback.queues.promoCacheKey
import com.skintclub.odyssey.playback.queues.radioCacheKey
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.utils.get

/*
 * "Radio Mode": episodes play as they aired on the radio, rather than the club version (or,
 * logged out, the promo clip). Ones that never aired play as they would otherwise.
 */

@Volatile
private var radioEpisodeIds: Set<String>? = null

/** Whether Radio Mode is on and [contentId] has a radio version. */
fun playsRadioVersion(context: Context, contentId: String): Boolean =
    context.dataStore.get(RadioModeKey, false) && contentId in radioEpisodeIds(context)

private fun radioEpisodeIds(context: Context): Set<String> =
    radioEpisodeIds ?: RadioAdsStore(context.applicationContext).contentIds().also { radioEpisodeIds = it }

/** The ids of the club's episodes that play in full while logged out: the ones with a radio
 * version, in Radio Mode. Null while logged in, when they all do. */
fun loggedOutEpisodeIds(context: Context, loggedIn: Boolean, radioMode: Boolean): Set<String>? =
    when {
        loggedIn -> null
        radioMode -> radioEpisodeIds(context)
        else -> emptySet()
    }

/** An item with only a bare content id, as in a queue restored after a restart, following Radio
 * Mode like a newly queued one does. */
fun MediaItem.followingRadioMode(context: Context): MediaItem {
    if (localConfiguration?.uri?.toString() != mediaId || !playsRadioVersion(context, mediaId)) return this
    return withAudio("$ODYSSEY_RADIO_MODE_URI_SCHEME://$mediaId", radioCacheKey(mediaId))
}

/** This item with the version of the episode it would get if it was queued now, for when Radio
 * Mode or the login has changed since it was: the radio version, the club's or the promo. */
fun MediaItem.asQueuedNow(context: Context): MediaItem {
    val uri = localConfiguration?.uri ?: return this
    // A free radio episode or a secret one only has the one version.
    if (uri.scheme == ODYSSEY_RADIO_URI_SCHEME || isSecretEpisodeId(mediaId)) return this
    val isPromo = isPromoItem()
    return when {
        playsRadioVersion(context, mediaId) -> withAudio("$ODYSSEY_RADIO_MODE_URI_SCHEME://$mediaId", radioCacheKey(mediaId))
        context.dataStore[ClubAccessTokenKey] == null ->
            // A bare id that isn't a promo may be a free radio episode.
            if (uri.toString() == mediaId && !isPromo) {
                this
            } else {
                withAudio("$ODYSSEY_PROMO_URI_SCHEME://$mediaId", promoCacheKey(mediaId), PROMO_TITLE_SUFFIX)
            }
        isPromo || uri.scheme == ODYSSEY_RADIO_MODE_URI_SCHEME -> withAudio("$ODYSSEY_CONTENT_URI_SCHEME://$mediaId", mediaId)
        else -> this
    }
}

/** Whether this is an episode's promo clip, including one in a queue restored after a restart. */
fun MediaItem.isPromoItem(): Boolean =
    localConfiguration?.uri?.scheme == ODYSSEY_PROMO_URI_SCHEME ||
        mediaMetadata.title?.endsWith(PROMO_TITLE_SUFFIX) == true

private fun MediaItem.withAudio(uri: String, cacheKey: String, titleSuffix: String = ""): MediaItem {
    fun titled(title: String) = title.removeSuffix(PROMO_TITLE_SUFFIX) + titleSuffix
    return buildUpon()
        .setUri(uri)
        .setCustomCacheKey(cacheKey)
        .setTag(metadata?.let { it.copy(title = titled(it.title)) })
        .setMediaMetadata(mediaMetadata.buildUpon().setTitle(mediaMetadata.title?.toString()?.let(::titled)).build())
        .build()
}

/** The cache key [contentId]'s audio at [uri] is played from. A finished download is played
 * whichever version it is, so it works offline. */
fun playingCacheKey(uri: Uri?, contentId: String, downloadCache: Cache): String =
    if (uri?.scheme == ODYSSEY_RADIO_MODE_URI_SCHEME && !isFullyCached(contentId, downloadCache)) {
        radioCacheKey(contentId)
    } else {
        contentId
    }

/** The key a download of [contentId] from [uri] is streamed under on its way to the download
 * cache: the radio version's own, so it's never continued from streamed club audio. */
fun playerCacheKey(uri: Uri, contentId: String): String =
    if (uri.scheme == ODYSSEY_RADIO_MODE_URI_SCHEME) radioCacheKey(contentId) else contentId

/** [dataSpec] with the key it should be played from, if it's for a Radio Mode item. */
fun withPlayingCacheKey(dataSpec: DataSpec, downloadCache: Cache): DataSpec {
    val contentId = dataSpec.uri.takeIf { it.scheme == ODYSSEY_RADIO_MODE_URI_SCHEME }?.authority ?: return dataSpec
    return dataSpec.buildUpon().setKey(playingCacheKey(dataSpec.uri, contentId, downloadCache)).build()
}
