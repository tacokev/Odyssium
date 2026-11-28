@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.skintclub.odyssey.ui.screens

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import com.skintclub.odyssey.playback.queues.extractAlbumYear
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaItem
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.player.rememberEpisodeLiked
import com.skintclub.odyssey.viewmodels.OdysseyViewModel
import androidx.compose.material3.CircularProgressIndicator
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.skintclub.odyssey.LocalDownloadUtil
import com.skintclub.odyssey.playback.ExoDownloadService
import com.skintclub.odyssey.ui.menu.OdysseyPlaylistPickerDialog

private val CollectionHorizontalPadding = 16.dp
private val InfoCardShape = RoundedCornerShape(20.dp)
private val HeaderButtonHeight = 40.dp

/**
 * An episode page: the cover and the essentials (title, the album as a tappable chip, where the
 * episode sits in it, year and length) centred at the top, then one big Play button with Play
 * next and Like beside it, then "About this episode", the extra details, and the episodes either
 * side of it in its album. Reached from the random-episode button and from an episode's
 * "Details", so both land on the exact same screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OdysseyEpisodeDetailsScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
    albumName: String,
    episodeIndex: Int,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val albums by viewModel.albums.collectAsState()

    val album = albums.find { it.name == albumName } ?: return
    val episode = album.episodes.getOrNull(episodeIndex) ?: return
    val metadata = odysseyEpisodeToMediaMetadata(context, episode)
    val year = extractAlbumYear(episode)
    val contentId = (episode["id"] as? String)?.takeIf { it.isNotBlank() }
    val clubClient = remember { ClubClient(context) }
    var showTitleMenu by remember { mutableStateOf(false) }
    var responseToShow by remember { mutableStateOf<String?>(null) }

    responseToShow?.let { raw ->
        ContentResponseDialog(raw, onDismiss = { responseToShow = null })
    }

    // Opens another episode of this album. From a normal page it replaces this one, so stepping
    // through an album with Next doesn't pile up pages behind it; from the randomizer it's pushed
    // on top so back still returns to the randomizer's picks.
    val openEpisode: (Int) -> Unit = { index ->
        val current = navController.currentBackStackEntry
        val replace = !isRandomizerEntry(current)
        navController.navigate("odyssey_episode/${Uri.encode(album.name)}/$index") {
            if (replace) current?.destination?.id?.let { popUpTo(it) { inclusive = true } }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 56.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CollectionHorizontalPadding)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)),
        ) {
            // Header: cover and the essentials, centred.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    if (metadata.thumbnailUrl != null) {
                        AsyncImage(
                            model = metadata.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Box {
                    Text(
                        text = metadata.title,
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = { if (contentId != null) showTitleMenu = true },
                        ),
                    )
                    DropdownMenu(
                        expanded = showTitleMenu,
                        onDismissRequest = { showTitleMenu = false },
                    ) {
                        // The response the extra details below were parsed from - only
                        // there once they've loaded.
                        val raw = contentId?.let { clubClient.cachedContentDetails(it)?.rawJson }
                        DropdownMenuItem(
                            text = { Text("View response") },
                            enabled = raw != null,
                            onClick = {
                                showTitleMenu = false
                                responseToShow = raw
                            },
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                // The year, then the album beside it in the same plain text style - underlined,
                // since tapping it opens the album.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (year != null) {
                        Text(
                            text = "$year • ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = album.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textDecoration = TextDecoration.Underline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable { navController.navigate("odyssey_album/${Uri.encode(album.name)}") },
                    )
                }

                metadata.duration.takeIf { it > 0 }?.let { seconds ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${(seconds + 59) / 60} min",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            EpisodeHeaderActions(
                onPlay = {
                    playerConnection.playQueue(
                        OdysseyQueue(context = context, episodes = album.episodes, startIndex = episodeIndex),
                    )
                },
                onPlayNext = { playerConnection.playNext(odysseyEpisodeToMediaItem(context, episode)) },
            ) {
                // Download, like and add to playlist.
                EpisodeMoreOptionsButton(viewModel = viewModel, episode = episode)
            }

            OdysseyEpisodeExtraDetails(
                navController = navController,
                contentId = contentId,
                albums = albums,
                description = metadata.description?.takeIf { it.isNotBlank() },
            )

            val previous = album.episodes.getOrNull(episodeIndex - 1)
            val next = album.episodes.getOrNull(episodeIndex + 1)
            if (previous != null || next != null) {
                DetailSectionTitle("More from ${album.name}")
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.clip(InfoCardShape),
                ) {
                    previous?.let { NeighborEpisodeRow("Previous episode", it, R.drawable.ml_skip_previous) { openEpisode(episodeIndex - 1) } }
                    next?.let { NeighborEpisodeRow("Next episode", it, R.drawable.ml_skip_next) { openEpisode(episodeIndex + 1) } }
                }
            }

            Spacer(Modifier.height(24.dp))
        }

        IconButton(
            onClick = navController::navigateUp,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
        ) {
            Icon(
                painterResource(R.drawable.ml_arrow_back),
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** A section heading on the episode page, with the space above it that separates sections. */
@Composable
fun DetailSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMediumEmphasized,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

/** The episode page's actions: Play next and Play as connected expressive buttons, with [trailing]
 * (the more options button) beside them. */
@Composable
private fun EpisodeHeaderActions(
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    trailing: @Composable RowScope.() -> Unit,
) {
    HeaderActionButtons(
        actions = listOf(
            HeaderAction(R.drawable.ml_playlist_play, stringResource(R.string.play_next), onPlayNext),
            HeaderAction(R.drawable.ml_play_arrow, stringResource(R.string.play), onPlay),
        ),
        trailing = trailing,
    )
}

/** The previous or next episode in the album, as a row with its cover: tap to open it. */
@Composable
private fun NeighborEpisodeRow(
    label: String,
    episode: Map<String, Any>,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val metadata = remember(episode) { odysseyEpisodeToMediaMetadata(context, episode) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        AsyncImage(
            model = metadata.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = metadata.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** One of [HeaderActionButtons]' connected buttons. */
data class HeaderAction(
    @DrawableRes val icon: Int,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
)

/**
 * Metrolist's collection header actions: [actions] as connected 40dp buttons that widen as
 * they're pressed (the last is the main one, e.g. Play), with [trailing] small toggles beside them.
 */
@Composable
fun HeaderActionButtons(
    actions: List<HeaderAction>,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ButtonGroup(
            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
            modifier = Modifier.weight(1f),
            expandedRatio = 1f,
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            verticalAlignment = Alignment.CenterVertically,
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
                        Button(
                            onClick = action.onClick,
                            enabled = action.enabled,
                            interactionSource = interactionSource,
                            shapes = ButtonDefaults.shapes(shape = shapes.shape, pressedShape = shapes.shape),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .animateWidth(interactionSource, 12.dp)
                                .height(HeaderButtonHeight),
                        ) {
                            Icon(painterResource(action.icon), null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(action.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    menuContent = {
                        DropdownMenuItem(text = { Text(action.label) }, onClick = action.onClick, enabled = action.enabled)
                    },
                )
            }
        }
        trailing()
    }
}

/** A small 48x40dp toggle for beside [HeaderActionButtons] (like, add to library). */
@Composable
fun HeaderToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    @DrawableRes icon: Int,
    @DrawableRes checkedIcon: Int,
    description: String,
) {
    val shapes = ToggleButtonDefaults.shapesFor(HeaderButtonHeight)
    ToggleButton(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = ToggleButtonShapes(shapes.shape, shapes.shape, shapes.checkedShape),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .height(HeaderButtonHeight)
            .width(48.dp),
    ) {
        Icon(painterResource(if (checked) checkedIcon else icon), contentDescription = description, modifier = Modifier.size(20.dp))
    }
}

/** Metrolist's expandable description: [collapsedMaxLines] lines, then a "Show more" / "Show
 * less" link in the primary colour when the text is longer. */
@Composable
fun ExpandableText(
    text: String,
    collapsedMaxLines: Int = 3,
) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var hasOverflow by remember(text) { mutableStateOf(false) }
    Column(modifier = Modifier.animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedMaxLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) hasOverflow = it.hasVisualOverflow },
        )
        if (hasOverflow || expanded) {
            Text(
                text = if (expanded) "Show less" else "Show more",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clickable { expanded = !expanded },
            )
        }
    }
}

/** A section card in the style of the page's info card, with an optional [title] inside it. */
@Composable
fun ExpressiveCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = InfoCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (title != null) {
                Text(text = title, style = MaterialTheme.typography.titleMediumEmphasized)
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

/** A details page's cover art, fading into the background toward the bottom. Used by the
 * content page (podcasts, articles...). */
@Composable
internal fun DetailsPoster(imageUrl: String?) {
    Box {
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(380.dp)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
        )
    }
}

/** The round back button over a details page's cover art. */
@Composable
internal fun DetailsBackButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.35f),
            contentColor = Color.White,
        ),
        modifier = Modifier
            .padding(12.dp)
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top)),
    ) {
        Icon(
            painter = painterResource(R.drawable.arrow_back),
            contentDescription = null,
        )
    }
}

/** The raw content-detail response, pretty-printed, selectable, and copyable. */
@Composable
internal fun ContentResponseDialog(raw: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val pretty = remember(raw) {
        runCatching { GsonBuilder().setPrettyPrinting().create().toJson(JsonParser.parseString(raw)) }
            .getOrDefault(raw)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Response") },
        text = {
            SelectionContainer {
                Text(
                    text = pretty,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            TextButton(onClick = { clipboard.setText(AnnotatedString(pretty)) }) { Text("Copy") }
        },
    )
}

@Composable
private fun ActionIcon(@DrawableRes id: Int) {
    Icon(painter = painterResource(id), contentDescription = null, modifier = Modifier.size(24.dp))
}

/**
 * The episode page's "More options" button, beside Play next / Play: a menu to download, like
 * or add to a playlist (the same actions as the episode's menu).
 */
@Composable
internal fun EpisodeMoreOptionsButton(
    viewModel: OdysseyViewModel,
    episode: Map<String, Any>,
) {
    val context = LocalContext.current
    val metadata = remember(episode) { odysseyEpisodeToMediaMetadata(context, episode) }
    val episodeId = metadata.id
    val download by LocalDownloadUtil.current.getDownload(episodeId).collectAsState(initial = null)
    val isLiked = rememberEpisodeLiked(viewModel, episodeId)
    var expanded by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var confirmRemoveDownload by remember { mutableStateOf(false) }

    if (showPlaylistPicker) {
        OdysseyPlaylistPickerDialog(
            viewModel = viewModel,
            episodeIds = listOf(episodeId),
            onDismiss = { showPlaylistPicker = false },
            onDone = { showPlaylistPicker = false },
        )
    }

    if (confirmRemoveDownload) {
        AlertDialog(
            onDismissRequest = { confirmRemoveDownload = false },
            title = { Text(stringResource(R.string.remove_download)) },
            text = { Text(metadata.title) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemoveDownload = false
                    DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, episodeId, false)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveDownload = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    Box {
        // Sized and shaped like the small toggles beside the header buttons.
        val shapes = ToggleButtonDefaults.shapesFor(40.dp)
        FilledTonalButton(
            onClick = { expanded = true },
            shapes = ButtonDefaults.shapes(shape = shapes.shape, pressedShape = shapes.pressedShape),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .height(40.dp)
                .width(48.dp),
        ) {
            Icon(painterResource(R.drawable.ml_more_vert), contentDescription = "More options", modifier = Modifier.size(20.dp))
        }

        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            when (download?.state) {
                Download.STATE_COMPLETED -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.downloaded)) },
                    leadingIcon = { ActionIcon(R.drawable.offline) },
                    // A finished download is removed only after a confirm, so a stray tap doesn't lose it.
                    onClick = {
                        expanded = false
                        confirmRemoveDownload = true
                    },
                )

                Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                    val progress = download?.percentDownloaded?.takeIf { it.isFinite() && it >= 0f }?.div(100f)
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.downloading)) },
                        leadingIcon = {
                            if (progress != null) {
                                CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            } else {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        },
                        // Tapping an in-progress download cancels it, as in the episode menu.
                        onClick = {
                            expanded = false
                            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, episodeId, false)
                        },
                    )
                }

                else -> DropdownMenuItem(
                    text = { Text(stringResource(R.string.download)) },
                    leadingIcon = { ActionIcon(R.drawable.download) },
                    onClick = {
                        expanded = false
                        val uri = odysseyEpisodeToMediaItem(context, episode).localConfiguration?.uri ?: return@DropdownMenuItem
                        val request = DownloadRequest
                            .Builder(episodeId, uri)
                            .setCustomCacheKey(episodeId)
                            .setData(metadata.title.toByteArray())
                            .build()
                        DownloadService.sendAddDownload(context, ExoDownloadService::class.java, request, false)
                    },
                )
            }

            DropdownMenuItem(
                text = { Text(stringResource(if (isLiked) R.string.liked else R.string.like)) },
                leadingIcon = { ActionIcon(if (isLiked) R.drawable.favorite else R.drawable.favorite_border) },
                onClick = {
                    expanded = false
                    viewModel.setEpisodeLiked(episodeId, !isLiked)
                },
            )

            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_to_playlist)) },
                leadingIcon = { ActionIcon(R.drawable.playlist_add) },
                onClick = {
                    expanded = false
                    showPlaylistPicker = true
                },
            )
        }
    }
}
