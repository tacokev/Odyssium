package com.skintclub.odyssey.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.DisposableEffect
import androidx.media3.common.PlaybackParameters
import kotlinx.coroutines.delay

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import coil.request.ImageRequest
import com.skintclub.odyssey.ui.theme.ComponentShapes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.PlayerHorizontalPadding
import com.skintclub.odyssey.constants.ShowTranscriptKey
import com.skintclub.odyssey.constants.SwipeThumbnailKey
import com.skintclub.odyssey.constants.ThumbnailCornerRadius
import com.skintclub.odyssey.constants.TranscriptsEnabledKey
import com.skintclub.odyssey.transcripts.Transcripts
import com.skintclub.odyssey.utils.rememberPreference
import kotlin.math.roundToInt

@Composable
fun Thumbnail(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    changeColor: Boolean = false,
    color: Color,
    // When false, the artwork image itself is hidden (but gestures, lyrics, and error
    // states still work as normal). Used by the Apple Music player background style,
    // which already shows the cover as part of the background, so this avoids drawing
    // the same cover art twice.
    showArtwork: Boolean = true,
    // Material 3 Expressive treatment (default player style): rounder art that eases back
    // while paused and springs forward on play, swipes that spring back, and crossfading covers.
    expressive: Boolean = false,
    // Metrolist's "Full screen" thumbnail: the cover runs edge to edge from the top of the screen
    // (behind the status bar), square-cornered, fading out into the background at its bottom.
    fullscreen: Boolean = false,
    // With Metrolist's full screen bleed the cover is the player's background, so this draws no
    // image and just fills the space with the cover's gestures (tap, double-tap seek, hold for 2x).
    artworkInBackground: Boolean = false,
    // The cover to show; null uses the current episode's own thumbnailUrl.
    artworkUrl: String? = null,
) {
    val playerConnection = LocalPlayerConnection.current ?: return

    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val error by playerConnection.error.collectAsState()

    val swipeThumbnail by rememberPreference(SwipeThumbnailKey, true)

    // The imported transcript replaces the cover while it's turned on, from the player's menu
    // or by tapping the cover; the X over it goes back to the cover.
    val context = LocalContext.current
    val transcriptsEnabled by rememberPreference(TranscriptsEnabledKey, false)
    var showTranscript by rememberPreference(ShowTranscriptKey, false)
    val transcriptEntries by remember { Transcripts.episodeIds(context) }.collectAsState()
    val hasTranscript = mediaMetadata?.id?.let {
        transcriptsEnabled && transcriptEntries?.containsKey(it) == true
    } == true
    val transcriptEpisodeId = mediaMetadata?.id?.takeIf { hasTranscript && showTranscript }

    // The double-tap skip cue shown over the cover; it fades once taps stop coming.
    var seekCue by remember { mutableStateOf<SeekCue?>(null) }

    // Holding the cover plays at 2x until it's let go, then the speed it was at comes back.
    // The previous speed is kept here (null when not holding), and restored if the player is
    // closed mid-hold too.
    var speedBeforeHold by remember { mutableStateOf<Float?>(null) }
    fun endHold() {
        speedBeforeHold?.let { speed ->
            val player = playerConnection.player
            player.playbackParameters = PlaybackParameters(speed, player.playbackParameters.pitch)
        }
        speedBeforeHold = null
    }
    DisposableEffect(Unit) { onDispose { endHold() } }
    LaunchedEffect(seekCue?.id) {
        if (seekCue != null) {
            delay(SEEK_CUE_MS)
            seekCue = null
        }
    }

    var offsetX by remember { mutableFloatStateOf(0f) }
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val artScale by animateFloatAsState(
        targetValue = if (expressive && !fullscreen && !isPlaying) 0.88f else 1f,
        animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        label = "artworkScale",
    )
    // Released drags spring home instead of snapping; while dragging it follows the finger.
    var dragging by remember { mutableStateOf(false) }
    val shownOffsetX by animateFloatAsState(
        targetValue = offsetX,
        animationSpec = if (dragging || !expressive) snap() else MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "artworkOffset",
    )
    val artShape = when {
        fullscreen -> RectangleShape
        expressive -> ComponentShapes.AlbumArt
        else -> RoundedCornerShape(12.dp)
    }

    Box(modifier = modifier) {
        AnimatedVisibility(
            visible = error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (fullscreen) Modifier else Modifier.statusBarsPadding()),
        ) {
            Box(
                // Full screen art is still edge to edge, but centred in the space above the
                // controls rather than pinned to the top of the screen.
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (fullscreen) 0.dp else PlayerHorizontalPadding)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { dragging = true },
                                onDragCancel = {
                                    dragging = false
                                    offsetX = 0f
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    if (swipeThumbnail) {
                                        offsetX += dragAmount
                                    }
                                },
                                onDragEnd = {
                                    if (offsetX > 300) {
                                        if (playerConnection.player.previousMediaItemIndex != -1) {
                                            playerConnection.player.seekToPreviousMediaItem()
                                        }
                                    } else if (offsetX < -300) {
                                        if (playerConnection.player.nextMediaItemIndex != -1) {
                                            playerConnection.player.seekToNext()
                                        }
                                    }
                                    dragging = false
                                    offsetX = 0f
                                },
                            )
                        },
            ) {
                if (transcriptEpisodeId != null) {
                    Box(modifier = Modifier.fillMaxSize().then(if (fullscreen) Modifier.statusBarsPadding().padding(horizontal = PlayerHorizontalPadding) else Modifier)) {
                        TranscriptView(
                            episodeId = transcriptEpisodeId,
                            sliderPositionProvider = sliderPositionProvider,
                            color = color,
                            modifier = Modifier.fillMaxSize(),
                        )
                        IconButton(
                            onClick = { showTranscript = false },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = color.copy(alpha = 0.12f),
                                contentColor = color,
                            ),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(36.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = "Show cover art",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                } else Box(
                    modifier =
                        Modifier
                            .then(
                                if (artworkInBackground) {
                                    Modifier.fillMaxSize()
                                } else {
                                    Modifier
                                        .offset { IntOffset(shownOffsetX.roundToInt(), 0) }
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            scaleX = artScale
                                            scaleY = artScale
                                        }
                                        .clip(artShape)
                                },
                            )
                            .pointerInput(hasTranscript) {
                                detectTapGestures(
                                    onPress = {
                                        // Released (or the press turned into a swipe): back to normal speed.
                                        tryAwaitRelease()
                                        endHold()
                                    },
                                    onLongPress = {
                                        val player = playerConnection.player
                                        // Only while it's actually playing - paused, holding does nothing.
                                        // In a listening party, the party sets the speed.
                                        if (player.isPlaying && !playerConnection.service.partyActive.value) {
                                            if (speedBeforeHold == null) speedBeforeHold = player.playbackParameters.speed
                                            player.playbackParameters = PlaybackParameters(HOLD_SPEED, player.playbackParameters.pitch)
                                        }
                                    },
                                    onTap = { if (hasTranscript) showTranscript = true },
                                    onDoubleTap = { offset ->
                                        val forward = offset.x >= size.width / 2
                                        if (forward) playerConnection.player.seekForward() else playerConnection.player.seekBack()
                                        // Repeated double-taps on the same side add up (10s, 20s, ...).
                                        val previous = seekCue
                                        seekCue = SeekCue(
                                            forward = forward,
                                            seconds = if (previous?.forward == forward) previous.seconds + SKIP_SECONDS else SKIP_SECONDS,
                                            id = System.nanoTime(),
                                        )
                                    },
                                )
                            },
                ) {
                    if (!artworkInBackground) AsyncImage(
                        model =
                            remember(artworkUrl ?: mediaMetadata?.thumbnailUrl, expressive) {
                                ImageRequest.Builder(context)
                                    .data(artworkUrl ?: mediaMetadata?.thumbnailUrl)
                                    .crossfade(expressive)
                                    .build()
                            },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(if (fullscreen) Modifier.fadeOutBottom() else Modifier)
                                .alpha(if (showArtwork) 1f else 0f),
                    )
                    SeekCueOverlay(seekCue, forward = false)
                    SeekCueOverlay(seekCue, forward = true)
                    HoldSpeedBadge(visible = speedBeforeHold != null)
                }
            }
        }

        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier =
                Modifier
                    .padding(32.dp)
                    .align(Alignment.Center),
        ) {
            error?.let { error ->
                PlaybackError(
                    error = error,
                    retry = playerConnection.player::prepare,
                )
            }
        }
    }
}

/** Fades the bottom third of the content out to transparent, so a full-bleed cover melts into
 * whatever background is behind the player. */
private fun Modifier.fadeOutBottom(): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(0f to Color.Black, 0.65f to Color.Black, 1f to Color.Transparent),
                blendMode = BlendMode.DstIn,
            )
        }

private const val SKIP_SECONDS = 10
private const val HOLD_SPEED = 2f

/** A "2x" pill at the top of the cover while it's held for double speed. */
@Composable
private fun BoxScope.HoldSpeedBadge(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.fast_forward),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "2x",
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
        }
    }
}
private const val SEEK_CUE_MS = 400L

/** One burst of double-tap skipping: which way, how far so far, and a fresh [id] per tap. */
private data class SeekCue(
    val forward: Boolean,
    val seconds: Int,
    val id: Long,
)

/**
 * YouTube-style skip feedback on one half of the cover: a soft dark wash from that edge, the
 * replay/forward icon popping in, and the running total skipped. Shown while [cue] is on this side.
 */
@Composable
private fun BoxScope.SeekCueOverlay(
    cue: SeekCue?,
    forward: Boolean,
) {
    val visible = cue != null && cue.forward == forward
    // Keep the last numbers on screen while it fades out.
    var shown by remember { mutableStateOf<SeekCue?>(null) }
    if (visible) shown = cue
    val pop = remember { Animatable(1f) }
    val popSpring = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    LaunchedEffect(cue?.id) {
        if (visible) {
            pop.snapTo(0.75f)
            pop.animateTo(1f, popSpring)
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = Modifier
            .align(if (forward) Alignment.CenterEnd else Alignment.CenterStart)
            .fillMaxHeight()
            .fillMaxWidth(0.5f),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = if (forward) {
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))
                        } else {
                            listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                        },
                    ),
                ),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
            ) {
                Icon(
                    painter = painterResource(if (forward) R.drawable.forward_10 else R.drawable.replay_10),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = "${shown?.seconds ?: SKIP_SECONDS}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }
        }
    }
}
