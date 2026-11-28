@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.skintclub.odyssey.ui.player

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import com.skintclub.odyssey.R
import kotlinx.coroutines.delay

/*
 * The expanded player's controls - Metrolist's Modern, Vintage and Classic player types, its
 * share/like pair, its bottom button row, and its Gradient backgrounds - ported from Metrolist
 * (GPL-3.0). Icons are Metrolist's rounded Material Symbols (the ml_* drawables).
 */

/** Black or white, whichever reads on [buttonColor]. */
fun onButtonColorFor(buttonColor: Color): Color = if (buttonColor.luminance() > 0.5f) Color.Black else Color.White

@DrawableRes
private fun playPauseIcon(isPlaying: Boolean, ended: Boolean): Int =
    when {
        ended -> R.drawable.ml_replay
        isPlaying -> R.drawable.ml_pause
        else -> R.drawable.ml_play_arrow
    }

/** The optional seek back / forward buttons (Settings > Player style > Seek buttons). */
data class SeekButtons(
    @DrawableRes val backIcon: Int,
    @DrawableRes val forwardIcon: Int,
    val backLabel: String,
    val forwardLabel: String,
    val onSeekBack: () -> Unit,
    val onSeekForward: () -> Unit,
)

/** Metrolist's resting colour for the player's tonal buttons: half-transparent in dark theme. */
@Composable
private fun inactiveControlContainerColor(): Color =
    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isSystemInDarkTheme()) 0.5f else 1f)

/** Metrolist blends the player's tonal buttons into artwork backgrounds (screen blend in dark theme). */
@Composable
private fun Modifier.playerControlBlend(enabled: Boolean): Modifier {
    val dark = isSystemInDarkTheme()
    return graphicsLayer {
        blendMode = if (enabled && dark) BlendMode.Screen else BlendMode.SrcOver
        compositingStrategy = CompositingStrategy.Offscreen
    }
}

/**
 * Metrolist's Modern controls: tonal previous / next pills either side of a wide labelled
 * play-pause button, all three squeezing and stretching as they're pressed.
 */
@Composable
fun ModernPlayerControls(
    isPlaying: Boolean,
    isEnded: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onSkipPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    blendWithBackground: Boolean,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 72.dp,
    useRoundedRect: Boolean = false,
    seekButtons: SeekButtons? = null,
) {
    val prevInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val isPrevPressed by prevInteraction.collectIsPressedAsState()
    val isNextPressed by nextInteraction.collectIsPressedAsState()
    val isPlayPressed by playInteraction.collectIsPressedAsState()

    val weightSpring = spring<Float>(dampingRatio = 0.6f, stiffness = 500f)
    val playWeight by animateFloatAsState(
        when {
            isPlayPressed -> 2.2f
            isPrevPressed || isNextPressed -> 1.3f
            else -> 1.9f
        },
        weightSpring,
        label = "playPauseWeight",
    )
    val prevWeight by animateFloatAsState(
        when {
            isPrevPressed -> 0.9f
            isPlayPressed -> 0.4f
            isNextPressed -> 0.5f
            else -> 0.6f
        },
        weightSpring,
        label = "previousWeight",
    )
    val nextWeight by animateFloatAsState(
        when {
            isNextPressed -> 0.9f
            isPlayPressed -> 0.4f
            isPrevPressed -> 0.5f
            else -> 0.6f
        },
        weightSpring,
        label = "nextWeight",
    )

    val sideShape = RoundedCornerShape(buttonHeight / 2)
    val playShape =
        when {
            useRoundedRect -> RoundedCornerShape(16.dp)
            isPlaying -> RoundedCornerShape(20.dp)
            else -> RoundedCornerShape(48.dp)
        }
    val sideContainer = MaterialTheme.colorScheme.secondaryContainer
    val sideContent = MaterialTheme.colorScheme.onSecondaryContainer
    val labelFade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (seekButtons != null) {
            ModernSeekButton(seekButtons.backIcon, seekButtons.backLabel, seekButtons.onSeekBack, sideShape, sideContainer, sideContent, buttonHeight, blendWithBackground)
            Spacer(Modifier.width(8.dp))
        }

        FilledTonalButton(
            onClick = onSkipPrevious,
            enabled = canSkipPrevious,
            shapes = ButtonDefaults.shapes(shape = sideShape),
            interactionSource = prevInteraction,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = sideContainer.copy(alpha = 0.8f),
                contentColor = sideContent,
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .height(buttonHeight)
                .weight(prevWeight)
                .playerControlBlend(blendWithBackground),
        ) {
            Icon(painterResource(R.drawable.ml_skip_previous), contentDescription = "Previous", modifier = Modifier.size(24.dp))
        }

        Spacer(Modifier.width(8.dp))


        FilledTonalButton(
            onClick = onTogglePlay,
            shapes = ButtonDefaults.shapes(shape = playShape),
            interactionSource = playInteraction,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .height(buttonHeight)
                // Narrower with the seek buttons beside it, so all five fit.
                .widthIn(min = if (seekButtons != null) 0.dp else 160.dp)
                .weight(playWeight),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(playPauseIcon(isPlaying, isEnded)),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                val label = when {
                    isEnded -> "Replay"
                    isPlaying -> "Pause"
                    else -> "Play"
                }
                AnimatedContent(
                    targetState = label,
                    transitionSpec = { fadeIn(labelFade) togetherWith fadeOut(labelFade) },
                    label = "playPauseLabel",
                ) { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.width(8.dp))


        FilledTonalButton(
            onClick = onSkipNext,
            enabled = canSkipNext,
            shapes = ButtonDefaults.shapes(shape = sideShape),
            interactionSource = nextInteraction,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = sideContainer.copy(alpha = 0.85f),
                contentColor = sideContent,
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .height(buttonHeight)
                .weight(nextWeight)
                .playerControlBlend(blendWithBackground),
        ) {
            Icon(painterResource(R.drawable.ml_skip_next), contentDescription = "Next", modifier = Modifier.size(24.dp))
        }

        if (seekButtons != null) {
            Spacer(Modifier.width(8.dp))
            ModernSeekButton(seekButtons.forwardIcon, seekButtons.forwardLabel, seekButtons.onSeekForward, sideShape, sideContainer, sideContent, buttonHeight, blendWithBackground)
        }
    }
}

/** A seek back / forward pill for [ModernPlayerControls], styled like its previous / next pills. */
@Composable
private fun RowScope.ModernSeekButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    shape: androidx.compose.ui.graphics.Shape,
    container: Color,
    content: Color,
    height: Dp,
    blendWithBackground: Boolean,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(shape = shape),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = container.copy(alpha = 0.8f),
            contentColor = content,
        ),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .height(height)
            .weight(0.6f)
            .playerControlBlend(blendWithBackground),
    ) {
        Icon(painterResource(icon), contentDescription = label, modifier = Modifier.size(24.dp))
    }
}

/**
 * Metrolist's Vintage controls (after Navidrome/Navic): large bare rounded previous / play-pause /
 * next icons in the text colour, the play button popping as it's released.
 */
@Composable
fun VintagePlayerControls(
    isPlaying: Boolean,
    isEnded: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onSkipPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 72.dp,
    iconSize: Dp = 54.dp,
    seekButtons: SeekButtons? = null,
) {
    // With seek buttons there are five, so previous / next shrink a little and they spread out.
    val skipButtonSize = if (seekButtons != null) 60.dp else buttonSize
    val skipIconSize = if (seekButtons != null) 44.dp else iconSize
    val seekColors = IconButtonDefaults.iconButtonColors(contentColor = color)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(isPressed) {
        if (!isPressed) {
            if (scale.value != 1f) {
                scale.animateTo(1.2f, tween(durationMillis = 100, easing = FastOutSlowInEasing))
                scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            }
        } else {
            scale.animateTo(0.95f)
        }
    }

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement =
            if (seekButtons != null) Arrangement.SpaceEvenly else Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (seekButtons != null) {
            IconButton(
                onClick = seekButtons.onSeekBack,
                colors = seekColors,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(painterResource(seekButtons.backIcon), contentDescription = seekButtons.backLabel, modifier = Modifier.size(30.dp))
            }
        }

        IconButton(
            onClick = onSkipPrevious,
            enabled = canSkipPrevious,
            colors = IconButtonDefaults.iconButtonColors(contentColor = color, disabledContentColor = color.copy(alpha = 0.38f)),
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(skipButtonSize),
        ) {
            Icon(painterResource(R.drawable.ml_skip_previous), contentDescription = "Previous", modifier = Modifier.size(skipIconSize))
        }


        IconButton(
            onClick = onTogglePlay,
            interactionSource = interactionSource,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(buttonSize).scale(scale.value),
        ) {
            Icon(
                painterResource(playPauseIcon(isPlaying, isEnded)),
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = color,
                modifier = Modifier.size((iconSize + 8.dp).coerceAtMost(buttonSize)),
            )
        }

        IconButton(
            onClick = onSkipNext,
            enabled = canSkipNext,
            colors = IconButtonDefaults.iconButtonColors(contentColor = color, disabledContentColor = color.copy(alpha = 0.38f)),
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(skipButtonSize),
        ) {
            Icon(painterResource(R.drawable.ml_skip_next), contentDescription = "Next", modifier = Modifier.size(skipIconSize))
        }

        if (seekButtons != null) {
            IconButton(
                onClick = seekButtons.onSeekForward,
                colors = seekColors,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(painterResource(seekButtons.forwardIcon), contentDescription = seekButtons.forwardLabel, modifier = Modifier.size(30.dp))
            }
        }
    }
}

/**
 * Metrolist's Classic controls: repeat, previous, a filled play-pause that's rounder while paused,
 * next, and like. With [seekButtons], seek back and forward take repeat's and like's places.
 */
@Composable
fun ClassicPlayerControls(
    isPlaying: Boolean,
    isEnded: Boolean,
    repeatMode: Int,
    isLiked: Boolean,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onToggleRepeat: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlay: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleLike: () -> Unit,
    color: Color,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 72.dp,
    seekButtons: SeekButtons? = null,
) {
    // The seek buttons take repeat's and like's places, so it's always five controls.
    val playSize = buttonSize
    val sideButtonSize = 48.dp
    // The filled play-pause is in the theme's (darker) primary container colour, like the other players' play
    // button, rather than the text colour (white over artwork and gradients).
    val buttonColor = MaterialTheme.colorScheme.primaryContainer
    val onButton = MaterialTheme.colorScheme.onPrimaryContainer
    val roundness by animateDpAsState(
        targetValue = if (isPlaying) playSize / 3 else playSize / 2,
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "classicPlayPauseRoundness",
    )
    val iconColors = IconButtonDefaults.iconButtonColors(
        contentColor = color,
        disabledContentColor = color.copy(alpha = 0.38f),
    )

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        if (seekButtons == null) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onToggleRepeat,
                    colors = iconColors,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(sideButtonSize).alpha(if (repeatMode == REPEAT_MODE_OFF) 0.5f else 1f),
                ) {
                    Icon(
                        painterResource(if (repeatMode == REPEAT_MODE_ONE) R.drawable.ml_repeat_one else R.drawable.ml_repeat),
                        contentDescription = "Repeat",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        if (seekButtons != null) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = seekButtons.onSeekBack,
                    colors = iconColors,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(sideButtonSize),
                ) {
                    Icon(painterResource(seekButtons.backIcon), contentDescription = seekButtons.backLabel, modifier = Modifier.size(26.dp))
                }
            }
        }

        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            IconButton(
                onClick = onSkipPrevious,
                enabled = canSkipPrevious,
                colors = iconColors,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(sideButtonSize),
            ) {
                Icon(painterResource(R.drawable.ml_skip_previous), contentDescription = "Previous", modifier = Modifier.size(32.dp))
            }
        }

        Spacer(Modifier.width(8.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(playSize)
                .clip(RoundedCornerShape(roundness))
                .background(buttonColor)
                .clickable(role = Role.Button, onClick = onTogglePlay),
        ) {
            Icon(
                painterResource(playPauseIcon(isPlaying, isEnded)),
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = onButton,
                modifier = Modifier.size(40.dp),
            )
        }

        Spacer(Modifier.width(8.dp))

        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            IconButton(
                onClick = onSkipNext,
                enabled = canSkipNext,
                colors = iconColors,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(sideButtonSize),
            ) {
                Icon(painterResource(R.drawable.ml_skip_next), contentDescription = "Next", modifier = Modifier.size(32.dp))
            }
        }

        if (seekButtons != null) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = seekButtons.onSeekForward,
                    colors = iconColors,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(sideButtonSize),
                ) {
                    Icon(painterResource(seekButtons.forwardIcon), contentDescription = seekButtons.forwardLabel, modifier = Modifier.size(26.dp))
                }
            }
        }

        if (seekButtons == null) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                IconButton(
                    onClick = onToggleLike,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = if (isLiked) MaterialTheme.colorScheme.error else color,
                    ),
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(sideButtonSize),
                ) {
                    Icon(
                        painterResource(if (isLiked) R.drawable.ml_favorite else R.drawable.ml_favorite_border),
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

/** The Classic player's round filled buttons beside the title (share and more), in the theme's
 * primary container colour. */
@Composable
fun ClassicCircleButton(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    color: Color,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * Metrolist's share + like pair beside the title: two connected tonal buttons, the like one filling
 * with the primary colour once liked. [onShareClick] null leaves just the like button.
 */
@Composable
fun PlayerLikeShareButtons(
    isLiked: Boolean,
    onLikeClick: () -> Unit,
    onShareClick: (() -> Unit)?,
    blendWithBackground: Boolean,
    modifier: Modifier = Modifier,
    groupHeight: Dp = 40.dp,
    buttonWidth: Dp = 48.dp,
    iconSize: Dp = 20.dp,
) {
    val shareInteraction = remember { MutableInteractionSource() }
    val likeInteraction = remember { MutableInteractionSource() }
    val shareColors = ToggleButtonDefaults.toggleButtonColors(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    )
    val likeColors = ToggleButtonDefaults.toggleButtonColors(
        containerColor = inactiveControlContainerColor(),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        checkedContainerColor = MaterialTheme.colorScheme.primary,
        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
    )
    val likeIcon = if (isLiked) R.drawable.ml_favorite else R.drawable.ml_favorite_border
    // A Material button group, as in Metrolist: the pressed button widens and nudges its
    // neighbour aside.
    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        expandedRatio = 1f,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.height(groupHeight).playerControlBlend(blendWithBackground),
    ) {
        if (onShareClick != null) {
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = false,
                        onCheckedChange = { onShareClick() },
                        shapes = ButtonGroupDefaults.connectedLeadingButtonShapes().withStaticCorners(),
                        contentPadding = PaddingValues(0.dp),
                        colors = shareColors,
                        interactionSource = shareInteraction,
                        modifier = Modifier
                            .size(width = buttonWidth, height = groupHeight)
                            .animateWidth(shareInteraction, 12.dp),
                    ) {
                        Icon(painterResource(R.drawable.ml_share), contentDescription = "Share", modifier = Modifier.size(iconSize))
                    }
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        leadingIcon = { Icon(painterResource(R.drawable.ml_share), null) },
                        text = { Text("Share") },
                        onClick = {
                            onShareClick()
                            menuState.dismiss()
                        },
                    )
                },
            )
        }
        customItem(
            buttonGroupContent = {
                ToggleButton(
                    checked = isLiked,
                    onCheckedChange = { onLikeClick() },
                    shapes = if (onShareClick != null) {
                        ButtonGroupDefaults.connectedTrailingButtonShapes().withStaticCorners()
                    } else {
                        ToggleButtonDefaults.shapesFor(groupHeight)
                    },
                    contentPadding = PaddingValues(0.dp),
                    colors = likeColors,
                    interactionSource = likeInteraction,
                    modifier = Modifier
                        .size(width = buttonWidth, height = groupHeight)
                        .animateWidth(likeInteraction, 12.dp),
                ) {
                    Icon(
                        painterResource(likeIcon),
                        contentDescription = if (isLiked) "Unlike" else "Like",
                        modifier = Modifier.size(iconSize),
                    )
                }
            },
            menuContent = { menuState ->
                DropdownMenuItem(
                    leadingIcon = { Icon(painterResource(likeIcon), null) },
                    text = { Text(if (isLiked) "Unlike" else "Like") },
                    onClick = {
                        onLikeClick()
                        menuState.dismiss()
                    },
                )
            },
        )
    }
}

/** One button of [PlayerBottomControls]' connected group. [text] replaces the icon (the sleep timer's time left). */
private data class BottomAction(
    @DrawableRes val icon: Int,
    val description: String,
    val checked: Boolean,
    val onClick: () -> Unit,
    val text: String? = null,
)

/**
 * Metrolist's bottom row for the Modern and Vintage players: a connected group of queue, sleep
 * timer, shuffle, transcript (Metrolist's lyrics) and repeat toggles, and a round "more" button.
 */
@Composable
fun PlayerBottomControls(
    onOpenQueue: () -> Unit,
    isSleepTimerActive: Boolean,
    sleepTimerLabel: String?,
    onSleepTimerClick: () -> Unit,
    isShuffleOn: Boolean,
    onToggleShuffle: () -> Unit,
    isTranscriptVisible: Boolean,
    onTranscriptClick: (() -> Unit)?,
    repeatMode: Int,
    onToggleRepeat: () -> Unit,
    onMoreClick: () -> Unit,
    blendWithBackground: Boolean,
    modifier: Modifier = Modifier,
    touchTarget: Dp = 40.dp,
) {
    val actions = listOfNotNull(
        BottomAction(R.drawable.ml_queue_music, "Queue", false, onOpenQueue),
        BottomAction(R.drawable.ml_bedtime, "Sleep timer", isSleepTimerActive, onSleepTimerClick, sleepTimerLabel),
        BottomAction(R.drawable.ml_shuffle, "Shuffle", isShuffleOn, onToggleShuffle),
        onTranscriptClick?.let { BottomAction(R.drawable.ml_lyrics, "Transcript", isTranscriptVisible, it) },
        BottomAction(
            if (repeatMode == REPEAT_MODE_ONE) R.drawable.ml_repeat_one else R.drawable.ml_repeat,
            "Repeat",
            repeatMode != REPEAT_MODE_OFF,
            onToggleRepeat,
        ),
    )
    val buttonWidth = touchTarget + 2.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val inactiveContainer = inactiveControlContainerColor()
        val toggleColors = ToggleButtonDefaults.toggleButtonColors(
            containerColor = inactiveContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        )
        // A Material button group, as in Metrolist: pressing one widens it and squeezes the
        // others, a ripple of width through the row.
        ButtonGroup(
            overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
            expandedRatio = 1f,
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f, fill = false)
                .height(touchTarget)
                .playerControlBlend(blendWithBackground),
        ) {
            actions.forEachIndexed { index, action ->
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        val shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            actions.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        }
                        ToggleButton(
                            checked = action.checked,
                            onCheckedChange = { action.onClick() },
                            shapes = shapes.withStaticCorners(),
                            interactionSource = interactionSource,
                            contentPadding = if (action.text != null) PaddingValues(horizontal = 8.dp) else PaddingValues(0.dp),
                            colors = toggleColors,
                            modifier = Modifier
                                .animateWidth(interactionSource, 12.dp)
                                .then(
                                    if (action.text != null) Modifier.widthIn(min = buttonWidth) else Modifier.width(buttonWidth),
                                ),
                        ) {
                            if (action.text != null) {
                                Text(action.text, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            } else {
                                Icon(painterResource(action.icon), contentDescription = action.description, modifier = Modifier.size(24.dp))
                            }
                        }
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    painterResource(action.icon),
                                    contentDescription = null,
                                    tint = if (action.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            text = { Text(action.description) },
                            onClick = {
                                action.onClick()
                                menuState.dismiss()
                            },
                        )
                    },
                )
            }
        }

        FilledTonalIconButton(
            onClick = onMoreClick,
            shapes = IconButtonDefaults.shapes(shape = CircleShape),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = inactiveControlContainerColor(),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier
                .size(touchTarget)
                .playerControlBlend(blendWithBackground),
        ) {
            Icon(painterResource(R.drawable.ml_more_vert), contentDescription = "More options", modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * Metrolist's Classic bottom bar: queue, sleep timer and (when there is one) transcript, as
 * icon + label items that drop their labels when the row is too narrow.
 */
@Composable
fun ClassicBottomBar(
    sleepTimerLabel: String?,
    onQueueClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onTranscriptClick: (() -> Unit)?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val itemCount = if (onTranscriptClick != null) 3 else 2
        val showLabels = maxWidth / itemCount >= 110.dp
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 12.dp),
        ) {
            ClassicBottomBarItem(R.drawable.ml_queue_music, "Queue", showLabels, color, onQueueClick)
            ClassicBottomBarItem(
                R.drawable.ml_bedtime,
                sleepTimerLabel ?: "Sleep timer",
                showLabels || sleepTimerLabel != null,
                color,
                onSleepTimerClick,
            )
            if (onTranscriptClick != null) {
                ClassicBottomBarItem(R.drawable.ml_lyrics, "Transcript", showLabels, color, onTranscriptClick)
            }
        }
    }
}

@Composable
private fun ClassicBottomBarItem(
    @DrawableRes icon: Int,
    label: String,
    showLabel: Boolean,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(painterResource(icon), contentDescription = label, tint = color, modifier = Modifier.size(20.dp))
        if (showLabel) {
            Spacer(Modifier.width(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
        }
    }
}

/**
 * Metrolist's Gradient / Animated gradient backgrounds: the artwork's [colors] down the screen
 * (cycling slowly when [animate]), under a light dark scrim. Colour changes fade over half a second.
 */
@Composable
fun GradientBackground(
    colors: List<Color>,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    if (colors.isEmpty()) return
    val palette = when {
        colors.size >= 3 -> colors.take(3)
        colors.size == 2 -> listOf(colors[0], colors[1], lerp(colors[1], Color.Black, 0.6f))
        else -> listOf(colors[0], colors[0].copy(alpha = 0.7f), Color.Black)
    }
    val animated = palette.map { animateColorAsState(it, tween(500), label = "gradientStop").value }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            delay(50)
            val now = withFrameMillis { it }
            phase = (phase + (now - last).coerceIn(0L, 100L) * 0.00025f) % animated.size
            last = now
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                if (!animate) {
                    drawRect(Brush.verticalGradient(0f to animated[0], 0.5f to animated[1], 1f to animated[2]))
                } else {
                    val base = phase.toInt()
                    val fraction = phase - base
                    fun at(offset: Int): Color =
                        lerp(animated[(base + offset) % animated.size], animated[(base + offset + 1) % animated.size], fraction)
                    drawRect(Brush.verticalGradient(0f to at(0), 0.5f to at(1), 1f to at(2)))
                }
            }
            .background(Color.Black.copy(alpha = 0.2f)),
    )
}

/** Sleep timer time left as m:ss, for the bottom controls. */
fun Long.toSleepTimerLabel(): String {
    val totalSeconds = (this / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

/** Metrolist keeps its player buttons' corners fixed while pressed (the group's width animation
 * is the press feedback), so the shapes don't also morph. */
private fun ToggleButtonShapes.withStaticCorners(): ToggleButtonShapes =
    copy(pressedShape = shape, checkedShape = shape)
