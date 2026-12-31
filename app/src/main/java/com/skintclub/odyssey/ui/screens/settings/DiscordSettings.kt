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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.content.pm.verify.domain.DomainVerificationManager
import android.content.pm.verify.domain.DomainVerificationUserState
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
import com.skintclub.odyssey.utils.rememberPreference

/** Whether opening club links in the app is something to turn on (see [ClubLinksPreference]). */
private val canSetClubLinks = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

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

/** "Open club links in the app": from Android 12 on, a link to a domain the app can't verify
 * (the club doesn't list this app) opens in the browser until it's enabled by hand under the
 * app's "Open by default" settings - this goes straight there, and shows whether it's on.
 * Earlier versions ask which app to use on the first tap, so there's nothing to set. */
@Composable
private fun ClubLinksPreference() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun linksEnabled(): Boolean {
        val manager = context.getSystemService(DomainVerificationManager::class.java) ?: return false
        val state = runCatching { manager.getDomainVerificationUserState(context.packageName) }.getOrNull() ?: return false
        return state.hostToStateMap[CLUB_WEB_HOST] in setOf(
            DomainVerificationUserState.DOMAIN_STATE_SELECTED,
            DomainVerificationUserState.DOMAIN_STATE_VERIFIED,
        )
    }

    var enabled by remember { mutableStateOf(linksEnabled()) }
    // Re-checked on coming back from the system settings page.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) enabled = linksEnabled()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    PreferenceEntry(
        title = { Text("Open club links in the app") },
        description = if (enabled) {
            "On - Adventures in Odyssey links open here."
        } else {
            "Off - tap, then \"Add link\" and check $CLUB_WEB_HOST."
        },
        icon = { Icon(painterResource(R.drawable.add_link), null) },
        onClick = {
            context.startActivity(
                Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${context.packageName}")),
            )
        },
    )
}
