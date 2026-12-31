package com.skintclub.odyssey.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.PartyHistoryKey
import com.skintclub.odyssey.constants.PartyNameKey
import com.skintclub.odyssey.constants.PartyServerKey
import com.skintclub.odyssey.party.PartyServer
import com.skintclub.odyssey.party.PartyStatus
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.component.preferenceTile
import com.skintclub.odyssey.ui.screens.PARTY_ROUTE
import com.skintclub.odyssey.ui.screens.PartyAddressField
import com.skintclub.odyssey.ui.screens.PartyNameDialog
import com.skintclub.odyssey.ui.screens.PartyWaiting
import com.skintclub.odyssey.utils.rememberPreference

/** Integrations' "Listening party": this person's display name, and starting a party.
 * Joining one, and everything else about it, is on the party's own page. */
@Composable
fun PartySettings(navController: NavController) {
    val service = LocalPlayerConnection.current?.service ?: return
    val state by service.party.state.collectAsState()
    var name by rememberPreference(PartyNameKey, defaultValue = "")
    var savedServer by rememberPreference(PartyServerKey, defaultValue = "")
    // Typed text is kept here, as a preference only catches up a moment after each key.
    var typedServer by rememberSaveable { mutableStateOf<String?>(null) }
    val currentServer = typedServer ?: savedServer
    val (partyHistory, onPartyHistoryChange) = rememberPreference(PartyHistoryKey, defaultValue = true)
    var editingName by remember { mutableStateOf(false) }
    // Whether the name is being asked for in order to start.
    var startAfterName by remember { mutableStateOf(false) }
    // Set from starting here until the party's ready, which opens its page.
    var starting by rememberSaveable { mutableStateOf(false) }

    fun openParty() = navController.navigate(PARTY_ROUTE) { launchSingleTop = true }

    fun start(name: String) {
        val server = PartyServer.url(currentServer)
            ?: return service.partyNotice("Type your party server's address.")
        if (name.isBlank()) {
            startAfterName = true
            editingName = true
            return
        }
        savedServer = currentServer.trim()
        starting = true
        service.party.create(server, name)
    }

    val inRoom = state.room != null
    LaunchedEffect(inRoom) {
        if (!inRoom || !starting) return@LaunchedEffect
        starting = false
        openParty()
    }

    if (editingName) {
        PartyNameDialog(
            name,
            onDone = {
                name = it
                if (startAfterName) start(it)
            },
            onDismiss = { editingName = false },
        )
    }

    PreferenceGroup(title = stringResource(R.string.listening_party)) {
        PreferenceEntry(
            title = { Text("Display name") },
            description = name.ifBlank { "Not set. This is what others in a party see." },
            icon = { Icon(painterResource(R.drawable.person), null) },
            onClick = {
                startAfterName = false
                editingName = true
            },
        )
        when {
            inRoom -> PreferenceEntry(
                title = { Text("You're in a party") },
                description = "Tap to open it",
                icon = { Icon(painterResource(R.drawable.ml_groups), null) },
                onClick = ::openParty,
            )
            state.status != PartyStatus.IDLE -> Column(Modifier.preferenceTile()) {
                PartyWaiting(state, onCancel = service.party::leave)
            }
            else -> Column(Modifier.preferenceTile().padding(16.dp)) {
                PartyAddressField(currentServer, { typedServer = it }, "Server", "party.example.com") { start(name) }
                Button(onClick = { start(name) }, modifier = Modifier.padding(top = 12.dp)) { Text("Start a party") }
            }
        }
        SwitchPreference(
            title = { Text("Party episodes in history") },
            description = "Show episodes you listened to in a party in your history. When off, their progress isn't saved either.",
            icon = { Icon(painterResource(R.drawable.history), null) },
            checked = partyHistory,
            onCheckedChange = onPartyHistoryChange,
        )
    }
}
