package com.skintclub.odyssey.party

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import timber.log.Timber

enum class PartyStatus {
    IDLE,
    CONNECTING,

    /** For the host to let this person in. */
    WAITING,
    JOINED,
    RECONNECTING,
}

/** Whose suggestions the host's app adds without asking. */
enum class AddPolicy { ASK, CHOSEN, EVERYONE }

data class PartyState(
    val status: PartyStatus = PartyStatus.IDLE,
    val server: String = "",
    val userId: String = "",
    val room: PartyRoom? = null,
    /** Whether the server's clock is known, so the room can be followed exactly. */
    val clockReady: Boolean = false,
    val joinRequests: List<PartyMessage.JoinRequest> = emptyList(),
    val suggestions: List<PartyMessage.SuggestionReceived> = emptyList(),
    val addPolicy: AddPolicy = AddPolicy.ASK,
    /** The people [AddPolicy.CHOSEN] applies to, by user id. */
    val trusted: Set<String> = emptySet(),
    val autoAcceptJoins: Boolean = false,
) {
    val isHost: Boolean get() = room != null && room.hostId == userId
}

/** What it takes to get back into a party after the app has closed. */
data class PartySession(
    val server: String,
    val token: String,
    val addPolicy: AddPolicy = AddPolicy.ASK,
    val trusted: Set<String> = emptySet(),
    val autoAcceptJoins: Boolean = false,
)

/**
 * A listening party's connection and room state. It knows nothing about audio or the screen.
 *
 * Everyone, the host included, follows the room as the server announces it. The host's controls
 * only send requests, so there's one code path to keep in sync.
 *
 * Belongs to the main thread: call it from there, with a [scope] that runs there. [now] is a
 * clock that never jumps, in milliseconds. [saveSession] is given what [resume] needs, or null
 * once the party is over.
 */
class PartyClient(
    private val scope: CoroutineScope,
    private val sockets: WebSocket.Factory,
    private val now: () -> Long,
    private val saveSession: (PartySession?) -> Unit = {},
) {
    private val _state = MutableStateFlow(PartyState())
    val state: StateFlow<PartyState> = _state.asStateFlow()

    /** Things to tell the user. */
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    var clock = ServerClock(now)
        private set

    private val room get() = _state.value.room

    private var connection: Connection? = null
    private var token: String? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null
    private var attempt = 0
    private var lastPong = 0L

    /** Suggestions approved here that the server hasn't added to the queue yet, by track id. */
    private val approving = mutableSetOf<String>()

    /** What played before, for [previous]. */
    private val played = ArrayDeque<PartyTrack>()
    private var goingBack = false

    fun create(server: String, username: String) = start(PartyState(server = server), PartyMessage.CreateRoom(username))

    fun join(server: String, roomCode: String, username: String) =
        start(PartyState(server = server), PartyMessage.JoinRoom(roomCode.trim().uppercase(), username))

    fun resume(session: PartySession) = start(
        PartyState(
            server = session.server,
            addPolicy = session.addPolicy,
            trusted = session.trusted,
            autoAcceptJoins = session.autoAcceptJoins,
        ),
        PartyMessage.Reconnect(session.token),
        session.token,
    )

    fun leave() {
        send(PartyMessage.LeaveRoom)
        end(null)
    }

    private fun start(initial: PartyState, opening: PartyMessage, token: String? = null) {
        disconnect()
        reset()
        this.token = token
        _state.value = initial.copy(status = PartyStatus.CONNECTING)
        open(opening)
    }

    private fun reset() {
        token = null
        attempt = 0
        approving.clear()
        played.clear()
        goingBack = false
        clock = ServerClock(now)
        _state.value = PartyState()
    }

    // ---- The connection ----

    /** One socket. Its callbacks arrive on OkHttp's threads and carry on, in order, on the main
     * one, where they're ignored once it's been replaced. */
    private inner class Connection(private val opening: PartyMessage) : WebSocketListener() {
        var socket: WebSocket? = null
        var isOpen = false

        private fun onMain(block: () -> Unit) {
            scope.launch { if (connection === this@Connection) block() }
        }

        override fun onOpen(webSocket: WebSocket, response: Response) = onMain {
            isOpen = true
            send(PartyMessage.ClientCapabilities(clientVersion = CLIENT_VERSION, features = listOf("replace_queue")))
            send(opening)
            startPinging()
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            // Taken here, so a busy main thread doesn't throw the clock off.
            val received = now()
            val message = try {
                PartyProto.decode(bytes.toByteArray())
            } catch (e: Exception) {
                Timber.w(e, "Bad message from the party server")
                return
            }
            onMain { receive(message, received) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
            onMain(::lost)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Timber.w(t, "Party connection failed")
            onMain(::lost)
        }
    }

    private fun open(opening: PartyMessage) {
        val request = try {
            Request.Builder().url(_state.value.server).header("User-Agent", CLIENT_VERSION).build()
        } catch (_: IllegalArgumentException) {
            end("That server address isn't valid.")
            return
        }
        // The clock is kept while reconnecting, as it's the same server: playback stays in step
        // meanwhile, and new samples soon replace the old ones.
        connection = Connection(opening).also {
            connection = it
            it.socket = sockets.newWebSocket(request, it)
        }
    }

    private fun startPinging() {
        lastPong = now()
        pingJob?.cancel()
        pingJob = scope.launch {
            var sent = 0L
            while (isActive) {
                if (now() - lastPong > PONG_TIMEOUT_MS) {
                    connection?.socket?.cancel()
                    lost()
                    return@launch
                }
                send(PartyMessage.Ping(clientTime = now(), sequence = ++sent))
                // A few quick pings first, to learn the server's clock before anything plays.
                delay(if (sent < QUICK_PINGS) QUICK_PING_MS else PING_MS)
            }
        }
    }

    private fun send(message: PartyMessage): Boolean {
        val socket = connection?.takeIf { it.isOpen }?.socket ?: return false
        return socket.send(PartyProto.encode(message).toByteString())
    }

    private fun lost() {
        connection = null
        pingJob?.cancel()
        val status = _state.value.status
        if (status == PartyStatus.IDLE) return
        val token = token
        if (token == null) {
            end(
                if (status == PartyStatus.WAITING) {
                    "The connection dropped while waiting for the host."
                } else {
                    "Couldn't reach that server."
                },
            )
            return
        }
        _state.update { it.copy(status = PartyStatus.RECONNECTING) }
        val wait = RECONNECT_DELAYS_MS[attempt.coerceAtMost(RECONNECT_DELAYS_MS.lastIndex)]
        attempt++
        reconnectJob = scope.launch {
            delay(wait)
            open(PartyMessage.Reconnect(token))
        }
    }

    private fun disconnect() {
        val old = connection
        connection = null
        pingJob?.cancel()
        reconnectJob?.cancel()
        // Closing only works once it's open. Before that, it'd carry on trying to connect.
        if (old?.isOpen == true) old.socket?.close(1000, null) else old?.socket?.cancel()
    }

    /** Ends the party on this side, saying why unless [message] is null. */
    private fun end(message: String?) {
        disconnect()
        reset()
        saveSession(null)
        message?.let(::notice)
    }

    private fun notice(message: String) {
        _notices.tryEmit(message)
    }

    private fun remember() {
        val token = token ?: return
        val state = _state.value
        saveSession(PartySession(state.server, token, state.addPolicy, state.trusted, state.autoAcceptJoins))
    }

    // ---- What the server says ----

    private fun receive(message: PartyMessage, received: Long) {
        when (message) {
            PartyMessage.ServerCapabilities -> _state.update {
                if (it.status == PartyStatus.CONNECTING) it.copy(status = PartyStatus.WAITING) else it
            }
            is PartyMessage.RoomCreated -> {
                enter(message.userId, message.sessionToken, PartyRoom(roomCode = message.roomCode, hostId = message.userId))
                send(PartyMessage.RequestSync)
            }
            is PartyMessage.JoinApproved -> enter(message.userId, message.sessionToken, message.state)
            is PartyMessage.Reconnected -> enter(message.userId, token, message.state)
            is PartyMessage.JoinRejected -> end(message.reason.ifEmpty { "The host didn't let you in." })
            is PartyMessage.Kicked -> end(message.reason.ifEmpty { "You were removed from the party." })
            is PartyMessage.JoinRequest ->
                if (_state.value.autoAcceptJoins) {
                    send(PartyMessage.ApproveJoin(message.userId))
                } else {
                    _state.update { s -> s.copy(joinRequests = s.joinRequests.filter { it.userId != message.userId } + message) }
                }
            is PartyMessage.UserJoined -> {
                _state.update { s -> s.copy(joinRequests = s.joinRequests.filter { it.userId != message.userId }) }
                val user = PartyUser(message.userId, message.username, isHost = false, isConnected = true)
                updateUsers { users -> users.filter { it.userId != user.userId } + user }
            }
            is PartyMessage.UserLeft -> {
                updateUsers { users -> users.filter { it.userId != message.userId } }
                _state.update { it.copy(trusted = it.trusted - message.userId) }
            }
            is PartyMessage.UserReconnected -> setConnected(message.userId, true)
            is PartyMessage.UserDisconnected -> setConnected(message.userId, false)
            is PartyMessage.HostChanged -> hostChanged(message)
            is PartyMessage.SyncState -> updateRoom { room ->
                val new = message.state
                if (new.revision < room.revision) {
                    room
                } else {
                    new.copy(roomCode = room.roomCode, hostId = room.hostId, users = room.users)
                }
            }
            is PartyMessage.SyncPlayback -> applyPlayback(message.playback)
            is PartyMessage.SuggestionReceived ->
                if (addsWithoutAsking(message.fromUserId)) {
                    approveSuggestion(message)
                } else {
                    _state.update { s ->
                        s.copy(suggestions = s.suggestions.filter { it.suggestionId != message.suggestionId } + message)
                    }
                }
            is PartyMessage.SuggestionApproved -> notice("“${message.track?.title.orEmpty()}” was added to the queue.")
            is PartyMessage.SuggestionRejected -> notice(message.reason.ifEmpty { "The host didn't add your episode." })
            is PartyMessage.Pong -> {
                lastPong = now()
                clock.addSample(message, received)
                _state.update { it.copy(clockReady = clock.ready) }
            }
            is PartyMessage.Error -> serverError(message)
            else -> Unit
        }
    }

    private fun enter(userId: String, token: String?, room: PartyRoom) {
        this.token = token
        attempt = 0
        val users = if (room.users.any { it.userId == userId }) {
            room.users
        } else {
            listOf(PartyUser(userId, "You", isHost = room.hostId == userId, isConnected = true)) + room.users
        }
        _state.update {
            it.copy(
                status = PartyStatus.JOINED,
                userId = userId,
                room = room.copy(users = users),
                joinRequests = emptyList(),
            )
        }
        remember()
    }

    private fun updateRoom(change: (PartyRoom) -> PartyRoom) = _state.update { s -> s.copy(room = s.room?.let(change)) }

    private fun updateUsers(change: (List<PartyUser>) -> List<PartyUser>) = updateRoom { it.copy(users = change(it.users)) }

    private fun setConnected(userId: String, connected: Boolean) =
        updateUsers { users -> users.map { if (it.userId == userId) it.copy(isConnected = connected) else it } }

    private fun hostChanged(message: PartyMessage.HostChanged) {
        if (room == null) return
        updateRoom { room ->
            room.copy(
                hostId = message.newHostId,
                users = room.users.map { it.copy(isHost = it.userId == message.newHostId) },
            )
        }
        if (_state.value.isHost) {
            notice("You're the host now.")
        } else {
            _state.update { it.copy(joinRequests = emptyList(), suggestions = emptyList()) }
            notice("${message.newHostName} is the host now.")
        }
    }

    private fun serverError(error: PartyMessage.Error) {
        if (_state.value.status != PartyStatus.JOINED) {
            if (token != null && error.code !in LOST_SESSION) return // Reconnecting; the retry handles it.
            end(
                when {
                    token != null -> "That party has ended."
                    error.code == "room_not_found" -> "No party has that code."
                    else -> error.message
                },
            )
            return
        }
        when (error.code) {
            // Expected now and then, when two people act at once.
            "stale_track", "stale_action" -> Unit
            "duplicate_track", "duplicate_suggestion" -> notice("That episode is already playing or queued.")
            else -> notice(error.message)
        }
    }

    private fun applyPlayback(p: Playback) {
        val before = room ?: return
        if (p.revision != 0L && p.revision < before.revision) return
        val room = if (p.revision != 0L) before.copy(revision = p.revision) else before
        val moved = room.copy(position = p.position, lastUpdate = p.serverTime)
        val after = when (p.action) {
            "play" -> moved.copy(isPlaying = true)
            "pause" -> moved.copy(isPlaying = false)
            "seek" -> moved
            "change_track" -> {
                if (before.currentTrack != null && before.currentTrack.id != p.track?.id && !goingBack) {
                    played += before.currentTrack
                }
                goingBack = false
                moved.copy(currentTrack = p.track, isPlaying = false, queue = p.queue)
            }
            "queue_add", "queue_remove", "queue_clear", "sync_queue" -> room.copy(queue = p.queue)
            else -> room
        }
        updateRoom { after }
        if (p.action == "queue_add" && _state.value.isHost) settleApproved(p.track)
    }

    // ---- What the host can do ----

    private fun request(playback: Playback) = send(PartyMessage.PlaybackAction(playback))

    private fun serverNow() = clock.now() ?: 0

    fun play(position: Long) {
        request(Playback("play", room?.currentTrack?.id.orEmpty(), position, capturedAtServerTime = serverNow()))
    }

    fun pause(position: Long) {
        request(Playback("pause", room?.currentTrack?.id.orEmpty(), position))
    }

    fun seek(position: Long) {
        request(Playback("seek", room?.currentTrack?.id.orEmpty(), position, capturedAtServerTime = serverNow()))
    }

    /** Switches the party to [track], with [queue] as the new one if given. A track that's
     * queued drops the ones before it too. */
    fun changeTrack(track: PartyTrack, queue: List<PartyTrack>? = null) {
        request(Playback("change_track", track.id, track = track, queue = queue.orEmpty(), replaceQueue = queue != null))
        // Changing the track always leaves the room paused at the start.
        request(Playback("play", track.id, position = 0, capturedAtServerTime = serverNow()))
    }

    /** False if there's nothing queued. */
    fun next(): Boolean {
        val track = room?.queue?.firstOrNull() ?: return false
        changeTrack(track)
        return true
    }

    /** False if nothing has played before this. */
    fun previous(): Boolean {
        val room = room ?: return false
        val track = played.removeLastOrNull() ?: return false
        goingBack = true
        changeTrack(track, queue = (listOfNotNull(room.currentTrack) + room.queue).filter { it.id != track.id })
        return true
    }

    fun removeFromQueue(trackId: String) {
        request(Playback("queue_remove", trackId))
    }

    fun moveInQueue(from: Int, to: Int) {
        val queue = room?.queue?.toMutableList() ?: return
        queue.add(to, queue.removeAt(from))
        request(Playback("sync_queue", queue = queue))
    }

    /** Adds [track], or for a guest, sends it to the host. */
    fun add(track: PartyTrack) {
        val state = _state.value
        when {
            !state.isHost -> send(PartyMessage.SuggestTrack(track))
            state.room?.currentTrack == null -> changeTrack(track)
            else -> request(Playback("queue_add", track = track))
        }
    }

    fun approveJoin(userId: String) {
        dropJoinRequest(userId)
        send(PartyMessage.ApproveJoin(userId))
    }

    fun rejectJoin(userId: String) {
        dropJoinRequest(userId)
        send(PartyMessage.RejectJoin(userId))
    }

    private fun dropJoinRequest(userId: String) =
        _state.update { s -> s.copy(joinRequests = s.joinRequests.filter { it.userId != userId }) }

    fun approveSuggestion(suggestion: PartyMessage.SuggestionReceived) {
        dropSuggestion(suggestion.suggestionId)
        approving += suggestion.track.id
        send(PartyMessage.ApproveSuggestion(suggestion.suggestionId))
    }

    fun rejectSuggestion(suggestionId: String) {
        dropSuggestion(suggestionId)
        send(PartyMessage.RejectSuggestion(suggestionId))
    }

    private fun dropSuggestion(suggestionId: String) =
        _state.update { s -> s.copy(suggestions = s.suggestions.filter { it.suggestionId != suggestionId }) }

    /** The server puts an approved suggestion at the front of the queue. Move it to the end, so
     * several play in the order they came in - or start it, if nothing's on. */
    private fun settleApproved(track: PartyTrack?) {
        if (track == null || !approving.remove(track.id)) return
        val room = room ?: return
        if (room.currentTrack == null) {
            changeTrack(track)
            return
        }
        val rest = room.queue.filter { it.id != track.id }
        if (rest.isNotEmpty()) request(Playback("sync_queue", queue = rest + track))
    }

    private fun addsWithoutAsking(userId: String): Boolean = when (_state.value.addPolicy) {
        AddPolicy.ASK -> false
        AddPolicy.CHOSEN -> userId in _state.value.trusted
        AddPolicy.EVERYONE -> true
    }

    fun setTrusted(userId: String, trusted: Boolean) {
        _state.update { it.copy(trusted = if (trusted) it.trusted + userId else it.trusted - userId) }
        policyChanged()
    }

    fun setAddPolicy(policy: AddPolicy) {
        _state.update { it.copy(addPolicy = policy) }
        policyChanged()
    }

    fun setAutoAcceptJoins(on: Boolean) {
        _state.update { it.copy(autoAcceptJoins = on) }
        if (on) _state.value.joinRequests.forEach { approveJoin(it.userId) }
        policyChanged()
    }

    private fun policyChanged() {
        _state.value.suggestions.filter { addsWithoutAsking(it.fromUserId) }.forEach(::approveSuggestion)
        remember()
    }

    fun kick(userId: String) {
        send(PartyMessage.KickUser(userId))
    }

    fun makeHost(userId: String) {
        send(PartyMessage.TransferHost(userId))
    }

    private companion object {
        const val CLIENT_VERSION = "odyssium-android/1"
        const val QUICK_PINGS = 5
        const val QUICK_PING_MS = 300L
        const val PING_MS = 5_000L
        const val PONG_TIMEOUT_MS = 30_000L
        val RECONNECT_DELAYS_MS = longArrayOf(500, 1_000, 2_000, 4_000, 8_000, 15_000)
        val LOST_SESSION = setOf("session_not_found", "session_expired", "room_not_found", "missing_session_token")
    }
}
