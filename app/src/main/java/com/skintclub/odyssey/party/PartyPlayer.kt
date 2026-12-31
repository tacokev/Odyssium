package com.skintclub.odyssey.party

import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The player as this person's controls see it: the app's own, the notification's, headphones'
 * and Android Auto's. Outside a party ([active] is false) it's just [player].
 *
 * During one, the host's controls ask the party, and take effect when the server announces them,
 * as they do for everyone. A guest's play and pause only affect this phone, and the rest does
 * nothing. What's playing can't be replaced from here: that takes leaving the party first.
 *
 * [PartyFollower] uses [player] itself.
 */
class PartyPlayer(
    private val player: Player,
    private val party: PartyClient,
    private val follower: PartyFollower,
    private val active: StateFlow<Boolean>,
    scope: CoroutineScope,
) : ForwardingPlayer(player) {
    private val inParty: Boolean get() = active.value
    private val isHost: Boolean get() = party.state.value.isHost
    private val length: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE

    /** Where the party is, which is right even while this phone is still loading. */
    private val position: Long
        get() = party.state.value.room?.positionAt(party.clock.now())?.coerceAtMost(length) ?: 0

    private val listeners = mutableListOf<Player.Listener>()

    /** Hears of [player]'s commands after everyone else, to correct what they were told. */
    private val correction = object : Player.Listener {
        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            if (inParty) announceCommands()
        }
    }

    init {
        scope.launch {
            combine(active, party.state) { active, state ->
                Triple(active, state.isHost, state.room?.queue.isNullOrEmpty())
            }.distinctUntilChanged().collect { announceCommands() }
        }
    }

    private fun announceCommands() {
        if (listeners.isEmpty()) return
        val commands = availableCommands
        listeners.toList().forEach { it.onAvailableCommandsChanged(commands) }
    }

    override fun addListener(listener: Player.Listener) {
        super.addListener(listener)
        listeners += listener
        player.removeListener(correction)
        player.addListener(correction)
    }

    override fun removeListener(listener: Player.Listener) {
        super.removeListener(listener)
        listeners -= listener
    }

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands()
        if (!inParty) return commands
        val hasNext = !party.state.value.room?.queue.isNullOrEmpty()
        return commands.buildUpon()
            .removeAll(
                Player.COMMAND_SET_MEDIA_ITEM,
                Player.COMMAND_CHANGE_MEDIA_ITEMS,
                Player.COMMAND_SET_SPEED_AND_PITCH,
                Player.COMMAND_SET_SHUFFLE_MODE,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            )
            .addIf(Player.COMMAND_SEEK_TO_NEXT, isHost && hasNext)
            .addIf(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, isHost && hasNext)
            .addIf(Player.COMMAND_SEEK_TO_PREVIOUS, isHost)
            .addIf(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, isHost)
            .removeIf(Player.COMMAND_SEEK_TO_DEFAULT_POSITION, !isHost)
            .removeIf(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, !isHost)
            .removeIf(Player.COMMAND_SEEK_BACK, !isHost)
            .removeIf(Player.COMMAND_SEEK_FORWARD, !isHost)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    // ---- Playing and pausing ----

    override fun play() = setPlayWhenReady(true)

    override fun pause() = setPlayWhenReady(false)

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        val room = party.state.value.room
        when {
            !inParty || room == null -> super.setPlayWhenReady(playWhenReady)
            !isHost -> follower.setPaused(!playWhenReady)
            !playWhenReady -> if (room.isPlaying) party.pause(position)
            else -> {
                // The host may have been paused alone, by unplugging headphones say.
                if (follower.paused.value) follower.setPaused(false)
                if (!room.isPlaying) party.play(if (position >= length - AT_END_MS) 0 else position)
            }
        }
    }

    override fun stop() = if (inParty) pause() else super.stop()

    /** Play buttons call this first when the player has stopped, as it does after an error. */
    override fun prepare() {
        if (!inParty) super.prepare() else if (follower.error.value != null) follower.retry()
    }

    // ---- Moving around ----

    /** Does [ask] if this is the host's to ask, or [otherwise] outside a party. */
    private inline fun control(otherwise: () -> Unit, ask: () -> Unit) {
        if (!inParty) otherwise() else if (isHost) ask()
    }

    private fun seekParty(to: Long) = party.seek(to.coerceIn(0, length))

    override fun seekTo(positionMs: Long) = control({ super.seekTo(positionMs) }) { seekParty(positionMs) }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) =
        control({ super.seekTo(mediaItemIndex, positionMs) }) { seekParty(if (positionMs == C.TIME_UNSET) 0 else positionMs) }

    override fun seekToDefaultPosition() = control({ super.seekToDefaultPosition() }) { seekParty(0) }

    override fun seekToDefaultPosition(mediaItemIndex: Int) =
        control({ super.seekToDefaultPosition(mediaItemIndex) }) { seekParty(0) }

    override fun seekBack() = control({ super.seekBack() }) { seekParty(position - seekBackIncrement) }

    override fun seekForward() = control({ super.seekForward() }) { seekParty(position + seekForwardIncrement) }

    override fun seekToNext() = control({ super.seekToNext() }) { party.next() }

    override fun seekToNextMediaItem() = control({ super.seekToNextMediaItem() }) { party.next() }

    /** As outside a party: back to the start first, unless it's only just begun. */
    override fun seekToPrevious() = control({ super.seekToPrevious() }) {
        if (position > maxSeekToPreviousPosition || !party.previous()) seekParty(0)
    }

    override fun seekToPreviousMediaItem() = control({ super.seekToPreviousMediaItem() }) {
        if (!party.previous()) seekParty(0)
    }

    // ---- The party's own: its speed, and what's playing ----

    override fun setPlaybackSpeed(speed: Float) {
        if (!inParty) super.setPlaybackSpeed(speed)
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = super.setPlaybackParameters(
        if (inParty) PlaybackParameters(player.playbackParameters.speed, playbackParameters.pitch) else playbackParameters,
    )

    override fun setShuffleModeEnabled(shuffleModeEnabled: Boolean) {
        if (!inParty) super.setShuffleModeEnabled(shuffleModeEnabled)
    }

    override fun setMediaItem(mediaItem: MediaItem) {
        if (!inParty) super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        if (!inParty) super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        if (!inParty) super.setMediaItem(mediaItem, resetPosition)
    }

    override fun setMediaItems(mediaItems: List<MediaItem>) {
        if (!inParty) super.setMediaItems(mediaItems)
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, resetPosition: Boolean) {
        if (!inParty) super.setMediaItems(mediaItems, resetPosition)
    }

    override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        if (!inParty) super.setMediaItems(mediaItems, startIndex, startPositionMs)
    }

    override fun addMediaItem(mediaItem: MediaItem) {
        if (!inParty) super.addMediaItem(mediaItem)
    }

    override fun addMediaItem(index: Int, mediaItem: MediaItem) {
        if (!inParty) super.addMediaItem(index, mediaItem)
    }

    override fun addMediaItems(mediaItems: List<MediaItem>) {
        if (!inParty) super.addMediaItems(mediaItems)
    }

    override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) {
        if (!inParty) super.addMediaItems(index, mediaItems)
    }

    override fun moveMediaItem(currentIndex: Int, newIndex: Int) {
        if (!inParty) super.moveMediaItem(currentIndex, newIndex)
    }

    override fun moveMediaItems(fromIndex: Int, toIndex: Int, newIndex: Int) {
        if (!inParty) super.moveMediaItems(fromIndex, toIndex, newIndex)
    }

    override fun replaceMediaItem(index: Int, mediaItem: MediaItem) {
        if (!inParty) super.replaceMediaItem(index, mediaItem)
    }

    override fun replaceMediaItems(fromIndex: Int, toIndex: Int, mediaItems: List<MediaItem>) {
        if (!inParty) super.replaceMediaItems(fromIndex, toIndex, mediaItems)
    }

    override fun removeMediaItem(index: Int) {
        if (!inParty) super.removeMediaItem(index)
    }

    override fun removeMediaItems(fromIndex: Int, toIndex: Int) {
        if (!inParty) super.removeMediaItems(fromIndex, toIndex)
    }

    override fun clearMediaItems() {
        if (!inParty) super.clearMediaItems()
    }

    private companion object {
        const val AT_END_MS = 100L
    }
}
