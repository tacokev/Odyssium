package com.skintclub.odyssey

import android.app.SearchManager
import android.provider.MediaStore
import com.skintclub.odyssey.playback.OdysseyAutoLibrary
import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.Arrangement

import androidx.compose.foundation.layout.Row

import androidx.compose.foundation.layout.size

import androidx.compose.material3.NavigationBarItem

import androidx.compose.material3.NavigationBarDefaults

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.widget.Toast
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.edit
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.rememberNavController
import coil.imageLoader
import coil.request.ImageRequest
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubLink
import com.skintclub.odyssey.club.parseClubLink
import com.skintclub.odyssey.notifications.CommentReviewNotifier
import com.skintclub.odyssey.notifications.NewContentNotifier
import com.skintclub.odyssey.club.SECRET_EPISODES_ROUTE
import com.skintclub.odyssey.club.containsSecretShareCode
import com.skintclub.odyssey.constants.*
import com.skintclub.odyssey.db.MusicDatabase
import com.skintclub.odyssey.extensions.*
import com.skintclub.odyssey.models.MediaMetadata
import com.skintclub.odyssey.club.FreeRadio
import com.skintclub.odyssey.constants.WelcomeSeenKey
import com.skintclub.odyssey.playback.DownloadUtil
import com.skintclub.odyssey.playback.MusicService
import com.skintclub.odyssey.playback.MusicService.MusicBinder
import com.skintclub.odyssey.playback.PlayerConnection
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import com.skintclub.odyssey.playback.queues.isPromo
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaItem
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.component.*
import com.skintclub.odyssey.ui.component.shimmer.ShimmerTheme
import com.skintclub.odyssey.ui.menu.OdysseyEpisodeMenu
import com.skintclub.odyssey.ui.player.BottomSheetPlayer
import com.skintclub.odyssey.ui.video.VideoPlayerActivity
import com.skintclub.odyssey.ui.screens.*
import com.skintclub.odyssey.ui.screens.search.OdysseySearchResultsList
import com.skintclub.odyssey.ui.screens.search.TranscriptSearchResultsList
import com.skintclub.odyssey.ui.screens.settings.DarkMode
import com.skintclub.odyssey.ui.screens.settings.rememberArtworkTheme
import com.skintclub.odyssey.ui.screens.settings.rememberMaterialYou
import com.skintclub.odyssey.ui.screens.settings.rememberThemePaletteStyle
import com.skintclub.odyssey.ui.screens.settings.rememberThemeSeedColor
import com.skintclub.odyssey.ui.theme.DefaultThemeColor
import com.skintclub.odyssey.ui.theme.InnerTuneTheme
import com.skintclub.odyssey.ui.theme.extractThemeColor
import com.skintclub.odyssey.ui.utils.appBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.utils.canSetClubLinks
import com.skintclub.odyssey.ui.utils.clubLinksEnabled
import com.skintclub.odyssey.ui.utils.resetHeightOffset
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.utils.get
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.ClubLinkTarget
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import kotlin.math.sin
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import com.skintclub.odyssey.ui.screens.AUDIOTRIVIA_ROUTE
import com.skintclub.odyssey.ui.screens.audiotriviaRoute
import com.skintclub.odyssey.utils.thud
import com.skintclub.odyssey.utils.tick
import com.skintclub.odyssey.utils.vibratorOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import com.skintclub.odyssey.constants.NavigationRailWidth
import com.skintclub.odyssey.ui.screens.settings.UpdateDialog
import com.skintclub.odyssey.utils.AppRelease
import com.skintclub.odyssey.utils.UpdateChecker
import com.skintclub.odyssey.ui.component.FloatingNavItem
import com.skintclub.odyssey.ui.component.FloatingNavigationBar
import com.skintclub.odyssey.ui.component.FloatingNavigationBarHeight
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlinx.coroutines.withContext
import com.skintclub.odyssey.ui.screens.odysseyContentRoute

private const val NAV_ANIM_MS = 300

/* Every screen opened from another (albums, episodes, playlists, stats, history, settings...)
 * shares one Material 3 Expressive "Z axis" transition: the new screen grows into place from
 * slightly smaller while fading in, and the one underneath grows a touch past full size as it
 * fades away, so the new page reads as coming forward. Going back runs it in reverse. Motion
 * uses springs, a bit quicker than the expressive scheme's own, rather than fixed-length
 * tweens, so it settles naturally and follows a predictive back gesture smoothly. Switching
 * tabs and stepping through the randomizer are the exceptions, handled where the NavHost picks
 * its transitions. */
private val navScale = spring<Float>(dampingRatio = 0.9f, stiffness = 800f)
private val navFadeInSpec = spring<Float>(stiffness = 2400f)
private val navFadeOutSpec = spring<Float>(stiffness = 3800f)

private const val NAV_SCALE_BEHIND = 0.92f
private const val NAV_SCALE_AHEAD = 1.04f

private fun navEnter(): EnterTransition =
    scaleIn(navScale, initialScale = NAV_SCALE_BEHIND) + fadeIn(navFadeInSpec)

private fun navExit(): ExitTransition =
    scaleOut(navScale, targetScale = NAV_SCALE_AHEAD) + fadeOut(navFadeOutSpec)

private fun navPopEnter(): EnterTransition =
    scaleIn(navScale, initialScale = NAV_SCALE_AHEAD) + fadeIn(navFadeInSpec)

private fun navPopExit(): ExitTransition =
    scaleOut(navScale, targetScale = NAV_SCALE_BEHIND) + fadeOut(navFadeOutSpec)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    companion object {
        /** A route for the app to open when started from a notification. */
        const val EXTRA_OPEN_ROUTE = "com.skintclub.odyssey.OPEN_ROUTE"
    }

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var freeRadio: FreeRadio

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)

    /** A club link the app was opened with (tapped anywhere on the phone, or shared to it),
     * waiting for the UI to open it. */
    private val pendingClubLink = MutableStateFlow<ClubLink?>(null)

    /** A screen a notification asked to open ([EXTRA_OPEN_ROUTE]). */
    private val pendingRoute = MutableStateFlow<String?>(null)
    private val pendingSecretShare = MutableStateFlow<String?>(null)
    private val serviceConnection =
        object : ServiceConnection {
            override fun onServiceConnected(
                name: ComponentName?,
                service: IBinder?,
            ) {
                if (service is MusicBinder) {
                    playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                    service.service.resumeParty()
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                playerConnection?.dispose()
                playerConnection = null
            }
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeClubLink(intent)
        takeVoiceSearch(intent)
    }

    /** "Play <episode> on Odyssium", when the phone's assistant asks the app rather than its
     * media session: plays what was named, the same way Android Auto's voice requests do. */
    private fun takeVoiceSearch(intent: Intent?) {
        if (intent?.action != MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) return
        val query = intent.getStringExtra(SearchManager.QUERY).orEmpty()
        lifecycleScope.launch {
            val playable = withContext(Dispatchers.IO) {
                runCatching { OdysseyAutoLibrary(this@MainActivity, downloadUtil).resolveVoiceQuery(query) }.getOrNull()
            } ?: return@launch
            val connection = snapshotFlow { playerConnection }.filterNotNull().first()
            connection.playQueue(OdysseyQueue(this@MainActivity, playable.episodes, playable.index))
        }
    }

    /** Queues [intent]'s club link, if it has one: a tapped link's URL, or a shared one's text. */
    private fun takeClubLink(intent: Intent?) {
        intent?.getStringExtra(EXTRA_OPEN_ROUTE)?.let { route ->
            pendingRoute.value = route
            return
        }
        val text = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return
        // Secret episodes shared from another Odyssium (a share code in the message).
        if (containsSecretShareCode(text)) {
            pendingSecretShare.value = text
            return
        }
        // A shared link can arrive with a title or message around it.
        val link = parseClubLink(text) ?: text.split(Regex("""\s+""")).firstNotNullOfOrNull(::parseClubLink)
        if (link != null) pendingClubLink.value = link
    }

    override fun onStart() {
        super.onStart()
        startService(Intent(this, MusicService::class.java))
        bindService(Intent(this, MusicService::class.java), serviceConnection, Context.BIND_AUTO_CREATE)
    }

    override fun onStop() {
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (dataStore.get(StopMusicOnTaskClearKey, false) && playerConnection?.isPlaying?.value == true && isFinishing) {
            stopService(Intent(this, MusicService::class.java))
            unbindService(serviceConnection)
            playerConnection = null
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Only a fresh launch: after a rotation, savedInstanceState is set and the link that
        // opened the app has already been handled. Reopening the app from Recents can also bring
        // back the intent that first opened it, which would play the link again.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) {
            takeClubLink(intent)
            takeVoiceSearch(intent)
        }
        // Android 13+ starts apps with notifications off. Without them there's no playback
        // notification, so no lock screen controls and the system freezes the app soon after
        // it leaves the screen, stopping the episode.
        if (savedInstanceState == null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 0)
        }
        // The new content check (see NewContentNotifier); left alone if already scheduled.
        lifecycleScope.launch { NewContentNotifier.schedule(this@MainActivity) }
        // The posted-comment check (see CommentReviewNotifier), if anything is waiting.
        lifecycleScope.launch(Dispatchers.IO) { CommentReviewNotifier.ensureScheduled(this@MainActivity) }

        lifecycleScope.launch {
            dataStore.data
                .map { it[DisableScreenshotKey] ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    if (it) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
        }

        setContent {
            val materialYou by rememberMaterialYou()
            val artworkTheme by rememberArtworkTheme()
            val themeSeedColor by rememberThemeSeedColor()
            val themePaletteStyle by rememberThemePaletteStyle()
            val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
            val pureBlack by rememberPreference(PureBlackKey, defaultValue = false)
            val isSystemInDarkTheme = isSystemInDarkTheme()
            val useDarkTheme =
                remember(darkTheme, isSystemInDarkTheme) {
                    if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
                }
            LaunchedEffect(useDarkTheme) {
                setSystemBarAppearance(useDarkTheme)
            }
            // The playing episode's cover color, with Material You and artwork colors on; null
            // otherwise, or with nothing playing, which leaves the wallpaper's colors.
            var artworkColor by remember { mutableStateOf<Color?>(null) }

            LaunchedEffect(playerConnection, materialYou, artworkTheme) {
                val playerConnection = playerConnection
                if (!materialYou || !artworkTheme || playerConnection == null) {
                    artworkColor = null
                    return@LaunchedEffect
                }
                playerConnection.service.currentMediaMetadata.collectLatest { song ->
                    artworkColor =
                        if (song != null) {
                            withContext(Dispatchers.IO) {
                                val result =
                                    imageLoader.execute(
                                        ImageRequest
                                            .Builder(this@MainActivity)
                                            .data(song.thumbnailUrl)
                                            .allowHardware(false) // pixel access is not supported on Config#HARDWARE bitmaps
                                            .build(),
                                    )
                                (result.drawable as? BitmapDrawable)?.bitmap?.extractThemeColor()
                            }
                        } else {
                            null
                        }
                }
            }

            InnerTuneTheme(
                darkTheme = useDarkTheme,
                pureBlack = pureBlack,
                themeColor = if (materialYou) artworkColor ?: DefaultThemeColor else Color(themeSeedColor),
                themeColorFromArtwork = materialYou && artworkColor != null,
                useWallpaperColors = materialYou && artworkColor == null,
                paletteStyle = themePaletteStyle,
            ) {
                BoxWithConstraints(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface),
                ) {
                    val focusManager = LocalFocusManager.current
                    val density = LocalDensity.current
                    val windowsInsets = WindowInsets.systemBars
                    val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }
                    val topInset = with(density) { windowsInsets.getTop(density).toDp() }

                    // Pure black only blacks out `surface`/`background` (see ColorScheme.pureBlack),
                    // not surfaceContainer, so the top/bottom bars need their own override here.
                    val useBlackBars = useDarkTheme && pureBlack
                    val navigationBarColor = if (useBlackBars) Color.Black else NavigationBarDefaults.containerColor
                    val navigationBarTonalElevation = if (useBlackBars) 0.dp else NavigationBarDefaults.Elevation

                    val navController = rememberNavController()
                    val navBackStackEntry by navController.currentBackStackEntryAsState()

                    val navigationItems = remember { Screens.MainScreens }
                    val compactNavigationBar by rememberPreference(CompactNavigationBarKey, defaultValue = false)
                    val floatingNavigationBar by rememberPreference(FloatingNavBarKey, defaultValue = false)
                    val floatingTopBar by rememberPreference(FloatingTopBarKey, defaultValue = false)

                    val topLevelScreens =
                        listOf(
                            Screens.Home.route,
                            Screens.Playlists.route,
                        )

                    val (query, onQueryChange) =
                        rememberSaveable(stateSaver = TextFieldValue.Saver) {
                            mutableStateOf(TextFieldValue())
                        }
                    var active by rememberSaveable {
                        mutableStateOf(false)
                    }
                    val onActiveChange: (Boolean) -> Unit = { newActive ->
                        active = newActive
                        if (!newActive) {
                            focusManager.clearFocus()
                            if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                                onQueryChange(TextFieldValue())
                            }
                        }
                    }
                    // Going to another page from inside search (an episode's Details, say) closes
                    // search, so the page isn't left hidden behind it.
                    var searchEntryId by remember { mutableStateOf(navBackStackEntry?.id) }
                    LaunchedEffect(navBackStackEntry?.id) {
                        val entryId = navBackStackEntry?.id
                        if (entryId != searchEntryId) {
                            searchEntryId = entryId
                            if (active) onActiveChange(false)
                        }
                    }
                    val searchBarFocusRequester = remember { FocusRequester() }

                    val shouldShowNavigationBar =
                        remember(navBackStackEntry, active) {
                            navBackStackEntry?.destination?.route == null ||
                                (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route } && !active)
                        }

                    // The status bar strip (and the top bars that match it) take the bottom bar's
                    // tint on its tabs, so those screens' top and bottom match; everywhere else,
                    // the screens' own background, so the top reads as one surface with the page.
                    // The floating bar has no tint of its own to match, so it's the surface there too.
                    val onBottomBarTab = maxWidth < 600.dp && // no bottom bar beside the wide-window rail
                        !floatingNavigationBar &&
                        navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }
                    val topBarColor by animateColorAsState(
                        when {
                            useBlackBars -> Color.Black
                            onBottomBarTab -> navigationBarColor
                            else -> MaterialTheme.colorScheme.surface
                        },
                        tween(NAV_ANIM_MS),
                        label = "topBarColor",
                    )
                    val fullNavigationBarHeight = when {
                        floatingNavigationBar -> FloatingNavigationBarHeight
                        compactNavigationBar -> CompactNavigationBarHeight
                        else -> NavigationBarHeight
                    }
                    // Wide windows (tablets, unfolded foldables, most landscape phones) get a
                    // navigation rail down the left edge instead of the floating bottom pill.
                    val useNavigationRail = maxWidth >= 600.dp
                    val railWidth = if (useNavigationRail) NavigationRailWidth else 0.dp
                    val showBottomBar = shouldShowNavigationBar && !useNavigationRail
                    val navigationBarHeight by animateDpAsState(
                        targetValue = if (showBottomBar) fullNavigationBarHeight else 0.dp,
                        animationSpec = NavigationBarAnimationSpec,
                        label = "navigationBarHeight",
                    )

                    val navigationBarGap = if (showBottomBar) MiniPlayerNavigationBarSpacing else 0.dp

                    val playerBottomSheetState =
                        rememberBottomSheetState(
                            dismissedBound = 0.dp,
                            collapsedBound =
                                bottomInset +
                                    (if (showBottomBar) fullNavigationBarHeight else 0.dp) +
                                    navigationBarGap +
                                    MiniPlayerHeight,
                            expandedBound = maxHeight,
                        )

                    val playerAwareWindowInsets =
                        remember(bottomInset, showBottomBar, fullNavigationBarHeight, navigationBarGap, playerBottomSheetState.isDismissed) {
                            var bottom = bottomInset
                            if (showBottomBar) bottom += fullNavigationBarHeight
                            if (!playerBottomSheetState.isDismissed) bottom += MiniPlayerHeight + navigationBarGap
                            windowsInsets
                                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                                .add(WindowInsets(top = AppBarHeight, bottom = bottom))
                        }

                    val searchBarScrollBehavior =
                        appBarScrollBehavior(
                            canScroll = {
                                (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                            },
                        )
                    val topAppBarScrollBehavior =
                        appBarScrollBehavior(
                            canScroll = {
                                (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                            },
                        )

                    // Set here (rather than left for SearchBar to set) so the limit is
                    // already in place the first time the user scrolls, since SearchBar
                    // itself isn't composed until search is activated at least once.
                    val topActionsHeightOffsetLimit =
                        with(density) { -(AppBarHeight.toPx() + windowsInsets.getTop(density)) }
                    SideEffect {
                        if (searchBarScrollBehavior.state.heightOffsetLimit != topActionsHeightOffsetLimit) {
                            searchBarScrollBehavior.state.heightOffsetLimit = topActionsHeightOffsetLimit
                        }
                    }

                    LaunchedEffect(navBackStackEntry) {
                        searchBarScrollBehavior.state.resetHeightOffset()
                        topAppBarScrollBehavior.state.resetHeightOffset()
                    }
                    LaunchedEffect(active) {
                        if (active) {
                            searchBarScrollBehavior.state.resetHeightOffset()
                            topAppBarScrollBehavior.state.resetHeightOffset()
                            searchBarFocusRequester.requestFocus()
                        }
                    }

                    LaunchedEffect(playerConnection) {
                        val player = playerConnection?.player ?: return@LaunchedEffect
                        if (player.currentMediaItem == null) {
                            if (!playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.dismiss()
                            }
                        } else {
                            if (playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }
                    }

                    DisposableEffect(playerConnection, playerBottomSheetState) {
                        val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                        val listener =
                            object : Player.Listener {
                                override fun onMediaItemTransition(
                                    mediaItem: MediaItem?,
                                    reason: Int,
                                ) {
                                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                        mediaItem != null &&
                                        playerBottomSheetState.isDismissed
                                    ) {
                                        playerBottomSheetState.collapseSoft()
                                    } else if (mediaItem == null && !playerBottomSheetState.isDismissed) {
                                        // Nothing's left, as after a party joined with nothing queued.
                                        playerBottomSheetState.dismiss()
                                    }
                                }
                            }
                        player.addListener(listener)
                        onDispose {
                            player.removeListener(listener)
                        }
                    }

                    val coroutineScope = rememberCoroutineScope()

                    val odysseyViewModel: OdysseyViewModel = hiltViewModel()
                    val odysseyAlbums by odysseyViewModel.albums.collectAsState()
                    val odysseyNeedsRelogin by odysseyViewModel.needsRelogin.collectAsState()
                    if (odysseyNeedsRelogin) {
                        AlertDialog(
                            onDismissRequest = odysseyViewModel::onReloginHandled,
                            title = { Text("Login required") },
                            text = { Text("Your Club session has expired. Log in again to keep browsing episodes.") },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        odysseyViewModel.onReloginHandled()
                                        navController.navigate("odyssey_login") {
                                            popUpTo(0)
                                        }
                                    },
                                ) {
                                    Text("Login")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = odysseyViewModel::onReloginHandled) {
                                    Text("Later")
                                }
                            },
                        )
                    }
                    playerConnection?.let { connection ->
                        val leaveParty by connection.leavingParty.collectAsState()
                        leaveParty?.let { leave ->
                            val stay = { connection.leavingParty.value = null }
                            AlertDialog(
                                onDismissRequest = stay,
                                title = { Text("Leave the party?") },
                                text = { Text("This takes you out of the listening party. Everyone else can carry on.") },
                                confirmButton = {
                                    TextButton(
                                        onClick = {
                                            stay()
                                            leave()
                                        },
                                    ) {
                                        Text("Leave")
                                    }
                                },
                                dismissButton = { TextButton(onClick = stay) { Text("Stay") } },
                            )
                        }
                    }
                    val searchIndex by odysseyViewModel.searchIndex.collectAsState()
                    val searchResults = remember(searchIndex, query.text) { searchIndex.search(query.text) }
                    // With transcriptions on, the search bar's trailing button switches it to
                    // searching what's said in the episodes instead of their titles.
                    val transcriptsEnabled by rememberPreference(TranscriptsEnabledKey, defaultValue = false)
                    var searchTranscriptsChosen by rememberSaveable { mutableStateOf(false) }
                    val searchTranscripts = transcriptsEnabled && searchTranscriptsChosen

                    // The secret feature: pasting (or submitting) a CDN episode path/URL plays it
                    // right away and files it under Secret Episodes. False if [input] isn't one.
                    val playSecretEpisode: (String) -> Boolean = { input ->
                        val episode = odysseyViewModel.addSecretEpisode(input)
                        if (episode != null) {
                            playerConnection?.playQueue(OdysseyQueue(this@MainActivity, listOf(episode), 0))
                            Toast.makeText(this@MainActivity, R.string.added_to_secret_episodes, Toast.LENGTH_SHORT).show()
                            onQueryChange(TextFieldValue())
                            onActiveChange(false)
                        }
                        episode != null
                    }
                    // A pasted share code (secret episodes from someone else's Odyssium) imports
                    // them and opens Secret Episodes. False if [input] has no share code.
                    val importSecretShare: (String) -> Boolean = { input ->
                        odysseyViewModel.importSecretShare(input) { result ->
                            Toast.makeText(
                                this@MainActivity,
                                result?.summary() ?: "That share code is damaged - ask for it again",
                                Toast.LENGTH_LONG,
                            ).show()
                            if (result != null) {
                                navController.navigate(SECRET_EPISODES_ROUTE) { launchSingleTop = true }
                            }
                        }.also { imported ->
                            if (imported) {
                                onQueryChange(TextFieldValue())
                                onActiveChange(false)
                            }
                        }
                    }
                    val onSearchQueryChange: (TextFieldValue) -> Unit = { value ->
                        if (!importSecretShare(value.text) && !playSecretEpisode(value.text)) onQueryChange(value)
                    }
                    LaunchedEffect(Unit) {
                        pendingSecretShare.filterNotNull().collect { text ->
                            pendingSecretShare.value = null
                            importSecretShare(text)
                        }
                    }
                    // Opens where a club link leads. An episode is just played when [playEpisode]
                    // (a link entered in search); otherwise (a link tapped elsewhere) it opens its
                    // page, and only one without a page is just played. With "Play links right
                    // away" on, a link from outside the app, or with a time in it, plays as well
                    // as opening the page. If not, the page's Play button starts at that time.
                    // [fromOutside]: a link from outside the app starts afresh from Home, so
                    // Back from it goes Home (then out) rather than through whatever was open
                    // before. One tapped inside the app opens on top of where it was tapped.
                    suspend fun openClubLink(link: ClubLink, playEpisode: Boolean, fromOutside: Boolean = !playEpisode) {
                        val target = odysseyViewModel.resolveClubLink(link)
                        val linkStartMs = (link as? ClubLink.Content)?.startMs
                        // A time past the end would skip straight to the next episode.
                        fun startWithin(lengthMs: Long?) =
                            linkStartMs?.takeIf { lengthMs == null || lengthMs <= 0 || it < lengthMs } ?: 0L
                        val startMs = (link as? ClubLink.Content)
                            ?.let { startWithin(odysseyViewModel.cachedContent(it.contentId)?.mediaLength) } ?: 0L
                        val playLinks = dataStore.get(PlayLinksKey, true)
                        val playToo = playLinks && (fromOutside || linkStartMs != null)
                        fun open(route: String) {
                            navController.navigate(route) {
                                if (fromOutside) {
                                    popUpTo(navController.graph.findStartDestination().id)
                                    launchSingleTop = true
                                }
                            }
                        }
                        suspend fun play(episodes: List<Map<String, Any>>, index: Int) {
                            // Opened cold by a link, the player service may still be binding.
                            val connection = snapshotFlow { playerConnection }.filterNotNull().first()
                            val player = connection.player
                            // Already in the player: carry on with it, and keep its queue.
                            if (!playEpisode &&
                                player.currentMediaItem?.let { it.mediaId == episodes[index]["id"] && !it.isPromo } == true &&
                                player.playbackState != Player.STATE_ENDED
                            ) {
                                if (linkStartMs != null) player.seekTo(startMs)
                                player.prepare()
                                player.play()
                                return
                            }
                            connection.playQueue(OdysseyQueue(this@MainActivity, episodes, index, startPositionMs = startMs))
                        }
                        when (target) {
                            is ClubLinkTarget.AlbumEpisode ->
                                if (playEpisode) {
                                    play(target.episodes, target.index)
                                } else {
                                    open("odyssey_episode/${Uri.encode(target.albumName)}/${target.index}?startMs=$startMs")
                                    if (playToo) play(target.episodes, target.index)
                                }
                            // Played from search; otherwise its details page (a podcast's...).
                            is ClubLinkTarget.Episode -> {
                                val contentId = target.episodes[target.index]["id"] as? String
                                if (playEpisode || contentId.isNullOrBlank()) {
                                    play(target.episodes, target.index)
                                } else {
                                    open(odysseyContentRoute(contentId, startMs))
                                    if (playToo) play(target.episodes, target.index)
                                }
                            }
                            is ClubLinkTarget.Content -> open(odysseyContentRoute(target.contentId))
                            is ClubLinkTarget.Video -> startActivity(
                                VideoPlayerActivity.intent(
                                    context = this@MainActivity,
                                    shelfTitle = target.shelfTitle,
                                    videos = target.videos,
                                    startIndex = target.index,
                                    startPositionMs = startWithin(target.videos[target.index].mediaLength),
                                    playWhenReady = playLinks || !fromOutside,
                                ),
                            )
                            is ClubLinkTarget.Comic ->
                                open("odyssey_comic/${Uri.encode(target.seriesId)}/${Uri.encode(target.contentId)}")
                            is ClubLinkTarget.Album -> open("odyssey_album/${Uri.encode(target.name)}")
                            is ClubLinkTarget.ComicSeries -> open("odyssey_comic_series/${Uri.encode(target.seriesId)}")
                            is ClubLinkTarget.Playlist -> open("odyssey_playlist/${Uri.encode(target.playlistId)}")
                            is ClubLinkTarget.Grouping -> open("odyssey_grouping/${Uri.encode(target.groupingId)}")
                            ClubLinkTarget.NotFound ->
                                Toast.makeText(this@MainActivity, "Couldn't open that link in the app", Toast.LENGTH_SHORT).show()
                        }
                    }

                    LaunchedEffect(Unit) {
                        pendingRoute.filterNotNull().collect { route ->
                            pendingRoute.value = null
                            runCatching { navController.navigate(route) { launchSingleTop = true } }
                                .onFailure { Timber.w(it, "Couldn't open $route") }
                        }
                    }
                    LaunchedEffect(Unit) {
                        pendingClubLink.filterNotNull().collect { link ->
                            pendingClubLink.value = null
                            openClubLink(link, playEpisode = false)
                        }
                    }
                    // A club link tapped inside the app (the alternate Home page's banners and
                    // new content) opens the same way.
                    LaunchedEffect(Unit) {
                        odysseyViewModel.clubLinkRequests.collect { link ->
                            openClubLink(link, playEpisode = false, fromOutside = false)
                        }
                    }

                    // Enter plays the top result: the first episode, or failing that the whole
                    // first grouping. A club link plays the episode it points to.
                    val onSearchSubmit: (String) -> Unit = { text ->
                        val clubLink = parseClubLink(text)
                        if (clubLink != null) {
                            onQueryChange(TextFieldValue())
                            onActiveChange(false)
                            coroutineScope.launch {
                                openClubLink(clubLink, playEpisode = true)
                            }
                        } else if (searchTranscripts) {
                            if (!playSecretEpisode(text)) focusManager.clearFocus()
                        } else if (!playSecretEpisode(text)) {
                            val firstEpisode = searchResults.episodes.firstOrNull()
                            val queue = if (firstEpisode != null) {
                                OdysseyQueue(this@MainActivity, firstEpisode.queue, firstEpisode.queueIndex)
                            } else {
                                searchResults.groupings.firstOrNull()
                                    ?.let(odysseyViewModel::episodesOf)
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.let { OdysseyQueue(this@MainActivity, it, 0) }
                            }
                            if (queue != null) {
                                playerConnection?.playQueue(queue)
                                onActiveChange(false)
                            }
                        }
                    }

                    CompositionLocalProvider(
                        LocalDatabase provides database,
                        LocalContentColor provides contentColorFor(MaterialTheme.colorScheme.surface),
                        LocalPlayerConnection provides playerConnection,
                        LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                        LocalDownloadUtil provides downloadUtil,
                        LocalFreeRadio provides freeRadio,
                        LocalShimmerTheme provides ShimmerTheme,
                        LocalTopBarColor provides topBarColor,
                    ) {
                        // Opens the randomizer's page on its current pick. Already on it, the
                        // pager there slides to the new pick by itself.
                        val openRandomizerPick: (Pair<String, Int>) -> Unit = { (albumName, episodeIndex) ->
                            if (!isRandomizerEntry(navController.currentBackStackEntry)) {
                                navController.navigate("odyssey_episode/${Uri.encode(albumName)}/$episodeIndex?randomizer=true") {
                                    popUpTo(ODYSSEY_EPISODE_ROUTE) { inclusive = true }
                                }
                            }
                        }

                        Box(Modifier.padding(start = railWidth)) {
                            NavHost(
                                navController = navController,
                                startDestination = Screens.Home.route,
                                // Top-level tabs cross-fade, the randomizer slides from one episode to the
                                // next, and anything else zooms and fades.
                                enterTransition = {
                                    if (isTabSwitch(topLevelScreens)) {
                                        fadeIn(tween(NAV_ANIM_MS))
                                    } else if (isRandomizerStep()) {
                                        slideInHorizontally(tween(NAV_ANIM_MS, easing = FastOutSlowInEasing)) { it }
                                    } else {
                                        navEnter()
                                    }
                                },
                                exitTransition = {
                                    if (isTabSwitch(topLevelScreens)) {
                                        fadeOut(tween(NAV_ANIM_MS))
                                    } else if (isRandomizerStep()) {
                                        slideOutHorizontally(tween(NAV_ANIM_MS, easing = FastOutSlowInEasing)) { -it / 4 }
                                    } else {
                                        navExit()
                                    }
                                },
                                popEnterTransition = {
                                    if (isTabSwitch(topLevelScreens)) fadeIn(tween(NAV_ANIM_MS)) else navPopEnter()
                                },
                                popExitTransition = {
                                    if (isTabSwitch(topLevelScreens)) fadeOut(tween(NAV_ANIM_MS)) else navPopExit()
                                },
                                // The back gesture would otherwise use Navigation's default preview (the
                                // screen shrinking), then jump to the pop transition on release.
                                predictivePopEnterTransition = {
                                    if (isTabSwitch(topLevelScreens)) fadeIn(tween(NAV_ANIM_MS)) else navPopEnter()
                                },
                                predictivePopExitTransition = {
                                    if (isTabSwitch(topLevelScreens)) fadeOut(tween(NAV_ANIM_MS)) else navPopExit()
                                },
                                modifier =
                                    Modifier
                                        .nestedScroll(
                                            if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                                                searchBarScrollBehavior.nestedScrollConnection
                                            } else {
                                                topAppBarScrollBehavior.nestedScrollConnection
                                            },
                                        ),
                            ) {
                                navigationBuilder(navController, topAppBarScrollBehavior, odysseyViewModel)
                            }
                        }

                        // The random-episode button lives here, above NavHost, as a sibling
                        // of the animated route content rather than inside each screen's own
                        // composable - otherwise it got swept up in NavHost's horizontal slide
                        // transition along with the episode content every time a new random
                        // episode replaced the current one.
                        val excludeBonusEpisodes by rememberPreference(ExcludeBonusEpisodesKey, defaultValue = true)
                        val excludeSubsequentParts by rememberPreference(ExcludeSubsequentPartsKey, defaultValue = true)
                        val randomizerListMode by rememberEnumPreference(RandomizerListModeKey, defaultValue = RandomizerListMode.OFF)
                        val randomizerPlaylistId by rememberPreference(RandomizerPlaylistIdKey, defaultValue = "")
                        val randomizerPlayOnPress by rememberPreference(RandomizerPlayOnPressKey, defaultValue = false)
                        val randomizerNonRepeating by rememberPreference(RandomizerNonRepeatingKey, defaultValue = true)
                        var randomizerDiceFace by remember { mutableStateOf((1..6).random()) }
                        // Logged out there's only something for it to pick from in Radio Mode.
                        val loggedOutEpisodeIds by odysseyViewModel.loggedOutEpisodeIds.collectAsState()
                        val canRandomize = loggedOutEpisodeIds?.isEmpty() != true

                        val fabBottom = with(LocalDensity.current) {
                            playerAwareWindowInsets.getBottom(this).toDp()
                        }
                        val animatedFabBottom by animateDpAsState(
                            fabBottom,
                            tween(NAV_ANIM_MS, easing = FastOutSlowInEasing),
                            label = "randomizerFabBottom",
                        )
                        // Holding the dice button opens Audiotrivia: after a moment it starts
                        // ticking, the ticks speeding up and getting stronger (and the dice
                        // wobbling harder) until a final thud launches the game. Letting go
                        // before then cancels it, without rolling the dice either.
                        val randomizerInteraction = remember { MutableInteractionSource() }
                        var randomizerHold by remember { mutableFloatStateOf(0f) }
                        var randomizerWobble by remember { mutableFloatStateOf(0f) }
                        var suppressRandomizerClick by remember { mutableStateOf(false) }
                        LaunchedEffect(randomizerInteraction) {
                            val vibrator = vibratorOrNull()
                            randomizerInteraction.interactions.collectLatest { interaction ->
                                randomizerHold = 0f
                                randomizerWobble = 0f
                                if (interaction !is PressInteraction.Press) return@collectLatest
                                suppressRandomizerClick = false
                                delay(RANDOMIZER_HOLD_DELAY_MS)
                                suppressRandomizerClick = true
                                val start = withFrameMillis { it }
                                var nextTick = start
                                var lastFrame = start
                                var wobblePhase = 0f
                                while (true) {
                                    val now = withFrameMillis { it }
                                    val hold = ((now - start) / RANDOMIZER_HOLD_RAMP_MS.toFloat()).coerceAtMost(1f)
                                    randomizerHold = hold
                                    // Wobbles faster as well as wider the longer it's held.
                                    wobblePhase += (now - lastFrame) * (0.02f + 0.06f * hold)
                                    lastFrame = now
                                    randomizerWobble = sin(wobblePhase) * hold
                                    if (now >= nextTick) {
                                        vibrator?.tick(hold)
                                        nextTick = now + (140 - 110 * hold).toLong()
                                    }
                                    if (hold >= 1f) break
                                }
                                vibrator?.thud()
                                randomizerHold = 0f
                                randomizerWobble = 0f
                                navController.navigate(audiotriviaRoute(quick = true))
                            }
                        }
                        val randomizerScale by animateFloatAsState(
                            1f + 0.22f * randomizerHold,
                            spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                            label = "randomizerHoldScale",
                        )
                        AnimatedVisibility(
                            visible = canRandomize && (
                                navBackStackEntry?.destination?.route == Screens.Home.route ||
                                    navBackStackEntry?.destination?.route == ODYSSEY_ALBUMS_ROUTE ||
                                    navBackStackEntry?.destination?.route == ODYSSEY_EPISODE_ROUTE
                                ),
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.BottomEnd),
                        ) {
                            FloatingActionButton(
                                interactionSource = randomizerInteraction,
                                containerColor = lerp(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.tertiaryContainer,
                                    randomizerHold,
                                ),
                                onClick = {
                                    if (suppressRandomizerClick) {
                                        suppressRandomizerClick = false
                                        return@FloatingActionButton
                                    }
                                    val (albumName, episodeIndex) =
                                        odysseyViewModel.pickRandomEpisode(
                                            excludeBonusEpisodes,
                                            excludeSubsequentParts,
                                            randomizerListMode,
                                            randomizerPlaylistId,
                                            randomizerNonRepeating,
                                        ) ?: return@FloatingActionButton
                                    randomizerDiceFace = (1..6).random()
                                    odysseyViewModel.recordRandomPick(albumName, episodeIndex)
                                    if (randomizerPlayOnPress) {
                                        val album = odysseyAlbums.find { it.name == albumName }
                                        if (album != null && album.episodes.getOrNull(episodeIndex) != null) {
                                            playerConnection?.playQueue(
                                                OdysseyQueue(
                                                    context = this@MainActivity,
                                                    episodes = album.episodes,
                                                    startIndex = episodeIndex,
                                                ),
                                            )
                                        }
                                    } else {
                                        openRandomizerPick(albumName to episodeIndex)
                                    }
                                },
                                // Slides up and down as the bottom bar and mini player come and go
                                // (Home has the bar, Albums and episode pages don't) instead of
                                // jumping straight to its new height.
                                modifier = Modifier
                                    .padding(bottom = animatedFabBottom)
                                    .padding(16.dp)
                                    .graphicsLayer {
                                        scaleX = randomizerScale
                                        scaleY = randomizerScale
                                        rotationZ = randomizerWobble * 16f
                                    },
                            ) {
                                Icon(
                                    painter = painterResource(diceFaceDrawable(randomizerDiceFace)),
                                    contentDescription = null,
                                )
                            }
                        }

                        // Scrim behind the status bar so its icons stay legible over whatever
                        // scrolls up underneath, instead of the transparent edge-to-edge status
                        // bar showing busy content straight through. Skipped on the episode
                        // details page so its cover art reads as a clean, unbroken poster, and on
                        // About so its night-sky backdrop runs right up under the status bar.
                        AnimatedVisibility(
                            visible = navBackStackEntry?.destination?.route.let {
                                it != ODYSSEY_EPISODE_ROUTE && it != "settings/about"
                            },
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.align(Alignment.TopCenter),
                        ) {
                            // The floating top bar has no bar to match, so on the tabs the scrim
                            // fades out instead of ending in a hard edge.
                            if (floatingTopBar && navBackStackEntry?.destination?.route in topLevelScreens) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(topInset + 16.dp)
                                        .background(Brush.verticalGradient(listOf(topBarColor, topBarColor.copy(alpha = 0f)))),
                                )
                            } else {
                                Surface(
                                    color = topBarColor,
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(topInset),
                                ) {}
                            }
                        }

                        AnimatedVisibility(
                            visible = active,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.padding(start = railWidth),
                        ) {
                            SearchBar(
                                query = query,
                                onQueryChange = onSearchQueryChange,
                                onSearch = onSearchSubmit,
                                active = active,
                                onActiveChange = onActiveChange,
                                scrollBehavior = searchBarScrollBehavior,
                                placeholder = {
                                    Text(
                                        text = if (searchTranscripts) {
                                            stringResource(R.string.search_transcripts)
                                        } else {
                                            stringResource(R.string.search)
                                        },
                                    )
                                },
                                trailingIcon = if (transcriptsEnabled) {
                                    {
                                        IconButton(
                                            onClick = { searchTranscriptsChosen = !searchTranscriptsChosen },
                                            onLongClick = {},
                                        ) {
                                            Icon(
                                                painterResource(R.drawable.lyrics),
                                                contentDescription = stringResource(R.string.search_transcripts),
                                                tint = if (searchTranscripts) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    LocalContentColor.current
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                leadingIcon = {
                                    IconButton(
                                        onClick = { onActiveChange(false) },
                                        onLongClick = {},
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.arrow_back),
                                            contentDescription = null,
                                        )
                                    }
                                },
                                focusRequester = searchBarFocusRequester,
                                // Pure black only blacks out surface/background, not the search
                                // bar's raised container, so it needs the same override as the bars.
                                colors = if (useBlackBars) {
                                    SearchBarDefaults.colors(containerColor = Color.Black)
                                } else {
                                    SearchBarDefaults.colors()
                                },
                                tonalElevation = if (useBlackBars) 0.dp else SearchBarDefaults.TonalElevation,
                                modifier = Modifier.align(Alignment.TopCenter),
                            ) {
                                if (searchTranscripts) {
                                    TranscriptSearchResultsList(
                                        query = query.text,
                                        searchIndex = searchIndex,
                                        onDismiss = { onActiveChange(false) },
                                    )
                                } else {
                                    OdysseySearchResultsList(
                                        results = searchResults,
                                        navController = navController,
                                        viewModel = odysseyViewModel,
                                        onDismiss = { onActiveChange(false) },
                                    )
                                }
                            }
                        }

                        val isHomeSelected =
                            navBackStackEntry?.destination?.hierarchy?.any { it.route == Screens.Home.route } == true
                        val isPlaylistsSelected =
                            navBackStackEntry?.destination?.hierarchy?.any { it.route == Screens.Playlists.route } == true
                        val navigateHome = {
                            if (!isHomeSelected) {
                                navController.navigate(Screens.Home.route) {
                                    popUpTo(navController.graph.startDestinationId) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                        val navigatePlaylists = {
                            if (!isPlaylistsSelected) {
                                navController.navigate(Screens.Playlists.route) {
                                    popUpTo(navController.graph.startDestinationId) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                        val activateSearch = { onActiveChange(true) }

                        if (useNavigationRail) {
                            WideNavigationRail(
                                modifier = Modifier.width(NavigationRailWidth),
                                colors =
                                    WideNavigationRailDefaults.colors(
                                        containerColor = if (useBlackBars) Color.Black else MaterialTheme.colorScheme.surface,
                                    ),
                            ) {
                                WideNavigationRailItem(
                                    railExpanded = false,
                                    selected = isHomeSelected,
                                    onClick = navigateHome,
                                    icon = { Icon(painterResource(R.drawable.home), null) },
                                    label = { Text(stringResource(R.string.home)) },
                                )
                                WideNavigationRailItem(
                                    railExpanded = false,
                                    selected = active,
                                    onClick = activateSearch,
                                    icon = { Icon(painterResource(R.drawable.search), null) },
                                    label = { Text(stringResource(R.string.search)) },
                                )
                                WideNavigationRailItem(
                                    railExpanded = false,
                                    selected = isPlaylistsSelected,
                                    onClick = navigatePlaylists,
                                    icon = { Icon(painterResource(R.drawable.queue_music), null) },
                                    label = { Text(stringResource(R.string.filter_library)) },
                                )
                            }
                        }

                        // Hidden in Audiotrivia, which plays through its own player and needs
                        // the space above the keyboard.
                        if (navBackStackEntry?.destination?.route != AUDIOTRIVIA_ROUTE) {
                            BottomSheetPlayer(
                                state = playerBottomSheetState,
                                navController = navController,
                                odysseyViewModel = odysseyViewModel,
                            )
                        }

                        val navigationBarModifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .offset {
                                    if (navigationBarHeight == 0.dp) {
                                        IntOffset(
                                            x = 0,
                                            y = (bottomInset + fullNavigationBarHeight).roundToPx(),
                                        )
                                    } else {
                                        val slideOffset =
                                            (bottomInset + fullNavigationBarHeight) *
                                                playerBottomSheetState.progress.coerceIn(
                                                    0f,
                                                    1f,
                                                )
                                        val hideOffset =
                                            (bottomInset + fullNavigationBarHeight) *
                                                (1 - navigationBarHeight / fullNavigationBarHeight)
                                        IntOffset(
                                            x = 0,
                                            y = (slideOffset + hideOffset).roundToPx(),
                                        )
                                    }
                                }
                        // The floating bar is just its pill and search circle, the content showing
                        // (and tappable) around them, so it gets no Surface strip behind it.
                        if (floatingNavigationBar) {
                            Box(navigationBarModifier) {
                                FloatingNavigationBar(
                                    items = listOf(
                                        FloatingNavItem(stringResource(R.string.home), R.drawable.home, isHomeSelected, navigateHome),
                                        FloatingNavItem(
                                            stringResource(R.string.filter_library),
                                            R.drawable.queue_music,
                                            isPlaylistsSelected,
                                            navigatePlaylists,
                                        ),
                                    ),
                                    separate = FloatingNavItem(stringResource(R.string.search), R.drawable.search, active, activateSearch),
                                    modifier = Modifier
                                        .windowInsetsPadding(windowsInsets.only(WindowInsetsSides.Bottom))
                                        .height(fullNavigationBarHeight),
                                )
                            }
                        } else Surface(
                            color = navigationBarColor,
                            tonalElevation = navigationBarTonalElevation,
                            modifier = navigationBarModifier,
                        ) {
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .windowInsetsPadding(windowsInsets.only(WindowInsetsSides.Bottom))
                                        .height(fullNavigationBarHeight),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (compactNavigationBar) {
                                    CompactNavigationBarButton(
                                        selected = isHomeSelected,
                                        iconRes = R.drawable.home,
                                        onClick = navigateHome,
                                    )
                                    CompactNavigationBarButton(
                                        selected = active,
                                        iconRes = R.drawable.search,
                                        onClick = activateSearch,
                                    )
                                    CompactNavigationBarButton(
                                        selected = isPlaylistsSelected,
                                        iconRes = R.drawable.queue_music,
                                        onClick = navigatePlaylists,
                                    )
                                } else {
                                    NavigationBarItem(
                                        selected = isHomeSelected,
                                        icon = { Icon(painter = painterResource(R.drawable.home), contentDescription = null) },
                                        label = {
                                            Text(text = stringResource(R.string.home), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        },
                                        onClick = navigateHome,
                                    )
                                    NavigationBarItem(
                                        selected = active,
                                        icon = { Icon(painter = painterResource(R.drawable.search), contentDescription = null) },
                                        label = {
                                            Text(text = stringResource(R.string.search), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        },
                                        onClick = activateSearch,
                                    )
                                    NavigationBarItem(
                                        selected = isPlaylistsSelected,
                                        icon = { Icon(painter = painterResource(R.drawable.queue_music), contentDescription = null) },
                                        label = {
                                            Text(
                                                text = stringResource(R.string.filter_library),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        onClick = navigatePlaylists,
                                    )
                                }
                            }
                        }

                        BottomSheetMenu(
                            state = LocalMenuState.current,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )

                        // Covers everything the first time the app opens logged out, except the
                        // login flow it leads to. Only ever once: logging in or skipping marks it
                        // seen, and logged out after that (skipped, logged out, or a session that
                        // expired) the app works without an account. Null until the stored login
                        // and the flag are read, so launches that don't need it don't flash it.
                        val isLoggedIntoClub by remember { ClubClient(this@MainActivity).isLoggedInFlow() }
                            .collectAsState(initial = null)
                        val welcomeSeen by remember { dataStore.data.map { it[WelcomeSeenKey] ?: false } }
                            .collectAsState(initial = null)
                        LaunchedEffect(isLoggedIntoClub) {
                            if (isLoggedIntoClub == true) dataStore.edit { it[WelcomeSeenKey] = true }
                        }
                        val inLoginFlow = navBackStackEntry?.destination?.route in
                            setOf("odyssey_login", "odyssey_profile_select")
                        if (isLoggedIntoClub == false && welcomeSeen == false && !inLoginFlow) {
                            // Either way in leads on to the page about club links, if those
                            // aren't already set to open here.
                            fun leaveWelcome(seen: Boolean) = coroutineScope.launch {
                                dataStore.edit {
                                    it[LinksIntroPendingKey] = canSetClubLinks && !clubLinksEnabled(this@MainActivity)
                                    if (seen) it[WelcomeSeenKey] = true
                                }
                            }
                            OdysseyWelcomeScreen(
                                onLogin = {
                                    leaveWelcome(seen = false)
                                    navController.navigate("odyssey_login")
                                },
                                onSkip = { leaveWelcome(seen = true) },
                            )
                        }

                        val linksIntroPending by remember { dataStore.data.map { it[LinksIntroPendingKey] ?: false } }
                            .collectAsState(initial = false)
                        val showLinksIntro = linksIntroPending && welcomeSeen == true && !inLoginFlow
                        if (showLinksIntro) {
                            OdysseyLinksIntroScreen(
                                onDone = { coroutineScope.launch { dataStore.edit { it.remove(LinksIntroPendingKey) } } },
                            )
                        }

                        // A new release on GitHub, found by the launch check: at most once a day,
                        // with automatic checks on, and not a version the user chose to skip.
                        var availableUpdate by remember { mutableStateOf<AppRelease?>(null) }
                        LaunchedEffect(Unit) {
                            if (!BuildConfig.UPDATE_CHECK) return@LaunchedEffect
                            val prefs = dataStore.data.first()
                            if (!(prefs[AutoUpdateCheckKey] ?: true)) return@LaunchedEffect
                            val now = System.currentTimeMillis()
                            if (now - (prefs[LastUpdateCheckKey] ?: 0L) < UpdateChecker.CHECK_INTERVAL_MS) return@LaunchedEffect
                            val release = runCatching { UpdateChecker.latestRelease() }.getOrNull() ?: return@LaunchedEffect
                            dataStore.edit { it[LastUpdateCheckKey] = now }
                            if (UpdateChecker.isNewer(release) && prefs[SkippedUpdateVersionKey] != release.version) {
                                availableUpdate = release
                            }
                        }
                        val showWelcome = isLoggedIntoClub == false && welcomeSeen == false && !inLoginFlow
                        availableUpdate?.takeIf { !showWelcome && !showLinksIntro }?.let { release ->
                            UpdateDialog(
                                release = release,
                                onDismiss = { availableUpdate = null },
                                onSkip = {
                                    availableUpdate = null
                                    coroutineScope.launch { dataStore.edit { it[SkippedUpdateVersionKey] = release.version } }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            window.statusBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            window.navigationBarColor = (if (isDark) Color.Transparent else Color.Black.copy(alpha = 0.2f)).toArgb()
        }
    }
}

/** Icon-only bottom nav button for [CompactNavigationBarKey]. Unlike [NavigationBarItem] its
 * whole footprint is a centered 64x36dp capsule, so it stays vertically centered no matter how
 * short the bar is — [NavigationBarItem] instead assumes room for a label under the icon and
 * top-aligns within whatever height it's given, which looks off once that height is compact. */
@Composable
private fun CompactNavigationBarButton(
    selected: Boolean,
    iconRes: Int,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(width = 64.dp, height = 36.dp)
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .clickable(onClick = onClick),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The random-episode button's face, re-rolled on every press to sell the "randomizer" bit
 * instead of always showing the same static die face. */
/** How long the dice button has to be held before it starts ramping toward Audiotrivia, so an
 * ordinary tap never buzzes. */
private const val RANDOMIZER_HOLD_DELAY_MS = 250L

/** How long the ramp then takes to launch the game. */
private const val RANDOMIZER_HOLD_RAMP_MS = 1400L

private fun diceFaceDrawable(face: Int): Int =
    when (face) {
        1 -> R.drawable.dice_1
        2 -> R.drawable.dice_2
        3 -> R.drawable.dice_3
        4 -> R.drawable.dice_4
        5 -> R.drawable.dice_5
        else -> R.drawable.dice_6
    }

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }
val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }
val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalFreeRadio = staticCompositionLocalOf<FreeRadio> { error("No FreeRadio provided") }

/** The status-bar strip's color (black in pure-black mode; on the bottom bar's tabs the bottom
 * bar's own tint, so the top and bottom of those screens match; elsewhere the screens' surface
 * color), so screen top bars that slide up behind it can match it exactly. */
val LocalTopBarColor = compositionLocalOf { Color.Unspecified }

/** Whether this transition is between two of the bottom bar's tabs, which cross-fade. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch(topLevelScreens: Collection<String>) =
    initialState.destination.route in topLevelScreens && targetState.destination.route in topLevelScreens

/** Whether this transition is the randomizer moving from one episode page to another. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.isRandomizerStep() =
    initialState.destination.route == ODYSSEY_EPISODE_ROUTE && targetState.destination.route == ODYSSEY_EPISODE_ROUTE

