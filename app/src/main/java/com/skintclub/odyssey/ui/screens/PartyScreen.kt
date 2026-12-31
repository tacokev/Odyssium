package com.skintclub.odyssey.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubLink
import com.skintclub.odyssey.club.formatVideoLength
import com.skintclub.odyssey.club.parseClubLink
import com.skintclub.odyssey.club.videoThumbnailUrl
import com.skintclub.odyssey.constants.PartyNameKey
import com.skintclub.odyssey.constants.PartyServerKey
import com.skintclub.odyssey.constants.ThumbnailCornerRadius
import com.skintclub.odyssey.party.AddPolicy
import com.skintclub.odyssey.party.PartyClient
import com.skintclub.odyssey.party.PartyRoom
import com.skintclub.odyssey.party.PartyServer
import com.skintclub.odyssey.party.PartyState
import com.skintclub.odyssey.party.PartyStatus
import com.skintclub.odyssey.party.PartyTrack
import com.skintclub.odyssey.playback.MusicService
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ListPreference
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.component.TextFieldDialog
import com.skintclub.odyssey.ui.component.preferenceTile
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.video.PartyVideo
import com.skintclub.odyssey.ui.video.PartyVideoActivity
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.delay

const val PARTY_ROUTE = "party"

private const val MAX_RESULTS = 20
private const val MAX_NAME_LENGTH = 50

/** How long connecting can take before the server is probably asleep. */
private const val SLOW_CONNECT_MS = 4_000L

/** Joining and running a listening party. Starting one, and the name others see, are in
 * Settings > Integrations (see PartySettings). Its wording matches the web extension's. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val service = LocalPlayerConnection.current?.service
    // These are here rather than in the lobby, which is gone while connecting: a new name
    // wouldn't be saved in time, and the invite is still wanted if joining fails.
    val name = rememberPreference(PartyNameKey, defaultValue = "")
    val invite = rememberSaveable { mutableStateOf("") }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .imePadding()
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))
        if (service != null) {
            val state by service.party.state.collectAsState()
            val room = state.room
            LaunchedEffect(room != null) {
                if (room != null) invite.value = ""
            }
            when {
                state.status == PartyStatus.IDLE -> Lobby(service, name, invite, onOpenSettings = { navController.navigate("settings/discord") })
                room == null -> PartyWaiting(state, onCancel = service.party::leave)
                else -> Party(service, state, room, viewModel, onSignIn = { navController.navigate("odyssey_login") })
            }
        }
    }

    ExpressiveLargeTopAppBar(
        title = stringResource(R.string.listening_party),
        scrollBehavior = largeTopBar,
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}

// ---- Joining ----

@Composable
private fun Lobby(service: MusicService, nameState: MutableState<String>, inviteState: MutableState<String>, onOpenSettings: () -> Unit) {
    var name by nameState
    var invite by inviteState
    val savedServer by rememberPreference(PartyServerKey, defaultValue = "")
    var askingName by remember { mutableStateOf(false) }

    fun join(name: String) {
        val invited = PartyServer.parseInvite(invite)
            ?: return service.partyNotice("Paste the whole invite, like party.example.com/ABCD1234.")
        val server = invited.server ?: PartyServer.url(savedServer)
            ?: return service.partyNotice("That code needs its server. Ask for the full invite.")
        if (name.isBlank()) {
            askingName = true
            return
        }
        service.party.join(server, invited.code, name)
    }

    if (askingName) {
        PartyNameDialog(
            name,
            onDone = {
                name = it
                join(it)
            },
            onDismiss = { askingName = false },
        )
    }

    Text(
        "Hear the same episode at the same moment, wherever everyone is.",
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
    )
    PreferenceGroup(title = "Join a party") {
        Tile {
            PartyAddressField(invite, { invite = it }, "Invite", "party.example.com/ABCD1234") { join(name) }
            Button(onClick = { join(name) }, modifier = Modifier.padding(top = 12.dp)) { Text("Join") }
        }
    }
    PreferenceGroup {
        PreferenceEntry(
            title = { Text("Start a party or change your name") },
            description = "In Settings > Integrations",
            icon = { Icon(painterResource(R.drawable.settings), null) },
            onClick = onOpenSettings,
        )
    }
}

/** Asks for the name others in a party see. */
@Composable
internal fun PartyNameDialog(name: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    TextFieldDialog(
        title = { Text("Display name") },
        initialTextFieldValue = TextFieldValue(name, selection = TextRange(name.length)),
        isInputValid = { it.isNotBlank() },
        // The keyboard's Done button doesn't check that it's valid.
        onDone = { typed -> typed.trim().take(MAX_NAME_LENGTH).takeIf { it.isNotEmpty() }?.let(onDone) },
        onDismiss = onDismiss,
    )
}

@Composable
internal fun PartyAddressField(value: String, onValueChange: (String) -> Unit, label: String, example: String, onGo: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(example) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun PartyWaiting(state: PartyState, onCancel: () -> Unit) {
    var slow by remember(state.status) { mutableStateOf(false) }
    LaunchedEffect(state.status) {
        delay(SLOW_CONNECT_MS)
        slow = true
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier.fillMaxWidth().padding(32.dp),
    ) {
        CircularProgressIndicator()
        Text(
            when (state.status) {
                PartyStatus.RECONNECTING -> "Getting back to the party…"
                PartyStatus.WAITING -> "Waiting for the host to let you in…"
                else -> if (slow) "Waking the server up. This can take a minute." else "Connecting…"
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onCancel) { Text("Cancel") }
    }
}

// ---- The party ----

@Composable
private fun Party(
    service: MusicService,
    state: PartyState,
    room: PartyRoom,
    viewModel: OdysseyViewModel,
    onSignIn: () -> Unit,
) {
    val context = LocalContext.current
    val party = service.party
    val signedIn by remember { ClubClient(context).isLoggedInFlow() }.collectAsState(initial = true)

    Header(service, state, room)
    if (!signedIn) {
        PreferenceGroup {
            Tile {
                Text("Sign in to the Club, so this phone can play full episodes on your account.")
                Button(onClick = onSignIn, modifier = Modifier.padding(top = 12.dp)) { Text("Sign in") }
            }
        }
    }
    NowPlaying(service, state, room)
    if (state.isHost && (state.joinRequests.isNotEmpty() || state.suggestions.isNotEmpty())) Requests(party, state)
    UpNext(service, state, room, viewModel)
    People(party, state, room)
    if (state.isHost) {
        PreferenceGroup(title = "Party settings") {
            ListPreference(
                title = { Text("Who can add episodes") },
                selectedValue = state.addPolicy,
                values = AddPolicy.entries,
                valueText = {
                    when (it) {
                        AddPolicy.ASK -> "Only you. Others need your approval"
                        AddPolicy.CHOSEN -> "You and people you choose"
                        AddPolicy.EVERYONE -> "Everyone"
                    }
                },
                onValueSelected = party::setAddPolicy,
            )
            SwitchPreference(
                title = { Text("Let anyone with the invite join without asking") },
                checked = state.autoAcceptJoins,
                onCheckedChange = party::setAutoAcceptJoins,
            )
        }
    }
}

@Composable
private fun Header(service: MusicService, state: PartyState, room: PartyRoom) {
    val context = LocalContext.current
    val invite = PartyServer.invite(state.server, room.roomCode)
    PreferenceGroup {
        Tile {
            Text(
                if (state.isHost) "You're hosting" else "Listening with ${room.nameOf(room.hostId)}",
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.status == PartyStatus.RECONNECTING) {
                Text("Connection lost. Reconnecting…", color = MaterialTheme.colorScheme.error)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                FilledTonalButton(
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("Invite", invite))
                        // Newer versions of Android say so themselves.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) service.partyNotice("Invite copied.")
                    },
                ) { Text("Copy invite: ${room.roomCode}") }
                IconButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invite)
                        context.startActivity(Intent.createChooser(send, null))
                    },
                    onLongClick = {},
                ) { Icon(painterResource(R.drawable.share), contentDescription = "Share invite") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = service.party::leave) { Text("Leave") }
            }
        }
    }
}

@Composable
private fun NowPlaying(service: MusicService, state: PartyState, room: PartyRoom) {
    val error by service.partyFollower.error.collectAsState()
    val paused by service.partyFollower.paused.collectAsState()
    val watching by service.partyVideo.collectAsState()
    val context = LocalContext.current
    val track = room.currentTrack
    PreferenceGroup(title = "Now playing") {
        if (track == null) {
            Tile { Text("Nothing playing yet") }
            return@PreferenceGroup
        }
        if (watching && error == null) {
            PartyVideo(
                player = service.controls,
                title = track.title,
                isFullscreen = false,
                onFullscreenChange = { context.startActivity(Intent(context, PartyVideoActivity::class.java)) },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(ThumbnailCornerRadius)).aspectRatio(16f / 9f),
            )
        }
        TrackRow(track, track.album, coverSize = 72.dp)
        error?.let {
            Tile {
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = service.partyFollower::retry) { Text("Try again") }
            }
        }
        if (!state.isHost) {
            Tile {
                Text(
                    when {
                        !room.isPlaying -> "The host has paused."
                        paused -> "Paused for you. Play to catch up with everyone."
                        else -> "The host controls playback. Pausing only pauses for you."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun Requests(party: PartyClient, state: PartyState) {
    PreferenceGroup(title = "Waiting for you") {
        for (request in state.joinRequests) {
            PersonRow(request.username, "Wants to join") {
                TextButton(onClick = { party.rejectJoin(request.userId) }) { Text("Don't allow") }
                Button(onClick = { party.approveJoin(request.userId) }) { Text("Let in") }
            }
        }
        for (suggestion in state.suggestions) {
            TrackRow(suggestion.track, "Suggested by ${suggestion.fromUsername}") {
                TextButton(onClick = { party.rejectSuggestion(suggestion.suggestionId) }) { Text("No") }
                Button(onClick = { party.approveSuggestion(suggestion) }) { Text("Add") }
            }
        }
    }
}

@Composable
private fun UpNext(service: MusicService, state: PartyState, room: PartyRoom, viewModel: OdysseyViewModel) {
    val context = LocalContext.current
    val party = service.party
    val searchIndex by viewModel.searchIndex.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val linked = remember(query) { (parseClubLink(query.trim()) as? ClubLink.Content)?.contentId }
    val results = remember(query, searchIndex) {
        if (query.isBlank() || linked != null) {
            emptyList()
        } else {
            searchIndex.search(query).episodes.take(MAX_RESULTS)
        }
    }
    val allVideos by viewModel.allVideos.collectAsState()
    val videos = remember(query, allVideos) {
        val words = query.lowercase().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || linked != null) {
            emptyList()
        } else {
            allVideos.filter { video -> words.all { it in video.name.lowercase() } }.take(MAX_RESULTS)
        }
    }
    val addLabel = if (state.isHost) "Add" else "Suggest"

    fun addLinked() {
        service.addToParty(linked ?: return)
        query = ""
    }

    PreferenceGroup(title = "Up next") {
        Tile {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search or paste a Club link") },
                singleLine = true,
                trailingIcon = if (query.isEmpty()) {
                    null
                } else {
                    {
                        IconButton(onClick = { query = "" }, onLongClick = {}) {
                            Icon(painterResource(R.drawable.close), contentDescription = "Clear")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = if (linked != null) ImeAction.Go else ImeAction.Search),
                keyboardActions = KeyboardActions(onGo = { addLinked() }),
                modifier = Modifier.fillMaxWidth(),
            )
            if (linked != null) {
                Button(onClick = ::addLinked, modifier = Modifier.padding(top = 12.dp)) { Text(addLabel) }
            }
        }
        if (query.isNotBlank() && linked == null) {
            if (results.isEmpty() && videos.isEmpty()) Tile { Text("No episodes or videos match.") }
            for (result in results) {
                val episode = remember(result) { odysseyEpisodeToMediaMetadata(context, result.episode) }
                TrackRow(
                    PartyTrack(id = episode.id, title = episode.title, thumbnail = episode.thumbnailUrl.orEmpty()),
                    result.albumName ?: episode.artists.joinToString { it.name },
                ) {
                    TextButton(onClick = { service.addToParty(episode.id) }) { Text(addLabel) }
                }
            }
            for (video in videos) {
                TrackRow(
                    PartyTrack(id = video.id, title = video.name, thumbnail = videoThumbnailUrl(video).orEmpty()),
                    listOfNotNull("Video", formatVideoLength(video.mediaLength)).joinToString(" · "),
                ) {
                    TextButton(onClick = { service.addToParty(video.id) }) { Text(addLabel) }
                }
            }
            return@PreferenceGroup
        }
        room.queue.forEachIndexed { index, track ->
            TrackRow(track, if (track.suggestedBy.isNotEmpty()) "Added by ${track.suggestedBy}" else track.album) {
                if (!state.isHost) return@TrackRow
                OptionsMenu(track.title) { option ->
                    option("Play now") { party.changeTrack(track, queue = room.queue.filter { it.id != track.id }) }
                    if (index > 0) {
                        option("Play next") { party.moveInQueue(index, 0) }
                        option("Move up") { party.moveInQueue(index, index - 1) }
                    }
                    option("Remove") { party.removeFromQueue(track.id) }
                }
            }
        }
        if (room.queue.isEmpty()) {
            Tile {
                Text(
                    if (state.isHost) "Search above to add an episode." else "Search above to suggest an episode.",
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun People(party: PartyClient, state: PartyState, room: PartyRoom) {
    val choosing = state.addPolicy == AddPolicy.CHOSEN
    PreferenceGroup(title = "Listening") {
        for (user in room.users) {
            val isHost = user.userId == room.hostId
            val trusted = user.userId in state.trusted
            val about = listOfNotNull(
                "Host".takeIf { isHost },
                "Reconnecting".takeIf { !user.isConnected },
                "Can add episodes".takeIf { state.isHost && !isHost && choosing && trusted },
            ).joinToString(" · ")
            val you = user.userId == state.userId && user.username != "You"
            PersonRow(user.username + if (you) " (you)" else "", about) {
                if (!state.isHost || isHost) return@PersonRow
                OptionsMenu(user.username) { option ->
                    if (choosing) {
                        option(if (trusted) "Don't let them add episodes" else "Let them add episodes") {
                            party.setTrusted(user.userId, !trusted)
                        }
                    }
                    option("Make host") { party.makeHost(user.userId) }
                    option("Remove from party") { party.kick(user.userId) }
                }
            }
        }
    }
}

// ---- Pieces ----

private fun PartyRoom.nameOf(userId: String) = users.find { it.userId == userId }?.username ?: "the host"

@Composable
private fun Tile(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.preferenceTile().padding(16.dp), content = content)

@Composable
private fun TrackRow(track: PartyTrack, detail: String, coverSize: Dp = 48.dp, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.preferenceTile().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        AsyncImage(
            // Covers come from whoever added the episode, so only real web images are loaded.
            model = track.thumbnail.takeIf { it.startsWith("https://") },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(coverSize).clip(RoundedCornerShape(ThumbnailCornerRadius)),
        )
        TwoLines(track.title, detail)
        actions()
    }
}

@Composable
private fun PersonRow(name: String, detail: String, actions: @Composable RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.preferenceTile().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Icon(painterResource(R.drawable.person), contentDescription = null, modifier = Modifier.padding(vertical = 12.dp))
        TwoLines(name, detail)
        actions()
    }
}

@Composable
private fun RowScope.TwoLines(title: String, detail: String) {
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail.isNotEmpty()) {
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A ⋮ button for [name], with a menu of whatever [options] adds. */
@Composable
private fun OptionsMenu(name: String, options: @Composable (option: @Composable (String, () -> Unit) -> Unit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, onLongClick = {}) {
            Icon(painterResource(R.drawable.more_vert), contentDescription = "Options for $name")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options { label, onClick ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onClick()
                    },
                )
            }
        }
    }
}
