@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.skintclub.odyssey.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.skintclub.odyssey.LocalDownloadUtil
import com.skintclub.odyssey.R
import com.skintclub.odyssey.playback.ExoDownloadService
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaItem
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.menu.OdysseyPlaylistPickerDialog
import com.skintclub.odyssey.ui.player.rememberEpisodeLiked
import com.skintclub.odyssey.viewmodels.OdysseyViewModel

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
