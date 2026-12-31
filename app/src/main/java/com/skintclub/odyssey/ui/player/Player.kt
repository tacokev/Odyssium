package com.skintclub.odyssey.ui.player

import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.BoxWithConstraints
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.Player.STATE_READY
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.SECRET_EPISODES_ROUTE
import com.skintclub.odyssey.club.SECRET_EPISODES_TITLE
import com.skintclub.odyssey.club.isSecretEpisodeId
import com.skintclub.odyssey.constants.DarkModeKey
import com.skintclub.odyssey.constants.ImmersivePlayerKey
import com.skintclub.odyssey.constants.MiniPlayerStyle
import com.skintclub.odyssey.constants.MiniPlayerStyleKey
import com.skintclub.odyssey.constants.SeekIncrement
import com.skintclub.odyssey.constants.SeekIncrementKey
import com.skintclub.odyssey.constants.PlayerBackgroundStyle
import com.skintclub.odyssey.constants.PlayerBackgroundStyleKey
import com.skintclub.odyssey.constants.PlayerHorizontalPadding
import com.skintclub.odyssey.constants.PlayerStyle
import com.skintclub.odyssey.constants.PlayerStyleKey
import com.skintclub.odyssey.constants.PlayerThumbnailStyle
import com.skintclub.odyssey.constants.PlayerThumbnailStyleKey
import com.skintclub.odyssey.constants.PureBlackKey
import com.skintclub.odyssey.constants.RoundedRectPlayButtonKey
import com.skintclub.odyssey.constants.ShowTranscriptKey
import com.skintclub.odyssey.constants.SliderStyle
import com.skintclub.odyssey.constants.SliderStyleKey
import com.skintclub.odyssey.constants.SliderTrackThicknessKey
import com.skintclub.odyssey.constants.TranscriptsEnabledKey
import com.skintclub.odyssey.extensions.togglePlayPause
import com.skintclub.odyssey.extensions.toggleRepeatMode
import com.skintclub.odyssey.models.MediaMetadata
import com.skintclub.odyssey.playback.queues.ODYSSEY_GROUPING_ARTIST_ID_PREFIX
import com.skintclub.odyssey.transcripts.Transcripts
import com.skintclub.odyssey.ui.component.BottomSheet
import com.skintclub.odyssey.ui.component.BottomSheetState
import com.skintclub.odyssey.ui.component.COLLAPSED_ANCHOR
import com.skintclub.odyssey.ui.component.LocalMenuState
import com.skintclub.odyssey.ui.component.rememberBottomSheetState
import com.skintclub.odyssey.ui.menu.PlayerMenu
import com.skintclub.odyssey.ui.screens.Screens
import com.skintclub.odyssey.ui.screens.settings.DarkMode
import com.skintclub.odyssey.ui.theme.extractGradientColors
import com.skintclub.odyssey.utils.makeTimeString
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.skintclub.odyssey.ui.screens.odysseyContentRoute
import com.skintclub.odyssey.club.isSecretEpisodeId

/** Height of the queue sheet's peek: Metrolist's bottom button row (40dp buttons and their spacing). */
private val PlayerBottomControlsHeight = 72.dp

/**
 * Isolated into its own composable so the continuous per-frame `state.progress` reads driving this
 * brush only recompose this tiny function instead of the whole [BottomSheetPlayer].
 */
@Composable
private fun rememberPlayerSheetBrush(
    state: BottomSheetState,
    isFloatingMiniPlayer: Boolean,
    color: Color,
): Brush {
    val floatingBackdropAlpha =
        if (isFloatingMiniPlayer) ((state.progress - 0.25f) * 4).coerceIn(0f, 1f) else 1f
    val faded = color.copy(alpha = color.alpha * floatingBackdropAlpha)
    return Brush.verticalGradient(listOf(faded, faded))
}

/**
 * The expanded player, laid out as Metrolist's: its Modern, Vintage or Classic player type, a
 * compact or full-screen cover, and its Blurred artwork / Solid / Gradient / Animated gradient /
 * Liquid backgrounds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    odysseyViewModel: OdysseyViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current

    val clipboardManager = LocalClipboardManager.current
    val density = LocalDensity.current
    val bottomInset = with(density) { WindowInsets.systemBars.getBottom(density).toDp() }

    val playerConnection = LocalPlayerConnection.current ?: return

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val useDarkTheme = if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    val pureBlack by rememberPreference(PureBlackKey, defaultValue = false)

    // Metrolist's player style settings.
    val playerType by rememberEnumPreference(PlayerStyleKey, defaultValue = PlayerStyle.MODERN)
    val playerBackground by rememberEnumPreference(PlayerBackgroundStyleKey, defaultValue = PlayerBackgroundStyle.SOLID)
    val thumbnailStyle by rememberEnumPreference(PlayerThumbnailStyleKey, PlayerThumbnailStyle.COMPACT)
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val sliderThickness by rememberPreference(SliderTrackThicknessKey, 5f)
    val immersivePlayer by rememberPreference(ImmersivePlayerKey, false)
    val roundedRectPlayButton by rememberPreference(RoundedRectPlayButtonKey, false)

    val useBlackBackground = useDarkTheme && pureBlack && playerBackground == PlayerBackgroundStyle.SOLID

    val playbackState by playerConnection.playbackState.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    // The album's cover, or the episode's own with "Episode cover" on (see rememberPlayerArtworkUrl).
    val artworkUrl = rememberPlayerArtworkUrl(odysseyViewModel, mediaMetadata)
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val canSeek by playerConnection.canSeek.collectAsState()

    // Immersive player: hide the status and navigation bars while the player is expanded, and
    // bring them back as soon as it collapses (or the setting is turned off).
    val window = LocalActivity.current?.window
    val view = LocalView.current
    val hideSystemBars = immersivePlayer && state.isExpanded
    DisposableEffect(window, hideSystemBars) {
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (hideSystemBars) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (hideSystemBars) controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // The imported transcript stands in for Metrolist's lyrics button.
    val transcriptsEnabled by rememberPreference(TranscriptsEnabledKey, false)
    var showTranscript by rememberPreference(ShowTranscriptKey, false)
    val transcriptEntries by remember { Transcripts.episodeIds(context) }.collectAsState()
    val hasTranscript = mediaMetadata?.id?.let { transcriptsEnabled && transcriptEntries?.containsKey(it) == true } == true

    // The "artist" shown for an Odyssey episode is actually its containing album/grouping
    // (see odysseyEpisodeToMediaMetadata) - its Artist.id carries a marker prefix so it can
    // be told apart from an actual artist and made to open that grouping instead.
    val odysseyGroupingName =
        mediaMetadata?.artists?.firstOrNull()?.id
            ?.takeIf { it.startsWith(ODYSSEY_GROUPING_ARTIST_ID_PREFIX) }
            ?.removePrefix(ODYSSEY_GROUPING_ARTIST_ID_PREFIX)
    val onArtistClick: (() -> Unit)? =
        odysseyGroupingName?.let { groupingName ->
            {
                state.collapseSoft()
                // Pop up to Home first so repeated taps don't keep stacking the same album screen.
                val route = if (groupingName == SECRET_EPISODES_TITLE) {
                    SECRET_EPISODES_ROUTE
                } else {
                    "odyssey_album/${Uri.encode(groupingName)}"
                }
                navController.navigate(route) {
                    popUpTo(Screens.Home.route)
                }
            }
        }

    var position by rememberSaveable(playbackState) {
        mutableLongStateOf(playerConnection.player.currentPosition)
    }
    var duration by rememberSaveable(playbackState) {
        mutableLongStateOf(playerConnection.player.duration)
    }
    var sliderPosition by remember {
        mutableStateOf<Long?>(null)
    }

    // Artwork colours for the Gradient and Animated gradient backgrounds.
    var gradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    val usesGradient =
        playerBackground == PlayerBackgroundStyle.GRADIENT || playerBackground == PlayerBackgroundStyle.ANIMATED_GRADIENT
    LaunchedEffect(artworkUrl, usesGradient) {
        if (!usesGradient) {
            gradientColors = emptyList()
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val bitmap =
                (
                    context.imageLoader
                        .execute(
                            ImageRequest
                                .Builder(context)
                                .data(artworkUrl)
                                .allowHardware(false)
                                .build(),
                        ).drawable as? BitmapDrawable
                )?.bitmap
            // Dark picks keep the white text readable, as Metrolist's gradients always use white.
            bitmap?.extractGradientColors(darkTheme = true)?.takeIf { it.isNotEmpty() }?.let { gradientColors = it }
        }
    }

    val hasArtwork = artworkUrl != null

    // Metrolist's portrait "Full screen" thumbnail: the cover is drawn behind the whole player
    // (pinned to the top, zoomed to most of its height) and bleeds down into a blurred, toned
    // continuation of itself, in place of the background style. Not while the transcript is up,
    // which needs a plain background to be read against.
    val transcriptShowing = showTranscript && hasTranscript
    val isPortrait = LocalConfiguration.current.orientation != Configuration.ORIENTATION_LANDSCAPE
    val artworkBleed = thumbnailStyle == PlayerThumbnailStyle.FULLSCREEN && isPortrait && hasArtwork && !transcriptShowing

    // Metrolist's text colour per background: white over artwork and gradients, the theme's
    // on-surface colour over a solid background.
    val textColor =
        if (artworkBleed) Color.White else when (playerBackground) {
            PlayerBackgroundStyle.BLURRED_ARTWORK, PlayerBackgroundStyle.LIQUID ->
                if (hasArtwork) Color.White else MaterialTheme.colorScheme.onSurface
            PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.ANIMATED_GRADIENT ->
                if (gradientColors.isNotEmpty()) Color.White else MaterialTheme.colorScheme.onSurface
            PlayerBackgroundStyle.SOLID -> MaterialTheme.colorScheme.onSurface
        }
    // Tonal buttons screen-blend into anything but a solid background, as in Metrolist.
    val blendControls = artworkBleed || playerBackground != PlayerBackgroundStyle.SOLID

    val sleepTimerEnabled =
        remember(playerConnection.service.sleepTimer.triggerTime, playerConnection.service.sleepTimer.pauseWhenSongEnd) {
            playerConnection.service.sleepTimer.isActive
        }

    var sleepTimerTimeLeft by remember {
        mutableLongStateOf(0L)
    }

    LaunchedEffect(sleepTimerEnabled) {
        if (sleepTimerEnabled) {
            while (isActive) {
                sleepTimerTimeLeft =
                    if (playerConnection.service.sleepTimer.pauseWhenSongEnd) {
                        playerConnection.player.duration - playerConnection.player.currentPosition
                    } else {
                        playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis()
                    }
                delay(1000L)
            }
        }
    }

    var showSleepTimerDialog by remember {
        mutableStateOf(false)
    }

    if (showSleepTimerDialog) {
        SleepTimerDialog(
            sleepTimer = playerConnection.service.sleepTimer,
            timeLeftMs = sleepTimerTimeLeft,
            onDismiss = { showSleepTimerDialog = false },
        )
    }
    // As in Metrolist, the sleep timer buttons always open the dialog; a running timer is
    // cancelled from there.
    val onSleepTimerClick: () -> Unit = { showSleepTimerDialog = true }

    LaunchedEffect(playbackState) {
        if (playbackState == STATE_READY) {
            while (isActive) {
                delay(100)
                position = playerConnection.player.currentPosition
                duration = playerConnection.player.duration
            }
        }
    }

    var showDetailsDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // If the currently playing track is an Odyssey episode, "Details" (and tapping the title)
    // lands on that episode's full page rather than the generic technical info dialog below.
    val odysseyAlbums by odysseyViewModel.albums.collectAsState()
    val currentOdysseyEpisode =
        remember(mediaMetadata, odysseyAlbums) {
            val albumName = mediaMetadata?.album?.title ?: return@remember null
            val album = odysseyAlbums.find { it.name == albumName } ?: return@remember null
            val episodeIndex =
                album.episodes.indexOfFirst { episode ->
                    val id = episode["id"] as? String ?: episode["download_url"] as? String
                    id != null && id == mediaMetadata?.id
                }
            if (episodeIndex == -1) null else albumName to episodeIndex
        }
    // Club content outside the albums (a podcast...) has its content page instead.
    val currentContentId = mediaMetadata?.id?.takeIf {
        currentOdysseyEpisode == null && it.isNotBlank() && !isSecretEpisodeId(it) && !it.contains('/')
    }
    val onShowDetails: () -> Unit = {
        val episode = currentOdysseyEpisode
        if (episode == null && currentContentId != null) {
            state.collapseSoft()
            navController.navigate(odysseyContentRoute(currentContentId)) {
                popUpTo(Screens.Home.route)
            }
        } else if (episode != null) {
            state.collapseSoft()
            navController.navigate("odyssey_episode/${Uri.encode(episode.first)}/${episode.second}") {
                popUpTo(Screens.Home.route)
            }
        } else {
            showDetailsDialog = true
        }
    }
    val onTitleClick: (() -> Unit)? = if (currentOdysseyEpisode != null || currentContentId != null) onShowDetails else null
    val titleClickModifier = if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier

    if (showDetailsDialog) {
        AlertDialog(
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { showDetailsDialog = false },
            containerColor = if (useBlackBackground) Color.Black else AlertDialogDefaults.containerColor,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.info),
                    contentDescription = null,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { showDetailsDialog = false },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            text = {
                Column(
                    modifier =
                        Modifier
                            .sizeIn(minWidth = 280.dp, maxWidth = 560.dp)
                            .verticalScroll(rememberScrollState()),
                ) {
                    listOf(
                        stringResource(R.string.song_title) to mediaMetadata?.title,
                        stringResource(R.string.song_artists) to mediaMetadata?.artists?.joinToString { it.name },
                        stringResource(R.string.media_id) to mediaMetadata?.id,
                        stringResource(R.string.volume) to "${(playerConnection.player.volume * 100).toInt()}%",
                    ).forEach { (label, text) ->
                        val displayText = text ?: stringResource(R.string.unknown)
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.titleMedium,
                            modifier =
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(displayText))
                                        Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
                                    },
                                ),
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            },
        )
    }

    val queueSheetState =
        rememberBottomSheetState(
            dismissedBound = 0.dp,
            collapsedBound = bottomInset + PlayerBottomControlsHeight,
            expandedBound = state.expandedBound,
            // The queue always rests collapsed (its peek visible) whenever the player is open.
            initialAnchor = COLLAPSED_ANCHOR,
        )

    val miniPlayerStyle by rememberEnumPreference(MiniPlayerStyleKey, defaultValue = MiniPlayerStyle.EXPRESSIVE)
    val seekIncrement by rememberEnumPreference(SeekIncrementKey, defaultValue = SeekIncrement.OFF)
    val isFloatingMiniPlayer = miniPlayerStyle != MiniPlayerStyle.DEFAULT

    val onMoreClick: () -> Unit = {
        mediaMetadata?.let { metadata ->
            menuState.show {
                PlayerMenu(
                    mediaMetadata = metadata,
                    navController = navController,
                    playerBottomSheetState = state,
                    viewModel = odysseyViewModel,
                    onShowDetailsDialog = onShowDetails,
                    onDismiss = menuState::dismiss,
                )
            }
        }
    }
    // Shares the episode's club page; a secret episode has none, so there's no share button.
    val onShareClick: (() -> Unit)? =
        mediaMetadata?.id?.takeUnless { isSecretEpisodeId(it) }?.let { id ->
            {
                val intent =
                    Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "https://app.adventuresinodyssey.com/content/$id")
                    }
                context.startActivity(Intent.createChooser(intent, null))
            }
        }
    val onToggleTranscript: (() -> Unit)? = if (hasTranscript) ({ showTranscript = !showTranscript }) else null

    val solidColor =
        if (useBlackBackground) Color.Black else MaterialTheme.colorScheme.surfaceContainer

    BottomSheet(
        state = state,
        modifier = modifier,
        brushBackgroundColor = rememberPlayerSheetBrush(
            state = state,
            isFloatingMiniPlayer = isFloatingMiniPlayer,
            color = solidColor,
        ),
        onDismiss = {
            if (playerConnection.service.partyActive.value) state.collapseSoft()
            playerConnection.dismiss()
        },
        collapsedContent = {
            // Providers rather than values, so the 100ms position ticks only recompose the
            // mini player's progress drawing.
            MiniPlayer(
                positionProvider = { position },
                durationProvider = { duration },
                viewModel = odysseyViewModel,
            )
        },
    ) {
        // Background
        if (artworkBleed) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val viewport = IntSize(constraints.maxWidth, constraints.maxHeight)
                Crossfade(
                    targetState = artworkUrl,
                    animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                    label = "fullscreenArtwork",
                ) { url ->
                    if (url != null) {
                        // Metrolist requests the cover at the player's width by its default
                        // seam height (0.66 of the player), filling that box.
                        val artwork = rememberFullscreenArtworkBitmap(url, IntSize(viewport.width, (viewport.height * 0.66f).roundToInt()))
                        FullscreenArtworkBleed(url = url, artwork = artwork, viewport = viewport)
                    }
                }
            }
        } else when (playerBackground) {
            PlayerBackgroundStyle.BLURRED_ARTWORK -> {
                if (hasArtwork) {
                    Crossfade(
                        targetState = artworkUrl,
                        animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
                        label = "blurredArtwork",
                    ) { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().blur(150.dp),
                        )
                    }
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)))
                }
            }
            PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.ANIMATED_GRADIENT ->
                GradientBackground(
                    colors = gradientColors,
                    animate = playerBackground == PlayerBackgroundStyle.ANIMATED_GRADIENT && state.isExpanded,
                )
            PlayerBackgroundStyle.LIQUID ->
                if (hasArtwork) {
                    LiquidBackground(
                        artworkUrl = artworkUrl,
                        animate = state.isExpanded && isPlaying,
                    )
                }
            PlayerBackgroundStyle.SOLID -> {}
        }

        val isEnded = playbackState == STATE_ENDED
        val onTogglePlay: () -> Unit = {
            if (isEnded) {
                playerConnection.player.seekTo(0, 0)
                playerConnection.player.playWhenReady = true
            } else {
                playerConnection.player.togglePlayPause()
            }
        }

        // Seek back / forward either side of play-pause, on every player style, when turned on.
        // ExoPlayer's own seekBack()/seekForward() use an increment fixed when the player was
        // built, so the offset (clamped to the episode) is applied here instead.
        val seekButtons = remember(seekIncrement, canSeek) {
            if (seekIncrement == SeekIncrement.OFF || !canSeek) {
                null
            } else {
                SeekButtons(
                    backIcon = if (seekIncrement.backMs == 30_000L) R.drawable.replay_30 else R.drawable.replay_10,
                    forwardIcon = if (seekIncrement.forwardMs == 30_000L) R.drawable.forward_30 else R.drawable.forward_10,
                    backLabel = "Back ${seekIncrement.backMs / 1000} seconds",
                    forwardLabel = "Forward ${seekIncrement.forwardMs / 1000} seconds",
                    onSeekBack = {
                        val player = playerConnection.player
                        player.seekTo((player.currentPosition - seekIncrement.backMs).coerceAtLeast(0))
                    },
                    onSeekForward = {
                        val player = playerConnection.player
                        var target = player.currentPosition + seekIncrement.forwardMs
                        val length = player.duration
                        if (length != C.TIME_UNSET && length > 0) target = target.coerceAtMost(length)
                        player.seekTo(target)
                    },
                )
            }
        }

        val controlsContent: @Composable ColumnScope.(MediaMetadata) -> Unit = { metadata ->
            val isLiked = rememberEpisodeLiked(odysseyViewModel, metadata.id)
            val onToggleLike = { odysseyViewModel.setEpisodeLiked(metadata.id, !isLiked) }
            val isClassic = playerType == PlayerStyle.CLASSIC

            // Title and episode group, with share + like (Classic: share + more circles).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val titleFade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
                    AnimatedContent(
                        targetState = metadata.title,
                        transitionSpec = { fadeIn(titleFade) togetherWith fadeOut(titleFade) },
                        label = "playerTitle",
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = titleClickModifier.basicMarquee(initialDelayMillis = 3000),
                        )
                    }
                    Text(
                        text = metadata.artists.joinToString { it.name },
                        style = MaterialTheme.typography.titleMedium,
                        color = textColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (onArtistClick != null) Modifier.clickable(onClick = onArtistClick) else Modifier,
                    )
                }

                Spacer(Modifier.width(12.dp))

                if (isClassic) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (onShareClick != null) {
                            ClassicCircleButton(R.drawable.ml_share, "Share", onShareClick, textColor)
                        }
                        ClassicCircleButton(R.drawable.ml_more_vert, "More options", onMoreClick, textColor)
                    }
                } else {
                    PlayerLikeShareButtons(
                        isLiked = isLiked,
                        onLikeClick = onToggleLike,
                        onShareClick = onShareClick,
                        blendWithBackground = blendControls,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Progress bar and times. Classic tints the bar with the text colour.
            val progressColor = if (isClassic) textColor else MaterialTheme.colorScheme.primary
            val inactiveColor = progressColor.copy(alpha = progressColor.alpha * (77f / 255f))
            val durationMs = if (duration == C.TIME_UNSET || duration <= 0L) 0L else duration
            val shownPosition = sliderPosition ?: position
            val ads by playerConnection.service.currentAds.collectAsState()
            Column(Modifier.padding(horizontal = PlayerHorizontalPadding)) {
                PlaybackProgressSlider(
                    value = if (durationMs > 0) (shownPosition.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                    onValueChange = { fraction -> sliderPosition = (fraction * durationMs).toLong() },
                    onValueChangeFinished = {
                        sliderPosition?.let {
                            playerConnection.player.seekTo(it)
                            position = it
                        }
                        sliderPosition = null
                    },
                    isPlaying = isPlaying,
                    enabled = durationMs > 0 && canSeek,
                    style = sliderStyle,
                    trackThicknessDp = sliderThickness.coerceIn(2f, 10f),
                    adMarkers = MaterialTheme.colorScheme.adMarkers(
                        ads = if (durationMs > 0) {
                            ads.map { (it.startMs.toFloat() / durationMs).coerceIn(0f, 1f)..(it.endMs.toFloat() / durationMs).coerceIn(0f, 1f) }
                        } else {
                            emptyList()
                        },
                        barColor = progressColor,
                        contentColor = textColor,
                    ),
                    colors = SliderDefaults.colors(
                        thumbColor = progressColor,
                        activeTrackColor = progressColor,
                        inactiveTrackColor = inactiveColor,
                        disabledThumbColor = progressColor,
                        disabledActiveTrackColor = progressColor,
                        disabledInactiveTrackColor = inactiveColor,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = makeTimeString(shownPosition),
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor.copy(alpha = 0.75f),
                    )
                    Text(
                        text = if (durationMs > 0) makeTimeString(durationMs) else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor.copy(alpha = 0.75f),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            when (playerType) {
                PlayerStyle.MODERN ->
                    ModernPlayerControls(
                        isPlaying = isPlaying,
                        isEnded = isEnded,
                        canSkipPrevious = canSkipPrevious,
                        canSkipNext = canSkipNext,
                        onSkipPrevious = playerConnection::seekToPrevious,
                        onTogglePlay = onTogglePlay,
                        onSkipNext = playerConnection::seekToNext,
                        blendWithBackground = blendControls,
                        useRoundedRect = roundedRectPlayButton,
                        seekButtons = seekButtons,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlayerHorizontalPadding),
                    )

                PlayerStyle.VINTAGE ->
                    VintagePlayerControls(
                        isPlaying = isPlaying,
                        isEnded = isEnded,
                        canSkipPrevious = canSkipPrevious,
                        canSkipNext = canSkipNext,
                        onSkipPrevious = playerConnection::seekToPrevious,
                        onTogglePlay = onTogglePlay,
                        onSkipNext = playerConnection::seekToNext,
                        color = textColor,
                        seekButtons = seekButtons,
                        modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                    )

                PlayerStyle.CLASSIC ->
                    ClassicPlayerControls(
                        isPlaying = isPlaying,
                        isEnded = isEnded,
                        repeatMode = repeatMode,
                        isLiked = isLiked,
                        canSkipPrevious = canSkipPrevious,
                        canSkipNext = canSkipNext,
                        onToggleRepeat = playerConnection.player::toggleRepeatMode,
                        onSkipPrevious = playerConnection::seekToPrevious,
                        onTogglePlay = onTogglePlay,
                        onSkipNext = playerConnection::seekToNext,
                        onToggleLike = onToggleLike,
                        color = textColor,
                        seekButtons = seekButtons,
                        modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                    )
            }
        }

        val fullscreenArt = thumbnailStyle == PlayerThumbnailStyle.FULLSCREEN

        when (LocalConfiguration.current.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {
                Row(
                    modifier =
                        Modifier
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                            .padding(bottom = queueSheetState.collapsedBound),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f),
                    ) {
                        Thumbnail(
                            sliderPositionProvider = { sliderPosition },
                            artworkUrl = artworkUrl,
                            modifier = Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection),
                            color = textColor,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier
                                .weight(1f)
                                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top)),
                    ) {
                        Spacer(Modifier.weight(1f))
                        mediaMetadata?.let { controlsContent(it) }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            else -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                            .padding(bottom = queueSheetState.collapsedBound),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f),
                    ) {
                        Thumbnail(
                            sliderPositionProvider = { sliderPosition },
                            artworkUrl = artworkUrl,
                            modifier = Modifier
                                .nestedScroll(state.preUpPostDownNestedScrollConnection)
                                .then(if (fullscreenArt) Modifier else Modifier.padding(top = 48.dp)),
                            color = textColor,
                            fullscreen = fullscreenArt,
                            // The cover itself is drawn as the player's background (see artworkBleed),
                            // so this is just the touch area for its gestures.
                            artworkInBackground = artworkBleed,
                        )
                        // Metrolist's collapse arrow, top left.
                        IconButton(
                            onClick = state::collapseSoft,
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = if (fullscreenArt && hasArtwork) Color.White else textColor,
                            ),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(start = 8.dp, top = 4.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ml_keyboard_arrow_down),
                                contentDescription = "Collapse",
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    mediaMetadata?.let { controlsContent(it) }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        Queue(
            state = queueSheetState,
            playerBottomSheetState = state,
            navController = navController,
            backgroundColor = if (useBlackBackground) Color.Black else MaterialTheme.colorScheme.surface,
            onBackgroundColor = textColor,
            isSleepTimerActive = sleepTimerEnabled,
            onSleepTimerClick = onSleepTimerClick,
            peekContent = {
                val sleepLabel = sleepTimerTimeLeft.takeIf { sleepTimerEnabled }?.toSleepTimerLabel()
                if (playerType == PlayerStyle.CLASSIC) {
                    ClassicBottomBar(
                        sleepTimerLabel = sleepLabel,
                        onQueueClick = { queueSheetState.expandSoft() },
                        onSleepTimerClick = onSleepTimerClick,
                        onTranscriptClick = onToggleTranscript,
                        color = textColor,
                    )
                } else {
                    PlayerBottomControls(
                        onOpenQueue = { queueSheetState.expandSoft() },
                        isSleepTimerActive = sleepTimerEnabled,
                        sleepTimerLabel = sleepLabel,
                        onSleepTimerClick = onSleepTimerClick,
                        isShuffleOn = shuffleModeEnabled,
                        onToggleShuffle = { playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled },
                        isTranscriptVisible = showTranscript,
                        onTranscriptClick = onToggleTranscript,
                        repeatMode = repeatMode,
                        onToggleRepeat = playerConnection.player::toggleRepeatMode,
                        onMoreClick = onMoreClick,
                        blendWithBackground = blendControls,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            },
        )
    }
}
