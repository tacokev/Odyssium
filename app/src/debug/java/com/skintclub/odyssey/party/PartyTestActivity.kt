package com.skintclub.odyssey.party

import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.skintclub.odyssey.club.AIOClient
import com.skintclub.odyssey.club.ClubLink
import com.skintclub.odyssey.club.RadioEpisode
import com.skintclub.odyssey.club.parseClubLink
import com.skintclub.odyssey.playback.MusicService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

/** A bare screen for trying [PartyClient] and [PartyFollower], in debug builds only. */
class PartyTestActivity : ComponentActivity() {
    private var service by mutableStateOf<MusicService?>(null)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service = (binder as? MusicService.MusicBinder)?.service
        }

        override fun onServiceDisconnected(name: ComponentName) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        bindService(Intent(this, MusicService::class.java), connection, BIND_AUTO_CREATE)
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    service?.let { PartyTestScreen(it) }
                }
            }
        }
    }

    override fun onDestroy() {
        unbindService(connection)
        super.onDestroy()
    }
}

@Composable
private fun PartyTestScreen(service: MusicService) {
    val party = service.party
    val follower = service.partyFollower
    val state by party.state.collectAsState()
    val error by follower.error.collectAsState()
    val paused by follower.paused.collectAsState()
    val scope = rememberCoroutineScope()
    val notices = remember { mutableStateListOf<String>() }
    var position by remember { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf("") }
    var invite by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var radio by remember { mutableStateOf(emptyList<RadioEpisode>()) }

    LaunchedEffect(party) { party.notices.collect { notices.add(0, it) } }
    LaunchedEffect(Unit) { radio = runCatching { AIOClient.fetchAiredRadio() }.getOrDefault(emptyList()) }
    LaunchedEffect(party) {
        while (true) {
            val player = service.player
            val drift = follower.driftMs
            position = "${player.currentPosition / 1000}s, " +
                (drift?.let { "$it ms behind the party, speed ${player.playbackParameters.speed}" } ?: "not playing along")
            if (drift != null) Timber.i("Party drift $drift speed ${player.playbackParameters.speed}")
            delay(500)
        }
    }

    fun add(id: String) {
        scope.launch {
            runCatching { fetchTrack(id) }
                .onSuccess(party::add)
                .onFailure { notices.add(0, "Couldn't find that episode: ${it.message}") }
        }
    }

    Column(
        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Status: ${state.status}")
        notices.firstOrNull()?.let { Text("Notice: $it") }
        if (state.status == PartyStatus.IDLE) {
            OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), label = { Text("Server") }, singleLine = true)
            Button(onClick = { PartyServer.url(server)?.let { party.create(it, NAME) } ?: notices.add(0, "Not a server address") }) {
                Text("Start a party")
            }
            OutlinedTextField(invite, { invite = it }, Modifier.fillMaxWidth(), label = { Text("Invite, or code") }, singleLine = true)
            Button(
                onClick = {
                    val parsed = PartyServer.parseInvite(invite)
                    val address = parsed?.server ?: PartyServer.url(server)
                    if (parsed == null || address == null) notices.add(0, "Not an invite") else party.join(address, parsed.code, NAME)
                },
            ) { Text("Join") }
            return@Column
        }
        Button(onClick = party::leave) { Text("Leave") }
        val room = state.room ?: return@Column

        SelectionContainer { Text("Invite: ${PartyServer.invite(state.server, room.roomCode)}") }
        Text(room.users.joinToString(prefix = "Here: ") { it.username + (if (it.userId == room.hostId) " (host)" else "") + if (it.isConnected) "" else " (away)" })
        for (request in state.joinRequests) {
            Button(onClick = { party.approveJoin(request.userId) }) { Text("Let ${request.username} in") }
        }
        HorizontalDivider()
        Text("Playing: ${room.currentTrack?.title ?: "nothing"}${if (room.isPlaying) "" else " (paused)"}")
        Text(position)
        error?.let {
            Text("Error: $it")
            Button(onClick = follower::retry) { Text("Try again") }
        }
        Text("Next: ${room.queue.joinToString { it.title }.ifEmpty { "nothing" }}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { follower.setPaused(!paused) }) { Text(if (paused) "Resume here" else "Pause here") }
            if (state.isHost) {
                fun now() = room.positionAt(party.clock.now())
                Button(onClick = { if (room.isPlaying) party.pause(now()) else party.play(now()) }) {
                    Text(if (room.isPlaying) "Pause for all" else "Play for all")
                }
                Button(onClick = { party.seek((now() - 30_000).coerceAtLeast(0)) }) { Text("-30s") }
                Button(onClick = { party.seek(now() + 30_000) }) { Text("+30s") }
                // The audio's own length: the one the Club lists can be some seconds off.
                Button(onClick = { party.seek((service.player.duration - 10_000).coerceAtLeast(0)) }) { Text("Near the end") }
                Button(onClick = { party.previous() }) { Text("Previous") }
                Button(onClick = { party.next() }) { Text("Next") }
            }
        }
        if (state.isHost) {
            for (user in room.users.filter { it.userId != state.userId }) {
                Button(onClick = { party.makeHost(user.userId) }) { Text("Make ${user.username} host") }
            }
            for (suggestion in state.suggestions) {
                Button(onClick = { party.approveSuggestion(suggestion) }) {
                    Text("Add ${suggestion.fromUsername}'s “${suggestion.track.title}”")
                }
            }
        }
        HorizontalDivider()
        Text(if (state.isHost) "Add to party" else "Suggest to party")
        OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text("Club link to an episode") }, singleLine = true)
        Button(onClick = { (parseClubLink(link) as? ClubLink.Content)?.let { add(it.contentId) } ?: notices.add(0, "Not an episode link") }) {
            Text("Add link")
        }
        Text("Free radio episodes (no sign-in needed):")
        for (episode in radio) Button(onClick = { add(episode.id) }) { Text(episode.shortName ?: episode.name) }
    }
}

private const val NAME = "Phone"

/** The same fields the web extension's `toTrack` picks. */
private suspend fun fetchTrack(id: String): PartyTrack {
    val item = JsonParser.parseString(AIOClient.fetchPromoContentJson(id)).asJsonObject
    val album = item.text("album_name").orEmpty()
    return PartyTrack(
        id = item.text("id") ?: id,
        title = item.text("short_name") ?: item.text("name") ?: "Episode",
        artist = album.ifEmpty { "Adventures in Odyssey" },
        album = album,
        duration = item.get("media_length")?.takeIf { it.isJsonPrimitive }?.asDouble?.toLong() ?: 0,
        thumbnail = listOfNotNull(item.text("thumbnail_medium"), item.text("thumbnail_small"))
            .firstOrNull { it.startsWith("https://") }.orEmpty(),
    )
}

private fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
