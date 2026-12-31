package com.skintclub.odyssey.ui.screens.settings

import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.skintclub.odyssey.club.CLUB_WEB_HOST
import androidx.navigation.NavController
import com.skintclub.odyssey.ui.component.preferenceTile
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.DiscordPresenceKey
import com.skintclub.odyssey.discord.DiscordRpc
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.component.SwitchPreference
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.utils.canSetClubLinks
import com.skintclub.odyssey.ui.utils.openClubLinksSettings
import com.skintclub.odyssey.ui.utils.rememberClubLinksEnabled
import com.skintclub.odyssey.utils.rememberPreference

/** "Integrations": how the app works with things outside it: club links, and Discord. Neither needs a club login. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscordSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    val (discordPresence, onDiscordPresenceChange) = rememberPreference(DiscordPresenceKey, defaultValue = false)
    val context = LocalContext.current
    val signedIn by DiscordRpc.signedIn.collectAsState()
    val userName by DiscordRpc.userName.collectAsState()
    val error by DiscordRpc.error.collectAsState()

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .imePadding()
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))
        if (canSetClubLinks) {
            PreferenceGroup { ClubLinksPreference() }
        }
        PreferenceGroup {
            if (signedIn) {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.discord_signed_in)) },
                    description = userName?.let { stringResource(R.string.discord_signed_in_as, it) },
                    icon = { Icon(painterResource(R.drawable.discord), null) },
                    trailingContent = {
                        TextButton(onClick = DiscordRpc::signOut) { Text(stringResource(R.string.discord_sign_out)) }
                    },
                )
            } else {
                PreferenceEntry(
                    title = { Text(stringResource(R.string.discord_sign_in)) },
                    description = stringResource(R.string.discord_sign_in_desc),
                    icon = { Icon(painterResource(R.drawable.discord), null) },
                    onClick = { context.findActivity()?.let(DiscordRpc::signIn) },
                )
            }
            error?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.preferenceTile().padding(16.dp),
                )
            }
            SwitchPreference(
                title = { Text(stringResource(R.string.discord_presence)) },
                description = stringResource(R.string.discord_presence_desc),
                icon = { Icon(painterResource(R.drawable.play), null) },
                checked = discordPresence,
                onCheckedChange = onDiscordPresenceChange,
                isEnabled = signedIn,
            )
        }
        Text(
            text = stringResource(R.string.discord_unofficial_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
        )
        PartySettings(navController)
    }

    ExpressiveLargeTopAppBar(
        title = stringResource(R.string.integrations),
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** "Open club links in the app": goes straight to the system page that turns it on (see
 * [canSetClubLinks]), and shows whether it is. */
@Composable
private fun ClubLinksPreference() {
    val context = LocalContext.current
    PreferenceEntry(
        title = { Text("Open club links in the app") },
        description = if (rememberClubLinksEnabled()) {
            "On - Adventures in Odyssey links open here."
        } else {
            "Off - tap, then \"Add link\" and check $CLUB_WEB_HOST."
        },
        icon = { Icon(painterResource(R.drawable.add_link), null) },
        onClick = { openClubLinksSettings(context) },
    )
}
