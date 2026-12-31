package com.skintclub.odyssey.playback

import com.skintclub.odyssey.constants.RandomizerListMode
import com.skintclub.odyssey.playback.queues.isBonusEpisode
import com.skintclub.odyssey.playback.queues.isSubsequentPart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the randomizer's settings let it pick from. */
data class RandomizerFilter(
    val excludeBonusEpisodes: Boolean,
    val excludeSubsequentParts: Boolean,
    val listMode: RandomizerListMode,
    /** The blacklisted or whitelisted playlist's episodes, or null for no restriction. */
    val listEpisodeIds: Set<String>?,
    /** See [loggedOutEpisodeIds]. */
    val playableIds: Set<String>?,
) {
    fun allows(episode: Map<String, Any>): Boolean {
        val id = episode["id"] as? String
        val passesList = when {
            listEpisodeIds == null -> true
            listMode == RandomizerListMode.WHITELIST -> id in listEpisodeIds
            else -> id !in listEpisodeIds
        }
        return passesList &&
            !(excludeBonusEpisodes && isBonusEpisode(episode)) &&
            !(excludeSubsequentParts && isSubsequentPart(episode)) &&
            (playableIds == null || id in playableIds)
    }
}

/** The random episodes picked this session (album name, episode index), oldest first, and which
 * one is current - like a browser's history, but only for the randomizer, so the system back
 * button still leaves the details page in one press. */
data class RandomizerHistory(
    val picks: List<Pair<String, Int>> = emptyList(),
    val position: Int = -1,
    /** Goes up by one with every fresh pick, and every move between picks that didn't come from
     * the randomizer page, so the page can tell those from its own swipes. */
    val pickCount: Int = 0,
) {
    val current: Pair<String, Int>? get() = picks.getOrNull(position)
}

/**
 * The randomizer's picks. Shared by the dice button and its page, and the player's next and
 * previous buttons (see [RandomizerButtons]), which also work without the app's screens. Only for
 * the main thread.
 */
object Randomizer {
    private const val HISTORY_LIMIT = 100

    private val _history = MutableStateFlow(RandomizerHistory())
    val history = _history.asStateFlow()

    /** The shuffled, not-yet-served pool backing "Non-Repeating Randomizer": every eligible
     * (album name, episode index) pair for [bagFilter], consumed from the end until empty, then
     * rebuilt fresh (episodes can repeat across cycles, just not within one). */
    private var bag = mutableListOf<Pair<String, Int>>()

    /** The exact filter [bag] was built from; a pick with a different one invalidates the bag
     * immediately instead of finishing it out. */
    private var bagFilter: RandomizerFilter? = null

    /**
     * Picks an episode [filter] allows from [albums] (their names and episodes). Returns the album's
     * name and an index into its full, unfiltered episode list, or null if nothing is eligible.
     *
     * [nonRepeating] switches from an independent random pick every time (a random album,
     * weighted equally regardless of episode count, then a random episode within it) to drawing
     * from [bag] so the same episode can't repeat until every other eligible episode has been
     * served at least once.
     */
    fun pick(
        albums: List<Pair<String, List<Map<String, Any>>>>,
        filter: RandomizerFilter,
        nonRepeating: Boolean,
    ): Pair<String, Int>? {
        fun eligible() = albums.map { (name, episodes) ->
            episodes.indices.filter { filter.allows(episodes[it]) }.map { name to it }
        }
        if (!nonRepeating) return eligible().filter { it.isNotEmpty() }.randomOrNull()?.random()
        if (filter != bagFilter || bag.isEmpty()) {
            bag = eligible().flatten().shuffled().toMutableList()
            bagFilter = filter
        }
        return if (bag.isEmpty()) null else bag.removeAt(bag.lastIndex)
    }

    /** For when the episodes may have changed: the next pick starts a new [bag]. */
    fun emptyBag() {
        bag = mutableListOf()
        bagFilter = null
    }

    /** Records a fresh pick as the current one. Anything that was ahead of the current one (after
     * going back) is dropped, and only the newest [HISTORY_LIMIT] picks are kept. */
    fun record(pick: Pair<String, Int>) = add(_history.value.let { it.picks.take(it.position + 1) } + pick)

    /** Adds an episode that wasn't picked to the end of the list, as the current one. */
    fun append(episode: Pair<String, Int>) = add(_history.value.picks + episode)

    private fun add(picks: List<Pair<String, Int>>) {
        val kept = picks.takeLast(HISTORY_LIMIT)
        _history.value = RandomizerHistory(kept, kept.lastIndex, _history.value.pickCount + 1)
    }

    /** Makes the pick at [position] the current one. Doesn't touch [bag]: going back to an episode
     * doesn't make it eligible again. [fromPage] is for when the randomizer page is already on it. */
    fun moveTo(position: Int, fromPage: Boolean = false) {
        val history = _history.value
        if (position !in history.picks.indices || position == history.position) return
        _history.value = history.copy(position = position, pickCount = history.pickCount + if (fromPage) 0 else 1)
    }
}
