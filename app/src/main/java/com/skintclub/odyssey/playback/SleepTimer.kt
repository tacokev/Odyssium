package com.skintclub.odyssey.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pauses playback after a while or at the end of the episode, with Metrolist's options: finish the
 * episode that's playing when the time runs out, and fade the volume out before pausing.
 */
class SleepTimer(
    private val scope: CoroutineScope,
    val player: Player,
    /** How to pause when it's time. */
    private val pause: () -> Unit = player::pause,
) : Player.Listener {
    private var sleepTimerJob: Job? = null
    private var fadeJob: Job? = null
    /** The volume to put back afterwards; set only once a fade has actually started. */
    private var volumeBeforeFade: Float? = null

    var triggerTime by mutableStateOf(-1L)
        private set
    var pauseWhenSongEnd by mutableStateOf(false)
        private set

    /** The volume fades to silence over the last [FADE_MS] before pausing. */
    var fadeOut by mutableStateOf(false)
        private set

    /** When the time runs out, the episode that's playing finishes before pausing. */
    var finishCurrentSong by mutableStateOf(false)
        private set

    val isActive: Boolean
        get() = triggerTime != -1L || pauseWhenSongEnd

    /** Kept for older callers: [minute] minutes, or -1 for the end of the episode. */
    fun start(minute: Int) {
        if (minute == -1) stopAfterCurrentSong(fadeOut = false) else start(minute * 60_000L, fadeOut = false, finishCurrentSong = false)
    }

    fun start(
        durationMs: Long,
        fadeOut: Boolean,
        finishCurrentSong: Boolean,
    ) {
        clear()
        this.fadeOut = fadeOut
        this.finishCurrentSong = finishCurrentSong
        triggerTime = System.currentTimeMillis() + durationMs
        sleepTimerJob =
            scope.launch {
                if (finishCurrentSong) {
                    delay(durationMs)
                    // Time's up: let the episode finish, then pause (fading its last seconds).
                    triggerTime = -1L
                    beginPauseAtSongEnd()
                } else {
                    if (fadeOut) {
                        delay((durationMs - FADE_MS).coerceAtLeast(0L))
                        fadeVolume(durationMs.coerceAtMost(FADE_MS))
                    } else {
                        delay(durationMs)
                    }
                    pause()
                    restoreVolume()
                    triggerTime = -1L
                    this@SleepTimer.fadeOut = false
                }
            }
    }

    /** Pauses when the playing episode ends, fading its last seconds out when [fadeOut]. */
    fun stopAfterCurrentSong(fadeOut: Boolean) {
        clear()
        this.fadeOut = fadeOut
        beginPauseAtSongEnd()
    }

    private fun beginPauseAtSongEnd() {
        pauseWhenSongEnd = true
        if (!fadeOut) return
        fadeJob =
            scope.launch {
                val fullVolume = player.volume
                while (isActive) {
                    val duration = player.duration
                    if (duration != C.TIME_UNSET && duration > 0) {
                        val remaining = (duration - player.currentPosition).coerceAtLeast(0L)
                        if (remaining < FADE_MS) {
                            if (volumeBeforeFade == null) volumeBeforeFade = fullVolume
                            player.volume = fullVolume * (remaining.toFloat() / FADE_MS).coerceIn(0f, 1f)
                        } else if (volumeBeforeFade != null) {
                            // Seeked back out of the fade: full volume again.
                            player.volume = fullVolume
                            volumeBeforeFade = null
                        }
                    }
                    delay(100)
                }
            }
    }

    private suspend fun fadeVolume(fadeMs: Long) {
        val fullVolume = player.volume
        volumeBeforeFade = fullVolume
        val steps = (fadeMs / 100).coerceAtLeast(1)
        for (step in 1..steps) {
            delay(100)
            player.volume = fullVolume * (1f - step.toFloat() / steps)
        }
    }

    private fun restoreVolume() {
        fadeJob?.cancel()
        fadeJob = null
        volumeBeforeFade?.let { player.volume = it }
        volumeBeforeFade = null
    }

    fun clear() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        restoreVolume()
        pauseWhenSongEnd = false
        triggerTime = -1L
        fadeOut = false
        finishCurrentSong = false
    }

    private fun pauseAtSongEnd() {
        pauseWhenSongEnd = false
        pause()
        restoreVolume()
        fadeOut = false
        finishCurrentSong = false
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        if (pauseWhenSongEnd) pauseAtSongEnd()
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        if (playbackState == Player.STATE_ENDED && pauseWhenSongEnd) pauseAtSongEnd()
    }

    private companion object {
        const val FADE_MS = 10_000L
    }
}
