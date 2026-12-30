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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.PartyNameKey
import com.skintclub.odyssey.constants.PartyServerKey
import com.skintclub.odyssey.party.PartyServer
import com.skintclub.odyssey.party.PartyStatus
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.ui.component.TextFieldDialog
import com.skintclub.odyssey.ui.component.preferenceTile
import com.skintclub.odyssey.ui.screens.PARTY_ROUTE
import com.skintclub.odyssey.ui.screens.PartyAddressField
import com.skintclub.odyssey.ui.screens.PartyWaiting
import com.skintclub.odyssey.utils.rememberPreference

private const val MAX_NAME_LENGTH = 50

/** Integrations' "Listening party": this person's display name, and joining with an invite.
 * Everything else about a party is on its own page. */
@Composable
fun PartySettings(navController: NavController) {
    val service = LocalPlayerConnection.current?.service ?: return
    val state by service.party.state.collectAsState()
    var name by rememberPreference(PartyNameKey, defaultValue = "")
    val savedServer by rememberPreference(PartyServerKey, defaultValue = "")
    var invite by rememberSaveable { mutableStateOf("") }
    var editingName by remember { mutableStateOf(false) }
    // Set from joining here until let in, which opens the party's page.
    var joining by rememberSaveable { mutableStateOf(false) }

    fun openParty() = navController.navigate(PARTY_ROUTE) { launchSingleTop = true }

    fun join() {
        val invited = PartyServer.parseInvite(invite)
            ?: return service.partyNotice("Paste the whole invite, like party.example.com/ABCD1234.")
        val server = invited.server ?: PartyServer.url(savedServer)
            ?: return service.partyNotice("That code needs its server. Ask for the full invite.")
        if (name.isBlank()) {
            service.partyNotice("Set your display name first, so people know who you are.")
            editingName = true
            return
        }
        joining = true
        service.party.join(server, invited.code, name)
    }

    val inRoom = state.room != null
    LaunchedEffect(inRoom) {
        if (!inRoom || !joining) return@LaunchedEffect
        joining = false
        invite = ""
        openParty()
    }

    if (editingName) {
        TextFieldDialog(
            title = { Text("Display name") },
            initialTextFieldValue = TextFieldValue(name, selection = TextRange(name.length)),
            isInputValid = { it.isNotBlank() },
            onDone = { name = it.trim().take(MAX_NAME_LENGTH) },
            onDismiss = { editingName = false },
        )
    }

    PreferenceGroup(title = stringResource(R.string.listening_party)) {
        PreferenceEntry(
            title = { Text("Display name") },
            description = name.ifBlank { "Not set. This is what others in a party see." },
            icon = { Icon(painterResource(R.drawable.person), null) },
            onClick = { editingName = true },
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
                PartyAddressField(invite, { invite = it }, "Invite", "party.example.com/ABCD1234", ::join)
                Button(onClick = ::join, modifier = Modifier.padding(top = 12.dp)) { Text("Join a party") }
            }
        }
    }
}
