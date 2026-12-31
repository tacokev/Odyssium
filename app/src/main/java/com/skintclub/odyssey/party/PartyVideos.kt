package com.skintclub.odyssey.party

import android.content.Context
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.playback.ODYSSEY_VIDEO_URI_SCHEME
import com.skintclub.odyssey.playback.downloadedVideoSourceFactory
import com.skintclub.odyssey.playback.isFullyCached
import com.skintclub.odyssey.playback.videoStreamDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import timber.log.Timber
import java.io.IOException

/**
 * Lets the audio player take a party's videos too, so [PartyFollower] keeps them in step just as
 * it does episodes. They're streamed past the player's cache, where one video could push out
 * every episode. Anything else goes to [episodes].
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PartyVideos(
    private val context: Context,
    private val clubClient: ClubClient,
    private val downloadCache: Cache,
    private val episodes: MediaSource.Factory,
) : MediaSource.Factory {
    /** For the video last returned by [itemFor]. */
    @Volatile
    private var cookieHeader: String? = null

    private var failedId: String? = null
    private var failedAt = 0L
    private var failures = 0

    /** [item], a video's, with where to play it from: its download, else the club's stream, else
     * the single file the stream is made from. */
    suspend fun itemFor(item: MediaItem): MediaItem {
        val id = item.mediaId
        val failures = if (id == failedId) failures else 0
        val video = item.buildUpon()
            .setMediaMetadata(item.mediaMetadata.buildUpon().setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO).build())
        if (failures == 0 && isFullyCached(id, downloadCache)) {
            return video.setUri("$ODYSSEY_VIDEO_URI_SCHEME://$id").build()
        }
        if (failures > 1) delay(RETRY_DELAY_MS)
        val source = try {
            clubClient.fetchVideoSource(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Couldn't fetch the source of party video $id")
            throw IOException("This video couldn't be loaded.", e)
        }
        val url = source?.run { if (failures > 1) downloadUrl ?: streamUrl else streamUrl ?: downloadUrl }
            ?: throw IOException("This video isn't available to play.")
        cookieHeader = source.cookieHeader
        return video
            .setUri(url)
            .setCustomCacheKey(null)
            .apply { if (url.toUri().path.orEmpty().endsWith(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
    }

    /** Whether the video [id], which just stopped with an error, is worth loading again: its
     * cookies run out during a long one, and a stream that won't play may do as a single file. */
    fun shouldRetry(id: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (id != failedId || now - failedAt > FORGET_FAILURES_MS) failures = 0
        failedId = id
        failedAt = now
        failures++
        return failures <= MAX_RETRIES
    }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        if (!mediaItem.isPartyVideo) return episodes.createMediaSource(mediaItem)
        if (mediaItem.localConfiguration?.uri?.scheme == ODYSSEY_VIDEO_URI_SCHEME) {
            return downloadedVideoSourceFactory(downloadCache).createMediaSource(mediaItem)
        }
        val cookies = cookieHeader
        return DefaultMediaSourceFactory(videoStreamDataSource(context) { cookies }).createMediaSource(mediaItem)
    }

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider) = apply {
        episodes.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy) = apply {
        episodes.setLoadErrorHandlingPolicy(policy)
    }

    override fun getSupportedTypes(): IntArray = episodes.supportedTypes

    private companion object {
        const val MAX_RETRIES = 2
        const val RETRY_DELAY_MS = 2_000L
        const val FORGET_FAILURES_MS = 60_000L
    }
}
