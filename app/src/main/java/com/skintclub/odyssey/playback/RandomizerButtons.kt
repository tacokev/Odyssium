package com.skintclub.odyssey.playback

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.skintclub.odyssey.playback.queues.Queue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * "Next/Previous for Randomizer": the next and previous buttons go through the randomizer's list
 * ([Randomizer.history]) instead of the queue. Next past the end of it picks a new episode.
 * They move from the episode that's playing, which is added to the list if it isn't in it. An
 * episode that ends by itself is still followed by the next one in the queue.
 *
 * During a listening party ([inParty]) they're the party's instead.
 *
 * [play] plays a queue, paused or not, and returns the job that loads it.
 */
class RandomizerButtons(
    private val player: Player,
    private val library: OdysseyAutoLibrary,
    private val scope: () -> CoroutineScope,
    private val inParty: () -> Boolean,
    private val play: (Queue, Boolean) -> Job,
) {
    /** The setting. */
    val enabled = MutableStateFlow(false)

    /** The player for the media session, whose skips follow the setting. */
    val sessionPlayer = SessionPlayer()

    private var skipping: Job? = null

    /** Whether the buttons go through the randomizer's list now. */
    val active: Boolean get() = enabled.value && !inParty() && player.mediaItemCount > 0

    fun setEnabled(value: Boolean) {
        enabled.value = value
        sessionPlayer.updateCommands()
    }

    fun next(playWhenReady: Boolean = player.playWhenReady) = skip(forward = true, playWhenReady)

    /** Like the player's own previous button, [restarts] the episode first if it's a little way in. */
    fun previous(restarts: Boolean, playWhenReady: Boolean = player.playWhenReady) {
        if (restarts && skipping?.isActive != true && player.currentPosition > player.maxSeekToPreviousPosition) {
            player.seekTo(0)
            if (playWhenReady) resume()
        } else {
            skip(forward = false, playWhenReady)
        }
    }

    /** One at a time, so each quick press moves on from the one before it. */
    private fun skip(forward: Boolean, playWhenReady: Boolean) {
        val before = skipping
        skipping = scope().launch {
            before?.join()
            try {
                move(forward, playWhenReady)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't skip to another random episode")
            }
        }
    }

    private suspend fun move(forward: Boolean, playWhenReady: Boolean) {
        val albums = withContext(Dispatchers.IO) { library.albums() }
        fun episodesIn(name: String) = albums.firstOrNull { it.name == name }?.episodes.orEmpty()
        fun idOf(pick: Pair<String, Int>?) = pick?.let { episodesIn(it.first).getOrNull(it.second)?.get("id") }

        // One may have started while this was waiting.
        if (inParty()) return
        val playing = player.currentMediaItem?.mediaId ?: return
        val history = Randomizer.history.value
        var inList = true
        if (idOf(history.current) != playing) {
            val position = history.picks.indexOfLast { idOf(it) == playing }
            val album = albums.firstOrNull { album -> album.episodes.any { it["id"] == playing } }
            when {
                position >= 0 -> Randomizer.moveTo(position)
                album != null -> Randomizer.append(album.name to album.episodes.indexOfFirst { it["id"] == playing })
                // Something that's in no album, such as a podcast.
                else -> inList = false
            }
        }

        val (picks, position) = Randomizer.history.value
        when {
            forward && inList && position < picks.lastIndex -> Randomizer.moveTo(position + 1)
            forward -> {
                val pick = library.pickForRandomizer()
                if (inParty()) return
                if (pick == null) {
                    player.seekToNext()
                    return
                }
                Randomizer.record(pick)
            }
            !inList && position >= 0 -> Unit
            position > 0 -> Randomizer.moveTo(position - 1)
            else -> {
                player.seekTo(0)
                if (playWhenReady) resume()
                return
            }
        }
        val (name, index) = Randomizer.history.value.current ?: return
        play(library.queueOf(episodesIn(name), index), playWhenReady).join()
    }

    private fun resume() {
        player.prepare()
        player.play()
    }

    @OptIn(UnstableApi::class)
    inner class SessionPlayer : ForwardingPlayer(player) {
        /** For each listener, one that corrects the commands it was just told, which are the
         * player's own. */
        private val corrections = mutableMapOf<Player.Listener, Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            super.addListener(listener)
            if (listener in corrections) return
            val correction = object : Player.Listener {
                override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
                    if (active) listener.onAvailableCommandsChanged(this@SessionPlayer.availableCommands)
                }
            }
            corrections[listener] = correction
            super.addListener(correction)
        }

        override fun removeListener(listener: Player.Listener) {
            super.removeListener(listener)
            corrections.remove(listener)?.let { super.removeListener(it) }
        }

        fun updateCommands() = corrections.keys.toList().forEach { it.onAvailableCommandsChanged(availableCommands) }

        // There's always a next one, even at the end of the queue.
        override fun getAvailableCommands(): Player.Commands =
            super.getAvailableCommands().let { if (active) it.buildUpon().addAll(*SKIP_COMMANDS).build() else it }

        override fun isCommandAvailable(command: Int) = availableCommands.contains(command)

        override fun hasNextMediaItem() = active || super.hasNextMediaItem()

        override fun seekToNext() = if (active) next() else super.seekToNext()

        override fun seekToNextMediaItem() = if (active) next() else super.seekToNextMediaItem()

        override fun seekToPrevious() = if (active) previous(restarts = true) else super.seekToPrevious()

        override fun seekToPreviousMediaItem() = if (active) previous(restarts = false) else super.seekToPreviousMediaItem()
    }

    private companion object {
        val SKIP_COMMANDS = intArrayOf(
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        )
    }
}
