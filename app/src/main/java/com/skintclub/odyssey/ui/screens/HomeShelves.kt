package com.skintclub.odyssey.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.skintclub.odyssey.LocalDatabase
import com.skintclub.odyssey.constants.ThumbnailCornerRadius
import com.skintclub.odyssey.db.entities.EventWithSong
import com.skintclub.odyssey.db.eventsForCurrentProfile
import com.skintclub.odyssey.playback.queues.isBonusEpisode
import com.skintclub.odyssey.playback.queues.odysseyEpisodeToMediaMetadata
import com.skintclub.odyssey.ui.theme.capsuleColor
import com.skintclub.odyssey.viewmodels.OdysseyViewModel.OdysseyAlbum
import com.skintclub.odyssey.viewmodels.albumNumberOf
import java.time.LocalDate
import kotlin.random.Random

// The alternate Home page's shelves after Metrolist's (GPL-3.0, github.com/metrolistgroup/metrolist):
// new releases and albums for you.

/** This profile's play events, which Albums for you is picked from. */
@Composable
fun rememberPlayEvents(): List<EventWithSong> {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val events by remember(database) { database.eventsForCurrentProfile(context) }.collectAsState(initial = emptyList())
    return events
}

/** An episode in its album, for the New releases row. */
data class AlbumEpisode(val album: OdysseyAlbum, val index: Int) {
    val episode get() = album.episodes[index]
}

/** The latest episodes, newest first: the newest numbered albums' episodes from the last back,
 * leaving out bonus episodes. */
fun latestEpisodes(albums: List<OdysseyAlbum>, count: Int = 12): List<AlbumEpisode> =
    albums.filter { albumNumberOf(it.name) != null }
        .sortedByDescending { albumNumberOf(it.name) }
        .asSequence()
        .flatMap { album -> album.episodes.indices.reversed().asSequence().map { AlbumEpisode(album, it) } }
        .filterNot { isBonusEpisode(it.episode) }
        .take(count)
        .toList()

/** Albums not played yet: first the neighbors of the albums played most (by number, a few either
 * side), then a pick that changes once a day. */
fun albumsForYou(
    albums: List<OdysseyAlbum>,
    events: List<EventWithSong>,
    count: Int = 12,
): List<OdysseyAlbum> {
    val albumOf = HashMap<String, String>()
    albums.forEach { album -> album.episodes.forEach { episode -> (episode["id"] as? String)?.let { albumOf[it] = album.name } } }
    val timeByAlbum = events.groupBy { albumOf[it.event.songId] }
        .filterKeys { it != null }
        .mapValues { (_, plays) -> plays.sumOf { it.event.playTime } }
    val played = timeByAlbum.keys
    val candidates = albums.filter { it.name !in played && it.episodes.isNotEmpty() && albumNumberOf(it.name) != null }
    val byNumber = candidates.associateBy { albumNumberOf(it.name)!! }
    val near = timeByAlbum.entries.sortedByDescending { it.value }.take(5)
        .mapNotNull { albumNumberOf(it.key!!) }
        .flatMap { number -> (1..3).flatMap { listOf(number + it, number - it) } }
        .mapNotNull { byNumber[it] }
        .distinct()
    val daily = candidates.shuffled(Random(LocalDate.now().toEpochDay()))
    return (near + daily).distinct().take(count)
}

/** A row of episode covers to scroll through, each opening its episode page. */
@Composable
fun EpisodeShelf(
    episodes: List<AlbumEpisode>,
    navController: NavController,
) {
    val context = LocalContext.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(episodes, key = { "${it.album.name}/${it.index}" }) { item ->
            val metadata = remember(item) { odysseyEpisodeToMediaMetadata(context, item.episode, showEpisodeNumber = false) }
            // The episode's own art where it has some, the album cover otherwise.
            val cover = (item.episode["image_medium"] as? String)?.takeIf { it.isNotBlank() } ?: metadata.thumbnailUrl
            ShelfCard(
                imageUrl = cover,
                title = metadata.title,
                subtitle = item.album.name,
                onClick = { navController.navigate("odyssey_episode/${Uri.encode(item.album.name)}/${item.index}") },
            )
        }
    }
}

/** A row of album covers to scroll through, each opening its album. */
@Composable
fun AlbumShelf(
    albums: List<OdysseyAlbum>,
    navController: NavController,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(albums, key = { it.name }) { album ->
            ShelfCard(
                imageUrl = album.coverUrl,
                title = album.name,
                subtitle = "${album.episodes.size} episodes",
                onClick = { navController.navigate("odyssey_album/${Uri.encode(album.name)}") },
            )
        }
    }
}

@Composable
private fun ShelfCard(
    imageUrl: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val request = remember(imageUrl) { ImageRequest.Builder(context).data(imageUrl).size(320, 320).build() }
    Column(
        modifier = Modifier
            .width(140.dp)
            .clip(RoundedCornerShape(ThumbnailCornerRadius))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(ThumbnailCornerRadius))
                .background(MaterialTheme.colorScheme.capsuleColor),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
