package com.skintclub.odyssey.playback

import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_MODE_URI_SCHEME
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_URI_SCHEME
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import kotlin.math.abs

/**
 * Skips the ads in free radio episodes ("Skip Ads"), by asking [player] for a message at the
 * start of each one. Seeking into an ad doesn't pass its start, so it plays from there.
 *
 * Timestamps only fit the airing they were made from, so they're only used when the audio is known
 * to be from that file (see [playingSourceFile]). In anything else the ads are looked for by the
 * story around them (see [AdFinder]). The club version, which has the same content id but no ads,
 * is left alone. If its audio can't be told from an airing's, there's nothing between the two
 * sides of an ad in it, so it isn't cut either.
 */
class AdSkipper(
    private val player: ExoPlayer,
    private val downloadCache: Cache,
    private val playerCache: Cache,
    dataSourceFactory: DataSource.Factory,
    private val store: RadioAdsStore,
) : Player.Listener {
    var enabled = false
        set(value) {
            field = value
            restart()
        }

    var radioAds: Map<String, RadioAds> = emptyMap()
        set(value) {
            field = value
            restart()
        }

    /** The ads known so far in the audio of [mediaId], played from [cacheKey], that came from
     * [sourceFile] (null if unknown). */
    private class Plan(val mediaId: String, val cacheKey: String, val sourceFile: String?) {
        var ads = emptyList<RadioAds.Ad>()
    }

    /** The current item's ads that will be skipped, for showing where they are. */
    val currentAds = MutableStateFlow(emptyList<RadioAds.Ad>())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val finder = AdFinder(dataSourceFactory)
    private var plan: Plan? = null
    private var search: Job? = null
    private var messages = emptyList<PlayerMessage>()

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) {
            if (plan?.mediaId == player.currentMediaItem?.mediaId) schedule() else restart()
        }
        // Which file it's playing is only known once it has loaded some.
        if (plan == null && events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)) start()
    }

    fun release() {
        player.removeListener(this)
        scope.cancel()
    }

    private fun restart() {
        search?.cancel()
        plan = null
        schedule()
        start()
    }

    private fun start() {
        val item = player.currentMediaItem ?: return
        if (!enabled || player.playbackState != Player.STATE_READY || !item.mayBeRadio()) return
        val radio = radioAds[item.mediaId]?.takeIf { it.ads.isNotEmpty() } ?: return
        val cacheKey = playingCacheKey(item.localConfiguration?.uri, item.mediaId, downloadCache)
        val sourceFile = playingSourceFile(cacheKey, downloadCache, playerCache)
        val plan = Plan(item.mediaId, cacheKey, sourceFile)
        this.plan = plan
        if (sourceFile == radio.airing && abs(player.duration - radio.durationMs) <= DURATION_TOLERANCE_MS) {
            plan.ads = radio.ads
            schedule()
        } else if (sourceFile?.let(::isRadioFile) ?: item.isRadio()) {
            search = scope.launch { findAds(item, plan, radio) }
        }
    }

    private suspend fun findAds(item: MediaItem, plan: Plan, radio: RadioAds) {
        try {
            val saved = plan.sourceFile?.let { store.foundAds(plan.mediaId, it) }
            if (saved != null) {
                plan.ads = saved
                schedule()
                return
            }
            val places = store.places(plan.mediaId, radio) ?: return
            finder.find(
                uri = item.localConfiguration!!.uri,
                cacheKey = plan.cacheKey,
                ads = places,
                searchAll = isFullyCached(plan.cacheKey, downloadCache, playerCache),
            ) { ad ->
                withContext(Dispatchers.Main) {
                    plan.ads += ad
                    schedule()
                }
            }
            plan.sourceFile
                ?.takeIf { it == playingSourceFile(plan.cacheKey, downloadCache, playerCache) }
                ?.let { store.saveFoundAds(plan.mediaId, it, plan.ads) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.w(e, "Couldn't look for the ads in ${plan.mediaId}")
        }
    }

    private fun schedule() {
        messages.forEach { it.cancel() }
        val plan = plan
        currentAds.value = plan?.ads.orEmpty()
        messages = plan?.ads.orEmpty().map { ad ->
            player
                .createMessage { _, _ -> skip(plan!!, ad) }
                .setLooper(Looper.getMainLooper())
                .setPosition(player.currentMediaItemIndex, ad.startMs)
                // Rewinding to before the ad skips it again.
                .setDeleteAfterDelivery(false)
                .send()
        }
    }

    private fun skip(plan: Plan, ad: RadioAds.Ad) {
        // The user may have moved on while the message was on its way.
        if (this.plan !== plan || player.currentMediaItem?.mediaId != plan.mediaId) return
        if (!ad.isPlaying()) return
        // Audio from another file may have been added since.
        val playing = playingSourceFile(plan.cacheKey, downloadCache, playerCache)
        if (playing != plan.sourceFile) {
            Timber.i("Checking the ads in ${plan.mediaId} again: now playing $playing, not ${plan.sourceFile}")
            restart()
            val now = this.plan ?: return
            now.ads.firstOrNull { it.isPlaying() }?.let { seekPast(now, it) }
            return
        }
        seekPast(plan, ad)
    }

    private fun RadioAds.Ad.isPlaying() = player.currentPosition in startMs - POSITION_TOLERANCE_MS until endMs

    private fun seekPast(plan: Plan, ad: RadioAds.Ad) {
        val late = player.currentPosition - ad.startMs
        Timber.i("Skipping an ad in ${plan.mediaId}: ${ad.startMs} to ${ad.endMs} ms, $late ms late")
        val duration = player.duration
        player.seekTo(if (duration == C.TIME_UNSET) ad.endMs else ad.endMs.coerceAtMost(duration))
    }

    private fun MediaItem.isRadio() =
        localConfiguration?.uri?.scheme.let { it == ODYSSEY_RADIO_URI_SCHEME || it == ODYSSEY_RADIO_MODE_URI_SCHEME }

    /** False for what's certainly the club version or a promo clip. A queue restored after a
     * restart has only the bare content id, whichever it was (see
     * [com.skintclub.odyssey.extensions.toMediaItem]), so that goes by the file. */
    private fun MediaItem.mayBeRadio() = isRadio() || localConfiguration?.uri?.toString() == mediaId

    private companion object {
        const val POSITION_TOLERANCE_MS = 1_000L
        const val DURATION_TOLERANCE_MS = 2_000L
    }
}
