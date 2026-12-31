package com.skintclub.odyssey.party

import java.io.ByteArrayOutputStream

/** [message] as the server would send it. [PartyProto] only writes what a client sends. */
fun encodeFromServer(message: PartyMessage): ByteArray = when (message) {
    PartyMessage.ServerCapabilities -> envelope("server_capabilities")
    is PartyMessage.RoomCreated -> envelope("room_created", 1 to message.roomCode, 2 to message.userId, 3 to message.sessionToken)
    is PartyMessage.JoinRequest -> envelope("join_request", 1 to message.userId, 2 to message.username)
    is PartyMessage.JoinApproved ->
        envelope("join_approved", 1 to message.state.roomCode, 2 to message.userId, 3 to message.sessionToken, 4 to room(message.state))
    is PartyMessage.JoinRejected -> envelope("join_rejected", 1 to message.reason)
    is PartyMessage.HostChanged -> envelope("host_changed", 1 to message.newHostId, 2 to message.newHostName)
    is PartyMessage.Kicked -> envelope("kicked", 1 to message.reason)
    is PartyMessage.SyncPlayback -> message.playback.let { p ->
        envelope(
            "sync_playback",
            1 to p.action, 2 to p.trackId, 3 to p.position, 4 to p.track?.let(::track),
            *p.queue.map { 6 to track(it) }.toTypedArray(),
            9 to p.serverTime, 10 to p.revision,
        )
    }
    is PartyMessage.Reconnected -> envelope("reconnected", 1 to message.state.roomCode, 2 to message.userId, 3 to room(message.state))
    is PartyMessage.Pong -> envelope("pong", 1 to message.clientTime, 2 to message.serverReceiveTime, 3 to message.serverSendTime)
    is PartyMessage.Error -> envelope("error", 1 to message.code, 2 to message.message)
    is PartyMessage.SuggestionReceived -> envelope(
        "suggestion_received", 1 to message.suggestionId, 2 to message.fromUserId, 3 to message.fromUsername, 4 to track(message.track),
    )
    else -> throw IllegalArgumentException("Not written for ${message::class.simpleName}")
}

private fun envelope(type: String, vararg fields: Pair<Int, Any?>) = fields(1 to type, 2 to fields(*fields))

private fun track(t: PartyTrack) = fields(1 to t.id, 2 to t.title, 5 to t.duration)

private fun room(r: PartyRoom) = fields(
    1 to r.roomCode, 2 to r.hostId, 4 to r.currentTrack?.let(::track), 5 to r.isPlaying, 6 to r.position, 7 to r.lastUpdate,
    *r.queue.map { 9 to track(it) }.toTypedArray(),
    10 to r.revision,
)

private fun fields(vararg fields: Pair<Int, Any?>): ByteArray {
    val out = ByteArrayOutputStream()
    fun varint(value: Long) {
        var rest = value
        while (rest > 127) {
            out.write((rest and 127 or 128).toInt())
            rest = rest shr 7
        }
        out.write(rest.toInt())
    }
    for ((number, value) in fields) {
        when (value) {
            null -> Unit
            is Boolean -> { varint(number * 8L); varint(if (value) 1 else 0) }
            is Long -> { varint(number * 8L); varint(value) }
            else -> {
                val bytes = value as? ByteArray ?: (value as String).encodeToByteArray()
                varint(number * 8L + 2)
                varint(bytes.size.toLong())
                out.write(bytes)
            }
        }
    }
    return out.toByteArray()
}
