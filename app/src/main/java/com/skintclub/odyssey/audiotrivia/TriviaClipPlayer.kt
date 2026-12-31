package com.skintclub.odyssey.audiotrivia

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.playback.AdFinder
import com.skintclub.odyssey.playback.RadioAds
import com.skintclub.odyssey.playback.RadioAdsStore
import com.skintclub.odyssey.playback.isFullyCached
import com.skintclub.odyssey.playback.isRadioFile
import com.skintclub.odyssey.playback.odysseyNetworkDataSource
import com.skintclub.odyssey.playback.playingCacheKey
import com.skintclub.odyssey.playback.playingSourceFile
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaItem
import com.skintclub.odyssey.playback.resolveOdysseyDataSpec
import com.skintclub.odyssey.playback.withPlayingCacheKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** What came of loading a clip (see [TriviaClipPlayer.load]). */
sealed interface TriviaClip {
    /** Ready to play, from [startMs] into the episode. */
    data class Ready(val startMs: Long) : TriviaClip

    /** This episode can't be used: it's too short, or it isn't known where its ads are. */
    data object Unsuitable : TriviaClip

    /** The episode couldn't be loaded. */
    data object Failed : TriviaClip
}

/** The game's own player: reads a downloaded episode from the download cache, streams the
 * rest, resolving the club's URLs just like the main player does - but never touches the
 * main player's queue, mini player or history. Logged out, it plays the radio versions, and
 * keeps the clips clear of their ads. */
@OptIn(UnstableApi::class)
class TriviaClipPlayer(context: Context, private val downloadCache: Cache) {
    private val appContext = context.applicationContext
    private val store = RadioAdsStore(appContext)
    private var radioAds: Map<String, RadioAds>? = null

    /** The CDN's file that's streamed for each cache key asked for. */
    private val streamedFiles = ConcurrentHashMap<String, String>()

    private val dataSourceFactory = run {
        val clubClient = ClubClient(appContext)
        val network = odysseyNetworkDataSource(
            DefaultDataSource.Factory(
                appContext,
                OkHttpDataSource.Factory(OkHttpClient()).setUserAgent(USER_AGENT),
            ),
        )
        val cached = CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(network)
            .setCacheWriteDataSinkFactory(null)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        ResolvingDataSource.Factory(cached) { asked ->
            val spec = withPlayingCacheKey(asked, downloadCache)
            if (spec.key?.let { isFullyCached(it, downloadCache) } == true) {
                spec
            } else {
                resolveOdysseyDataSpec(clubClient, spec).also { resolved ->
                    val file = resolved.uri.lastPathSegment
                    if (file != null) asked.key?.let { streamedFiles[it] = file }
                }
            }
        }
    }
    private val finder = AdFinder(dataSourceFactory)

    private val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(dataSourceFactory, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)),
        )
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true,
        )
        .build()

    private var endMessage: PlayerMessage? = null
    private var clipOver = false

    val position: Long get() = player.currentPosition
    val ended: Boolean get() = clipOver || player.playbackState == Player.STATE_ENDED
    var volume: Float
        get() = player.volume
        set(value) { player.volume = value }

    /** Loads [episode] and seeks to a random spot with room for a [clipMs] clip (see
     * [randomClipStart]), ready to play. [radioVersion] is for when the club's can't play: it has
     * ads to keep clear of. */
    suspend fun load(episode: Map<String, Any>, clipMs: Long, radioVersion: Boolean): TriviaClip {
        endMessage?.cancel()
        clipOver = false
        player.playWhenReady = false
        player.volume = 0f
        val item = odysseyEpisodeToMediaItem(appContext, episode, allowRadioVersion = radioVersion)
        player.setMediaItem(item)
        player.prepare()
        if (!player.awaitReady()) return TriviaClip.Failed.also { player.stop() }
        val durationMs = player.duration
        val ads = try {
            if (durationMs == C.TIME_UNSET) null else adsIn(item, durationMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Couldn't look for the ads in ${item.mediaId}")
            return TriviaClip.Failed.also { player.stop() }
        }
        val startMs = ads?.let { randomClipStart(durationMs, clipMs, it) }
            ?: return TriviaClip.Unsuitable.also { player.stop() }
        player.seekTo(startMs)
        if (!player.awaitReady()) return TriviaClip.Failed.also { player.stop() }
        // The game ends the clip itself, but not while the app is in the background.
        endMessage = player
            .createMessage { _, _ ->
                clipOver = true
                player.pause()
            }
            .setLooper(Looper.getMainLooper())
            .setPosition(startMs + clipMs)
            .send()
        return TriviaClip.Ready(startMs)
    }

    /** The parts of the audio [item] is playing that are or may be ads, or null if that isn't known. */
    private suspend fun adsIn(item: MediaItem, durationMs: Long): List<RadioAds.Ad>? {
        val id = item.mediaId
        val radio = (radioAds ?: store.radioAds().also { radioAds = it })[id]
        val uri = item.localConfiguration!!.uri
        val (cacheKey, downloaded, file) = withContext(Dispatchers.IO) {
            val key = playingCacheKey(uri, id, downloadCache)
            val recorded = playingSourceFile(key, downloadCache, downloadCache)
            if (isFullyCached(key, downloadCache)) {
                Triple(key, true, recorded)
            } else {
                val streamed = streamedFiles[item.localConfiguration!!.customCacheKey]
                // An unfinished download is played as far as it goes, and may be another version.
                val mixed = downloadCache.getCachedSpans(key).isNotEmpty() && recorded != streamed
                Triple(key, false, streamed.takeUnless { mixed })
            }
        }
        return when {
            file == null ->
                // A download from before its file was recorded can be either version. The radio
                // one's length gives it away.
                emptyList<RadioAds.Ad>().takeIf {
                    downloaded && (radio == null || abs(durationMs - radio.durationMs) > UNKNOWN_FILE_TOLERANCE_MS)
                }
            !isRadioFile(file) -> emptyList()
            radio == null -> null
            file == radio.airing && abs(durationMs - radio.durationMs) <= DURATION_TOLERANCE_MS -> radio.ads
            else -> avoidIn(item, cacheKey, file, radio, durationMs)
        }
    }

    /** What to keep clear of in another airing than the one there are timestamps for. */
    private suspend fun avoidIn(
        item: MediaItem,
        cacheKey: String,
        file: String,
        radio: RadioAds,
        durationMs: Long,
    ): List<RadioAds.Ad>? {
        // Nothing's known about the ads in other airings of an episode that had none.
        val firstAd = radio.ads.firstOrNull() ?: return null
        store.foundAds(item.mediaId, file)?.takeIf { it.size == radio.ads.size }?.let { return it }
        val place = store.places(item.mediaId, radio)?.first()?.firstOrNull() ?: return null
        // Finding every ad can take most of a minute. There's room enough for a clip before the
        // first one, if that's still where it was.
        if (!finder.startsInPlace(item.localConfiguration!!.uri, cacheKey, place)) return null
        return listOf(RadioAds.Ad(firstAd.startMs, durationMs))
    }

    fun play() {
        if (!clipOver) player.play()
    }

    fun pause() = player.pause()

    fun stop() {
        endMessage?.cancel()
        player.stop()
    }

    fun release() = player.release()

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        const val DURATION_TOLERANCE_MS = 2_000L
        const val UNKNOWN_FILE_TOLERANCE_MS = 10_000L
    }
}

/** How far a clip stays from the start and the end of its episode, to leave out the intro and
 * the closing credits. */
const val CLIP_EDGE_MS = 60_000L

/** How far a clip stays from an ad. */
private const val CLIP_AD_MARGIN_MS = 2_000L

/** A random start for a [clipMs] clip that's all at least [CLIP_EDGE_MS] from either end of the
 * episode and clear of its [ads], or null if there's no room for one. */
fun randomClipStart(durationMs: Long, clipMs: Long, ads: List<RadioAds.Ad>, random: Random = Random): Long? {
    val latest = durationMs - CLIP_EDGE_MS - clipMs
    val starts = mutableListOf<LongRange>()
    var from = CLIP_EDGE_MS
    ads.sortedBy { it.startMs }.forEach { ad ->
        starts += from..min(latest, ad.startMs - CLIP_AD_MARGIN_MS - clipMs)
        from = max(from, ad.endMs + CLIP_AD_MARGIN_MS)
    }
    starts += from..latest
    val possible = starts.filterNot { it.isEmpty() }
    if (possible.isEmpty()) return null
    var pick = random.nextLong(possible.sumOf { it.last - it.first + 1 })
    possible.forEach { range ->
        val size = range.last - range.first + 1
        if (pick < size) return range.first + pick
        pick -= size
    }
    return null
}

private suspend fun Player.awaitReady(timeoutMs: Long = 20_000): Boolean =
    withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val main = Handler(Looper.getMainLooper())
            val listener = object : Player.Listener {
                fun finish(value: Boolean) {
                    removeListener(this)
                    if (cont.isActive) cont.resume(value)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) finish(true)
                }

                override fun onPlayerError(error: PlaybackException) = finish(false)
            }
            cont.invokeOnCancellation { main.post { removeListener(listener) } }
            when {
                playerError != null -> cont.resume(false)
                playbackState == Player.STATE_READY -> cont.resume(true)
                else -> addListener(listener)
            }
        }
    } ?: false
