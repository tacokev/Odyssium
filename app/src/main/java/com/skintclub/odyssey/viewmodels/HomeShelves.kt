package com.skintclub.odyssey.viewmodels

import com.skintclub.odyssey.db.entities.EventWithSong
import com.skintclub.odyssey.playback.queues.isBonusEpisode
import com.skintclub.odyssey.viewmodels.OdysseyViewModel.OdysseyAlbum
import java.time.LocalDate
import kotlin.random.Random

/** The alternate Home page's rows, worked out from the library and the profile's listening. */
data class HomeShelves(
    val featured: List<FeaturedEpisode> = emptyList(),
    val continueListening: List<ContinueEpisode> = emptyList(),
    val latest: List<AlbumEpisode> = emptyList(),
    val forYou: List<OdysseyAlbum> = emptyList(),
)

/** One of the big posters at the top. */
data class FeaturedEpisode(
    val id: String,
    val title: String,
    val label: String,
    val imageUrl: String,
)

/** An episode the profile started and hasn't finished. */
data class ContinueEpisode(
    val id: String,
    val episode: OdysseySearchEpisode,
    val progress: EpisodeProgress,
)

/** An episode in its album. */
data class AlbumEpisode(val album: OdysseyAlbum, val index: Int) {
    val episode get() = album.episodes[index]

    /** The episode's own art where it has some, the album cover otherwise. */
    val coverUrl: String?
        get() = listOf("image_medium", "image_large")
            .firstNotNullOfOrNull { key -> (episode[key] as? String)?.takeIf(String::isNotBlank) }
}

private const val FEATURED_COUNT = 5

/** Less than this far in is more likely a stray tap than something to come back to. */
private const val CONTINUE_MIN_POSITION_MS = 10_000L

/** Past this much of an episode, only the credits are left. */
private const val CONTINUE_MAX_FRACTION = 0.97f

fun buildHomeShelves(
    feed: HomeFeed,
    searchIndex: OdysseySearchIndex,
    albums: List<OdysseyAlbum>,
    events: List<EventWithSong>,
    progress: Map<String, EpisodeProgress>,
): HomeShelves {
    val episodeById = searchIndex.episodes.associateBy { it.episode["id"] as? String }
    val latest = latestEpisodes(albums)
    val playTime = playTimeByAlbum(albums, events)
    return HomeShelves(
        featured = featuredEpisodes(feed, latest),
        continueListening = continueListening(episodeById, progress),
        latest = latest,
        forYou = albumsForYou(albums, playTime),
    )
}

/** The rows for a cold start, before the library has been read: [saved]'s, from the last launch,
 * with what's been listened to since ([local]). */
fun savedHomeShelves(
    feed: HomeFeed,
    saved: HomeShelves,
    local: Map<String, EpisodeProgress>,
): HomeShelves = saved.copy(
    // Without a feed yet, better none than ones it replaces a moment later.
    featured = featuredEpisodes(feed, latest = emptyList()),
    continueListening = continueListening(
        episodeById = saved.continueListening.associate { it.id to it.episode },
        progress = mergeProgress(saved.continueProgress, local),
    ),
)

/** How far the profile got into each Continue listening episode. */
val HomeShelves.continueProgress: Map<String, EpisodeProgress>
    get() = continueListening.associate { it.id to it.progress }

private fun EpisodeProgress.isUnderway() =
    !completed && positionMs >= CONTINUE_MIN_POSITION_MS && fraction < CONTINUE_MAX_FRACTION

/** The newest episodes and podcasts on the club, or the latest album episodes when the feed has
 * none. Videos and comics stay out: their art is the wrong shape for a poster. */
private fun featuredEpisodes(
    feed: HomeFeed,
    latest: List<AlbumEpisode>,
): List<FeaturedEpisode> {
    val fromFeed = feed.newContent.mapNotNull { content ->
        val kind = feed.kinds[content.id]
            ?.takeIf { it == NewContentKind.Episode || it == NewContentKind.Podcast }
            ?: return@mapNotNull null
        val image = content.thumbnailMedium?.takeIf(String::isNotBlank)
            ?: content.thumbnailSmall?.takeIf(String::isNotBlank)
            ?: return@mapNotNull null
        FeaturedEpisode(
            id = content.id,
            title = content.name,
            label = listOfNotNull(
                "New ${kind.label.lowercase()}",
                publishedLabel(content),
                content.mediaLength.takeIf { it >= 60_000 }?.let { "${it / 60_000} min" },
            ).joinToString(" · "),
            imageUrl = image,
        )
    }
    if (fromFeed.isNotEmpty()) return fromFeed.distinctBy { it.id }.take(FEATURED_COUNT)
    return latest.mapNotNull { item ->
        val id = item.episode["id"] as? String ?: return@mapNotNull null
        val image = listOf("image_medium", "image_large")
            .firstNotNullOfOrNull { key -> (item.episode[key] as? String)?.takeIf(String::isNotBlank) }
            ?: item.album.coverUrl
            ?: return@mapNotNull null
        FeaturedEpisode(
            id = id,
            title = item.episode["name"] as? String ?: return@mapNotNull null,
            label = item.album.name,
            imageUrl = image,
        )
    }.distinctBy { it.id }.take(FEATURED_COUNT)
}

/** Started but unfinished episodes, the last listened to first. */
private fun continueListening(
    episodeById: Map<String?, OdysseySearchEpisode>,
    progress: Map<String, EpisodeProgress>,
    count: Int = 12,
): List<ContinueEpisode> =
    progress.entries
        .filter { (_, saved) -> saved.isUnderway() }
        .sortedWith(compareBy(nullsLast(reverseOrder())) { it.value.updatedAt })
        .mapNotNull { (id, saved) -> episodeById[id]?.let { ContinueEpisode(id, it, saved) } }
        .take(count)

/** The latest episodes, newest first: the newest numbered albums' episodes from the last back,
 * leaving out bonus episodes. */
private fun latestEpisodes(albums: List<OdysseyAlbum>, count: Int = 12): List<AlbumEpisode> =
    albums.filter { albumNumberOf(it.name) != null }
        .sortedByDescending { albumNumberOf(it.name) }
        .asSequence()
        .flatMap { album -> album.episodes.indices.reversed().asSequence().map { AlbumEpisode(album, it) } }
        .filterNot { isBonusEpisode(it.episode) }
        .take(count)
        .toList()

/** How long the profile has played each album in the app, by album name. */
private fun playTimeByAlbum(albums: List<OdysseyAlbum>, events: List<EventWithSong>): Map<String, Long> {
    val albumOf = HashMap<String, String>()
    albums.forEach { album -> album.episodes.forEach { episode -> (episode["id"] as? String)?.let { albumOf[it] = album.name } } }
    val playTime = HashMap<String, Long>()
    events.forEach { play -> albumOf[play.event.songId]?.let { playTime.merge(it, play.event.playTime, Long::plus) } }
    return playTime
}

/** Albums not played yet: first the neighbors of the albums played most (by number, a few either
 * side), then a pick that changes once a day. */
private fun albumsForYou(
    albums: List<OdysseyAlbum>,
    playTime: Map<String, Long>,
    count: Int = 12,
): List<OdysseyAlbum> {
    val candidates = albums.filter { it.name !in playTime && it.episodes.isNotEmpty() && albumNumberOf(it.name) != null }
    val byNumber = candidates.associateBy { albumNumberOf(it.name)!! }
    val near = playTime.entries.sortedByDescending { it.value }.take(5)
        .mapNotNull { albumNumberOf(it.key) }
        .flatMap { number -> (1..3).flatMap { listOf(number + it, number - it) } }
        .mapNotNull { byNumber[it] }
        .distinct()
    val daily = candidates.shuffled(Random(LocalDate.now().toEpochDay()))
    return (near + daily).distinctBy { it.name }.take(count)
}
