package com.skintclub.odyssey.party

import android.os.Bundle
import androidx.media3.common.MediaItem
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.skintclub.odyssey.club.AIOClient
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.SECRET_EPISODES_TITLE
import com.skintclub.odyssey.club.SecretEpisode
import com.skintclub.odyssey.club.isSecretEpisodeId
import com.skintclub.odyssey.club.parseSecretEpisodePath
import com.skintclub.odyssey.club.secretEpisodeId
import com.skintclub.odyssey.club.secretEpisodeMap
import com.skintclub.odyssey.extensions.toMediaItem
import com.skintclub.odyssey.models.MediaMetadata
import com.skintclub.odyssey.playback.queues.ODYSSEY_GROUPING_ARTIST_ID_PREFIX
import com.skintclub.odyssey.playback.queues.ODYSSEY_RADIO_URI_SCHEME
import kotlinx.coroutines.CancellationException
import timber.log.Timber
import java.io.IOException
import kotlin.math.roundToLong

/** Someone who isn't signed in to the Club can't hear this episode. */
class SignInNeeded : IOException("Sign in to the Club to hear this episode.")

/**
 * [track] for the player, in full. Signed out, that's only possible for a free radio episode:
 * the Club offers a promo in place of anything else, and since it would be cached as the episode
 * itself, that has to be ruled out before the player is given anything.
 */
suspend fun partyMediaItem(clubClient: ClubClient, videos: PartyVideos, track: PartyTrack): MediaItem {
    val secret = isSecretEpisodeId(track.id)
    // The id came from someone else, and is what the player would open.
    if (if (secret) secretPath(track.id) == null else !clubContentId.matches(track.id)) {
        throw IOException("This can't be played here.")
    }
    val item = track.toMediaMetadata().toMediaItem().run {
        val extras = Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply { putBoolean(EXTRA_PARTY, true) }
        buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }
    if (clubClient.isLoggedIn()) return if (!secret && isVideo(clubClient, track.id)) videos.itemFor(item) else item
    // The club has never heard of a secret episode, so it can't be a free one.
    if (secret) throw SignInNeeded()
    try {
        AIOClient.fetchRadioDownloadUrl(track.id)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        throw SignInNeeded()
    }
    return item.buildUpon().setUri("$ODYSSEY_RADIO_URI_SCHEME://${track.id}").build()
}

/** Whether this is a party's rather than from this person's own queue. */
val MediaItem.isPartyItem: Boolean get() = mediaMetadata.extras?.getBoolean(EXTRA_PARTY) == true

val MediaItem.isPartyVideo: Boolean
    get() = isPartyItem && mediaMetadata.mediaType == androidx.media3.common.MediaMetadata.MEDIA_TYPE_VIDEO

private const val EXTRA_PARTY = "party"
private val clubContentId = Regex("[A-Za-z0-9]{15,18}")

/** The path of the secret episode [id], or null if it isn't exactly one. */
private fun secretPath(id: String): String? = parseSecretEpisodePath(id)?.takeIf { secretEpisodeId(it) == id }

/** If it can't be found out, it's taken for an episode, as most are. */
private suspend fun isVideo(clubClient: ClubClient, id: String): Boolean = try {
    clubClient.getContentDetails(id)?.type == "Video"
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Timber.w(e, "Couldn't tell whether $id is a video")
    false
}

/** The episode or video [id] as a party's track, with the same fields the web extension picks. */
suspend fun partyTrack(clubClient: ClubClient, id: String): PartyTrack {
    // All there is to know about a secret episode is in its id, which is also all the others need.
    secretPath(id)?.let { path ->
        val episode = secretEpisodeMap(SecretEpisode(path))
        return PartyTrack(id = id, title = episode["short_name"] as String, artist = SECRET_EPISODES_TITLE, album = SECRET_EPISODES_TITLE)
    }
    val json = clubClient.getContentDetails(id)?.rawJson ?: throw IOException("Couldn't find that episode.")
    val item = JsonParser.parseString(json).asJsonObject
    val found = item.text("id") ?: throw IOException("Couldn't find that episode.")
    if ((item.text("type") ?: "Audio") !in setOf("Audio", "Video")) throw IOException("That isn't an episode or a video.")
    val album = item.text("album_name").orEmpty()
    return PartyTrack(
        id = found,
        title = item.text("short_name") ?: item.text("name") ?: "Episode",
        artist = album.ifEmpty { "Adventures in Odyssey" },
        album = album,
        duration = item.get("media_length")?.takeIf { it.isJsonPrimitive }?.asDouble?.roundToLong() ?: 0,
        thumbnail = listOfNotNull(item.text("thumbnail_medium"), item.text("thumbnail_small"))
            .firstOrNull { it.startsWith("https://") }.orEmpty(),
    )
}

private fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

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
