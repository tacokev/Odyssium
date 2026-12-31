package com.skintclub.odyssey.party

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

/** An episode as a party sees it. [id] is the Club content id, [duration] is in milliseconds. */
data class PartyTrack(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: Long = 0,
    val thumbnail: String = "",
    val suggestedBy: String = "",
)

data class PartyUser(
    val userId: String = "",
    val username: String = "",
    val isHost: Boolean = false,
    val isConnected: Boolean = false,
)

/** What's playing in a room. [position] was right at the server time [lastUpdate]. */
data class PartyRoom(
    val roomCode: String = "",
    val hostId: String = "",
    val users: List<PartyUser> = emptyList(),
    val currentTrack: PartyTrack? = null,
    val isPlaying: Boolean = false,
    val position: Long = 0,
    val lastUpdate: Long = 0,
    val queue: List<PartyTrack> = emptyList(),
    val revision: Long = 0,
)

/**
 * Metroserver's messages. Its wire format is protobuf inside an Envelope; this is a small codec
 * for it, matching the web extension's `lib/proto.js` byte for byte. The field numbers mirror
 * metroproto/listentogether.proto.
 */
sealed interface PartyMessage {
    // Client to server.
    data class ClientCapabilities(
        val supportsProtobuf: Boolean = true,
        val supportsCompression: Boolean = true,
        val clientVersion: String = "",
        val features: List<String> = emptyList(),
    ) : PartyMessage
    data class CreateRoom(val username: String) : PartyMessage
    data class JoinRoom(val roomCode: String, val username: String) : PartyMessage
    data object LeaveRoom : PartyMessage
    data class ApproveJoin(val userId: String) : PartyMessage
    data class RejectJoin(val userId: String, val reason: String = "") : PartyMessage
    data class KickUser(val userId: String, val reason: String = "") : PartyMessage
    data class TransferHost(val newHostId: String) : PartyMessage
    data class PlaybackAction(val playback: Playback) : PartyMessage
    data class Ping(val clientTime: Long, val sequence: Long) : PartyMessage
    data object RequestSync : PartyMessage
    data class Reconnect(val sessionToken: String) : PartyMessage
    data class SuggestTrack(val track: PartyTrack) : PartyMessage
    data class ApproveSuggestion(val suggestionId: String) : PartyMessage
    data class RejectSuggestion(val suggestionId: String, val reason: String = "") : PartyMessage

    // Server to client.
    data object ServerCapabilities : PartyMessage
    data class RoomCreated(val roomCode: String, val userId: String, val sessionToken: String) : PartyMessage
    data class JoinRequest(val userId: String, val username: String) : PartyMessage
    data class JoinApproved(val userId: String, val sessionToken: String, val state: PartyRoom) : PartyMessage
    data class JoinRejected(val reason: String) : PartyMessage
    data class UserJoined(val userId: String, val username: String) : PartyMessage
    data class UserLeft(val userId: String) : PartyMessage
    data class UserReconnected(val userId: String) : PartyMessage
    data class UserDisconnected(val userId: String) : PartyMessage
    data class HostChanged(val newHostId: String, val newHostName: String) : PartyMessage
    data class Kicked(val reason: String) : PartyMessage
    data class SyncPlayback(val playback: Playback) : PartyMessage
    /** Only [state]'s playback half is set: the track, position, queue and revision. */
    data class SyncState(val state: PartyRoom) : PartyMessage
    data class Reconnected(val userId: String, val state: PartyRoom) : PartyMessage
    data class Pong(val clientTime: Long, val serverReceiveTime: Long, val serverSendTime: Long) : PartyMessage
    data class Error(val code: String, val message: String) : PartyMessage
    data class SuggestionReceived(
        val suggestionId: String,
        val fromUserId: String,
        val fromUsername: String,
        val track: PartyTrack,
    ) : PartyMessage
    data class SuggestionApproved(val track: PartyTrack?) : PartyMessage
    data class SuggestionRejected(val reason: String) : PartyMessage

    /** A type this client doesn't know. */
    data class Unknown(val type: String) : PartyMessage
}

/** A playback request from the host, or the server's announcement of one. */
data class Playback(
    val action: String = "",
    val trackId: String = "",
    val position: Long = 0,
    val track: PartyTrack? = null,
    val insertNext: Boolean = false,
    val queue: List<PartyTrack> = emptyList(),
    /** When [position] was right, in a message from the server. */
    val serverTime: Long = 0,
    val revision: Long = 0,
    /** The same, in a message from the host. */
    val capturedAtServerTime: Long = 0,
    /** On a change of track, take [queue] as the new one even if it's empty. */
    val replaceQueue: Boolean = false,
)

object PartyProto {
    fun encode(message: PartyMessage): ByteArray {
        val (type, payload) = body(message)
        return ProtoWriter().string(1, type).bytes(2, payload.toByteArray()).toByteArray()
    }

    /** Throws an [IOException] if [data] is cut off or isn't protobuf. */
    fun decode(data: ByteArray): PartyMessage {
        val envelope = ProtoFields(data)
        val payload = envelope.bytes(2)
        val unpacked = if (envelope.bool(3)) GZIPInputStream(ByteArrayInputStream(payload)).use { it.readBytes() } else payload
        return message(envelope.string(1), ProtoFields(unpacked))
    }

    private fun body(message: PartyMessage): Pair<String, ProtoWriter> {
        val out = ProtoWriter()
        val type = when (message) {
            is PartyMessage.ClientCapabilities -> "client_capabilities".also {
                out.bool(1, message.supportsProtobuf).bool(2, message.supportsCompression).string(3, message.clientVersion)
                message.features.forEach { out.bytes(4, it.encodeToByteArray()) }
            }
            is PartyMessage.CreateRoom -> "create_room".also { out.string(1, message.username) }
            is PartyMessage.JoinRoom -> "join_room".also { out.string(1, message.roomCode).string(2, message.username) }
            PartyMessage.LeaveRoom -> "leave_room"
            is PartyMessage.ApproveJoin -> "approve_join".also { out.string(1, message.userId) }
            is PartyMessage.RejectJoin -> "reject_join".also { out.string(1, message.userId).string(2, message.reason) }
            is PartyMessage.KickUser -> "kick_user".also { out.string(1, message.userId).string(2, message.reason) }
            is PartyMessage.TransferHost -> "transfer_host".also { out.string(1, message.newHostId) }
            is PartyMessage.PlaybackAction -> "playback_action".also { writePlayback(out, message.playback) }
            is PartyMessage.Ping -> "ping".also { out.int(1, message.clientTime).int(2, message.sequence) }
            PartyMessage.RequestSync -> "request_sync"
            is PartyMessage.Reconnect -> "reconnect".also { out.string(1, message.sessionToken) }
            is PartyMessage.SuggestTrack -> "suggest_track".also { out.bytes(1, track(message.track)) }
            is PartyMessage.ApproveSuggestion -> "approve_suggestion".also { out.string(1, message.suggestionId) }
            is PartyMessage.RejectSuggestion -> "reject_suggestion".also {
                out.string(1, message.suggestionId).string(2, message.reason)
            }
            else -> throw IllegalArgumentException("${message::class.simpleName} is only sent by the server")
        }
        return type to out
    }

    private fun writePlayback(out: ProtoWriter, p: Playback) {
        out.string(1, p.action).string(2, p.trackId).int(3, p.position)
        p.track?.let { out.bytes(4, track(it)) }
        out.bool(5, p.insertNext)
        p.queue.forEach { out.bytes(6, track(it)) }
        out.int(9, p.serverTime).int(10, p.revision).int(11, p.capturedAtServerTime).bool(12, p.replaceQueue)
    }

    private fun track(t: PartyTrack): ByteArray =
        ProtoWriter()
            .string(1, t.id)
            .string(2, t.title)
            .string(3, t.artist)
            .string(4, t.album)
            .int(5, t.duration)
            .string(6, t.thumbnail)
            .string(7, t.suggestedBy)
            .toByteArray()

    private fun message(type: String, p: ProtoFields): PartyMessage = when (type) {
        "server_capabilities" -> PartyMessage.ServerCapabilities
        "room_created" -> PartyMessage.RoomCreated(p.string(1), p.string(2), p.string(3))
        "join_request" -> PartyMessage.JoinRequest(p.string(1), p.string(2))
        "join_approved" -> PartyMessage.JoinApproved(p.string(2), p.string(3), readRoom(p.message(4) ?: ProtoFields.EMPTY))
        "join_rejected" -> PartyMessage.JoinRejected(p.string(1))
        "user_joined" -> PartyMessage.UserJoined(p.string(1), p.string(2))
        "user_left" -> PartyMessage.UserLeft(p.string(1))
        "user_reconnected" -> PartyMessage.UserReconnected(p.string(1))
        "user_disconnected" -> PartyMessage.UserDisconnected(p.string(1))
        "host_changed" -> PartyMessage.HostChanged(p.string(1), p.string(2))
        "kicked" -> PartyMessage.Kicked(p.string(1))
        "sync_playback" -> PartyMessage.SyncPlayback(readPlayback(p))
        "playback_action" -> PartyMessage.PlaybackAction(readPlayback(p))
        "sync_state" -> PartyMessage.SyncState(
            PartyRoom(
                currentTrack = p.message(1)?.let(::readTrack),
                isPlaying = p.bool(2),
                position = p.int(3),
                lastUpdate = p.int(4),
                queue = p.messages(5).map(::readTrack),
                revision = p.int(7),
            ),
        )
        "reconnected" -> PartyMessage.Reconnected(p.string(2), readRoom(p.message(3) ?: ProtoFields.EMPTY))
        "pong" -> PartyMessage.Pong(p.int(1), p.int(2), p.int(3))
        "error" -> PartyMessage.Error(p.string(1), p.string(2))
        "suggestion_received" -> PartyMessage.SuggestionReceived(
            p.string(1), p.string(2), p.string(3), readTrack(p.message(4) ?: ProtoFields.EMPTY),
        )
        "suggestion_approved" -> PartyMessage.SuggestionApproved(p.message(2)?.let(::readTrack))
        "suggestion_rejected" -> PartyMessage.SuggestionRejected(p.string(2))
        else -> PartyMessage.Unknown(type)
    }

    private fun readRoom(p: ProtoFields) = PartyRoom(
        roomCode = p.string(1),
        hostId = p.string(2),
        users = p.messages(3).map { PartyUser(it.string(1), it.string(2), it.bool(3), it.bool(4)) },
        currentTrack = p.message(4)?.let(::readTrack),
        isPlaying = p.bool(5),
        position = p.int(6),
        lastUpdate = p.int(7),
        queue = p.messages(9).map(::readTrack),
        revision = p.int(10),
    )

    private fun readPlayback(p: ProtoFields) = Playback(
        action = p.string(1),
        trackId = p.string(2),
        position = p.int(3),
        track = p.message(4)?.let(::readTrack),
        insertNext = p.bool(5),
        queue = p.messages(6).map(::readTrack),
        serverTime = p.int(9),
        revision = p.int(10),
        capturedAtServerTime = p.int(11),
        replaceQueue = p.bool(12),
    )

    private fun readTrack(p: ProtoFields) =
        PartyTrack(p.string(1), p.string(2), p.string(3), p.string(4), p.int(5), p.string(6), p.string(7))
}

private const val VARINT = 0
private const val FIXED64 = 1
private const val LENGTH_DELIMITED = 2
private const val FIXED32 = 5

/** Writes a message's fields. Like proto3, default values are left out. */
private class ProtoWriter {
    private val out = ByteArrayOutputStream()

    fun string(field: Int, value: String) = bytes(field, value.encodeToByteArray(), skipEmpty = true)

    fun bytes(field: Int, value: ByteArray, skipEmpty: Boolean = false) = apply {
        if (skipEmpty && value.isEmpty()) return@apply
        varint((field.toLong() shl 3) or LENGTH_DELIMITED.toLong())
        varint(value.size.toLong())
        out.write(value, 0, value.size)
    }

    fun int(field: Int, value: Long) = apply {
        if (value == 0L) return@apply
        varint((field.toLong() shl 3) or VARINT.toLong())
        varint(value)
    }

    fun bool(field: Int, value: Boolean) = int(field, if (value) 1 else 0)

    private fun varint(value: Long) {
        var rest = value
        while (rest and 0x7fL.inv() != 0L) {
            out.write((rest.toInt() and 0x7f) or 0x80)
            rest = rest ushr 7
        }
        out.write(rest.toInt())
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

/** A message's fields by number, read without a schema. A missing field reads as its default. */
private class ProtoFields(private val data: ByteArray) {
    private val fields = HashMap<Int, MutableList<Any>>()
    private var at = 0

    init {
        while (at < data.size) {
            val tag = varint()
            val value: Any? = when (val wire = (tag and 7).toInt()) {
                VARINT -> varint()
                LENGTH_DELIMITED -> take(varint())
                FIXED64 -> take(8).let { null }
                FIXED32 -> take(4).let { null }
                else -> throw IOException("Unsupported wire type $wire")
            }
            if (value != null) fields.getOrPut((tag ushr 3).toInt()) { mutableListOf() } += value
        }
    }

    fun int(field: Int): Long = fields[field]?.lastOrNull() as? Long ?: 0

    fun bool(field: Int): Boolean = int(field) != 0L

    fun bytes(field: Int): ByteArray = fields[field]?.lastOrNull() as? ByteArray ?: ByteArray(0)

    fun string(field: Int): String = bytes(field).decodeToString()

    fun message(field: Int): ProtoFields? = (fields[field]?.lastOrNull() as? ByteArray)?.let(::ProtoFields)

    fun messages(field: Int): List<ProtoFields> = fields[field].orEmpty().filterIsInstance<ByteArray>().map(::ProtoFields)

    private fun take(length: Long): ByteArray {
        if (length < 0 || length > data.size - at) throw IOException("Truncated message")
        return data.copyOfRange(at, at + length.toInt()).also { at += length.toInt() }
    }

    private fun varint(): Long {
        var result = 0L
        for (shift in 0 until 70 step 7) {
            if (at >= data.size) throw IOException("Truncated message")
            val b = data[at++].toLong()
            result = result or ((b and 0x7f) shl shift)
            if (b >= 0) return result
        }
        throw IOException("Invalid varint")
    }

    companion object {
        val EMPTY = ProtoFields(ByteArray(0))
    }
}
