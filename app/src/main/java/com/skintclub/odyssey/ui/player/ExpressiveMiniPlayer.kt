/*
 * Material 3 Expressive mini player: a floating rounded card with a wavy progress ring around a
 * shape-morphing play button. Design follows Metrolist's expressive mini player
 * (https://github.com/metrolistgroup/metrolist, GPL-3.0).
 */
package com.skintclub.odyssey.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import androidx.media3.common.Player
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.ui.screens.settings.DarkMode
import com.skintclub.odyssey.constants.DarkModeKey
import com.skintclub.odyssey.constants.MiniPlayerHeight
import com.skintclub.odyssey.constants.PureBlackMiniPlayerKey
import com.skintclub.odyssey.constants.SwipeThumbnailKey
import com.skintclub.odyssey.extensions.togglePlayPause
import com.skintclub.odyssey.ui.theme.ComponentShapes
import com.skintclub.odyssey.utils.rememberEnumPreference
import com.skintclub.odyssey.utils.rememberPreference
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** How far (px) the card must be flung sideways before it counts as a skip. */
private const val SwipeSkipThreshold = 220f

@Composable
fun ExpressiveMiniPlayer(
    positionProvider: () -> Long,
    durationProvider: () -> Long,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val playbackState by playerConnection.playbackState.collectAsState()
    val error by playerConnection.error.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val swipeToSkip by rememberPreference(SwipeThumbnailKey, defaultValue = true)
    val pureBlackPref by rememberPreference(PureBlackMiniPlayerKey, defaultValue = false)
    val darkMode by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val systemDark = isSystemInDarkTheme()
    val pureBlack = pureBlackPref && (if (darkMode == DarkMode.AUTO) systemDark else darkMode == DarkMode.ON)

    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    // The wave only moves while audio is actually playing; paused, it settles to a flat ring.
    val waveAmplitude by animateFloatAsState(
        if (isPlaying) 1f else 0f,
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "miniPlayerWave",
    )

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MiniPlayerHeight)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = 12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .graphicsLayer {
                        // Leans back slightly as it's dragged, so the gesture reads as physical.
                        val pull = (abs(offsetX.value) / (size.width.coerceAtLeast(1f))).coerceIn(0f, 1f)
                        alpha = 1f - pull * 0.6f
                        scaleX = 1f - pull * 0.06f
                        scaleY = scaleX
                    }.clip(ComponentShapes.MiniPlayer)
                    .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .then(
                        if (pureBlack) {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, ComponentShapes.MiniPlayer)
                        } else {
                            Modifier
                        },
                    ).pointerInput(swipeToSkip) {
                        if (!swipeToSkip) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragCancel = { scope.launch { offsetX.animateTo(0f, spatial) } },
                            onHorizontalDrag = { change, drag ->
                                change.consume()
                                scope.launch { offsetX.snapTo(offsetX.value + drag) }
                            },
                            onDragEnd = {
                                val player = playerConnection.player
                                when {
                                    offsetX.value > SwipeSkipThreshold && player.previousMediaItemIndex != -1 ->
                                        player.seekToPreviousMediaItem()
                                    offsetX.value < -SwipeSkipThreshold && player.nextMediaItemIndex != -1 ->
                                        player.seekToNext()
                                }
                                scope.launch { offsetX.animateTo(0f, spatial) }
                            },
                        )
                    },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(start = 2.dp, end = 8.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    mediaMetadata?.let { MiniMediaInfo(mediaMetadata = it, error = error) }
                }

                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(52.dp)) {
                    CircularWavyProgressIndicator(
                        progress = {
                            val duration = durationProvider()
                            if (duration > 0) (positionProvider().toFloat() / duration).coerceIn(0f, 1f) else 0f
                        },
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.secondaryContainer,
                        amplitude = { waveAmplitude },
                        waveSpeed = if (isPlaying) WavyProgressIndicatorDefaults.CircularWavelength else 0.dp,
                    )
                    FilledTonalIconButton(
                        onClick = {
                            if (playbackState == Player.STATE_ENDED) {
                                playerConnection.player.seekTo(0, 0)
                                playerConnection.player.playWhenReady = true
                            } else {
                                playerConnection.player.togglePlayPause()
                            }
                        },
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            painter =
                                painterResource(
                                    when {
                                        playbackState == Player.STATE_ENDED -> R.drawable.replay
                                        isPlaying -> R.drawable.pause
                                        else -> R.drawable.play
                                    },
                                ),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                IconButton(
                    enabled = canSkipNext,
                    onClick = playerConnection::seekToNext,
                    shapes = IconButtonDefaults.shapes(),
                ) {
                    Icon(painter = painterResource(R.drawable.skip_next), contentDescription = null)
                }
            }
        }
    }
}
