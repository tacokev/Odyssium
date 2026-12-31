package com.skintclub.odyssey.ui.screens

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.composable
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.skintclub.odyssey.club.ODYSSEY_COMICS_ROUTE
import com.skintclub.odyssey.club.ODYSSEY_COMMENT_BOARD_ROUTE
import com.skintclub.odyssey.club.ODYSSEY_COMIC_ROUTE
import com.skintclub.odyssey.club.ODYSSEY_COMIC_SERIES_ROUTE
import com.skintclub.odyssey.club.ODYSSEY_VIDEOS_ROUTE
import com.skintclub.odyssey.club.ODYSSEY_VIDEO_SHELF_ROUTE
import com.skintclub.odyssey.club.SECRET_EPISODES_ROUTE
import com.skintclub.odyssey.ui.screens.settings.AboutScreen
import com.skintclub.odyssey.ui.screens.settings.NotificationSettings
import com.skintclub.odyssey.ui.screens.settings.UpdateSettings
import com.skintclub.odyssey.ui.screens.settings.AccountSettings
import com.skintclub.odyssey.ui.screens.settings.AppearanceSettings
import com.skintclub.odyssey.ui.screens.settings.HOME_LAYOUT_SETTINGS_ROUTE
import com.skintclub.odyssey.ui.screens.settings.HomeLayoutSettings
import com.skintclub.odyssey.ui.screens.settings.PLAYER_STYLE_SETTINGS_ROUTE
import com.skintclub.odyssey.ui.screens.settings.PlayerStyleSettings
import com.skintclub.odyssey.ui.screens.settings.DiscordSettings
import com.skintclub.odyssey.ui.screens.settings.PlayerSettings
import com.skintclub.odyssey.ui.screens.settings.RandomizerSettings
import com.skintclub.odyssey.ui.screens.settings.SettingsScreen
import com.skintclub.odyssey.ui.screens.settings.StorageSettings
import com.skintclub.odyssey.viewmodels.ODYSSEY_AUDIOBOOKS_ROUTE
import com.skintclub.odyssey.viewmodels.OdysseyViewModel

/** Route pattern for [OdysseyEpisodeDetailsScreen], shared with its `popUpTo` callers so
 * repeated shuffles replace the current episode screen instead of stacking a new one each
 * time — back should return to wherever the shuffle chain started, not step through it. */
/** Where an episode page's Play button starts, in milliseconds: the time in the link that opened
 * the page. */
private val startMsArgument = navArgument("startMs") {
    type = NavType.LongType
    defaultValue = 0L
}

const val ODYSSEY_EPISODE_ROUTE = "odyssey_episode/{albumName}/{episodeIndex}?randomizer={randomizer}&startMs={startMs}"

/** Whether [entry] is the randomizer's episode page, which swipes through its picks. */
fun isRandomizerEntry(entry: NavBackStackEntry?): Boolean =
    entry?.destination?.route == ODYSSEY_EPISODE_ROUTE && entry.arguments?.getBoolean("randomizer") == true

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    odysseyViewModel: OdysseyViewModel,
) {
    screen(Screens.Home.route) {
        HomeScreen(navController, odysseyViewModel)
    }
    screen(ODYSSEY_ALBUMS_ROUTE) {
        OdysseyAlbumsScreen(navController, odysseyViewModel)
    }
    screen("odyssey_episodes") {
        OdysseyAllEpisodesScreen(navController, odysseyViewModel)
    }
    screen("odyssey_series") {
        OdysseySeriesScreen(navController, odysseyViewModel)
    }
    screen("odyssey_collections") {
        OdysseyCollectionsScreen(navController, odysseyViewModel)
    }
    screen(ODYSSEY_AUDIOBOOKS_ROUTE) {
        OdysseyAudiobooksScreen(navController, odysseyViewModel)
    }
    screen("odyssey_podcasts") {
        OdysseyPodcastsScreen(navController, odysseyViewModel)
    }
    screen(ODYSSEY_COMMENT_BOARD_ROUTE) {
        CommentBoardScreen(navController, odysseyViewModel)
    }
    screen(ODYSSEY_COMICS_ROUTE) {
        OdysseyComicsScreen(navController, odysseyViewModel)
    }
    screen(
        ODYSSEY_COMIC_SERIES_ROUTE,
        arguments = listOf(navArgument("groupingId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val groupingId = backStackEntry.arguments?.getString("groupingId").orEmpty()
        OdysseyComicSeriesScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            groupingId = groupingId,
        )
    }
    screen(
        ODYSSEY_COMIC_ROUTE,
        arguments = listOf(
            navArgument("groupingId") { type = NavType.StringType },
            navArgument("contentId") { type = NavType.StringType },
        ),
    ) { backStackEntry ->
        OdysseyComicReaderScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            groupingId = backStackEntry.arguments?.getString("groupingId").orEmpty(),
            contentId = backStackEntry.arguments?.getString("contentId").orEmpty(),
        )
    }
    screen(ODYSSEY_VIDEOS_ROUTE) {
        OdysseyVideosScreen(navController, odysseyViewModel)
    }
    screen(
        ODYSSEY_VIDEO_SHELF_ROUTE,
        arguments = listOf(navArgument("shelfId") { type = NavType.StringType }),
    ) { backStackEntry ->
        OdysseyVideoShelfScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            shelfId = backStackEntry.arguments?.getString("shelfId").orEmpty(),
        )
    }
    screen(
        ODYSSEY_GROUPING_ROUTE,
        arguments = listOf(navArgument("groupingId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val groupingId = backStackEntry.arguments?.getString("groupingId").orEmpty()
        OdysseyGroupingScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            groupingId = groupingId,
        )
    }
    screen(Screens.Playlists.route) {
        OdysseyPlaylistsScreen(navController, odysseyViewModel)
    }
    screen("odyssey_liked") {
        OdysseyLikedScreen(navController, odysseyViewModel)
    }
    screen("odyssey_downloaded") {
        OdysseyDownloadedScreen(navController, odysseyViewModel)
    }
    screen(SECRET_EPISODES_ROUTE) {
        OdysseySecretEpisodesScreen(navController, odysseyViewModel)
    }
    screen(
        "odyssey_playlist/{playlistId}",
        arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val playlistId = backStackEntry.arguments?.getString("playlistId").orEmpty()
        OdysseyPlaylistScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            playlistId = playlistId,
        )
    }
    screen(
        "odyssey_playlist_edit/{playlistId}",
        arguments = listOf(navArgument("playlistId") { type = NavType.StringType }),
    ) { backStackEntry ->
        val playlistId = backStackEntry.arguments?.getString("playlistId").orEmpty()
        OdysseyPlaylistEditScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            playlistId = playlistId,
        )
    }
    screen(
        "odyssey_album/{albumName}",
        arguments = listOf(navArgument("albumName") { type = NavType.StringType }),
    ) { backStackEntry ->
        val albumName = backStackEntry.arguments?.getString("albumName").orEmpty()
        OdysseyAlbumScreen(
            navController = navController,
            albumName = albumName,
            viewModel = odysseyViewModel,
        )
    }
    screen(
        ODYSSEY_CONTENT_ROUTE,
        arguments = listOf(navArgument("contentId") { type = NavType.StringType }, startMsArgument),
    ) { backStackEntry ->
        OdysseyContentDetailsScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            contentId = backStackEntry.arguments?.getString("contentId").orEmpty(),
            startMs = backStackEntry.arguments?.getLong("startMs") ?: 0L,
        )
    }
    screen(
        ODYSSEY_EPISODE_ROUTE,
        arguments = listOf(
            navArgument("albumName") { type = NavType.StringType },
            navArgument("episodeIndex") { type = NavType.IntType },
            navArgument("randomizer") {
                type = NavType.BoolType
                defaultValue = false
            },
            startMsArgument,
        ),
    ) { backStackEntry ->
        val albumName = backStackEntry.arguments?.getString("albumName").orEmpty()
        val episodeIndex = backStackEntry.arguments?.getInt("episodeIndex") ?: 0
        if (isRandomizerEntry(backStackEntry)) {
            RandomizerPager(navController, odysseyViewModel)
            return@screen
        }
        OdysseyEpisodeDetailsScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            albumName = albumName,
            episodeIndex = episodeIndex,
            startMs = backStackEntry.arguments?.getLong("startMs") ?: 0L,
        )
    }
    screen(PARTY_ROUTE) {
        PartyScreen(navController, odysseyViewModel)
    }
    screen("history") {
        HistoryScreen(navController, odysseyViewModel)
    }
    screen("stats") {
        StatsScreen(navController, odysseyViewModel)
    }
    screen("settings") {
        SettingsScreen(navController, scrollBehavior)
    }
    screen("settings/appearance") {
        AppearanceSettings(navController, scrollBehavior)
    }
    screen(HOME_LAYOUT_SETTINGS_ROUTE) {
        HomeLayoutSettings(navController)
    }
    screen(PLAYER_STYLE_SETTINGS_ROUTE) {
        PlayerStyleSettings(navController, scrollBehavior)
    }
    screen("settings/player") {
        PlayerSettings(navController, scrollBehavior)
    }
    screen("settings/randomizer") {
        RandomizerSettings(navController, scrollBehavior)
    }
    screen(
        AUDIOTRIVIA_ROUTE,
        arguments = listOf(
            navArgument("quick") {
                type = NavType.BoolType
                defaultValue = false
            },
        ),
    ) { backStackEntry ->
        AudiotriviaScreen(
            navController = navController,
            viewModel = odysseyViewModel,
            quickStart = backStackEntry.arguments?.getBoolean("quick") == true,
        )
    }
    screen("settings/discord") {
        DiscordSettings(navController, scrollBehavior)
    }
    screen("settings/account") {
        AccountSettings(navController, scrollBehavior)
    }
    screen("settings/storage") {
        StorageSettings(navController, scrollBehavior, odysseyViewModel)
    }
    screen("settings/notifications") {
        NotificationSettings(navController, scrollBehavior)
    }
    screen("settings/updates") {
        UpdateSettings(navController, scrollBehavior)
    }
    screen("settings/about") {
        AboutScreen(navController, scrollBehavior)
    }
    screen("odyssey_login") {
        OdysseyLoginScreen(navController)
    }
    screen("odyssey_logout") {
        OdysseyLogoutScreen(navController)
    }
    screen("odyssey_profile_select") {
        OdysseyProfileSelectScreen(
            navController = navController,
            odysseyViewModel = odysseyViewModel,
        )
    }
}

/** A destination with an opaque background, so screens sliding over each other during
 * navigation (and the predictive back gesture) don't show through one another. */
private fun NavGraphBuilder.screen(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) = composable(route, arguments) composable@{ backStackEntry ->
    // Going back, the page being left stays on top until its whole exit has finished - including
    // the slow tail of its spring scale - and until then it
    // swallowed every tap meant for the screen underneath. Once its fade-out is done (so it can't
    // be seen anyway) it stops taking touches. A predictive back gesture still being dragged is left alone.
    val transition = this@composable.transition
    // isSeeking is @RestrictTo, but it's the only way to tell a predictive back drag from a committed exit.
    @SuppressLint("RestrictedApi")
    val leaving = transition.targetState == EnterExitState.PostExit && !transition.isSeeking
    var passTouchesThrough by remember { mutableStateOf(false) }
    LaunchedEffect(leaving) {
        passTouchesThrough = false
        if (leaving) {
            // Tabs cross-fade over NAV_ANIM_MS (300ms); other pages fade out fast.
            delay(if (Screens.MainScreens.any { it.route == route }) 300L else 160L)
            passTouchesThrough = true
        }
    }
    Box(
        Modifier
            .then(if (passTouchesThrough) Modifier.ignoreTouches() else Modifier)
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        content(backStackEntry)
    }
}

/** How far [ignoreTouches] moves a page's touch area: well clear of any screen. */
private const val OFFSCREEN_TOUCH_PX = 100_000

/**
 * Takes the page out of hit testing without changing what's drawn: its layout is placed far
 * off-screen, so touches fall through to whatever is underneath, while its drawing is shifted
 * straight back so it still shows (and finishes fading) where it was.
 */
private fun Modifier.ignoreTouches(): Modifier =
    this
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { placeable.place(-OFFSCREEN_TOUCH_PX, 0) }
        }
        .drawWithContent {
            translate(left = OFFSCREEN_TOUCH_PX.toFloat()) { this@drawWithContent.drawContent() }
        }
