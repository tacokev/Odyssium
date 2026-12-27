package com.skintclub.odyssey.party

import androidx.media3.common.MediaItem
import com.skintclub.odyssey.club.AIOClient
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.extensions.toMediaItem
import com.skintclub.odyssey.models.MediaMetadata
import com.skintclub.odyssey.playback.queues.ODYSSEY_GROUPING_ARTIST_ID_PREFIX
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_URI_SCHEME
import kotlinx.coroutines.CancellationException
import java.io.IOException

/** Someone who isn't signed in to the Club can't hear this episode. */
class SignInNeeded : IOException("Sign in to the Club to hear this episode.")

/**
 * [track] for the player, in full. Signed out, that's only possible for a free radio episode:
 * the Club offers a promo in place of anything else, and since it would be cached as the episode
 * itself, that has to be ruled out before the player is given anything.
 */
suspend fun partyMediaItem(clubClient: ClubClient, track: PartyTrack): MediaItem {
    val item = track.toMediaMetadata().toMediaItem()
    if (clubClient.isLoggedIn()) return item
    try {
        AIOClient.fetchRadioDownloadUrl(track.id)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        throw SignInNeeded()
    }
    return item.buildUpon().setUri("$ODYSSEY_RADIO_URI_SCHEME://${track.id}").build()
}

private fun PartyTrack.toMediaMetadata(): MediaMetadata {
    val albumName = album.ifEmpty { artist }
    return MediaMetadata(
        id = id,
        title = title,
        artists = listOf(MediaMetadata.Artist(id = "$ODYSSEY_GROUPING_ARTIST_ID_PREFIX$albumName", name = albumName)),
        duration = -1,
        thumbnailUrl = thumbnail.takeIf { it.startsWith("https://") },
        album = MediaMetadata.Album(id = albumName, title = albumName),
    )
}
