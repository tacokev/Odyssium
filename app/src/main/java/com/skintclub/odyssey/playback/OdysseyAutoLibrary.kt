package com.skintclub.odyssey.playback

import android.content.Context
import androidx.media3.exoplayer.offline.Download
import com.skintclub.odyssey.club.ClubClient
import com.skintclub.odyssey.club.ClubGrouping
import com.skintclub.odyssey.club.ClubPlaylistOption
import com.skintclub.odyssey.club.LocalPlaylistStore
import com.skintclub.odyssey.club.OdysseyLiveLibrary
import com.skintclub.odyssey.club.withLocalPlaylists
import com.skintclub.odyssey.constants.ClubViewerIdKey
import com.skintclub.odyssey.constants.ClubAccessTokenKey
import com.skintclub.odyssey.constants.ExcludeBonusEpisodesKey
import com.skintclub.odyssey.constants.RadioModeKey
import com.skintclub.odyssey.constants.RandomizerListMode
import com.skintclub.odyssey.constants.RandomizerListModeKey
import com.skintclub.odyssey.constants.RandomizerNonRepeatingKey
import com.skintclub.odyssey.constants.RandomizerPlaylistIdKey
import com.skintclub.odyssey.constants.ExcludeSubsequentPartsKey
import com.skintclub.odyssey.extensions.toEnum
import com.skintclub.odyssey.playback.queues.OdysseyQueue
import com.skintclub.odyssey.playback.queues.Queue
import com.skintclub.odyssey.playback.queues.isBonusEpisode
import com.skintclub.odyssey.playback.queues.isSubsequentPart
import com.skintclub.odyssey.utils.dataStore
import com.skintclub.odyssey.viewmodels.albumNumberOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** An album as Android Auto lists it. */
class AutoAlbum(val name: String, val imageUrl: String?, val episodes: List<Map<String, Any>>)

/** Something to play: [episodes] queued, starting at [index]. */
class AutoPlayable(val title: String, val episodes: List<Map<String, Any>>, val index: Int = 0)

/**
 * The app's content for Android Auto and voice search, read from what the app has open (see
 * [OdysseyLiveLibrary]) or, when the app isn't open - the usual case in the car - from the
 * grouping cache, so it works without the app's screens ever being shown. Mirrors what the
 * app's own Albums, Liked, Downloaded and playlist screens list.
 */
class OdysseyAutoLibrary(
    private val context: Context,
    private val downloadUtil: DownloadUtil,
) {
    private val clubClient = ClubClient(context)
    private val localPlaylistStore = LocalPlaylistStore(context)

    suspend fun groupings(): List<ClubGrouping> {
        OdysseyLiveLibrary.groupings.value?.let { return it }
        val club = clubClient.getCachedGroupings()
        val local = runCatching { localPlaylistStore.playlists.first() }.getOrDefault(emptyList())
        return withLocalPlaylists(club, local, context.dataStore.data.first()[ClubViewerIdKey])
    }

    /** Every album, newest first (numbered albums by number, then the unnumbered ones). */
    suspend fun albums(groupings: List<ClubGrouping>? = null): List<AutoAlbum> {
        val all = groupings ?: groupings()
        val covers = all.filter { it.type == "Album" }.associate { it.name to it.imageUrl }
        return clubClient.albumEpisodesFrom(all)
            .groupBy { it["album_name"] as? String ?: "" }
            .map { (name, episodes) -> AutoAlbum(name, covers[name]?.takeIf { it.isNotBlank() }, episodes) }
            .sortedWith(compareBy<AutoAlbum>({ albumNumberOf(it.name) == null }, { -(albumNumberOf(it.name) ?: 0.0) }, { it.name }))
    }

    suspend fun albumEpisodes(): List<Map<String, Any>> = albums().flatMap { it.episodes }

    suspend fun liked(): List<Map<String, Any>> = albumEpisodes().filter { it["is_bookmarked"] == true }

    suspend fun downloaded(): List<Map<String, Any>> {
        val downloads = downloadUtil.downloads.value
        return albumEpisodes().filter { episode ->
            val id = episode["id"] as? String
            id != null && downloads[id]?.state == Download.STATE_COMPLETED
        }
    }

    suspend fun playlists(): List<ClubPlaylistOption> = clubClient.playlistsFrom(groupings()).filter { it.episodeCount > 0 }

    suspend fun playlistEpisodes(playlistId: String): List<Map<String, Any>> =
        clubClient.playlistEpisodesFrom(groupings(), playlistId)

    /** A random episode, following the randomizer's bonus and later-part settings, queued with
     * the rest of its album so a multi-part story carries on. Logged out in Radio Mode, it's one
     * that plays in full. */
    suspend fun random(): AutoPlayable? {
        val prefs = context.dataStore.data.first()
        val excludeBonus = prefs[ExcludeBonusEpisodesKey] ?: true
        val excludeLaterParts = prefs[ExcludeSubsequentPartsKey] ?: true
        val playableIds = loggedOutEpisodeIds(
            context,
            loggedIn = prefs[ClubAccessTokenKey] != null,
            radioMode = prefs[RadioModeKey] ?: false,
        )?.ifEmpty { null }
        val albums = albums()
        val (album, index) = albums
            .flatMap { album -> album.episodes.indices.map { album to it } }
            .filter { (album, index) ->
                val episode = album.episodes[index]
                !(excludeBonus && isBonusEpisode(episode)) && !(excludeLaterParts && isSubsequentPart(episode)) &&
                    (playableIds == null || (episode["id"] as? String) in playableIds)
            }
            .randomOrNull() ?: return null
        return AutoPlayable(album.name, album.episodes, index)
    }

    /** The randomizer's next pick, with all its settings. For the main thread, as [Randomizer] is. */
    suspend fun pickForRandomizer(): Pair<String, Int>? {
        val (albums, filter, nonRepeating) = withContext(Dispatchers.IO) {
            val prefs = context.dataStore.data.first()
            val all = groupings()
            val listMode = prefs[RandomizerListModeKey].toEnum(RandomizerListMode.OFF)
            val filter = RandomizerFilter(
                excludeBonusEpisodes = prefs[ExcludeBonusEpisodesKey] ?: true,
                excludeSubsequentParts = prefs[ExcludeSubsequentPartsKey] ?: true,
                listMode = listMode,
                listEpisodeIds = prefs[RandomizerPlaylistIdKey]
                    ?.takeIf { listMode != RandomizerListMode.OFF && it.isNotBlank() }
                    ?.let { clubClient.playlistEpisodeIds(all, it) },
                playableIds = loggedOutEpisodeIds(
                    context,
                    loggedIn = prefs[ClubAccessTokenKey] != null,
                    radioMode = prefs[RadioModeKey] ?: false,
                ),
            )
            Triple(albums(all).map { it.name to it.episodes }, filter, prefs[RandomizerNonRepeatingKey] ?: true)
        }
        return Randomizer.pick(albums, filter, nonRepeating)
    }

    fun queueOf(episodes: List<Map<String, Any>>, index: Int): Queue = OdysseyQueue(context, episodes, index)

    /**
     * What a spoken request names ("the vault", "episode 100", "liked episodes", an album or
     * a playlist), for "play ... on Odyssium". An episode plays with the rest of its album
     * after it; a blank or "something" request plays a random episode.
     */
    suspend fun resolveVoiceQuery(rawQuery: String): AutoPlayable? {
        val query = normalizeSpoken(rawQuery)
        if (query.isEmpty() || query in anythingQueries) return random()
        if (query in likedQueries) return liked().takeIf { it.isNotEmpty() }?.let { AutoPlayable("Liked", it) }
        if (query in downloadQueries) return downloaded().takeIf { it.isNotEmpty() }?.let { AutoPlayable("Downloaded", it) }

        val all = groupings()
        val albums = albums(all)
        episodeNumberOf(query)?.let { number ->
            albums.forEach { album ->
                val index = album.episodes.indexOfFirst { episodeNumberIn(it) == number }
                if (index >= 0) return AutoPlayable(album.name, album.episodes, index)
            }
        }

        val bestEpisode = albums
            .flatMap { album -> album.episodes.indices.map { album to it } }
            .map { (album, index) -> Triple(album, index, matchScore(query, spokenTitle(album.episodes[index]))) }
            .filter { it.third > 0 }
            // Ties (every part of a multi-part story) go to the earliest part.
            .maxWithOrNull(compareBy<Triple<AutoAlbum, Int, Int>> { it.third }.thenByDescending { partNumberIn(it.first.episodes[it.second]) ?: 0 })
        val bestAlbum = albums
            .map { it to matchScore(query, normalizeSpoken(it.name.replace(albumPrefixRegex, ""))) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
        val bestPlaylist = clubClient.playlistsFrom(all)
            .map { it to matchScore(query, normalizeSpoken(it.name)) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }

        // An exact album or playlist name beats a looser episode match; otherwise the episode.
        val episodeScore = bestEpisode?.third ?: 0
        if (bestPlaylist != null && bestPlaylist.second == EXACT && episodeScore < EXACT) {
            val episodes = clubClient.playlistEpisodesFrom(all, bestPlaylist.first.id)
            if (episodes.isNotEmpty()) return AutoPlayable(bestPlaylist.first.name, episodes)
        }
        if (bestAlbum != null && bestAlbum.second == EXACT && episodeScore < EXACT) {
            return AutoPlayable(bestAlbum.first.name, bestAlbum.first.episodes)
        }
        if (bestEpisode != null) return AutoPlayable(bestEpisode.first.name, bestEpisode.first.episodes, bestEpisode.second)
        if (bestAlbum != null) return AutoPlayable(bestAlbum.first.name, bestAlbum.first.episodes)
        return null
    }

    /** Episodes and albums matching a search typed (or said) in Android Auto's search. */
    suspend fun search(rawQuery: String): Pair<List<Pair<AutoAlbum, Int>>, List<AutoAlbum>> {
        val query = normalizeSpoken(rawQuery)
        if (query.isEmpty()) return emptyList<Pair<AutoAlbum, Int>>() to emptyList()
        val albums = albums()
        val number = episodeNumberOf(query)
        val episodes = albums
            .flatMap { album -> album.episodes.indices.map { album to it } }
            .map { (album, index) ->
                val episode = album.episodes[index]
                val score = if (number != null && episodeNumberIn(episode) == number) EXACT + 1 else matchScore(query, spokenTitle(episode))
                Triple(album, index, score)
            }
            .filter { it.third > 0 }
            .sortedByDescending { it.third }
            .take(MAX_SEARCH_RESULTS)
            .map { it.first to it.second }
        val matchingAlbums = albums
            .map { it to matchScore(query, normalizeSpoken(it.name.replace(albumPrefixRegex, ""))) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(MAX_SEARCH_RESULTS)
            .map { it.first }
        return episodes to matchingAlbums
    }

    companion object {
        private const val EXACT = 100
        private const val MAX_SEARCH_RESULTS = 30

        private val anythingQueries = setOf("something", "anything", "random", "a random episode", "random episode", "an episode", "episode", "episodes")
        private val likedQueries = setOf("liked", "liked episodes", "my liked episodes", "likes", "my likes", "favorites", "my favorites", "favorite episodes", "bookmarks", "bookmarked episodes")
        private val downloadQueries = setOf("downloads", "my downloads", "downloaded", "downloaded episodes")

        private val albumPrefixRegex = Regex("""^#\s*\d+\s*(½|1/2|\.5)?\s*[:.\-]?\s*""")
        private val appNameSuffixRegex = Regex("""\s+(on|in|from|using|with)\s+(the\s+)?odyssium(\s+(debug|app))?$""")
        private val episodeNumberRegex = Regex("""^#\s*(\d+)""")
        private val partRegex = Regex("""\bpart\s+(\d+)""")
        private val numberWords = mapOf(
            "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5",
            "six" to "6", "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10",
        )
        /** What people say before an episode's name that isn't part of it. */
        private val spokenPrefixes = listOf(
            "adventures in odyssey episode ", "adventures in odyssey ", "odyssey episode ",
            "the episode ", "episode number ", "episode ", "number ", "the odyssey episode ", "odyssey ",
        )

        /** Lowercase words and digits, number words as digits ("part two" -> "part 2"), and
         * any "adventures in odyssey" / "episode" lead-in dropped. */
        fun normalizeSpoken(text: String): String {
            var t = text.lowercase()
                .replace("&", " and ")
                .replace(Regex("['’`]"), "")
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
                .split(" ")
                .joinToString(" ") { numberWords[it] ?: it }
            // The assistant normally drops "on Odyssium" itself, but not always.
            t = t.replace(appNameSuffixRegex, "")
            spokenPrefixes.firstOrNull { t.startsWith(it) }?.let { t = t.removePrefix(it) }
            return t.trim()
        }

        /** An episode's name as it'd be said: no "#123:" in front. */
        private fun spokenTitle(episode: Map<String, Any>): String =
            normalizeSpoken((episode["name"] as? String).orEmpty().replace(albumPrefixRegex, ""))

        private fun episodeNumberIn(episode: Map<String, Any>): Int? =
            (episode["short_name"] as? String)?.let { episodeNumberRegex.find(it) }?.groupValues?.get(1)?.toIntOrNull()

        private fun partNumberIn(episode: Map<String, Any>): Int? =
            partRegex.find(spokenTitle(episode))?.groupValues?.get(1)?.toIntOrNull()

        /** "100", "number 100", "episode 100" (already stripped to "100") as an episode number. */
        private fun episodeNumberOf(query: String): Int? = query.toIntOrNull()

        /** How well [query] names [title]: exact, then the name without its part, then a
         * prefix, then contained, then every word somewhere in it; 0 for no match. */
        private fun matchScore(query: String, title: String): Int {
            if (title.isEmpty()) return 0
            val bareTitle = title.replace(Regex("""\s*part\s+\d+(\s+of\s+\d+)?$"""), "").trim()
            val withoutArticle = { s: String -> s.removePrefix("the ").removePrefix("a ").removePrefix("an ") }
            val q = withoutArticle(query)
            return when {
                query == title || q == withoutArticle(title) -> EXACT
                query == bareTitle || q == withoutArticle(bareTitle) -> EXACT - 5
                title.startsWith(query) || withoutArticle(title).startsWith(q) -> 70
                title.contains(q) -> 50
                q.split(" ").filter { it.length > 1 }.let { words -> words.isNotEmpty() && words.all { title.contains(it) } } -> 30
                else -> 0
            }
        }
    }
}
