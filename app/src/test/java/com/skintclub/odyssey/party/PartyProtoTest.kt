package com.skintclub.odyssey.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream

class PartyProtoTest {
    private val track = PartyTrack(
        id = "a354W0000046V5fQAE",
        title = "Émile’s “Test” 🎧",
        artist = "A",
        album = "B",
        duration = 1_500_000,
        thumbnail = "https://x/y.png",
        suggestedBy = "Sam",
    )

    @Test
    fun `messages survive a round trip`() {
        val sent = PartyMessage.PlaybackAction(
            Playback(
                action = "change_track",
                trackId = track.id,
                track = track,
                insertNext = true,
                queue = listOf(track, track),
                replaceQueue = true,
                serverTime = 1_798_000_000_123,
            ),
        )
        assertEquals(sent, PartyProto.decode(PartyProto.encode(sent)))
    }

    /** The same messages as in encode.mjs. */
    @Test
    fun `encodes to the same bytes as the web extension`() {
        val messages = mapOf(
            "capabilities" to
                PartyMessage.ClientCapabilities(clientVersion = "odyssium-android/1", features = listOf("replace_queue")),
            "create" to PartyMessage.CreateRoom("Zoë"),
            "join" to PartyMessage.JoinRoom("ABCD1234", "Sam"),
            "leave" to PartyMessage.LeaveRoom,
            "approveJoin" to PartyMessage.ApproveJoin("u1"),
            "rejectJoin" to PartyMessage.RejectJoin("u1"),
            "kick" to PartyMessage.KickUser("u1", "Bye"),
            "makeHost" to PartyMessage.TransferHost("u1"),
            "ping" to PartyMessage.Ping(123_456_789_012, 300),
            "sync" to PartyMessage.RequestSync,
            "reconnect" to PartyMessage.Reconnect("t".repeat(200)),
            "suggest" to PartyMessage.SuggestTrack(track),
            "approveSuggestion" to PartyMessage.ApproveSuggestion("s1"),
            "rejectSuggestion" to PartyMessage.RejectSuggestion("s1"),
            "play" to PartyMessage.PlaybackAction(Playback("play", track.id, capturedAtServerTime = 1_798_000_000_123)),
            "pause" to PartyMessage.PlaybackAction(Playback("pause", track.id, 61_234)),
            "negative" to PartyMessage.PlaybackAction(Playback("seek", position = -1)),
            "changeTrack" to PartyMessage.PlaybackAction(
                Playback(
                    "change_track",
                    track.id,
                    track = track,
                    queue = listOf(PartyTrack("b", "Second"), PartyTrack()),
                    replaceQueue = true,
                ),
            ),
        )
        val expected = javaClass.getResource("/party/encoded.txt")!!.readText().trim().lines()
            .associate { it.substringBefore(' ') to it.substringAfter(' ').trim() }
        assertEquals(expected.keys, messages.keys)
        for ((name, message) in messages) {
            assertEquals(name, expected[name], PartyProto.encode(message).joinToString("") { "%02x".format(it) })
        }
    }

    @Test
    fun `unknown messages and cut-off ones`() {
        val cut = PartyProto.encode(PartyMessage.JoinRoom("ABCD1234", "Sam")).dropLast(3).toByteArray()
        assertThrows(IOException::class.java) { PartyProto.decode(cut) }
        assertEquals(PartyMessage.Unknown("foo"), PartyProto.decode(byteArrayOf(0x0a, 3, 0x66, 0x6f, 0x6f)))
    }

    @Test
    fun `compressed payloads`() {
        val payload = field(1, "x".encodeToByteArray()) + field(2, "hello".encodeToByteArray())
        val packed = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(payload) } }.toByteArray()
        val message = field(1, "error".encodeToByteArray()) + field(2, packed) + byteArrayOf(0x18, 1)
        assertEquals(PartyMessage.Error("x", "hello"), PartyProto.decode(message))
    }

    @Test
    fun `fields from a newer server are skipped`() {
        val payload = byteArrayOf(0x55, 1, 2, 3, 4) + // field 10, fixed32
            byteArrayOf(0x59, 1, 2, 3, 4, 5, 6, 7, 8) + // field 11, fixed64
            field(12, byteArrayOf(9)) + field(1, "u1".encodeToByteArray())
        assertEquals(PartyMessage.UserLeft("u1"), PartyProto.decode(field(1, "user_left".encodeToByteArray()) + field(2, payload)))
    }

    private fun field(number: Int, bytes: ByteArray) = byteArrayOf((number shl 3 or 2).toByte(), bytes.size.toByte()) + bytes
}
