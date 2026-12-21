package com.skintclub.odyssey.ui.screens.settings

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
        PreferenceGroup {
            PreferenceEntry(
                title = { Text("Account") },
                icon = { Icon(painterResource(R.drawable.person), null) },
                onClick = { navController.navigate("settings/account") },
            )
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
                title = { Text("Content") },
                icon = { Icon(painterResource(R.drawable.download), null) },
                onClick = { navController.navigate("settings/content") },
            )
            PreferenceEntry(
                title = { Text(stringResource(R.string.storage)) },
                icon = { Icon(painterResource(R.drawable.storage), null) },
                onClick = { navController.navigate("settings/storage") },
            )
            PreferenceEntry(
                title = { Text("Updates") },
                icon = { Icon(painterResource(R.drawable.update), null) },
                onClick = { navController.navigate("settings/updates") },
            )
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
