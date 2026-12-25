package com.skintclub.odyssey.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import com.skintclub.odyssey.constants.RadioModeKey
import com.skintclub.odyssey.extensions.metadata
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_MODE_URI_SCHEME
import com.skintclub.odyssey.playback.queues.PROMO_TITLE_SUFFIX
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
fun playsRadioVersion(context: Context, contentId: String): Boolean {
    if (!context.dataStore.get(RadioModeKey, false)) return false
    val ids = radioEpisodeIds ?: RadioAdsStore(context.applicationContext).contentIds().also { radioEpisodeIds = it }
    return contentId in ids
}

/** An item with only a bare content id, as in a queue restored after a restart, following Radio
 * Mode like a newly queued one does. */
fun MediaItem.followingRadioMode(context: Context): MediaItem {
    if (localConfiguration?.uri?.toString() != mediaId || !playsRadioVersion(context, mediaId)) return this
    val title = mediaMetadata.title?.toString()?.removeSuffix(PROMO_TITLE_SUFFIX)
    return buildUpon()
        .setUri("$ODYSSEY_RADIO_MODE_URI_SCHEME://$mediaId")
        .setCustomCacheKey(radioCacheKey(mediaId))
        .setTag(metadata?.let { it.copy(title = it.title.removeSuffix(PROMO_TITLE_SUFFIX)) })
        .setMediaMetadata(mediaMetadata.buildUpon().setTitle(title).build())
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
