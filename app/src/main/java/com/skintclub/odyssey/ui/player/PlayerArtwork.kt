package com.skintclub.odyssey.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.skintclub.odyssey.constants.PlayerEpisodeCoverKey
import com.skintclub.odyssey.models.MediaMetadata
import com.skintclub.odyssey.utils.rememberPreference
import com.skintclub.odyssey.viewmodels.OdysseyViewModel

/**
 * The cover the players show for [metadata]: its album's (the episode's thumbnailUrl), or with
 * Settings > Player style > "Episode cover" on, the episode's own one when the club has it.
 */
@Composable
fun rememberPlayerArtworkUrl(
    viewModel: OdysseyViewModel,
    metadata: MediaMetadata?,
): String? {
    val useEpisodeCover by rememberPreference(PlayerEpisodeCoverKey, defaultValue = false)
    val albums by viewModel.albums.collectAsState()
    return remember(metadata?.id, metadata?.thumbnailUrl, useEpisodeCover, albums) {
        metadata?.let {
            if (useEpisodeCover) viewModel.episodeCoverUrl(it.id) ?: it.thumbnailUrl else it.thumbnailUrl
        }
    }
}

/** [rememberPlayerArtworkUrl] for the current episode, provided around the mini player so each
 * of its styles shows the same cover as the expanded player. Null falls back to thumbnailUrl. */
val LocalPlayerArtworkUrl = compositionLocalOf<String?> { null }

/** The cover to draw for [metadata] in the mini player. */
@Composable
fun miniPlayerArtworkUrl(metadata: MediaMetadata?): String? = LocalPlayerArtworkUrl.current ?: metadata?.thumbnailUrl
