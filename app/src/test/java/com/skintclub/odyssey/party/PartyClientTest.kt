package com.skintclub.odyssey.party

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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

@OptIn(ExperimentalCoroutinesApi::class)
class PartyClientTest {
    private val a = PartyTrack("a", "A")
    private val b = PartyTrack("b", "B")
    private val c = PartyTrack("c", "C")
    private val server = "wss://party.example.com/ws"

    @Test
    fun `hosting starts with capabilities, then the room`() = party {
        client.create(server, "Sam")
        socket.open()
        assertEquals(bytes(PartyMessage.CreateRoom("Sam")), socket.sent[1])
        assertEquals(PartyMessage.Unknown("client_capabilities"), PartyProto.decode(socket.sent[0].toByteArray()))
        socket.receive(PartyMessage.ServerCapabilities)
        assertEquals(PartyStatus.WAITING, state.status)
        socket.receive(PartyMessage.RoomCreated("ABCD1234", "me", "token"))
        assertEquals(PartyStatus.JOINED, state.status)
        assertTrue(state.isHost)
        assertEquals(bytes(PartyMessage.RequestSync), socket.sent.last())
        assertEquals("token", saved?.token)
    }

    @Test
    fun `cancelling while the server wakes up stops connecting`() = party {
        client.join(server, "ABCD1234", "Sam")
        assertEquals(PartyStatus.CONNECTING, state.status)
        client.leave()
        assertEquals(PartyStatus.IDLE, state.status)
        assertTrue(socket.cancelled)
        // Too late to matter.
        socket.open()
        socket.fail()
        assertEquals(PartyStatus.IDLE, state.status)
        assertTrue(socket.sent.isEmpty())
        assertTrue(notices.isEmpty())
    }

    @Test
    fun `playback only changes when the server says so`() = party {
        host()
        client.add(a)
        assertNull(state.room?.currentTrack)
        assertEquals(listOf("change_track", "play"), socket.playback().map { it.action })
        socket.play(Playback("change_track", "a", track = a, serverTime = 1000, revision = 1))
        socket.play(Playback("play", "a", position = 5, serverTime = 1010, revision = 2))
        assertEquals(a, state.room?.currentTrack)
        assertTrue(state.room!!.isPlaying)
        assertEquals(1010L, state.room!!.lastUpdate)
        // An old announcement is ignored, and a queue one doesn't touch the timeline.
        socket.play(Playback("pause", "a", serverTime = 900, revision = 1))
        socket.play(Playback("queue_add", "a", position = 999, track = b, queue = listOf(b), serverTime = 2000, revision = 3))
        assertTrue(state.room!!.isPlaying)
        assertEquals(5L, state.room!!.position)
        assertEquals(listOf(b), state.room!!.queue)
    }

    @Test
    fun `next and previous`() = party {
        host()
        socket.play(Playback("change_track", track = a, queue = listOf(b, c), revision = 1))
        assertTrue(client.next())
        socket.play(Playback("change_track", track = b, queue = listOf(c), revision = 2))
        socket.sent.clear()
        assertTrue(client.previous())
        val change = socket.playback().first()
        assertEquals(a, change.track)
        assertEquals(listOf(b, c), change.queue)
        assertTrue(change.replaceQueue)
        socket.play(Playback("change_track", track = a, queue = listOf(b, c), revision = 3))
        assertFalse(client.previous())
    }

    @Test
    fun `an approved suggestion moves to the end of the queue`() = party {
        host()
        socket.play(Playback("change_track", track = a, queue = listOf(b), revision = 1))
        client.setAddPolicy(AddPolicy.CHOSEN)
        val suggestion = PartyMessage.SuggestionReceived("s1", "guest", "Guest", c)
        socket.receive(suggestion)
        assertEquals(listOf(suggestion), state.suggestions)
        client.setTrusted("guest", true)
        assertEquals(emptyList<Any>(), state.suggestions)
        assertEquals(bytes(PartyMessage.ApproveSuggestion("s1")), socket.sent.last())
        socket.play(Playback("queue_add", track = c, queue = listOf(c, b), revision = 2))
        assertEquals(listOf(b, c), socket.playback().last().queue)
    }

    @Test
    fun `a dropped connection comes back in place`() = party {
        host()
        socket.play(Playback("change_track", track = a, revision = 1))
        socket.receive(PartyMessage.Pong(0, 50_000, 50_000))
        val first = socket
        first.fail()
        assertEquals(PartyStatus.RECONNECTING, state.status)
        assertEquals("the room is kept meanwhile", a, state.room?.currentTrack)
        scope.advanceTimeBy(501)
        assertTrue("and so is the clock", state.clockReady)
        assertEquals(50_000 + scope.testScheduler.currentTime, client.clock.now())
        assertTrue(socket !== first)
        socket.open()
        assertEquals(bytes(PartyMessage.Reconnect("token")), socket.sent[1])
        socket.receive(PartyMessage.Reconnected("me", PartyRoom("ABCD1234", "other", currentTrack = b, revision = 9)))
        assertEquals(PartyStatus.JOINED, state.status)
        assertFalse(state.isHost)
        assertEquals(b, state.room?.currentTrack)
        first.receive(PartyMessage.Kicked(""))
        assertEquals("the old socket is ignored", PartyStatus.JOINED, state.status)
    }

    @Test
    fun `a server that stops answering counts as dropped`() = party {
        host()
        val first = socket
        scope.advanceTimeBy(35_000)
        assertEquals(PartyStatus.RECONNECTING, state.status)
        assertTrue(first.cancelled)
    }

    @Test
    fun `the party ending while away`() = party {
        host()
        socket.fail()
        scope.advanceTimeBy(501)
        socket.open()
        socket.receive(PartyMessage.Error("session_not_found", "x"))
        assertEquals(PartyStatus.IDLE, state.status)
        assertNull(saved)
        assertEquals(listOf("That party has ended."), notices)
    }

    @Test
    fun `reasons for not getting in`() = party {
        client.join(server, " abcd1234", "Sam")
        socket.open()
        assertEquals(bytes(PartyMessage.JoinRoom("ABCD1234", "Sam")), socket.sent[1])
        socket.receive(PartyMessage.ServerCapabilities)
        socket.receive(PartyMessage.JoinRejected(""))
        client.join(server, "ABCD1234", "Sam")
        socket.open()
        socket.receive(PartyMessage.Error("room_not_found", "x"))
        client.join(server, "ABCD1234", "Sam")
        socket.fail()
        client.join("nonsense", "ABCD1234", "Sam")
        scope.runCurrent()
        assertEquals(
            listOf(
                "The host didn't let you in.",
                "No party has that code.",
                "Couldn't reach that server.",
                "That server address isn't valid.",
            ),
            notices,
        )
        assertEquals(PartyStatus.IDLE, state.status)
    }

    private fun bytes(message: PartyMessage) = PartyProto.encode(message).toByteString()

    // ---- A client on a pretend connection ----

    private fun party(test: Harness.() -> Unit) = runTest { Harness(this).run { test(); client.leave() } }

    private inner class Harness(val scope: TestScope) {
        val sockets = mutableListOf<FakeSocket>()
        val socket get() = sockets.last()
        var saved: PartySession? = null
        val notices = mutableListOf<String>()
        val client = PartyClient(
            scope,
            { request, listener -> FakeSocket(scope, request, listener).also(sockets::add) },
            { scope.testScheduler.currentTime },
            { saved = it },
        )
        val state get() = client.state.value

        init {
            scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) { client.notices.toList(notices) }
        }

        fun host() {
            client.create(server, "Sam")
            socket.open()
            socket.receive(PartyMessage.RoomCreated("ABCD1234", "me", "token"))
            socket.sent.clear()
        }
    }

    private class FakeSocket(
        private val scope: TestScope,
        private val request: Request,
        private val listener: WebSocketListener,
    ) : WebSocket {
        /** Everything but pings. */
        val sent = mutableListOf<ByteString>()
        var cancelled = false

        fun open() {
            listener.onOpen(
                this,
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(101).message("").build(),
            )
            scope.runCurrent()
        }

        fun receive(message: PartyMessage) {
            listener.onMessage(this, encodeFromServer(message).toByteString())
            scope.runCurrent()
        }

        fun play(playback: Playback) = receive(PartyMessage.SyncPlayback(playback))

        fun fail() {
            listener.onFailure(this, java.io.IOException("gone"), null)
            scope.runCurrent()
        }

        fun playback() = sent.map { PartyProto.decode(it.toByteArray()) }
            .filterIsInstance<PartyMessage.PlaybackAction>().map { it.playback }

        override fun send(bytes: ByteString): Boolean {
            if (PartyProto.decode(bytes.toByteArray()) != PartyMessage.Unknown("ping")) sent += bytes
            return true
        }

        override fun send(text: String) = throw UnsupportedOperationException()
        override fun close(code: Int, reason: String?) = true
        override fun cancel() { cancelled = true }
        override fun queueSize() = 0L
        override fun request() = request
    }
}
