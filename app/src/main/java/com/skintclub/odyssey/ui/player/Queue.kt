@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.skintclub.odyssey.ui.player

import android.annotation.SuppressLint
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.constants.QueueEditLockKey
import com.skintclub.odyssey.extensions.metadata
import com.skintclub.odyssey.extensions.move
import com.skintclub.odyssey.extensions.togglePlayPause
import com.skintclub.odyssey.extensions.toggleRepeatMode
import com.skintclub.odyssey.models.MediaMetadata
import com.skintclub.odyssey.ui.component.BottomSheet
import com.skintclub.odyssey.ui.component.BottomSheetState
import com.skintclub.odyssey.ui.component.LocalMenuState
import com.skintclub.odyssey.ui.menu.PlayerMenu
import com.skintclub.odyssey.utils.makeTimeString
import com.skintclub.odyssey.utils.rememberPreference
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/*
 * The queue, laid out as Metrolist's (GPL-3.0): a header card with the queue's name, size and
 * lock, a "Queue" heading, rounded rows (the playing one swelling into a pill with a spinning
 * cookie-shaped cover), swipe either way to remove, and a floating toolbar of sleep timer,
 * shuffle and repeat beside a collapse button.
 */

private val queueHorizontalInset = 12.dp
private val queueItemGap = 4.dp
private val queueItemShape = RoundedCornerShape(12.dp)

@SuppressLint("UnrememberedMutableState")
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Queue(
    state: BottomSheetState,
    playerBottomSheetState: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    backgroundColor: Color,
    onBackgroundColor: Color,
    // What shows in the sheet's peek at the bottom of the player (Metrolist's button row); just
    // a pull-up arrow when null.
    peekContent: (@Composable () -> Unit)? = null,
    isSleepTimerActive: Boolean = false,
    onSleepTimerClick: () -> Unit = {},
) {
    val resources = LocalResources.current
    val menuState = LocalMenuState.current

    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()
    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsState()

    val selectedSongs = remember { mutableStateListOf<MediaMetadata>() }
    var selection by remember { mutableStateOf(false) }
    var lockedByChoice by rememberPreference(QueueEditLockKey, defaultValue = false)
    // A listening party's queue is the host's, and isn't this one.
    val inParty by playerConnection.service.partyActive.collectAsState()
    val locked = lockedByChoice || inParty

    val snackbarHostState = remember { SnackbarHostState() }
    var dismissJob: Job? by remember { mutableStateOf(null) }
    val navigationBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BottomSheet(
        state = state,
        brushBackgroundColor = Brush.verticalGradient(listOf(Color.Unspecified, Color.Unspecified)),
        modifier = modifier,
        collapsedContent = {
            if (peekContent != null) {
                Box(
                    contentAlignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                        ),
                ) {
                    peekContent()
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(
                            WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                        ),
                ) {
                    IconButton(onClick = { state.expandSoft() }) {
                        Icon(painterResource(R.drawable.expand_less), tint = onBackgroundColor, contentDescription = null)
                    }
                }
            }
        },
    ) {
        val queueTitle by playerConnection.queueTitle.collectAsState()
        val queueWindows by playerConnection.queueWindows.collectAsState()
        val mutableQueueWindows = remember { mutableStateListOf<Timeline.Window>() }
        val queueLength = remember(queueWindows) { queueWindows.sumOf { it.mediaItem.metadata?.duration ?: 0 } }
        val coroutineScope = rememberCoroutineScope()

        // The "Queue" heading is the list's first item.
        val headerItems = 1
        val lazyListState = rememberLazyListState()
        var dragStartQueueIndex by remember { mutableIntStateOf(-1) }
        val reorderableState =
            rememberReorderableLazyListState(lazyListState) { from, to ->
                if (to.index >= headerItems && from.index >= headerItems) {
                    mutableQueueWindows.move(from.index - headerItems, to.index - headerItems)
                }
            }

        LaunchedEffect(queueWindows) {
            mutableQueueWindows.apply {
                clear()
                addAll(queueWindows)
            }
        }
        LaunchedEffect(mutableQueueWindows) {
            if (currentWindowIndex != -1) lazyListState.scrollToItem(currentWindowIndex + headerItems)
        }

        val removeWindow: (Timeline.Window) -> Unit = { window ->
            playerConnection.player.removeMediaItem(window.firstPeriodIndex)
            dismissJob?.cancel()
            dismissJob = coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = resources.getString(R.string.removed_song_from_playlist, window.mediaItem.metadata?.title),
                    actionLabel = resources.getString(R.string.undo),
                    duration = SnackbarDuration.Short,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    playerConnection.player.addMediaItem(window.mediaItem)
                    playerConnection.player.moveMediaItem(mutableQueueWindows.size, window.firstPeriodIndex)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backgroundColor),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) {
                BottomSheetDefaults.DragHandle(modifier = Modifier.align(Alignment.CenterHorizontally))

                QueueHeader(
                    title = queueTitle?.takeIf { it.isNotBlank() } ?: "Up next",
                    subtitle = "${queueWindows.size} ${if (queueWindows.size == 1) "episode" else "episodes"} · " +
                        makeTimeString(queueLength * 1000L),
                    selectedCount = if (selection) selectedSongs.size else 0,
                    selecting = selection,
                    allSelected = selection && selectedSongs.size == mutableQueueWindows.size && selectedSongs.isNotEmpty(),
                    onSelectAll = { all ->
                        selectedSongs.clear()
                        if (all) selectedSongs.addAll(queueWindows.mapNotNull { it.mediaItem.metadata })
                    },
                    onStartSelection = { selection = !inParty },
                    onClearSelection = {
                        selection = false
                        selectedSongs.clear()
                    },
                    isUnlocked = !locked,
                    onUnlockedChange = { lockedByChoice = !it },
                )

                Spacer(Modifier.height(queueItemGap))

                Box(
                    modifier = Modifier
                        .padding(horizontal = queueHorizontalInset)
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(queueItemShape),
                ) {
                    LazyColumn(
                        state = lazyListState,
                        verticalArrangement = Arrangement.spacedBy(queueItemGap),
                        contentPadding = PaddingValues(bottom = navigationBarBottomPadding + 95.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(state.preUpPostDownNestedScrollConnection),
                    ) {
                        item(key = "queue-heading") {
                            QueueSectionHeading("Queue")
                        }

                        itemsIndexed(
                            items = mutableQueueWindows,
                            key = { _, item -> item.uid.hashCode() },
                        ) { index, window ->
                            val metadata = window.mediaItem.metadata ?: return@itemsIndexed
                            ReorderableItem(reorderableState, key = window.uid.hashCode()) { isDragging ->
                                val currentWindow by rememberUpdatedState(window)
                                val isActive = index == currentWindowIndex
                                val isSelected = selection && metadata in selectedSongs
                                val dragModifier =
                                    if (!locked && !selection) {
                                        Modifier.draggableHandle(
                                            onDragStarted = {
                                                dragStartQueueIndex = mutableQueueWindows.indexOfFirst { it.uid == window.uid }
                                            },
                                            onDragStopped = {
                                                val toQueueIndex = mutableQueueWindows.indexOfFirst { it.uid == window.uid }
                                                if (dragStartQueueIndex != -1 && toQueueIndex != -1 && dragStartQueueIndex != toQueueIndex) {
                                                    if (!playerConnection.player.shuffleModeEnabled) {
                                                        playerConnection.player.moveMediaItem(dragStartQueueIndex, toQueueIndex)
                                                    } else {
                                                        playerConnection.service.player.setShuffleOrder(
                                                            DefaultShuffleOrder(
                                                                queueWindows
                                                                    .map { it.firstPeriodIndex }
                                                                    .toMutableList()
                                                                    .move(dragStartQueueIndex, toQueueIndex)
                                                                    .toIntArray(),
                                                                System.currentTimeMillis(),
                                                            ),
                                                        )
                                                    }
                                                }
                                                dragStartQueueIndex = -1
                                            },
                                        )
                                    } else {
                                        Modifier
                                    }
                                val openMenu = {
                                    menuState.show {
                                        PlayerMenu(
                                            mediaMetadata = metadata,
                                            navController = navController,
                                            playerBottomSheetState = playerBottomSheetState,
                                            isQueueTrigger = true,
                                            onShowDetailsDialog = {},
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                }
                                QueueSwipeToDismissBox(
                                    enabled = !locked && !selection && !isDragging,
                                    onDismiss = { removeWindow(currentWindow) },
                                ) {
                                    QueueTrackItem(
                                        metadata = metadata,
                                        isActive = isActive,
                                        isPlaying = isActive && isPlaying,
                                        isSelected = isSelected,
                                        isMoving = isDragging,
                                        showSelectionCheckbox = selection,
                                        showReorderHandle = !locked && !selection,
                                        dragHandleModifier = dragModifier,
                                        onClick = {
                                            if (selection) {
                                                if (metadata in selectedSongs) selectedSongs.remove(metadata) else selectedSongs.add(metadata)
                                            } else if (isActive) {
                                                playerConnection.player.togglePlayPause()
                                            } else {
                                                playerConnection.player.seekToDefaultPosition(window.firstPeriodIndex)
                                                playerConnection.player.playWhenReady = true
                                            }
                                        },
                                        onLongClick = openMenu,
                                        onMoreClick = openMenu,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            QueueBottomToolbar(
                isSleepTimerActive = isSleepTimerActive,
                isShuffleOn = shuffleModeEnabled,
                repeatMode = repeatMode,
                selecting = selection,
                canRemoveSelected = selectedSongs.isNotEmpty(),
                onSleepTimerClick = onSleepTimerClick,
                onToggleShuffle = { playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled },
                onCycleRepeat = playerConnection.player::toggleRepeatMode,
                onRemoveSelected = {
                    // Remove from the end so earlier indices stay valid.
                    mutableQueueWindows
                        .filter { it.mediaItem.metadata in selectedSongs }
                        .sortedByDescending { it.firstPeriodIndex }
                        .forEach { playerConnection.player.removeMediaItem(it.firstPeriodIndex) }
                    selectedSongs.clear()
                    selection = false
                },
                onCollapse = { state.collapseSoft() },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navigationBarBottomPadding + 6.dp),
            )

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navigationBarBottomPadding + 84.dp),
            )
        }
    }
}

@Composable
private fun QueueSectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge.copy(
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 28.sp,
            letterSpacing = 0.sp,
        ),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

/** Metrolist's queue header card: the queue's name and size, or the selection count with select-all and close. */
@Composable
private fun QueueHeader(
    title: String,
    subtitle: String,
    selectedCount: Int,
    selecting: Boolean,
    allSelected: Boolean,
    onSelectAll: (Boolean) -> Unit,
    onStartSelection: () -> Unit,
    onClearSelection: () -> Unit,
    isUnlocked: Boolean,
    onUnlockedChange: (Boolean) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = queueItemShape,
        modifier = Modifier
            .padding(horizontal = queueHorizontalInset)
            .fillMaxWidth()
            .heightIn(min = 64.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (selecting) "$selectedCount selected" else title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 28.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!selecting) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp,
                            letterSpacing = 0.5.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }

            if (selecting) {
                Checkbox(checked = allSelected, onCheckedChange = onSelectAll)
                Surface(shape = RoundedCornerShape(100.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    IconButton(onClick = onClearSelection, modifier = Modifier.size(48.dp), shapes = IconButtonDefaults.shapes()) {
                        Icon(
                            painterResource(R.drawable.close),
                            contentDescription = "Clear selection",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            } else {
                IconButton(onClick = onStartSelection, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.select), contentDescription = "Select")
                }
                FilledTonalIconToggleButton(
                    checked = isUnlocked,
                    onCheckedChange = onUnlockedChange,
                    modifier = Modifier.size(48.dp),
                    shapes = IconButtonDefaults.toggleableShapes(),
                ) {
                    Icon(
                        painterResource(if (isUnlocked) R.drawable.lock_open else R.drawable.lock),
                        contentDescription = if (isUnlocked) "Lock queue" else "Unlock queue",
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/** Swipe a row either way to remove it, over Metrolist's red delete background. */
@Composable
private fun QueueSwipeToDismissBox(
    enabled: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val isThresholdReached = dismissState.targetValue != SwipeToDismissBoxValue.Settled
    val backgroundColor by animateColorAsState(
        if (isThresholdReached) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "swipeBackgroundColor",
    )
    val iconColor by animateColorAsState(
        if (isThresholdReached) {
            MaterialTheme.colorScheme.onErrorContainer
        } else {
            MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
        },
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "swipeIconColor",
    )
    val iconScale by animateFloatAsState(
        if (isThresholdReached) 1.2f else 0.9f,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "swipeIconScale",
    )

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.clip(queueItemShape),
        backgroundContent = {
            val direction = dismissState.dismissDirection
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (direction == SwipeToDismissBoxValue.Settled) Color.Transparent else backgroundColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                    SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                    SwipeToDismissBoxValue.Settled -> Alignment.Center
                },
            ) {
                if (direction != SwipeToDismissBoxValue.Settled) {
                    Icon(
                        painterResource(R.drawable.delete),
                        contentDescription = "Remove",
                        tint = iconColor,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    )
                }
            }
        },
        enableDismissFromStartToEnd = enabled,
        enableDismissFromEndToStart = enabled,
        gesturesEnabled = enabled,
        onDismiss = { onDismiss() },
    ) {
        content()
    }
}

/** A Metrolist queue row. The playing one turns into a primary-container pill and its cover into
 * a cookie shape that slowly spins while playing. */
@Composable
private fun QueueTrackItem(
    metadata: MediaMetadata,
    isActive: Boolean,
    isPlaying: Boolean,
    isSelected: Boolean,
    isMoving: Boolean,
    showSelectionCheckbox: Boolean,
    showReorderHandle: Boolean,
    dragHandleModifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val highlight by animateFloatAsState(
        if (isActive) 1f else 0f,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "queueCurrentShape",
    )
    val shape = RoundedCornerShape(
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float =
                lerp(
                    queueItemShape.topStart.toPx(shapeSize, density),
                    CircleShape.topStart.toPx(shapeSize, density),
                    highlight.coerceIn(0f, 1f),
                )
        },
    )
    val colorProgress by animateFloatAsState(
        if (isActive) 1f else 0f,
        MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "currentSongColors",
    )
    val scheme = MaterialTheme.colorScheme
    val baseContainer = if (isSelected || isMoving) scheme.primaryContainer else scheme.surfaceContainer
    val baseContent = if (isSelected || isMoving) scheme.onPrimaryContainer else scheme.onSurface
    val baseSubtitle = if (isSelected || isMoving) scheme.onPrimaryContainer else scheme.secondary
    val container = lerp(baseContainer, scheme.primaryContainer, colorProgress)
    val content = lerp(baseContent, scheme.onPrimaryContainer, colorProgress)
    val subtitle = lerp(baseSubtitle, scheme.onPrimaryContainer, colorProgress)

    val artworkShape = animatedCurrentArtworkShape(isActive, RoundedCornerShape(6.dp))
    val artworkRotation by rememberArtworkRotation(spinning = isPlaying, enabled = isActive)

    Surface(
        color = container,
        contentColor = content,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showReorderHandle) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = dragHandleModifier.size(36.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.drag_handle),
                        contentDescription = "Reorder",
                        tint = if (isActive) content else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer { rotationZ = artworkRotation }
                    .clip(artworkShape)
                    .background(scheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (metadata.thumbnailUrl != null) {
                    AsyncImage(
                        model = metadata.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = -artworkRotation },
                    )
                } else {
                    Icon(painterResource(R.drawable.music_note), contentDescription = null, tint = scheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    text = metadata.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                        letterSpacing = 0.15.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = content,
                )
                Text(
                    text = listOf(
                        metadata.artists.joinToString { it.name },
                        if (metadata.duration > 0) makeTimeString(metadata.duration * 1000L) else "",
                    ).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 18.sp,
                        letterSpacing = 0.1.sp,
                    ),
                    color = subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (showSelectionCheckbox) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Checkbox(checked = isSelected, onCheckedChange = null)
                }
            } else {
                IconButton(onClick = onMoreClick, modifier = Modifier.size(40.dp), shapes = IconButtonDefaults.shapes()) {
                    Icon(
                        painterResource(R.drawable.ml_more_vert),
                        contentDescription = "More options",
                        tint = if (isActive || isSelected || isMoving) content else scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** Metrolist's floating queue toolbar: a pill of sleep timer / shuffle / repeat (or, while
 * selecting, remove) beside a collapse button. */
@Composable
private fun QueueBottomToolbar(
    isSleepTimerActive: Boolean,
    isShuffleOn: Boolean,
    repeatMode: Int,
    selecting: Boolean,
    canRemoveSelected: Boolean,
    onSleepTimerClick: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onRemoveSelected: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier.width(240.dp).height(72.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.width(176.dp).height(72.dp),
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = if (selecting) Arrangement.Center else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selecting) {
                    ToolbarIcon(R.drawable.delete, "Remove from queue", onSurface, onRemoveSelected, enabled = canRemoveSelected)
                } else {
                    ToolbarIcon(R.drawable.ml_bedtime, "Sleep timer", if (isSleepTimerActive) primary else onSurface, onSleepTimerClick)
                    ToolbarIcon(R.drawable.ml_shuffle, "Shuffle", if (isShuffleOn) primary else onSurface, onToggleShuffle)
                    ToolbarIcon(
                        if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ml_repeat_one else R.drawable.ml_repeat,
                        "Repeat",
                        if (repeatMode == Player.REPEAT_MODE_OFF) onSurface else primary,
                        onCycleRepeat,
                    )
                }
            }
        }

        Surface(
            onClick = onCollapse,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.tertiaryFixedDim.copy(alpha = 0.85f),
            contentColor = MaterialTheme.colorScheme.onTertiaryFixedVariant,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ml_keyboard_arrow_down), contentDescription = "Collapse", modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun ToolbarIcon(
    @DrawableRes icon: Int,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
        Icon(painterResource(icon), contentDescription = description, tint = tint)
    }
}

/** Metrolist's current-song cover shape: a rounded square that morphs into a 9-sided cookie. */
@Composable
private fun animatedCurrentArtworkShape(
    isCurrent: Boolean,
    inactiveShape: Shape,
): Shape {
    val progress by animateFloatAsState(
        if (isCurrent) 1f else 0f,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "currentSongArtworkShape",
    )
    val currentShape = MaterialShapes.Cookie9Sided.toShape()
    return remember(progress, inactiveShape, currentShape) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                if (progress <= 0f || size.minDimension <= 0f) return inactiveShape.createOutline(size, layoutDirection, density)
                if (progress >= 1f) return currentShape.createOutline(size, layoutDirection, density)
                val inactiveOutline = inactiveShape.createOutline(size, layoutDirection, density)
                val radius = (inactiveOutline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
                val morph = Morph(
                    RoundedPolygon
                        .rectangle(rounding = CornerRounding((radius * 2f / size.minDimension).coerceIn(0f, 1f)))
                        .normalized(),
                    MaterialShapes.Cookie9Sided,
                )
                return Outline.Generic(
                    morph.toPath(progress).apply { transform(Matrix().apply { scale(size.width, size.height) }) },
                )
            }
        }
    }
}

/** Spins the current cover once every 20 seconds while playing, settling on a symmetric angle when paused. */
@Composable
private fun rememberArtworkRotation(
    spinning: Boolean,
    enabled: Boolean,
): State<Float> {
    val angle = remember { Animatable(0f) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(spinning, enabled) {
        if (!enabled) {
            angle.snapTo(0f)
            return@LaunchedEffect
        }
        if (!spinning) {
            val target = kotlin.math.ceil(angle.value / 40f) * 40f
            if (target != angle.value) angle.animateTo(target, spatial)
            return@LaunchedEffect
        }
        while (true) {
            angle.animateTo(angle.value + 360f, tween(20_000, easing = LinearEasing))
            angle.snapTo(angle.value % 360f)
        }
    }
    return angle.asState()
}
