package com.skintclub.odyssey.party

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.skintclub.odyssey.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.abs
import kotlin.math.roundToInt

/** What [PartyFollower] needs from the service that owns the player. */
interface PartyPlayback {
    /** The full episode, on this person's own login. Throws, with a message to show, if they
     * can't have it: never the promo, which would put them out of step. */
    suspend fun itemFor(track: PartyTrack): MediaItem

    /** The party is about to use the player: put aside whatever was on it, and its settings. */
    fun takeOver()

    /** The party is done with the player, paused on its last episode. Its settings go back to how
     * they were, and so does what was on it, unless something else was started ([replaced]). */
    fun release(replaced: Boolean)

    /** Whether this person wants to stop at the end of this episode. */
    fun stopsAtEnd(): Boolean

    /** Forgets any audio cached for the episode [id], which turned out not to be all of it. */
    fun discard(id: String)
}

/**
 * Keeps [player] on the room's timeline. Everything here runs on the main thread, [scope]
 * included. [now] is the clock [party] uses.
 *
 * Playing or pausing the player directly (the notification, headphones being unplugged, another
 * app taking the audio) only affects this person: the party carries on, and playing again
 * catches up.
 */
class PartyFollower(
    private val player: Player,
    private val party: PartyClient,
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val playback: PartyPlayback,
) : Player.Listener {
    private val _error = MutableStateFlow<String?>(null)

    /** Why the current episode isn't playing here, or null if it is. */
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _paused = MutableStateFlow(false)

    /** This person's own pause. */
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private var track: PartyTrack? = null
    private var loadJob: Job? = null

    /** The item loaded for [track]. Once the player is on anything else, it's left alone. */
    private var item: MediaItem? = null
    private var active = false
    private var leavingToPlay = false

    /** What the player was last told here, to tell anyone else's play or pause apart. */
    private var playing = false
    private var ended = false

    /** The host has asked for whatever comes after the end of this episode. */
    private var movedOn = false
    private var lastSeek = 0L
    private val playhead = Playhead()

    /** Waits for the room to reach the point seeked to. See [start]. */
    private var startJob: Job? = null
    private var leadTries = 0

    /** How far ahead to aim, further each time the seek took too long to make it. */
    private val lead: Long get() = FIRST_LEAD_MS shl (leadTries - 1).coerceIn(0, MAX_LEAD_TRIES - 1)

    private val ownsPlayer: Boolean get() = item != null && player.currentMediaItem == item

    /** How far behind the room (or, if negative, ahead of it) the player is, or null when it
     * isn't playing along. */
    val driftMs: Long?
        get() = party.state.value.room?.takeIf { ownsPlayer && player.isPlaying }
            ?.let { room -> playhead.read()?.let { room.positionAt(party.clock.now()) - it } }

    init {
        player.addListener(this)
        scope.launch { party.state.collect { follow() } }
        scope.launch {
            while (isActive) {
                if (ownsPlayer && player.isPlaying) {
                    repeat((FOLLOW_MS / SAMPLE_MS).toInt()) {
                        delay(SAMPLE_MS)
                        playhead.read()
                    }
                } else {
                    delay(FOLLOW_MS)
                }
                follow()
            }
        }
    }

    fun setPaused(paused: Boolean) {
        _paused.value = paused
        follow()
    }

    /** Loads the current episode again, after an [error]. */
    fun retry() {
        val state = party.state.value
        state.room?.currentTrack?.let { load(it, state) }
    }

    /** Leaves the party, done with the player by the time this returns. If something else is about
     * to be played ([replaced]), what was on before the party isn't put back. */
    fun leave(replaced: Boolean) {
        leavingToPlay = replaced
        party.leave()
        follow()
        leavingToPlay = false
    }

    /** The player has given up on the current episode. */
    fun playbackFailed() {
        if (ownsPlayer) fail(CANT_LOAD)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!ownsPlayer) return
        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
            playing = false
            ended = true
            follow()
        } else if (player.playWhenReady != playing) {
            playing = player.playWhenReady
            setPaused(!playing)
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        if (!ownsPlayer) return
        if (playbackState == Player.STATE_ENDED) ended = true
        follow()
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) = follow()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (item == null || mediaItem == item) return
        // Something else was started. Leave it be.
        item = null
        startJob?.cancel()
        if (active) playback.release(replaced = true)
        active = false
    }

    private fun follow() {
        val state = party.state.value
        val room = state.room
        val current = room?.currentTrack
        if (current?.id != track?.id) {
            load(current, state)
            return
        }
        if (room == null || !ownsPlayer) return
        if (player.playbackState != Player.STATE_READY && player.playbackState != Player.STATE_ENDED) return
        // Silenced for a moment, by a phone call say. Catch up when it's over.
        if (player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) return

        val end = player.duration.takeIf { it != C.TIME_UNSET } ?: Long.MAX_VALUE
        if (isPromo(end)) {
            track?.let { playback.discard(it.id) }
            fail(CANT_LOAD)
            return
        }
        val target = room.positionAt(party.clock.now()).coerceAtMost(end)
        val drift = target - player.currentPosition
        if (state.status != PartyStatus.JOINED) movedOn = false

        if (!room.isPlaying || _paused.value) {
            setPlaying(false)
            setSpeed(1f)
            if (!room.isPlaying) {
                movedOn = false
                if (abs(drift) > START_TOLERANCE_MS) seek(target)
            }
            return
        }
        if (ended && end - target <= NEAR_END_MS) {
            moveOn(state, end)
            return
        }
        if (target >= end - 50) {
            // Let the last moment play out, as its end is what moves the host on. Someone who
            // gets here this late has to be taken to the end for that to happen.
            if (!player.playWhenReady || end - player.currentPosition > NEAR_END_MS) seek(end - 20)
            setSpeed(1f)
            setPlaying(true)
            return
        }
        if (!state.clockReady) return
        val (tooFar, _) = correction(drift)
        if (!player.playWhenReady) {
            start(target, end, drift)
        } else if (!tooFar) {
            playhead.read()?.let {
                setSpeed(correction(target - it).rate)
                if (BuildConfig.DEBUG) Timber.d("Party drift ${target - it} speed ${player.playbackParameters.speed}")
            }
        } else if (now() - lastSeek > SEEK_EVERY_MS) {
            setPlaying(false)
            aimAhead(target, end)
        }
    }

    /**
     * Starts playing in step. Seeking takes a while, and making up for it by speed alone would
     * take many times longer. So it's done in silence, to a point the room hasn't reached yet,
     * and playing starts from there when it does.
     */
    private fun start(target: Long, end: Long, drift: Long) {
        setSpeed(1f)
        val early = -drift
        when {
            !ended && early in 0..lead -> {
                startJob?.cancel()
                startJob = scope.launch {
                    delay(early)
                    leadTries = 0
                    setPlaying(true)
                }
            }
            // Close enough, or it can't be had any closer: the speed does the rest.
            !ended && (abs(drift) <= START_TOLERANCE_MS || (drift in 0..SEEK_EVERY_MS && leadTries >= MAX_LEAD_TRIES)) -> {
                leadTries = 0
                setPlaying(true)
            }
            else -> aimAhead(target, end)
        }
    }

    private fun aimAhead(target: Long, end: Long) {
        leadTries++
        setSpeed(1f)
        seek((target + lead).coerceAtMost(end - 20))
    }

    /** Only the host moves the party on. With nothing queued, it's left paused at the end. */
    private fun moveOn(state: PartyState, end: Long) {
        if (movedOn || !state.isHost || state.status != PartyStatus.JOINED) return
        movedOn = true
        if (playback.stopsAtEnd() || !party.next()) party.pause(end)
    }

    private fun load(next: PartyTrack?, state: PartyState) {
        loadJob?.cancel()
        track = next
        ended = false
        movedOn = false
        leadTries = 0
        _error.value = null
        if (next == null) {
            if (active) setPlaying(false)
            item = null
            if (state.room == null) _paused.value = false
            if (active) playback.release(replaced = leavingToPlay)
            active = false
            return
        }
        if (!active) playback.takeOver()
        active = true
        setSpeed(1f)
        setPlaying(false)
        item = null
        loadJob = scope.launch {
            val loaded = try {
                playback.itemFor(next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Couldn't load party episode ${next.id}")
                fail(e.message ?: CANT_LOAD)
                return@launch
            }
            val room = party.state.value.room ?: return@launch
            val start = room.positionAt(party.clock.now())
            setPlaying(false)
            player.setMediaItem(loaded, if (next.duration > 0) start.coerceIn(0, next.duration) else start)
            item = loaded
            player.prepare()
        }
    }

    private fun fail(message: String) {
        if (ownsPlayer) {
            setPlaying(false)
            player.stop()
        }
        item = null
        _error.value = message
    }

    /** Whether what loaded is the 30-second promo: [end] is nowhere near the episode's length. */
    private fun isPromo(end: Long) = end < PROMO_MAX_MS && (track?.duration ?: 0) > 2 * PROMO_MAX_MS

    private fun seek(position: Long) {
        startJob?.cancel()
        lastSeek = now()
        ended = false
        player.seekTo(position.coerceAtLeast(0))
    }

    private fun setPlaying(play: Boolean) {
        if (!play) startJob?.cancel()
        playing = play
        if (player.playWhenReady != play) player.playWhenReady = play
    }

    /**
     * Where the player really is. While playing, [Player.getCurrentPosition] is only brought up
     * to date every quarter of a second or so, and stands still in between. It's right when it
     * moves, so that's looked for often, and time is counted from there.
     */
    private inner class Playhead {
        private var reported = C.TIME_UNSET
        private var moved = C.TIME_UNSET
        private var movedAt = 0L

        /** Null when not playing, or until the position has been seen to move. */
        fun read(): Long? {
            if (!player.isPlaying) {
                reported = C.TIME_UNSET
                moved = C.TIME_UNSET
                return null
            }
            val position = player.currentPosition
            if (position != reported) {
                if (reported != C.TIME_UNSET) {
                    moved = position
                    movedAt = now()
                }
                reported = position
            }
            if (moved == C.TIME_UNSET || now() - movedAt > MAX_STANDSTILL_MS) return null
            return moved + ((now() - movedAt) * player.playbackParameters.speed).toLong()
        }
    }

    /** Whole half percents, as every change interrupts the audio pipeline. */
    private fun setSpeed(rate: Float) {
        val speed = (rate * 200).roundToInt() / 200f
        if (player.playbackParameters.speed != speed) player.setPlaybackSpeed(speed)
    }

    private companion object {
        const val FOLLOW_MS = 1_000L
        const val SAMPLE_MS = 25L
        const val MAX_STANDSTILL_MS = 1_500L
        const val START_TOLERANCE_MS = 100L
        const val SEEK_EVERY_MS = 2_000L
        const val FIRST_LEAD_MS = 500L
        const val MAX_LEAD_TRIES = 3
        const val NEAR_END_MS = 1_000L
        const val PROMO_MAX_MS = 60_000L
        const val CANT_LOAD = "This episode's audio couldn't be loaded."
    }
}
