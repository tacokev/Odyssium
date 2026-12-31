package com.skintclub.odyssey.party

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.math.abs

/** [PartyFollower] with a pretend player that takes time to load and seek, against a pretend
 * server whose clock is far from this one's. */
@OptIn(ExperimentalCoroutinesApi::class)
class PartyFollowerTest {
    private val length = 1_500_000L
    private val a = PartyTrack("a", "A", duration = length)
    private val b = PartyTrack("b", "B", duration = length)

    @Test
    fun `joining part way through catches up and stays in step`() = party {
        join(room(a, playing = true, position = 60_000))
        run(2_000)
        assertInStep() // Right from the start, not after a while of catching up.
        run(10_000)
        assertInStep()
        assertEquals("back to normal speed", 1f, player.speed)
    }

    @Test
    fun `a position that's only reported now and then isn't mistaken for drift`() = party {
        join(room(a, playing = true, position = 60_000))
        run(3_000)
        player.speedChanges = 0
        repeat(30) {
            run(1_000)
            assertInStep()
        }
        assertTrue("${player.speedChanges} speed changes", player.speedChanges <= 2)
    }

    @Test
    fun `pause, seek and play carry over`() = party {
        join(room(a, playing = true, position = 60_000))
        run(5_000)
        announce(Playback("pause", "a", position = 70_000))
        run(1_000)
        assertFalse(player.playWhenReady)
        assertEquals(70_000L, player.position)
        announce(Playback("seek", "a", position = 200_000))
        run(1_000)
        assertEquals(200_000L, player.position)
        announce(Playback("play", "a", position = 200_000))
        run(20_000)
        assertInStep()
        assertFalse("these weren't this person's own pauses", follower.paused.value)
    }

    @Test
    fun `pausing just here, then catching up`() = party {
        join(room(a, playing = true))
        run(5_000)
        player.pressPlayPause(false)
        run(20_000)
        assertTrue(follower.paused.value)
        assertFalse(player.playWhenReady)
        assertTrue(client.state.value.room!!.isPlaying)
        player.pressPlayPause(true)
        run(20_000)
        assertInStep()
    }

    @Test
    fun `only the host moves on at the end, once`() = party {
        join(room(a, playing = true, position = length - 5_000, queue = listOf(b), host = "me"))
        run(9_000)
        assertEquals(listOf("change_track", "play"), sent().map { it.action })
        assertEquals("b", sent().first().trackId)
        announce(Playback("change_track", "b", track = b))
        announce(Playback("play", "b"))
        run(20_000)
        assertEquals("b", player.item?.mediaId)
        assertInStep()
    }

    @Test
    fun `a guest waits at the end, unless made host`() = party {
        join(room(a, playing = true, position = length - 5_000, queue = listOf(b)))
        run(9_000)
        assertEquals(emptyList<Playback>(), sent())
        receive(PartyMessage.HostChanged("me", "Me"))
        run(1_000)
        assertEquals("b", sent().first().trackId)
    }

    @Test
    fun `with nothing queued the host pauses at the end, and can go back from there`() = party {
        join(room(a, playing = true, position = length - 3_000, host = "me"))
        run(6_000)
        assertEquals(listOf(Playback("pause", "a", length)), sent())
        announce(Playback("pause", "a", position = length))
        run(2_000)
        announce(Playback("seek", "a", position = 10_000))
        announce(Playback("play", "a", position = 10_000))
        run(20_000)
        assertInStep()
    }

    @Test
    fun `no login means a message, not a promo`() = party {
        problem = SignInNeeded()
        join(room(a, playing = true))
        run(3_000)
        assertEquals("Sign in to the Club to hear this episode.", follower.error.value)
        assertNull(player.item)
        problem = null
        follower.retry()
        run(20_000)
        assertNull(follower.error.value)
        assertInStep()
    }

    @Test
    fun `a promo that was cached as the episode is thrown away`() = party {
        player.duration = 30_000
        join(room(a, playing = true))
        run(3_000)
        assertFalse(player.playWhenReady)
        assertEquals(listOf("a"), discarded)
        assertEquals("This episode's audio couldn't be loaded.", follower.error.value)
    }

    @Test
    fun `something else being played is left alone`() = party {
        join(room(a, playing = true))
        run(5_000)
        val other = MediaItem.Builder().setMediaId("other").build()
        player.start(other)
        run(20_000)
        assertEquals(other, player.item)
        assertEquals(1f, player.speed)
        assertTrue(player.playWhenReady)
        assertEquals(20_000L, player.position)
        assertEquals(true, replaced)
        // The party's next episode has the player again.
        announce(Playback("change_track", "b", track = b))
        announce(Playback("play", "b"))
        run(5_000)
        assertTrue(takenOver)
        assertInStep()
    }

    @Test
    fun `something else being played carries on when the party ends`() = party {
        join(room(a, playing = true))
        run(5_000)
        player.start(MediaItem.Builder().setMediaId("other").build())
        client.leave()
        run(1_000)
        assertTrue(player.playWhenReady)
        assertEquals("other", player.item?.mediaId)
    }

    @Test
    fun `a host falling asleep pauses the party at the end`() = party {
        stopsAtEnd = true
        join(room(a, playing = true, position = length - 3_000, queue = listOf(b), host = "me"))
        run(6_000)
        assertEquals(listOf(Playback("pause", "a", length)), sent())
    }

    @Test
    fun `the player is let go when the party ends`() = party {
        join(room(a, playing = true))
        run(5_000)
        assertTrue(takenOver)
        client.leave()
        run(1_000)
        assertFalse(player.playWhenReady)
        assertEquals("this person's own queue comes back", false, replaced)
    }

    // ---- The pretend player and server ----

    @Test
    fun `a guest's controls only pause and resume this phone`() = party {
        join(room(a, playing = true, position = 60_000, queue = listOf(b)))
        run(3_000)
        controls.pause()
        assertFalse(player.playWhenReady)
        controls.seekTo(5_000)
        controls.seekToNext()
        controls.seekToPrevious()
        controls.seekForward()
        controls.setMediaItem(MediaItem.Builder().setMediaId("other").build())
        controls.clearMediaItems()
        controls.setPlaybackSpeed(2f)
        run(10_000)
        assertEquals("a", player.item?.mediaId)
        assertEquals(1f, player.speed)
        controls.play()
        run(3_000)
        assertInStep()
        assertEquals(emptyList<Playback>(), sent())
    }

    @Test
    fun `the host's controls ask the party and wait for its answer`() = party {
        join(room(a, playing = true, position = 60_000, queue = listOf(b), host = "me"))
        run(3_000)
        controls.pause()
        assertTrue("not until the server says so", player.playWhenReady)
        assertEquals("pause", sent().single().action)
        assertEquals(63_000.0, sent().single().position.toDouble(), 100.0)
        announce(Playback("pause", "a", 63_000))
        run(1_000)
        assertFalse(player.playWhenReady)
        controls.play()
        controls.seekTo(90_000)
        controls.seekTo(length + 5_000)
        assertEquals(listOf(Playback("play", "a", 63_000), Playback("seek", "a", 90_000), Playback("seek", "a", length)), sent().drop(1))
        controls.seekToNext()
        assertEquals(listOf("change_track", "play"), sent().drop(4).map { it.action })
        assertEquals(listOf("b", "b"), sent().drop(4).map { it.trackId })
    }

    @Test
    fun `a host paused alone resumes without asking the party`() = party {
        join(room(a, playing = true, position = 60_000, host = "me"))
        run(3_000)
        player.pressPlayPause(false) // Headphones unplugged, say.
        run(5_000)
        controls.play()
        run(3_000)
        assertInStep()
        assertEquals(emptyList<Playback>(), sent())
    }

    @Test
    fun `playing again from the end starts over`() = party {
        join(room(a, playing = false, position = length, host = "me"))
        run(3_000)
        controls.play()
        assertEquals(listOf(Playback("play", "a", 0)), sent())
    }

    @Test
    fun `play tries again after an error`() = party {
        problem = Exception("no signal")
        join(room(a, playing = true, position = 60_000))
        run(1_000)
        assertEquals("no signal", follower.error.value)
        problem = null
        controls.prepare()
        controls.play()
        run(3_000)
        assertInStep()
    }

    @Test
    fun `leaving to play something else is done at once`() = party {
        join(room(a, playing = true))
        run(3_000)
        follower.leave(replaced = true)
        assertFalse(takenOver)
        assertEquals(true, replaced)
        controls.setMediaItem(MediaItem.Builder().setMediaId("other").build(), 0)
        controls.play()
        run(5_000)
        assertEquals("other", player.item?.mediaId)
        assertTrue(player.playWhenReady)
    }

    private fun party(test: Harness.() -> Unit) = runTest {
        // Not the test's own scope, as following never finishes.
        val scope = CoroutineScope(coroutineContext + Job())
        try {
            Harness(this, scope).test()
        } finally {
            scope.cancel()
        }
    }

    private inner class Harness(private val test: TestScope, scope: CoroutineScope) : PartyPlayback {
        private val clock = { test.testScheduler.currentTime }
        private lateinit var listener: WebSocketListener
        private val messages = mutableListOf<ByteString>()
        private var revision = 1L
        var problem: Exception? = null
        private val active = MutableStateFlow(false)
        val takenOver get() = active.value
        var replaced: Boolean? = null
        var stopsAtEnd = false
        val discarded = mutableListOf<String>()
        val player = FakePlayer(scope, clock)

        private val socket = object : WebSocket {
            override fun request() = Request.Builder().url("wss://x.com/ws").build()
            override fun queueSize() = 0L
            override fun send(text: String) = false
            override fun close(code: Int, reason: String?) = true
            override fun cancel() = Unit
            override fun send(bytes: ByteString): Boolean {
                messages += bytes
                return true
            }
        }
        val client = PartyClient(scope, { _, l -> socket.also { listener = l } }, clock)
        val follower = PartyFollower(player.player, client, scope, clock, this)
        val controls = PartyPlayer(player.player, client, follower, active, scope)

        override suspend fun itemFor(track: PartyTrack): MediaItem {
            delay(200)
            problem?.let { throw it }
            return MediaItem.Builder().setMediaId(track.id).build()
        }
        override fun takeOver() { active.value = true }
        override fun release(replaced: Boolean) {
            active.value = false
            this.replaced = replaced
        }
        override fun stopsAtEnd() = stopsAtEnd
        override fun discard(id: String) { discarded += id }

        private fun serverNow() = clock() + SERVER_AHEAD_MS

        fun room(track: PartyTrack, playing: Boolean, position: Long = 0, queue: List<PartyTrack> = emptyList(), host: String = "them") =
            PartyRoom("ABCD1234", host, emptyList(), track, playing, position, serverNow(), queue, revision)

        fun join(room: PartyRoom) {
            client.join("wss://x.com/ws", "ABCD1234", "Me")
            listener.onOpen(socket, Response.Builder().request(socket.request()).protocol(Protocol.HTTP_1_1).code(101).message("").build())
            receive(PartyMessage.JoinApproved("me", "token", room))
            run(20)
            // The answer to the first ping, 40 ms after it was sent.
            run(20)
            receive(PartyMessage.Pong(clock() - 40, serverNow() - 20, serverNow() - 20))
        }

        fun receive(message: PartyMessage) {
            listener.onMessage(socket, encodeFromServer(message).toByteString())
            run(1)
        }

        fun announce(playback: Playback) =
            receive(PartyMessage.SyncPlayback(playback.copy(serverTime = serverNow(), revision = ++revision)))

        /** The playback requests sent so far, without their timestamps. */
        fun sent() = messages.map { PartyProto.decode(it.toByteArray()) }.filterIsInstance<PartyMessage.PlaybackAction>()
            .map { it.playback.copy(capturedAtServerTime = 0) }

        /** Keeps the connection alive while time passes. */
        fun run(ms: Long) = test.advanceTimeBy(ms)

        fun assertInStep() {
            val drift = client.state.value.room!!.position + serverNow() - client.state.value.room!!.lastUpdate - player.position
            assertTrue("$drift ms off", abs(drift) <= 65)
            assertTrue(player.playWhenReady)
        }
    }

    /** The parts of [Player] the follower uses. Seeking takes [SEEK_MS], and playing starts late. */
    private class FakePlayer(private val scope: CoroutineScope, private val now: () -> Long) {
        var duration = 1_500_000L
        var item: MediaItem? = null
        var playWhenReady = false
        var speed = 1f
        var speedChanges = 0
        private var state = Player.STATE_IDLE
        private var base = 0L
        private var since = 0L
        private var pending: Job? = null
        private var ending: Job? = null
        private val listeners = mutableListOf<Player.Listener>()

        private val moving get() = playWhenReady && state == Player.STATE_READY
        val position: Long
            get() = if (moving) (base + ((now() - since) * speed).toLong()).coerceAtMost(duration) else base

        /** Like ExoPlayer, only brought up to date now and then while playing. */
        private fun reported(): Long {
            if (!moving) return position
            val at = maxOf(since, now() - now() % UPDATE_MS)
            return (base + ((at - since) * speed).toLong()).coerceAtMost(duration)
        }

        /** Applies [change] to a clean slate at the current position. */
        private fun change(change: () -> Unit) {
            base = position
            since = now()
            change()
            ending?.cancel()
            if (!moving) return
            ending = scope.launch {
                delay(((duration - base) / speed).toLong())
                if (position < duration - 5) return@launch change {}
                base = duration
                playWhenReady = false
                listeners.forEach { it.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) }
                setState(Player.STATE_ENDED)
            }
        }

        private fun setState(to: Int) {
            if (state == to) return
            change { state = to }
            listeners.forEach { it.onPlaybackStateChanged(to) }
        }

        private fun setPlay(play: Boolean) {
            if (playWhenReady == play) return
            change { playWhenReady = play }
            listeners.forEach { it.onPlayWhenReadyChanged(play, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) }
        }

        fun pressPlayPause(play: Boolean) = setPlay(play)

        private fun load(wait: Long) {
            pending?.cancel()
            setState(Player.STATE_BUFFERING)
            pending = scope.launch {
                delay(wait)
                setState(if (base >= duration) Player.STATE_ENDED else Player.STATE_READY)
            }
        }

        private fun set(new: MediaItem?, at: Long) {
            pending?.cancel()
            change {
                state = Player.STATE_IDLE
                item = new
            }
            base = at
            listeners.forEach { it.onMediaItemTransition(new, Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) }
        }

        fun start(new: MediaItem) {
            set(new, 0)
            setPlay(true)
            setState(Player.STATE_READY)
        }

        private val handler = InvocationHandler { _, method, args ->
            when (method.name) {
                "addListener" -> listeners.add(args[0] as Player.Listener).let { }
                "removeListener" -> listeners.remove(args[0] as Player.Listener).let { }
                "getMaxSeekToPreviousPosition" -> 3_000L
                "getCurrentMediaItem" -> item
                "getPlaybackState" -> state
                "getPlaybackSuppressionReason" -> Player.PLAYBACK_SUPPRESSION_REASON_NONE
                "getPlayWhenReady" -> playWhenReady
                "isPlaying" -> moving
                "getCurrentPosition" -> reported()
                "getDuration" -> if (state == Player.STATE_IDLE) C.TIME_UNSET else duration
                "getPlaybackParameters" -> PlaybackParameters(speed)
                "setPlayWhenReady" -> setPlay(args[0] as Boolean)
                "setPlaybackSpeed" -> change { speed = args[0] as Float; speedChanges++ }
                "setMediaItem" -> set(args[0] as MediaItem, args[1] as Long)
                "prepare" -> load(700)
                "seekTo" -> {
                    change {}
                    load(SEEK_MS)
                    base = (args[0] as Long).coerceAtMost(duration)
                }
                "stop" -> { pending?.cancel(); setState(Player.STATE_IDLE) }
                "clearMediaItems" -> set(null, 0)
                "hashCode" -> 1
                "toString" -> "FakePlayer"
                else -> throw UnsupportedOperationException(method.name)
            }
        }
        val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java), handler) as Player
    }

    private companion object {
        const val SERVER_AHEAD_MS = 1_798_000_000_000
        const val SEEK_MS = 150L
        const val UPDATE_MS = 270L // Not a divisor of the follower's second.
    }
}
