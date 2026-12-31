package com.skintclub.odyssey.ui.screens.settings

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.constants.ClubMembershipExpiresKey
import com.skintclub.odyssey.constants.ClubProfileNameKey
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.skintclub.odyssey.constants.ClubProfilePictureKey
import com.skintclub.odyssey.utils.rememberPreference
import kotlinx.coroutines.CancellationException
import com.skintclub.odyssey.ui.component.rememberLargeTopBarScrollBehavior
import com.skintclub.odyssey.ui.component.LargeTopBarExtraHeight
import com.skintclub.odyssey.ui.component.ExpressiveLargeTopAppBar
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import com.skintclub.odyssey.ui.component.PreferenceGroup
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.BuildConfig
import com.skintclub.odyssey.R
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.PreferenceEntry
import com.skintclub.odyssey.ui.utils.backToMain

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val largeTopBar = rememberLargeTopBarScrollBehavior()
    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .nestedScroll(largeTopBar.nestedScrollConnection)
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(LargeTopBarExtraHeight))
        AccountTile(navController)
        PreferenceGroup {
            PreferenceEntry(
                title = { Text(stringResource(R.string.appearance)) },
                icon = { Icon(painterResource(R.drawable.palette), null) },
                onClick = { navController.navigate("settings/appearance") },
            )
            PreferenceEntry(
                title = { Text(stringResource(R.string.player_and_audio)) },
                icon = { Icon(painterResource(R.drawable.play), null) },
                onClick = { navController.navigate("settings/player") },
            )
            PreferenceEntry(
                title = { Text("Randomizer") },
                icon = { Icon(painterResource(R.drawable.casino), null) },
                onClick = { navController.navigate("settings/randomizer") },
            )
            PreferenceEntry(
                title = { Text("Notifications") },
                icon = { Icon(painterResource(R.drawable.notification), null) },
                onClick = { navController.navigate("settings/notifications") },
            )
            PreferenceEntry(
                title = { Text(stringResource(R.string.discord_integration)) },
                icon = { Icon(painterResource(R.drawable.discord), null) },
                onClick = { navController.navigate("settings/discord") },
            )
            PreferenceEntry(
                title = { Text(stringResource(R.string.storage)) },
                icon = { Icon(painterResource(R.drawable.storage), null) },
                onClick = { navController.navigate("settings/storage") },
            )
            if (BuildConfig.UPDATE_CHECK) {
                PreferenceEntry(
                    title = { Text("Updates") },
                    icon = { Icon(painterResource(R.drawable.update), null) },
                    onClick = { navController.navigate("settings/updates") },
                )
            }
            PreferenceEntry(
                title = { Text(stringResource(R.string.about)) },
                icon = { Icon(painterResource(R.drawable.info), null) },
                onClick = { navController.navigate("settings/about") },
            )
        }
    }

    ExpressiveLargeTopAppBar(
        title = stringResource(R.string.settings),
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

/**
 * The top of Settings: who's using the app, with the everyday account actions right there.
 * The picture switches profile (or logs in), the button beside the name logs in or out, and
 * Account settings opens everything else. Listening stats are beside it.
 */
@Composable
private fun AccountTile(navController: NavController) {
    val context = LocalContext.current
    val clubClient = remember { ClubClient(context) }
    val isLoggedIn by clubClient.isLoggedInFlow().collectAsState(initial = false)
    val profileName by rememberPreference(ClubProfileNameKey, defaultValue = "")
    val profilePicture by rememberPreference(ClubProfilePictureKey, defaultValue = "")
    val membershipExpires by rememberPreference(ClubMembershipExpiresKey, defaultValue = "")

    // Picks up a profile's name and picture if they weren't kept, or changed on the website.
    LaunchedEffect(isLoggedIn) {
        if (!isLoggedIn) return@LaunchedEffect
        try {
            clubClient.refreshSelectedProfile()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .clickable(onClickLabel = if (isLoggedIn) "Switch profile" else "Log in") {
                        navController.navigate(if (isLoggedIn) "odyssey_profile_select" else "odyssey_login")
                    },
            ) {
                if (isLoggedIn && profilePicture.isNotBlank()) {
                    AsyncImage(
                        model = profilePicture,
                        contentDescription = "Switch profile",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        painterResource(R.drawable.person),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = when {
                        !isLoggedIn -> "Not logged in"
                        profileName.isNotBlank() -> profileName
                        else -> "Choose a profile"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isLoggedIn) membershipLabel(membershipExpires) else "Log in to the Adventures in Odyssey Club",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(
                onClick = { navController.navigate(if (isLoggedIn) "odyssey_logout" else "odyssey_login") },
            ) {
                Icon(
                    painterResource(if (isLoggedIn) R.drawable.logout else R.drawable.login),
                    contentDescription = if (isLoggedIn) "Log out" else "Log in",
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { navController.navigate("stats") }) {
                Icon(painterResource(R.drawable.trending_up), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.stats), maxLines = 1)
            }
            FilledTonalButton(
                onClick = { navController.navigate("settings/account") },
                modifier = Modifier.weight(1f),
            ) {
                Icon(painterResource(R.drawable.settings), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Account settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** "Expires Mar 4, 2027" (or "Membership expired ..."), from the club's cached YYYY-MM-DD date. */
private fun membershipLabel(isoDate: String): String {
    val date = runCatching { LocalDate.parse(isoDate.take(10)) }.getOrNull() ?: return "Club member"
    val formatted = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    return if (date.isBefore(LocalDate.now())) "Membership expired $formatted" else "Expires $formatted"
}
