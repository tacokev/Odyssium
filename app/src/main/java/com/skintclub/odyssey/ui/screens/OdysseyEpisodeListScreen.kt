package com.skintclub.odyssey.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import com.skintclub.odyssey.club.ClubContent
import com.skintclub.odyssey.club.videoEpisodeMap
import com.skintclub.odyssey.ui.component.shimmer.ListPlaceholder
import com.skintclub.odyssey.ui.utils.coverThumbCacheKey
import androidx.compose.animation.animateContentSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as PlainIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.skintclub.odyssey.LocalDownloadUtil
import com.skintclub.odyssey.LocalPlayerAwareWindowInsets
import com.skintclub.odyssey.LocalPlayerConnection
import com.skintclub.odyssey.R
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubGrouping
import com.skintclub.odyssey.club.videoEpisodeSubtitle
import com.skintclub.odyssey.club.isVideoEpisode
import com.skintclub.odyssey.club.isVideoContent
import com.skintclub.odyssey.club.SECRET_EPISODES_TITLE
import com.skintclub.odyssey.constants.LibraryAlbumsKey
import com.skintclub.odyssey.constants.LibraryGroupingsKey
import com.skintclub.odyssey.constants.ShowEpisodeNumberKey
import com.skintclub.odyssey.constants.ThumbnailCornerRadius
import com.skintclub.odyssey.extensions.togglePlayPause
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaItem
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.component.IconButton
import com.skintclub.odyssey.ui.component.LocalMenuState
import com.skintclub.odyssey.ui.component.MediaMetadataListItem
import com.skintclub.odyssey.ui.menu.OdysseyEpisodeMenu
import com.skintclub.odyssey.ui.menu.OdysseyGroupingMenu
import com.skintclub.odyssey.ui.theme.capsuleColor
import com.skintclub.odyssey.ui.utils.appBarScrollBehavior
import com.skintclub.odyssey.ui.utils.backToMain
import com.skintclub.odyssey.ui.utils.collapsingTopAppBarColors
import com.skintclub.odyssey.ui.video.VideoPlayerActivity
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel

/**
 * Shared episode-list screen for anything that isn't a single album: liked episodes,
 * downloaded episodes, and user playlists. [episodes] can mix content from several albums,
 * so - unlike [OdysseyAlbumScreen], which can assume every episode's position in the list is
 * also its position within one shared album - each item's "Details"/menu navigation resolves
 * its own true (album, index) from [OdysseyViewModel.albums] rather than trusting the list's
 * own index.
 *
 * [grouping] is the real [ClubGrouping] behind this list (an Album or a Playlist) when there
 * is one - it drives the cover/description header and the top bar's menu/liked/downloaded
 * indicators. Liked and Downloaded aren't real groupings, so they pass null and get neither.
 *
 * [episodes] can have videos among them (a playlist's - see [isVideoEpisode]), if [grouping] has
 * them too. They open in the video player, and the queue and downloads leave them out.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun OdysseyEpisodeListScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
    title: String,
    episodes: List<Map<String, Any>>,
    grouping: ClubGrouping? = null,
    /** What the videos among [episodes] play from. */
    videos: List<ClubContent> = grouping?.contentList.orEmpty(),
    /** Secret Episodes only: long-press (or the top bar's share button) selects episodes to
     * share as a share code - see [com.skintclub.odyssey.club.secretShareMessage]. */
    shareSecretEpisodes: Boolean = false,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val scrollBehavior = appBarScrollBehavior()
    val albums by viewModel.albums.collectAsState()
    val showEpisodeNumber by rememberPreference(ShowEpisodeNumberKey, defaultValue = false)
    val audioEpisodes = remember(episodes) { episodes.filterNot(::isVideoEpisode) }
    fun playVideos(startId: String? = null) {
        val playable = videos.filter(::isVideoContent).distinctBy { it.id }
        val index = playable.indexOfFirst { it.id == startId }.coerceAtLeast(0)
        if (playable.isNotEmpty()) context.startActivity(VideoPlayerActivity.intent(context, title, playable, index))
    }
    var libraryAlbums by rememberPreference(LibraryAlbumsKey, defaultValue = emptySet<String>())
    var libraryGroupings by rememberPreference(LibraryGroupingsKey, defaultValue = emptySet<String>())
    val downloads by LocalDownloadUtil.current.downloads.collectAsState()

    // Selecting secret episodes to share. Back leaves selection before leaving the screen.
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(listOf<String>()) }
    fun toggleSelected(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }
    fun endSelection() {
        selecting = false
        selectedIds = emptyList()
    }
    BackHandler(enabled = selecting) { endSelection() }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    if (confirmDeleteSelected) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text(if (count == 1) "Remove 1 secret episode?" else "Remove $count secret episodes?") },
            text = { Text("They'll be removed from Secret Episodes and any playlists, and their downloads deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteSelected = false
                    selectedIds.forEach(viewModel::removeSecretEpisode)
                    endSelection()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }
    val shareSelected: () -> Unit = {
        viewModel.secretShareMessageFor(selectedIds)?.let { message ->
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(send, null))
            endSelection()
        }
    }

    // Maps an episode id to where it really lives, so the "..." menu's "Details"/queue
    // actions land on the same album/episode page regardless of which list you tapped from.
    val episodeLocations = remember(albums) {
        val map = mutableMapOf<String, Pair<String, Int>>()
        albums.forEach { album ->
            album.episodes.forEachIndexed { index, episode ->
                (episode["id"] as? String)?.let { id -> map[id] = album.name to index }
            }
        }
        map
    }

    val groupingDownloads = remember(episodes, downloads) {
        episodes.mapNotNull { episode -> (episode["id"] as? String)?.let { downloads[it] } }
    }
    val anyDownloading = groupingDownloads.any { it.state == Download.STATE_QUEUED || it.state == Download.STATE_DOWNLOADING }
    val anyDownloaded = groupingDownloads.any { it.state == Download.STATE_COMPLETED }
    val downloadingProgress = remember(groupingDownloads) {
        groupingDownloads
            .filter { it.state == Download.STATE_QUEUED || it.state == Download.STATE_DOWNLOADING }
            .mapNotNull { it.percentDownloaded.takeIf { p -> p.isFinite() && p >= 0f } }
            .takeIf { it.isNotEmpty() }
            ?.let { (it.average() / 100.0).toFloat() }
    }

    val isRefreshing by viewModel.isRefreshing.collectAsState()
    if (episodes.isEmpty() && isRefreshing) {
        // Still on the first load: rows shaped like the episodes that are coming.
        ListPlaceholder(
            contentPadding = LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                .asPaddingValues(),
        )
    } else if (episodes.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Vertical)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Nothing here yet.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
    }

    LazyColumn(
        contentPadding =
            LocalPlayerAwareWindowInsets.current
                .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top + WindowInsetsSides.Bottom)
                .asPaddingValues(),
        // The top inset is content padding (not a modifier) so the list scrolls up under the
        // top bar - otherwise the bar sliding away would leave an empty strip behind.
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
    ) {
        if (grouping != null) {
            val description = grouping.fullDescription?.takeIf { it.isNotBlank() }
                ?: grouping.description?.takeIf { it.isNotBlank() }
            if (!grouping.imageUrl.isNullOrBlank() || description != null) {
                item {
                    Column(modifier = Modifier.padding(12.dp)) {
                        if (!grouping.imageUrl.isNullOrBlank()) {
                            val coverRequest = remember(grouping.imageUrl) {
                                ImageRequest.Builder(context)
                                    .data(grouping.imageUrl)
                                    // The grid tile's cover is already in memory: show it at
                                    // once while the full-size one loads.
                                    .placeholderMemoryCacheKey(coverThumbCacheKey(grouping.imageUrl))
                                    .build()
                            }
                            AsyncImage(
                                model = coverRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(ThumbnailCornerRadius)),
                            )
                            if (description != null) Spacer(Modifier.height(12.dp))
                        }
                        if (description != null) {
                            ExpandableDescription(description)
                        }
                    }
                }
            }
        }

        item {
            val playAll = {
                if (audioEpisodes.isEmpty()) {
                    playVideos()
                } else {
                    playerConnection.playQueue(OdysseyQueue(context = context, episodes = audioEpisodes, startIndex = 0))
                }
            }
            val queueAll = {
                playerConnection.addToQueue(items = audioEpisodes.map { odysseyEpisodeToMediaItem(context, it) })
            }
            // Same buttons as the episode page, with a small add-to-library toggle on albums,
            // series and collections.
            HeaderActionButtons(
                actions = listOf(
                    HeaderAction(R.drawable.ml_queue_add, stringResource(R.string.add_to_queue), queueAll, audioEpisodes.isNotEmpty()),
                    HeaderAction(R.drawable.ml_play_arrow, stringResource(R.string.play), playAll, episodes.isNotEmpty()),
                ),
                modifier = Modifier.padding(12.dp),
            ) {
                val isAlbum = grouping?.type == "Album"
                if (grouping != null && (isAlbum || grouping.type == ClubClient.SERIES_TYPE || grouping.type == ClubClient.COLLECTION_TYPE)) {
                    val inLibrary = if (isAlbum) grouping.name in libraryAlbums else grouping.id in libraryGroupings
                    HeaderToggleButton(
                        checked = inLibrary,
                        onCheckedChange = {
                            if (isAlbum) {
                                libraryAlbums = if (inLibrary) libraryAlbums - grouping.name else libraryAlbums + grouping.name
                            } else {
                                libraryGroupings = if (inLibrary) libraryGroupings - grouping.id else libraryGroupings + grouping.id
                            }
                        },
                        icon = R.drawable.ml_library_add,
                        checkedIcon = R.drawable.ml_library_add_check,
                        description = if (inLibrary) "Remove from library" else "Add to library",
                    )
                }
            }
        }

        itemsIndexed(
            items = episodes,
            key = { index, episode -> (episode["id"] as? String) ?: (episode["download_url"] as? String) ?: index },
        ) { index, episode ->
            val metadata = remember(episode, showEpisodeNumber) {
                odysseyEpisodeToMediaMetadata(context, episode, showEpisodeNumber)
            }
            val location = episodeLocations[episode["id"] as? String]
            val isVideo = isVideoEpisode(episode)

            MediaMetadataListItem(
                mediaMetadata = metadata,
                isActive = mediaMetadata?.id == metadata.id,
                isPlaying = isPlaying,
                subtitle = if (isVideo) videoEpisodeSubtitle(episode) else null,
                thumbnailOverlay = {
                    if (isVideo) {
                        Icon(
                            painter = painterResource(R.drawable.play),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(4.dp)
                                .size(16.dp),
                        )
                    }
                },
                trailingContent = {
                    if (selecting && !isVideo) {
                        val id = episode["id"] as? String
                        Checkbox(
                            checked = id != null && id in selectedIds,
                            onCheckedChange = { if (id != null) toggleSelected(id) },
                        )
                        return@MediaMetadataListItem
                    }
                    val episodeDownload = (episode["id"] as? String)?.let { downloads[it] }
                    when (episodeDownload?.state) {
                        Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                            val progress = episodeDownload.percentDownloaded
                                .takeIf { it.isFinite() && it >= 0f }
                                ?.div(100f)
                            if (progress != null) {
                                CircularProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier.padding(end = 8.dp).size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(end = 8.dp).size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            }
                        }

                        Download.STATE_COMPLETED -> {
                            Icon(
                                painter = painterResource(R.drawable.offline),
                                contentDescription = null,
                                modifier = Modifier.padding(end = 8.dp).size(20.dp),
                            )
                        }

                        else -> {}
                    }
                    if (episode["is_bookmarked"] == true) {
                        Icon(
                            painter = painterResource(R.drawable.favorite),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(end = 8.dp).size(20.dp),
                        )
                    }
                    // The menu is the audio player's; a video's actions are in the video player.
                    if (isVideo) return@MediaMetadataListItem
                    PlainIconButton(
                        onClick = {
                            menuState.show {
                                OdysseyEpisodeMenu(
                                    navController = navController,
                                    viewModel = viewModel,
                                    mediaMetadata = metadata,
                                    mediaItem = odysseyEpisodeToMediaItem(context, episode),
                                    albumName = location?.first,
                                    episodeIndex = location?.second ?: index,
                                    isLiked = episode["is_bookmarked"] == true,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null,
                        )
                    }
                },
                modifier =
                    Modifier.animateItem()
                        .fillMaxWidth()
                        .then(
                            if (selecting && (episode["id"] as? String) in selectedIds) {
                                Modifier.background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f))
                            } else {
                                Modifier
                            },
                        )
                        .combinedClickable(
                            onClick = {
                                val id = episode["id"] as? String
                                if (selecting) {
                                    if (id != null) toggleSelected(id)
                                } else if (isVideo) {
                                    playVideos(id)
                                } else if (mediaMetadata?.id == metadata.id) {
                                    playerConnection.player.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        OdysseyQueue(
                                            context = context,
                                            episodes = audioEpisodes,
                                            startIndex = audioEpisodes.indexOf(episode),
                                        ),
                                    )
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val id = episode["id"] as? String
                                if (shareSecretEpisodes && id != null) {
                                    selecting = true
                                    if (id !in selectedIds) selectedIds = selectedIds + id
                                }
                            },
                        ),
            )
        }
    }

    if (selecting) {
        val allIds = episodes.mapNotNull { it["id"] as? String }
        TopAppBar(
            title = { Text(if (selectedIds.isEmpty()) "Select episodes" else "${selectedIds.size} selected") },
            scrollBehavior = scrollBehavior,
            colors = collapsingTopAppBarColors(),
            navigationIcon = {
                PlainIconButton(onClick = ::endSelection) {
                    Icon(painterResource(R.drawable.close), contentDescription = null)
                }
            },
            actions = {
                PlainIconButton(
                    onClick = { selectedIds = if (selectedIds.size == allIds.size) emptyList() else allIds },
                ) {
                    Icon(painterResource(R.drawable.select_all), contentDescription = null)
                }
                PlainIconButton(onClick = { confirmDeleteSelected = true }, enabled = selectedIds.isNotEmpty()) {
                    Icon(painterResource(R.drawable.delete), contentDescription = stringResource(R.string.delete))
                }
                PlainIconButton(onClick = shareSelected, enabled = selectedIds.isNotEmpty()) {
                    Icon(painterResource(R.drawable.share), contentDescription = stringResource(R.string.share))
                }
            },
        )
        return
    }

    TopAppBar(
        title = { Text(title) },
        scrollBehavior = scrollBehavior,
        colors = collapsingTopAppBarColors(),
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
        actions = {
            if (shareSecretEpisodes && episodes.isNotEmpty()) {
                PlainIconButton(onClick = { selecting = true }) {
                    Icon(painterResource(R.drawable.check_box), contentDescription = "Select")
                }
            }
            if (grouping != null) {
                // Groupings can't be liked themselves - only their episodes can - so this is
                // download-only, and only when something in the grouping actually is
                // downloading/downloaded (not just because the grouping exists).
                if (anyDownloading) {
                    if (downloadingProgress != null) {
                        CircularProgressIndicator(
                            progress = { downloadingProgress },
                            modifier = Modifier.padding(horizontal = 4.dp).size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(horizontal = 4.dp).size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                } else if (anyDownloaded) {
                    Icon(
                        painter = painterResource(R.drawable.offline),
                        contentDescription = null,
                        modifier = Modifier.padding(horizontal = 4.dp).size(20.dp),
                    )
                }
                PlainIconButton(
                    onClick = {
                        menuState.show {
                            OdysseyGroupingMenu(
                                navController = navController,
                                viewModel = viewModel,
                                grouping = grouping,
                                episodes = episodes,
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                    )
                }
            }
        },
    )
}

/** All bookmarked episodes across every album, newest-loaded-album-first (the same order
 * [OdysseyViewModel.albums] already sorts albums in). */
@Composable
fun OdysseyLikedScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val albums by viewModel.albums.collectAsState()
    val secretEpisodes by viewModel.secretEpisodes.collectAsState()
    val episodes = remember(albums, secretEpisodes) {
        (albums.flatMap { it.episodes } + secretEpisodes).filter { it["is_bookmarked"] == true }
    }
    val allVideos by viewModel.allVideos.collectAsState()
    val videos = remember(allVideos) { allVideos.filter { it.isBookmarked } }
    OdysseyEpisodeListScreen(navController, viewModel, "Liked", withVideos(episodes, videos), videos = videos)
}

/** Every episode with a completed local download. */
@Composable
fun OdysseyDownloadedScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val albums by viewModel.albums.collectAsState()
    val secretEpisodes by viewModel.secretEpisodes.collectAsState()
    val downloads by LocalDownloadUtil.current.downloads.collectAsState()
    val episodes = remember(albums, secretEpisodes, downloads) {
        (albums.flatMap { it.episodes } + secretEpisodes).filter { episode ->
            val id = episode["id"] as? String
            id != null && downloads[id]?.state == Download.STATE_COMPLETED
        }
    }
    val allVideos by viewModel.allVideos.collectAsState()
    val videos = remember(allVideos, downloads) { allVideos.filter { downloads[it.id]?.state == Download.STATE_COMPLETED } }
    OdysseyEpisodeListScreen(navController, viewModel, "Downloaded", withVideos(episodes, videos), videos = videos)
}

/** [episodes], then [videos] - each once, as a video, even if an album has it as an episode too. */
@Composable
private fun withVideos(episodes: List<Map<String, Any>>, videos: List<ClubContent>): List<Map<String, Any>> =
    remember(episodes, videos) {
        val ids = videos.mapTo(HashSet()) { it.id }
        episodes.filterNot { it["id"] in ids } + videos.map(::videoEpisodeMap)
    }

/** A user's own playlist, sourced from the cached content groupings rather than
 * [OdysseyViewModel.albums] since a playlist isn't an album. Any secret episodes added to it on
 * this device (the club never hears about those) follow the club's own content. */
@Composable
fun OdysseyPlaylistScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
    playlistId: String,
) {
    val context = LocalContext.current
    val clubClient = remember { ClubClient(context) }
    val groupings by viewModel.groupings.collectAsState()
    val grouping = remember(groupings, playlistId) { groupings.firstOrNull { it.id == playlistId } }
    val secretState by viewModel.secretEpisodesState.collectAsState()
    val episodes = remember(groupings, secretState, playlistId) {
        clubClient.playlistEpisodesFrom(groupings, playlistId, includeVideos = true) + viewModel.secretEpisodesInPlaylist(secretState, playlistId)
    }
    OdysseyEpisodeListScreen(navController, viewModel, grouping?.name ?: "Playlist", episodes, grouping)
}

/** The locally-added secret episodes (see [com.skintclub.odyssey.club.SecretEpisodesStore]), in number order. */
@Composable
fun OdysseySecretEpisodesScreen(
    navController: NavController,
    viewModel: OdysseyViewModel,
) {
    val secretEpisodes by viewModel.secretEpisodes.collectAsState()
    OdysseyEpisodeListScreen(navController, viewModel, SECRET_EPISODES_TITLE, secretEpisodes, shareSecretEpisodes = true)
}

/** A description (a grouping's, or an episode's devotional) as a capsule: clamped to [collapsedLines] with a
 * chevron, tapping it expands to the full text (and back). A description that already fits
 * gets neither the chevron nor the tap target. */
@Composable
fun ExpandableDescription(description: String, collapsedLines: Int = COLLAPSED_DESCRIPTION_LINES) {
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    // Latched from the collapsed layout: once expanded the text no longer overflows, but it
    // still needs the chevron to collapse again.
    var canExpand by remember(description) { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.capsuleColor)
            .then(if (canExpand) Modifier.clickable { expanded = !expanded } else Modifier)
            .animateContentSize()
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = if (canExpand) 8.dp else 16.dp),
    ) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (!expanded && result.hasVisualOverflow) canExpand = true
            },
            modifier = Modifier.weight(1f),
        )
        if (canExpand) {
            Icon(
                painter = painterResource(if (expanded) R.drawable.expand_less else R.drawable.expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

private const val COLLAPSED_DESCRIPTION_LINES = 3
